package io.github.stardust.myvodafone.domain.model

import io.github.stardust.myvodafone.core.format.DataUnit
import io.github.stardust.myvodafone.core.format.Numbers

/**
 * An allowance with a real quota behind it: something is left, or the plan states the allowance, or
 * the line really has a total it has used up.
 *
 * <p>The figures are kept as decimals, because a data line reports fractions of a gigabyte and
 * rounding them to whole numbers threw away the part that matters.
 */
data class QuotaBucket(
    /** The operator's own type code, kept so a new one is shown rather than dropped. */
    val type: String,
    val titleAr: String,
    val unit: DataUnit,
    val remaining: Double,
    val total: Double,
    val used: Double,
    val renewalDate: String = "",
    val daysToRenewal: Int = 0,
    /** The plan's own allowance for this kind, when it states one. */
    val planAllowance: Double = 0.0
) {
    /**
     * The unit this allowance is written in.
     *
     * <p>The site reports one bundle in megabytes and the next in gigabytes, and a data SIM reports
     * whole megabytes or even kilobytes. A figure of a thousand megabytes or more reads as gigabytes,
     * a million kilobytes or more reads as gigabytes too, and the badge, the figure and its total all
     * follow this one unit, so a card never shows "2.0 جيجابايت" beside a "ميجابايت" tag.
     */
    val displayUnit: DataUnit
        get() = when {
            unit == DataUnit.MB && total >= 1024.0 -> DataUnit.GB
            unit == DataUnit.KB && total >= 1024.0 * 1024.0 -> DataUnit.GB
            unit == DataUnit.KB && total >= 1024.0 -> DataUnit.MB
            else -> unit
        }

    val unitLabel: String
        get() = displayUnit.label

    /** A figure converted from the unit the site sent into the one the screens write. */
    private fun inDisplay(value: Double): Double = when {
        unit == DataUnit.MB && displayUnit == DataUnit.GB -> value / 1024.0
        unit == DataUnit.KB && displayUnit == DataUnit.MB -> value / 1024.0
        unit == DataUnit.KB && displayUnit == DataUnit.GB -> value / (1024.0 * 1024.0)
        else -> value
    }

    /**
     * The remaining figure without its unit, for the gauge that prints the unit on its own line.
     *
     * <p>A gigabyte figure keeps one decimal here as it does everywhere else on the card: the ring
     * used to say "21" while the line under it said "من 21.0 جيجابايت", and the operator's own site
     * writes 21.0. Every other unit keeps the whole-number form it had.
     */
    fun remainingNumber(): String =
        if (displayUnit == DataUnit.GB) Numbers.oneDecimal(inDisplay(remaining))
        else Numbers.whole(inDisplay(remaining))

    fun isData(): Boolean = unit.isData

    /** How much is left, as the fraction the bar draws. */
    fun progress(): Float {
        if (total <= 0.0 || remaining <= 0.0) return 0f
        return (remaining / total).coerceIn(0.0, 1.0).toFloat()
    }

    /** How much of the allowance has been used, for the consumption bar. */
    fun usedProgress(): Float {
        if (total <= 0.0 || used <= 0.0) return 0f
        return (used / total).coerceIn(0.0, 1.0).toFloat()
    }

    /** False when there is no allowance to draw a fraction of. */
    fun hasTotal(): Boolean = total > 0.0 && remaining >= 0.0

    /** True when the line is over its allowance, which is said in words rather than drawn as a bar. */
    fun negative(): Boolean = remaining < 0.0

    fun remainingText(): String =
        if (remaining < 0.0) "\u200E−" + Numbers.amount(inDisplay(-remaining), displayUnit)
        else Numbers.amount(inDisplay(remaining), displayUnit)

    fun totalText(): String = Numbers.amount(inDisplay(total), displayUnit)

    fun usedText(): String = Numbers.amount(inDisplay(used), displayUnit)
}
