package io.github.stardust.myvodafone.data.parser

import io.github.stardust.myvodafone.core.format.DataUnit
import io.github.stardust.myvodafone.domain.model.AccountSnapshot
import io.github.stardust.myvodafone.domain.model.ConsumptionCounter
import io.github.stardust.myvodafone.domain.model.QuotaBucket
import io.github.stardust.myvodafone.domain.model.ServiceGroup

/**
 * Splits a reading into the services the site itself splits the line into.
 *
 * <p>Allowances and consumption counters are grouped by the same rule, so the plan tab and the
 * services tab show the same flexes, the same internet and the same minutes under the same headings.
 * The old build listed products the line had not got, which is how a data SIM came to be told its
 * data SIM was unavailable; nothing here is listed that the report did not carry.
 */
object ServiceGrouper {

    @JvmStatic
    fun groups(snapshot: AccountSnapshot?): List<ServiceGroup> {
        if (snapshot == null) return emptyList()
        val buckets = HashMap<String, MutableList<QuotaBucket>>()
        val counters = HashMap<String, MutableList<ConsumptionCounter>>()
        for (bucket in snapshot.quotaBuckets) {
            buckets.getOrPut(keyOf(bucket.unit, bucket.type)) { ArrayList() }.add(bucket)
        }
        for (counter in snapshot.counters) {
            counters.getOrPut(keyOf(counter.unit, counter.type)) { ArrayList() }.add(counter)
        }

        val out = ArrayList<ServiceGroup>()
        add(out, "FLEX", "فلكس", "star", buckets, counters)
        add(out, "DATA", "إنترنت", "bars", buckets, counters)
        add(out, "VOICE", "دقايق", "phone", buckets, counters)
        add(out, "SMS", "رسايل", "message", buckets, counters)
        add(out, "OTHER", "وحدات تانية", "dots", buckets, counters)
        return out
    }

    /** Which service a figure belongs to, from the unit it is counted in before the operator's code. */
    private fun keyOf(unit: DataUnit, type: String): String {
        val kind = type.trim()
        return when {
            unit == DataUnit.FLEX -> "FLEX"
            unit.isData -> "DATA"
            unit == DataUnit.MINUTE -> "VOICE"
            unit == DataUnit.MESSAGE -> "SMS"
            kind.equals("FLEX", true) || kind.equals("DATAFLEXES", true) ||
                kind.equals("VOICEFLEXES", true) -> "FLEX"
            kind.equals("MI", true) || kind.equals("DATA", true) || kind.equals("INTERNET", true) -> "DATA"
            kind.equals("VOICE", true) || kind.equals("MINUTES", true) -> "VOICE"
            kind.equals("SMS", true) -> "SMS"
            else -> "OTHER"
        }
    }

    private fun add(
        out: MutableList<ServiceGroup>,
        key: String,
        title: String,
        glyph: String,
        buckets: Map<String, MutableList<QuotaBucket>>,
        counters: Map<String, MutableList<ConsumptionCounter>>
    ) {
        val groupBuckets = buckets[key] ?: emptyList()
        val groupCounters = counters[key] ?: emptyList()
        if (groupBuckets.isEmpty() && groupCounters.isEmpty()) return
        out.add(ServiceGroup(key, title, glyph, groupBuckets.toList(), groupCounters.toList()))
    }
}
