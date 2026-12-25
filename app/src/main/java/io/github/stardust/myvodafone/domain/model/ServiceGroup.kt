package io.github.stardust.myvodafone.domain.model

/**
 * One service the line carries, with everything the reading reported under it.
 *
 * <p>Built only from what the report contains: a group exists because the report carried allowances
 * or counters of that kind, never because the app expects the line to have it.
 */
data class ServiceGroup(
    /** The operator's own product code, kept so a new one shows up instead of disappearing. */
    val key: String,
    val title: String,
    val glyph: String,
    val buckets: List<QuotaBucket> = emptyList(),
    val counters: List<ConsumptionCounter> = emptyList()
) {
    fun leading(): QuotaBucket? = buckets.firstOrNull()
}
