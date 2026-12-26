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

    /** A code and nothing else: the shape a rate plan code arrives in, which is never a name. */
    private val BARE_NUMBER = Regex("^\\d+$")

    /** The fields a plan record can carry its name in, in the order the portal fills them. */
    private val PLAN_NAME_KEYS = arrayOf("PlanNameAr", "PlanName", "planName", "Name", "name", "Title", "title")

    /** Names the report uses for a kind of counter, which say nothing about the plan. */
    private val GENERIC_NAMES = setOf(
        "others", "other", "mi", "voice", "sms", "flex", "flexes", "data", "internet",
        "tariff", "data_sim", "datasim", "mobile_internet", "broadband", "dsl", "usb", "unknown"
    )

    private val END_DATE_KEYS = arrayOf("endDateTime", "endDate")
    private val DATE_KEYS = arrayOf(
        "endDateTime", "expiryDate", "expirationDate", "renewalDate", "nextRenewalDate", "endDate", "validTo"
    )

    /** Every spelling the site uses for the same three data units. */
    private val GB_UNITS = setOf("gb", "gbs", "gigabyte", "gigabytes", "gbyte", "gbytes")
    private val MB_UNITS = setOf("mb", "mbs", "megabyte", "megabytes", "mbyte", "mbytes", "mega")
    private val KB_UNITS = setOf("kb", "kbs", "kilobyte", "kilobytes", "kbyte", "kbytes")

    /** The kinds the report files data under, which are megabytes when no unit is written. */
    private val DATA_KINDS = setOf(
        "mi", "data", "internet", "usb", "data_sim", "datasim", "mobile_internet", "broadband", "dsl"
    )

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
        // The kind of line decides the name the badge falls back to, so both are settled together.
        val lineType = inferLineType(quotas)
        return AccountSnapshot(
            name = null,
            phone = number,
            planName = planName(plan, usage, ratePlan, lineType),
            balance = balance,
            currency = currency,
            quotaBuckets = quotas,
            counters = counters,
            lineType = lineType,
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
            val bucketBalance = first(bucket.optJSONArray("bucketBalance"))
            val remainingValue = value(bucketBalance, "remainingValue") ?: continue
            val remaining = remainingValue.optDouble("amount", 0.0)
            val bucketCounter = first(bucket.optJSONArray("bucketCounter"))
            val counterValue = bucketCounter?.optJSONObject("value")
            val units = remainingValue.optString("units", "")
            val unit = unitFor(type, units)
            // The counter can be counted in another unit than the balance beside it: 21,504 MB left
            // and 3 GB used is one allowance, not two figures to add as they stand.
            val used = usedIn(
                counterValue?.optDouble("amount", 0.0) ?: 0.0,
                counterValue?.optString("units", "") ?: "",
                type,
                unit
            )
            val title = title(type, units, name(entry, bucket))

            var renewal = ""
            var days = 0
            val end = RenewalDateParser.parse(
                extractEndDate(entry, bucket, bucketBalance, remainingValue, bucketCounter)
            )
            if (end != null) {
                renewal = RenewalDateParser.format(end)
                days = RenewalDateParser.daysUntil(end)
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
        val name = units.trim().lowercase(Locale.US)
        when {
            name in GB_UNITS -> return DataUnit.GB
            name in MB_UNITS -> return DataUnit.MB
            name in KB_UNITS -> return DataUnit.KB
            name.contains("flex") -> return DataUnit.FLEX
        }
        val kind = type.trim().lowercase(Locale.US)
        return when {
            kind.contains("flex") -> DataUnit.FLEX
            kind in DATA_KINDS -> DataUnit.MB
            kind == "voice" || kind == "minutes" -> DataUnit.MINUTE
            kind == "sms" -> DataUnit.MESSAGE
            name == "min" || name == "minutes" || name == "voice" -> DataUnit.MINUTE
            name == "sms" -> DataUnit.MESSAGE
            name == "le" || name == "egp" -> DataUnit.MONEY
            else -> DataUnit.UNKNOWN
        }
    }

    /**
     * A used figure moved into the unit its own balance is counted in.
     *
     * <p>The site names the counter's unit separately, and it is not always the balance's: a data SIM
     * reports what is left in megabytes and what has been used in gigabytes. Adding those two numbers
     * as they stand produced a total off by a factor of a thousand. A counter with no unit of its own
     * is read in the balance's unit, which is what the report means when it leaves it out.
     */
    private fun usedIn(used: Double, usedUnits: String, type: String, unit: DataUnit): Double {
        if (usedUnits.isBlank()) return used
        val from = unitFor(type, usedUnits)
        if (!from.isData || !unit.isData || from == unit) return used
        val megabytes = from.inMegabytes(used)
        return when (unit) {
            DataUnit.GB -> megabytes / 1024.0
            DataUnit.KB -> megabytes * 1024.0
            else -> megabytes
        }
    }

    /**
     * When the bundle ends, wherever the report puts it.
     *
     * <p>{@code validFor} sits inside {@code remainingValue} on a phone line, and on the
     * {@code bucketBalance}, the {@code bucket} or the {@code entry} itself on a data SIM, whose
     * TMF677 report the old reader never looked at, which left the renewal date blank on that line.
     * Each holder is asked for a validity object first and then for a plain date field, in that order,
     * so a real validity object always wins over a date field beside it.
     */
    internal fun extractEndDate(
        entry: JSONObject?,
        bucket: JSONObject?,
        bucketBalance: JSONObject?,
        remainingValue: JSONObject?,
        bucketCounter: JSONObject?
    ): String? {
        val holders = arrayOf(remainingValue, bucketBalance, bucket, entry, bucketCounter)
        for (holder in holders) {
            val validFor = holder?.optJSONObject("validFor") ?: continue
            for (key in END_DATE_KEYS) {
                val text = validFor.optString(key, "").trim()
                if (text.isNotEmpty()) return text
            }
        }
        for (holder in holders) {
            if (holder == null) continue
            for (key in DATE_KEYS) {
                val text = holder.optString(key, "").trim()
                if (text.isNotEmpty()) return text
            }
        }
        return null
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

    /**
     * The plan name beside the line, never a code.
     *
     * <p>The record names the plan in a field that is not the same on every service class, and a data
     * SIM often has no plan record at all: the old reader then fell straight through to the
     * {@code ratePlanCode} in the token and printed "1101" next to the number. Every field that can
     * carry a name is tried, then the names inside the usage report, then the rate plan, and a value
     * that is only digits is never shown as a name. When nothing names the plan, the line's own kind
     * says what it is.
     */
    private fun planName(plan: JSONObject?, usage: JSONArray?, ratePlan: String?, lineType: LineType): String {
        for (key in PLAN_NAME_KEYS) {
            val text = plan?.optString(key, "")?.trim() ?: ""
            if (isHumanName(text)) return text
        }
        usageName(usage)?.let { return it }
        val rate = ratePlan?.trim() ?: ""
        if (isHumanName(rate)) return rate
        return when (lineType) {
            LineType.DATA_SIM -> "خط داتا"
            LineType.FLEX -> "باقة فليكس"
            LineType.POSTPAID -> "نظام فاتورة"
            LineType.PREPAID_BALANCE_ONLY -> "كارت شحن"
        }
    }

    /** A name a person can read: not empty, and not a code made only of digits. */
    private fun isHumanName(candidate: String): Boolean =
        candidate.isNotEmpty() && !candidate.matches(BARE_NUMBER)

    /** The first name the usage report itself carries, on its entries, buckets or products. */
    private fun usageName(usage: JSONArray?): String? {
        if (usage == null) return null
        for (i in 0 until usage.length()) {
            val entry = usage.optJSONObject(i) ?: continue
            humanName(entry.optString("name", ""))?.let { return it }
            val buckets = entry.optJSONArray("bucket") ?: continue
            for (j in 0 until buckets.length()) {
                val bucket = buckets.optJSONObject(j) ?: continue
                humanName(bucket.optString("name", ""))?.let { return it }
                val product = bucket.optJSONObject("product")
                if (product != null) humanName(product.optString("name", ""))?.let { return it }
            }
        }
        return null
    }

    /** A name from the report, unless it is one of the report's own type codes. */
    private fun humanName(candidate: String): String? {
        val text = candidate.trim()
        if (!isHumanName(text)) return null
        if (GENERIC_NAMES.contains(text.lowercase(Locale.US))) return null
        return text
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
