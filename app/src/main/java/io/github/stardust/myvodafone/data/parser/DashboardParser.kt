package io.github.stardust.myvodafone.data.parser

import io.github.stardust.myvodafone.core.format.DataUnit
import io.github.stardust.myvodafone.domain.model.AccountSnapshot
import io.github.stardust.myvodafone.domain.model.ConsumptionCounter
import io.github.stardust.myvodafone.domain.model.LineType
import io.github.stardust.myvodafone.domain.model.QuotaBucket
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Turns the usage report and the plan record into the figures the screens show.
 *
 * <p>The report is a list keyed by {@code @type}: {@code FLEX} for flexes, {@code MI} for internet,
 * {@code VOICE} for minutes, {@code SMS} for messages and {@code Tariff} for the money balance. Each
 * entry carries its own bucket list, and every bucket becomes a row.
 *
 * <p>Two things the old parser got wrong and this one keeps apart: a figure that arrives in
 * gigabytes is not divided by 1024 again, and a bucket with nothing left and something used is a
 * consumption counter, not an allowance with an invented total. Nothing here invents a figure: an
 * allowance the report does not carry is simply absent.
 */
object DashboardParser {

    /** Parses one dashboard reading. Returns null when the report carries nothing this build can show. */
    @JvmStatic
    fun parse(usageJson: String?, planJson: String?, phone: String?, msisdn: String?, ratePlan: String?): AccountSnapshot? {
        if (usageJson == null || usageJson.trim().isEmpty()) return null
        val usage: JSONArray = try {
            JSONArray(usageJson)
        } catch (unreadable: Exception) {
            return null
        }
        val plan = planRecord(planJson)
        val planName = planName(plan, ratePlan)

        val quotas = ArrayList<QuotaBucket>()
        val counters = ArrayList<ConsumptionCounter>()
        var balance = ""
        var currency = ""
        try {
            for (i in 0 until usage.length()) {
                val entry = usage.optJSONObject(i) ?: continue
                val type = entry.optString("@type", "")
                if (type.equals("Tariff", true)) {
                    val money = money(entry)
                    if (money != null) {
                        balance = trim(money.optDouble("amount", 0.0))
                        currency = currency(money.optString("units", ""))
                    }
                    continue
                }
                collect(entry, type, plan, quotas, counters)
            }
        } catch (unreadable: Exception) {
            return null
        }
        if (quotas.isEmpty() && counters.isEmpty() && balance.isEmpty()) return null
        val number = if (msisdn == null || msisdn.isEmpty()) phone ?: "" else msisdn
        return AccountSnapshot(
            name = null,
            phone = number,
            planName = planName,
            balance = balance,
            currency = currency,
            quotaBuckets = quotas,
            counters = counters,
            lineType = inferLineType(quotas),
            readAtMillis = System.currentTimeMillis()
        )
    }

    /** Every bucket inside one allowance entry becomes either an allowance or a consumption counter. */
    private fun collect(
        entry: JSONObject,
        type: String,
        plan: JSONObject?,
        quotas: MutableList<QuotaBucket>,
        counters: MutableList<ConsumptionCounter>
    ) {
        val list = entry.optJSONArray("bucket") ?: return
        for (i in 0 until list.length()) {
            val bucket = list.optJSONObject(i) ?: continue
            val remainingValue = value(first(bucket.optJSONArray("bucketBalance")), "remainingValue") ?: continue
            val remaining = remainingValue.optDouble("amount", 0.0)
            val used = first(bucket.optJSONArray("bucketCounter"))
                ?.optJSONObject("value")?.optDouble("amount", 0.0) ?: 0.0
            val units = remainingValue.optString("units", "")
            val unit = unitFor(type, units)
            val title = title(type, units, name(entry, bucket))

            var renewal = ""
            var days = 0
            val validFor = remainingValue.optJSONObject("validFor")
            if (validFor != null) {
                val end = RenewalDateParser.parse(validFor.optString("endDateTime", null))
                if (end != null) {
                    renewal = RenewalDateParser.format(end)
                    days = RenewalDateParser.daysUntil(end)
                }
            }

            // The portal files what has been spent from a bundle under OTHERS, with nothing remaining
            // and a used figure. That is consumption to report, not an allowance to draw a bar for.
            if (isConsumptionCounter(type, remaining, used)) {
                counters.add(ConsumptionCounter(type, title, unit, used, renewal))
                continue
            }

            // The quota is what the counter has used plus what is left, even when that is negative.
            var total = remaining + Math.max(0.0, used)
            var allowance = 0.0
            if (remaining >= 0.0 && type.equals("FLEX", true) && plan != null) {
                val stated = plan.optDouble("PlanMinutes", 0.0)
                if (stated > 0.0) {
                    total = stated
                    allowance = stated
                }
            }
            if (remaining >= 0.0 && total < remaining) total = remaining
            // Nothing left, nothing used and no allowance behind it: a counter for a product the line
            // has not got, which is not a service to show.
            if (total <= 0.0) continue

            quotas.add(QuotaBucket(type, title, unit, remaining, total, used, renewal, days, allowance))
        }
    }

    /**
     * True for the sub-counters the portal sends under OTHERS: nothing left of the bundle, something
     * used from it. A typed allowance that is merely used up keeps its quota and is shown as such.
     */
    private fun isConsumptionCounter(type: String, remaining: Double, used: Double): Boolean {
        if (remaining != 0.0 || used <= 0.0) return false
        return type.isEmpty() || type.equals("OTHERS", true) || type.equals("OTHER", true)
    }

    /**
     * The Arabic name for an allowance. The portal reports the kind in {@code @type} and the
     * counter's own name in {@code units}, and some lines arrive as OTHERS with the real name in the
     * counter, so the counter's name is used before falling back to a generic one.
     */
    private fun title(type: String, units: String, bucketName: String?): String {
        val kind = type.trim()
        when {
            kind.equals("FLEX", true) || kind.equals("FLEXES", true) -> return "فليكسات"
            kind.equals("DATAFLEXES", true) || kind.equals("DATA_FLEXES", true) -> return "فليكسات إنترنت"
            kind.equals("VOICEFLEXES", true) || kind.equals("VOICE_FLEXES", true) -> return "فليكسات مكالمات"
            kind.equals("MI", true) || kind.equals("DATA", true) || kind.equals("INTERNET", true) -> return "الإنترنت"
            kind.equals("VOICE", true) || kind.equals("MINUTES", true) -> return "الدقائق"
            kind.equals("SMS", true) -> return "الرسائل"
        }
        arabicForCounter(units)?.let { return it }
        if (!bucketName.isNullOrEmpty()) return bucketName
        return if (kind.isEmpty() || kind.equals("OTHERS", true)) "وحدات أخرى" else kind
    }

    /** The counter's own name, when it is one the portal actually uses, as an Arabic title. */
    private fun arabicForCounter(units: String?): String? {
        val name = units?.trim() ?: return null
        return when {
            name.equals("DATAFLEXES", true) -> "فليكسات إنترنت"
            name.equals("VOICEFLEXES", true) -> "فليكسات مكالمات"
            name.equals("FLEX", true) || name.equals("FLEXES", true) -> "فليكسات"
            name.equals("MI", true) || name.equals("DATA", true) -> "الإنترنت"
            name.equals("VOICE", true) || name.equals("MINUTES", true) -> "الدقائق"
            name.equals("SMS", true) -> "الرسائل"
            else -> null
        }
    }

    /** A name the bucket itself carries, when the report includes one. */
    private fun name(entry: JSONObject, bucket: JSONObject): String? {
        for (key in arrayOf("name", "bucketName", "usageType", "description", "title")) {
            var value = bucket.optString(key, "")
            if (value.isEmpty()) value = entry.optString(key, "")
            if (value.isNotEmpty() && !value.equals("OTHERS", true)) return value
        }
        return null
    }

    /**
     * The unit the figure is counted in.
     *
     * <p>{@code units} is what the site actually measured in, so it wins: a bucket that says GB is
     * gigabytes, not megabytes. The kind is the fallback for entries that carry no unit.
     */
    private fun unitFor(type: String, units: String): DataUnit {
        val name = units.trim()
        when {
            name.equals("GB", true) -> return DataUnit.GB
            name.equals("MB", true) -> return DataUnit.MB
            name.equals("KB", true) -> return DataUnit.KB
            name.contains("flex", true) -> return DataUnit.FLEX
        }
        val kind = type.trim()
        return when {
            kind.equals("FLEX", true) || kind.equals("FLEXES", true) -> DataUnit.FLEX
            kind.equals("DATAFLEXES", true) || kind.equals("DATA_FLEXES", true) -> DataUnit.FLEX
            kind.equals("VOICEFLEXES", true) || kind.equals("VOICE_FLEXES", true) -> DataUnit.FLEX
            kind.equals("MI", true) || kind.equals("DATA", true) || kind.equals("INTERNET", true) -> DataUnit.MB
            kind.equals("VOICE", true) || kind.equals("MINUTES", true) -> DataUnit.MINUTE
            kind.equals("SMS", true) -> DataUnit.MESSAGE
            name.equals("MIN", true) || name.equals("MINUTES", true) || name.equals("VOICE", true) -> DataUnit.MINUTE
            name.equals("SMS", true) -> DataUnit.MESSAGE
            name.equals("LE", true) || name.equals("EGP", true) -> DataUnit.MONEY
            else -> DataUnit.UNKNOWN
        }
    }

    /**
     * What kind of line this reading describes, from the allowances it carries.
     *
     * <p>Flexes mean the mixed phone line. Internet with no voice or flex allowance is a data SIM,
     * which the old build misread as a prepaid phone line and then told the person its data SIM was
     * not available. Anything else with allowances is postpaid; a reading with only a balance is a
     * prepaid line with nothing left on it.
     */
    private fun inferLineType(quotas: List<QuotaBucket>): LineType {
        if (quotas.isEmpty()) return LineType.PREPAID_BALANCE_ONLY
        val hasFlex = quotas.any { it.type.equals("FLEX", true) || it.unit == DataUnit.FLEX }
        if (hasFlex) return LineType.FLEX
        val hasData = quotas.any { it.isData() }
        val hasVoice = quotas.any { it.unit == DataUnit.MINUTE }
        if (hasData && !hasVoice) return LineType.DATA_SIM
        return LineType.POSTPAID
    }

    /** The money balance inside a Tariff entry. */
    private fun money(tariff: JSONObject): JSONObject? {
        val bucket = first(tariff.optJSONArray("bucket"))
        val balance = first(bucket?.optJSONArray("bucketBalance"))
        return value(balance, "remainingValue")
    }

    private fun currency(units: String?): String {
        if (units.isNullOrEmpty()) return "جنيه"
        if (units.equals("LE", true) || units.equals("EGP", true)) return "جنيه"
        return units
    }

    private fun planName(plan: JSONObject?, ratePlan: String?): String {
        val name = plan?.optString("PlanName", "") ?: ""
        if (name.isNotEmpty()) return name
        return ratePlan ?: ""
    }

    private fun first(array: JSONArray?): JSONObject? =
        if (array == null || array.length() == 0) null else array.optJSONObject(0)

    private fun value(bucket: JSONObject?, key: String): JSONObject? = bucket?.optJSONObject(key)

    /** The plan record arrives either as one object or as a list holding it. */
    private fun planRecord(body: String?): JSONObject? {
        if (body.isNullOrEmpty()) return null
        return try {
            if (body.trim().startsWith("[")) {
                val list = JSONArray(body)
                for (i in 0 until list.length()) {
                    val item = list.optJSONObject(i)
                    if (item != null && item.has("PlanName")) return item
                }
                first(list)
            } else {
                JSONObject(body)
            }
        } catch (unreadable: Exception) {
            null
        }
    }

    /** A money figure: whole pounds stay whole, a fraction keeps two decimals. */
    private fun trim(amount: Double): String =
        if (amount == Math.rint(amount)) amount.toLong().toString()
        else String.format(Locale.US, "%.2f", amount)
}
