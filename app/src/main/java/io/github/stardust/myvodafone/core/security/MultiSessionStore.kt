package io.github.stardust.myvodafone.core.security

import android.content.Context
import io.github.stardust.myvodafone.domain.model.LineType
import io.github.stardust.myvodafone.domain.model.SavedLine
import org.json.JSONArray
import org.json.JSONObject

/**
 * Every line the app is signed in to, with the one currently shown.
 *
 * <p>The whole list is sealed with the device key, so a copy of the file is useless elsewhere. Only
 * tokens are held: the password is never stored, here or anywhere else.
 *
 * <p>Upgrading from v1.0.4 must not cost a sign-in, so [migrateFromV1IfNeeded] reads the single
 * session that build saved (same preference file, same entry, same keystore alias) and carries it
 * into this store the first time the new build runs.
 */
class MultiSessionStore(
    private val storage: Storage,
    private val box: SecretBox
) {

    /** The small piece of storage this needs, so the encoding can be tested without Android. */
    interface Storage {
        fun read(): String?
        fun write(value: String)
        fun clear()
    }

    /** Everything the store keeps: the lines and which of them is shown. */
    data class Snapshot(val lines: List<SavedLine> = emptyList(), val activeLineId: String? = null)

    fun load(): Snapshot {
        val stored = storage.read() ?: return Snapshot()
        val plain = box.open(stored) ?: return Snapshot()
        return try {
            decode(plain)
        } catch (unreadable: Exception) {
            Snapshot()
        }
    }

    fun save(snapshot: Snapshot) {
        val encoded = encode(snapshot)
        val sealed = encoded?.let { box.seal(it) }
        if (sealed == null) storage.clear() else storage.write(sealed)
    }

    /** Adds or replaces one line and makes it the active one. */
    fun saveLine(line: SavedLine): Snapshot {
        val current = load()
        val lines = current.lines.filterNot { it.id == line.id } + line
        val next = Snapshot(lines, line.id)
        save(next)
        return next
    }

    /**
     * Replaces one line in place, leaving which line is shown alone.
     *
     * <p>A background read renews a token for every line it reads. It must not decide what the app is
     * showing, so this is the write it uses: [saveLine] makes the line it saves the active one.
     */
    fun updateLine(line: SavedLine): Snapshot {
        val current = load()
        if (current.lines.none { it.id == line.id }) return current
        val next = current.copy(lines = current.lines.map { if (it.id == line.id) line else it })
        save(next)
        return next
    }

    fun setActive(id: String): Snapshot {
        val current = load()
        val next = current.copy(activeLineId = if (current.lines.any { it.id == id }) id else current.activeLineId)
        save(next)
        return next
    }

    /** Drops one line; the first remaining line becomes active when the active one is removed. */
    fun remove(id: String): Snapshot {
        val current = load()
        val lines = current.lines.filterNot { it.id == id }
        val active = when {
            lines.isEmpty() -> null
            current.activeLineId != id -> current.activeLineId
            else -> lines.first().id
        }
        val next = Snapshot(lines, active)
        save(next)
        return next
    }

    fun active(): SavedLine? {
        val current = load()
        return current.lines.firstOrNull { it.id == current.activeLineId } ?: current.lines.firstOrNull()
    }

    fun clear() = storage.clear()

    /**
     * Carries the v1.0.4 session into this store, once.
     *
     * @param legacy reads the old entry, or null when the old build left nothing.
     * @param forget clears the old entry after a successful migration.
     * @return true when a session was carried over.
     */
    fun migrateFromV1IfNeeded(legacy: () -> String?, forget: () -> Unit = {}): Boolean {
        val current = load()
        val stored = legacy() ?: return false
        // Nothing to do when the new store already has a line for that number.
        val plain = box.open(stored) ?: return false
        val line = lineFromV1(plain) ?: return false
        if (current.lines.any { it.phone == line.phone }) {
            forget()
            return false
        }
        save(Snapshot(current.lines + line, current.activeLineId ?: line.id))
        forget()
        return true
    }

    /** The JSON v1.0.4 wrote: phone, access, refresh, expires. */
    private fun lineFromV1(plain: String): SavedLine? = try {
        val json = JSONObject(plain)
        val phone = json.optString("phone", "")
        val access = json.optString("access", "")
        if (phone.isEmpty() || access.isEmpty()) {
            null
        } else {
            SavedLine(
                id = phone,
                label = "خطي",
                phone = phone,
                accessToken = access,
                refreshToken = json.optString("refresh", "").ifEmpty { null },
                expiresAt = json.optLong("expires", 0L),
                lineType = LineType.FLEX,
                addedAt = System.currentTimeMillis()
            )
        }
    } catch (unreadable: Exception) {
        null
    }

    companion object {
        private const val PREFS = "sessions-v2"
        private const val ENTRY = "lines"

        /** The preference file and entry v1.0.4 used, read once during the upgrade. */
        const val V1_PREFS = "session"
        const val V1_ENTRY = "payload"

        @JvmStatic
        fun forContext(context: Context): MultiSessionStore {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            return MultiSessionStore(
                object : Storage {
                    override fun read(): String? = prefs.getString(ENTRY, null)
                    override fun write(value: String) {
                        prefs.edit().putString(ENTRY, value).apply()
                    }
                    override fun clear() {
                        prefs.edit().remove(ENTRY).apply()
                    }
                },
                KeystoreCrypto()
            )
        }

        /** The old build's stored session, for the one-time migration. */
        @JvmStatic
        fun legacyPayload(context: Context): String? =
            context.getSharedPreferences(V1_PREFS, Context.MODE_PRIVATE).getString(V1_ENTRY, null)

        @JvmStatic
        fun forgetLegacy(context: Context) {
            context.getSharedPreferences(V1_PREFS, Context.MODE_PRIVATE).edit().remove(V1_ENTRY).apply()
        }

        @JvmStatic
        fun encode(snapshot: Snapshot): String? = try {
            val json = JSONObject()
            json.put("active", snapshot.activeLineId ?: "")
            val lines = JSONArray()
            for (line in snapshot.lines) {
                lines.put(JSONObject().apply {
                    put("id", line.id)
                    put("label", line.label)
                    put("phone", line.phone)
                    put("access", line.accessToken)
                    put("refresh", line.refreshToken ?: "")
                    put("expires", line.expiresAt)
                    put("lineType", line.lineType.name)
                    put("addedAt", line.addedAt)
                })
            }
            json.put("lines", lines)
            json.toString()
        } catch (unwritable: Exception) {
            null
        }

        @JvmStatic
        fun decode(plain: String): Snapshot {
            val json = JSONObject(plain)
            val lines = ArrayList<SavedLine>()
            val array = json.optJSONArray("lines")
            for (i in 0 until (array?.length() ?: 0)) {
                val item = array?.optJSONObject(i) ?: continue
                val phone = item.optString("phone", "")
                if (phone.isEmpty()) continue
                lines.add(
                    SavedLine(
                        id = item.optString("id", phone),
                        label = item.optString("label", "خطي"),
                        phone = phone,
                        accessToken = item.optString("access", ""),
                        refreshToken = item.optString("refresh", "").ifEmpty { null },
                        expiresAt = item.optLong("expires", 0L),
                        lineType = LineType.entries.firstOrNull { it.name == item.optString("lineType", "") }
                            ?: LineType.FLEX,
                        addedAt = item.optLong("addedAt", 0L)
                    )
                )
            }
            val active = json.optString("active", "")
            return Snapshot(lines, active.ifEmpty { null })
        }
    }
}
