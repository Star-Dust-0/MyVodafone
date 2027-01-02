package io.github.stardust.myvodafone.data.local

import android.content.Context
import io.github.stardust.myvodafone.core.format.DataUnit
import io.github.stardust.myvodafone.domain.model.AccountSnapshot
import io.github.stardust.myvodafone.domain.model.ConsumptionCounter
import io.github.stardust.myvodafone.domain.model.LineType
import io.github.stardust.myvodafone.domain.model.QuotaBucket
import org.json.JSONArray
import org.json.JSONObject

/**
 * Keeps the last reading of each line, so the app opens with figures instead of a spinner and
 * switching lines is instant rather than a shimmer.
 *
 * <p>v2.1.0 kept one reading under one key, so a second line overwrote the first and every switch
 * began from an empty screen. A reading belongs to the line it was read from: it is stored under that
 * line's id, and a line whose reading is missing simply has none. The old single key is still read
 * once, so an upgrade does not cost the reading the app already had.
 *
 * <p>Allowances and consumption counters are stored as they are, with their decimals: a data line's
 * 12.5 GB has to come back as 12.5 GB, not as 12.
 */
class AccountCache(private val storage: Storage) {

    /** The small piece of storage this needs, so the encoding can be tested without Android. */
    interface Storage {
        fun read(key: String): String?
        fun write(key: String, value: String)
        fun clear(key: String)

        /** Every key the store holds, so a sign-out can drop all of them. */
        fun keys(): Set<String>
    }

    /** The reading kept for one line, or null when that line has none. */
    fun load(lineId: String?): AccountSnapshot? {
        if (lineId.isNullOrBlank()) return decode(storage.read(LEGACY_ENTRY))
        return decode(storage.read(entryFor(lineId)))
    }

    /** Keeps a line's reading, or forgets it when there is nothing to keep. */
    fun save(lineId: String?, account: AccountSnapshot?) {
        if (lineId.isNullOrBlank()) return
        if (account == null) {
            clear(lineId)
            return
        }
        val encoded = encode(account)
        if (encoded == null) storage.clear(entryFor(lineId)) else storage.write(entryFor(lineId), encoded)
    }

    /** Forgets one line's reading, leaving every other line's alone. */
    fun clear(lineId: String?) {
        if (lineId.isNullOrBlank()) return
        storage.clear(entryFor(lineId))
    }

    /** Forgets every reading: what a sign-out does. */
    fun clearAll() {
        for (key in storage.keys()) {
            if (key.startsWith(ENTRY_PREFIX) || key == LEGACY_ENTRY) storage.clear(key)
        }
    }

    companion object {
        private const val PREFS = "account-cache"

        /** The one key v2.1.0 wrote, still read so an upgrade keeps its reading. */
        private const val LEGACY_ENTRY = "last-reading"

        private const val ENTRY_PREFIX = "last-reading:"

        private fun entryFor(lineId: String): String = ENTRY_PREFIX + lineId

        @JvmStatic
        fun forContext(context: Context): AccountCache {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            return AccountCache(object : Storage {
                override fun read(key: String): String? = prefs.getString(key, null)
                override fun write(key: String, value: String) {
                    prefs.edit().putString(key, value).apply()
                }
                override fun clear(key: String) {
                    prefs.edit().remove(key).apply()
                }
                override fun keys(): Set<String> = prefs.all.keys.toSet()
            })
        }

        @JvmStatic
        fun encode(account: AccountSnapshot): String? = try {
            val json = JSONObject()
            json.put("name", account.name ?: "")
            json.put("phone", account.phone)
            json.put("plan", account.planName)
            json.put("balance", account.balance)
            json.put("currency", account.currency)
            json.put("lineType", account.lineType.name)
            json.put("readAt", account.readAtMillis)
            val quotas = JSONArray()
            for (bucket in account.quotaBuckets) {
                quotas.put(JSONObject().apply {
                    put("type", bucket.type)
                    put("title", bucket.titleAr)
                    put("unit", bucket.unit.name)
                    put("remaining", bucket.remaining)
                    put("total", bucket.total)
                    put("used", bucket.used)
                    put("renewal", bucket.renewalDate)
                    put("days", bucket.daysToRenewal)
                    put("allowance", bucket.planAllowance)
                })
            }
            json.put("quotas", quotas)
            val counters = JSONArray()
            for (counter in account.counters) {
                counters.put(JSONObject().apply {
                    put("type", counter.type)
                    put("title", counter.titleAr)
                    put("unit", counter.unit.name)
                    put("used", counter.used)
                    put("renewal", counter.renewalDate)
                })
            }
            json.put("counters", counters)
            json.toString()
        } catch (unwritable: Exception) {
            null
        }

        @JvmStatic
        fun decode(stored: String?): AccountSnapshot? {
            if (stored.isNullOrEmpty()) return null
            return try {
                val json = JSONObject(stored)
                val quotas = ArrayList<QuotaBucket>()
                val list = json.optJSONArray("quotas")
                for (i in 0 until (list?.length() ?: 0)) {
                    val item = list?.optJSONObject(i) ?: continue
                    quotas.add(
                        QuotaBucket(
                            type = item.optString("type", ""),
                            titleAr = item.optString("title", ""),
                            unit = unit(item.optString("unit", "")),
                            remaining = item.optDouble("remaining", 0.0),
                            total = item.optDouble("total", 0.0),
                            used = item.optDouble("used", 0.0),
                            renewalDate = item.optString("renewal", ""),
                            daysToRenewal = item.optInt("days", 0),
                            planAllowance = item.optDouble("allowance", 0.0)
                        )
                    )
                }
                val counters = ArrayList<ConsumptionCounter>()
                val counterList = json.optJSONArray("counters")
                for (i in 0 until (counterList?.length() ?: 0)) {
                    val item = counterList?.optJSONObject(i) ?: continue
                    counters.add(
                        ConsumptionCounter(
                            type = item.optString("type", ""),
                            titleAr = item.optString("title", ""),
                            unit = unit(item.optString("unit", "")),
                            used = item.optDouble("used", 0.0),
                            renewalDate = item.optString("renewal", "")
                        )
                    )
                }
                AccountSnapshot(
                    name = emptyToNull(json.optString("name", "")),
                    phone = json.optString("phone", ""),
                    planName = json.optString("plan", ""),
                    balance = json.optString("balance", ""),
                    currency = json.optString("currency", ""),
                    quotaBuckets = quotas,
                    counters = counters,
                    lineType = lineType(json.optString("lineType", "")),
                    readAtMillis = json.optLong("readAt", 0L)
                )
            } catch (unreadable: Exception) {
                null
            }
        }

        private fun unit(name: String): DataUnit =
            DataUnit.entries.firstOrNull { it.name == name } ?: DataUnit.UNKNOWN

        private fun lineType(name: String): LineType =
            LineType.entries.firstOrNull { it.name == name } ?: LineType.POSTPAID

        private fun emptyToNull(value: String): String? = if (value.isEmpty()) null else value
    }
}
