package io.github.stardust.myvodafone.core.security

import android.content.Context
import io.github.stardust.myvodafone.domain.model.LineType
import org.json.JSONArray
import org.json.JSONObject

/**
 * One saved number, described without its password.
 *
 * <p>The sign-in screen draws this list before anything is unlocked: the number, what kind of line
 * it is, an optional name and when it was last used. There is no password and no token here, which
 * is why the index can live in plain preferences while the sessions themselves stay sealed with the
 * device key.
 */
data class SavedAccountMeta(
    /** Normalized 11-digit phone number: the same key the session store uses. */
    val id: String,
    val phone: String,
    /** The name the person gave the line, or blank when they did not give one. */
    val label: String,
    val lineType: LineType,
    val lastUsedMillis: Long
)

/**
 * The index of saved numbers: a JSON array in its own preferences file.
 *
 * <p>It is deliberately separate from [MultiSessionStore]. Signing out clears the sessions; the
 * numbers stay, so the next sign-in is a password and not a password plus eleven digits. Everything
 * that can be decided without a device - the codec, the ordering, renaming and removing - is in the
 * companion object and tested on the JVM.
 */
class SavedAccountsIndex(private val storage: Storage) {

    /** The small piece of storage this needs, so the encoding can be tested without Android. */
    interface Storage {
        fun read(): String?
        fun write(value: String)
    }

    /** Every saved number, most recently used first. */
    fun list(): List<SavedAccountMeta> = decode(storage.read())

    /**
     * Adds a number, or updates the one already saved under it.
     *
     * <p>A name the person typed earlier is kept when this call has none to offer: signing in again
     * from the form must not silently drop the label they gave the line.
     */
    fun upsert(
        phone: String,
        label: String,
        lineType: LineType,
        now: Long = System.currentTimeMillis()
    ): List<SavedAccountMeta> {
        val id = normalize(phone)
        if (id.isEmpty()) return list()
        val current = list()
        val existing = current.firstOrNull { it.id == id }
        val kept = if (label.isBlank()) existing?.label.orEmpty() else label.trim()
        val merged = SavedAccountMeta(
            id = id,
            phone = id,
            label = kept,
            lineType = lineType,
            lastUsedMillis = now
        )
        val next = sortByUse(current.filterNot { it.id == id } + merged)
        save(next)
        return next
    }

    /** Gives a saved number a new name, keeping its place in the list. */
    fun rename(id: String, newLabel: String): List<SavedAccountMeta> {
        val key = normalize(id)
        val next = sortByUse(
            list().map { if (it.id == key) it.copy(label = newLabel.trim()) else it }
        )
        save(next)
        return next
    }

    /** Drops a number from the index. The session, if any, is the caller's to remove. */
    fun remove(id: String): List<SavedAccountMeta> {
        val key = normalize(id)
        val next = list().filterNot { it.id == key }
        save(next)
        return next
    }

    /** Marks a number as the one just used, so it moves to the top of the list. */
    fun touch(id: String, now: Long = System.currentTimeMillis()): List<SavedAccountMeta> {
        val key = normalize(id)
        val next = sortByUse(list().map { if (it.id == key) it.copy(lastUsedMillis = now) else it })
        save(next)
        return next
    }

    private fun save(list: List<SavedAccountMeta>) {
        storage.write(encode(list))
    }

    companion object {
        private const val PREFS = "saved-accounts-index-v1"
        private const val ENTRY = "items"

        private const val K_ID = "id"
        private const val K_PHONE = "phone"
        private const val K_LABEL = "label"
        private const val K_LINE_TYPE = "lineType"
        private const val K_LAST_USED = "lastUsed"

        /** The index as one JSON string. */
        @JvmStatic
        fun encode(list: List<SavedAccountMeta>): String {
            val array = JSONArray()
            for (item in list) {
                array.put(
                    JSONObject()
                        .put(K_ID, item.id)
                        .put(K_PHONE, item.phone)
                        .put(K_LABEL, item.label)
                        .put(K_LINE_TYPE, item.lineType.name)
                        .put(K_LAST_USED, item.lastUsedMillis)
                )
            }
            return array.toString()
        }

        /**
         * The index back, most recently used first.
         *
         * <p>An entry that cannot be read is skipped instead of costing the whole list: a half-written
         * file must not leave the person with no saved numbers at all.
         */
        @JvmStatic
        fun decode(raw: String?): List<SavedAccountMeta> {
            if (raw.isNullOrBlank()) return emptyList()
            val array = try {
                JSONArray(raw)
            } catch (unreadable: Exception) {
                return emptyList()
            }
            val items = ArrayList<SavedAccountMeta>(array.length())
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val phone = normalize(item.optString(K_PHONE).ifBlank { item.optString(K_ID) })
                if (phone.isEmpty()) continue
                val type = LineType.entries.firstOrNull { it.name == item.optString(K_LINE_TYPE) }
                    ?: LineType.FLEX
                items.add(
                    SavedAccountMeta(
                        id = normalize(item.optString(K_ID)).ifEmpty { phone },
                        phone = phone,
                        label = item.optString(K_LABEL),
                        lineType = type,
                        lastUsedMillis = item.optLong(K_LAST_USED, 0L)
                    )
                )
            }
            return sortByUse(items)
        }

        /** Newest first: the line opened last is the one most likely to be wanted again. */
        @JvmStatic
        fun sortByUse(list: List<SavedAccountMeta>): List<SavedAccountMeta> =
            list.sortedWith(compareByDescending<SavedAccountMeta> { it.lastUsedMillis }.thenBy { it.phone })

        /**
         * The eleven local digits of an Egyptian mobile number, whatever shape it arrived in: the
         * operator answers with the country code sometimes, and the same line must be one entry.
         */
        @JvmStatic
        fun normalize(phone: String?): String {
            val digits = (phone ?: "").filter { it.isDigit() }
            return when {
                digits.length == 12 && digits.startsWith("20") -> "0" + digits.substring(2)
                digits.length == 11 && digits.startsWith("0") -> digits
                digits.length == 10 && digits.startsWith("1") -> "0" + digits
                else -> digits
            }
        }

        @JvmStatic
        fun forContext(context: Context): SavedAccountsIndex {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            return SavedAccountsIndex(object : Storage {
                override fun read(): String? = prefs.getString(ENTRY, null)
                override fun write(value: String) {
                    prefs.edit().putString(ENTRY, value).apply()
                }
            })
        }
    }
}
