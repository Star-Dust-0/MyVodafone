package io.github.stardust.myvodafone.domain.model

/**
 * One reading of a line: what is left of each allowance, what has been consumed, the balance, and
 * what kind of line this turned out to be.
 *
 * <p>Allowances and consumption counters are separate lists on purpose. The plan tab and the
 * services tab both read this one object, so they cannot tell two different stories about the same
 * line.
 */
data class AccountSnapshot(
    val name: String?,
    val phone: String,
    val planName: String,
    val balance: String,
    val currency: String,
    val quotaBuckets: List<QuotaBucket>,
    val counters: List<ConsumptionCounter>,
    val lineType: LineType,
    val readAtMillis: Long
) {
    fun hasBuckets(): Boolean = quotaBuckets.isNotEmpty()

    /**
     * The allowance the home screen leads with.
     *
     * <p>A flex line leads with its flex allowance; a data SIM leads with its largest internet
     * allowance by total size, because that is the one the line exists for. Anything else leads with
     * the first allowance the report carried.
     */
    fun primaryBucket(): QuotaBucket? {
        if (quotaBuckets.isEmpty()) return null
        if (lineType == LineType.FLEX) {
            val flex = quotaBuckets.firstOrNull { it.type.equals("FLEX", true) || it.unit == io.github.stardust.myvodafone.core.format.DataUnit.FLEX }
            if (flex != null) return flex
        }
        if (lineType == LineType.DATA_SIM) {
            val data = quotaBuckets.filter { it.isData() }
            if (data.isNotEmpty()) return data.maxByOrNull { it.unit.inMegabytes(it.total) }
        }
        return quotaBuckets.first()
    }
}
