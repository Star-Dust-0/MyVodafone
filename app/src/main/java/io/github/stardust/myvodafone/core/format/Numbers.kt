package io.github.stardust.myvodafone.core.format

import java.util.Locale

/**
 * Figures in the unit the site actually sent them in.
 *
 * <p>A value that arrives in gigabytes is shown in gigabytes; it is not divided again. Megabytes
 * become gigabytes once they reach 1024, and kilobytes become megabytes the same way, so a data line
 * reads "12.5 جيجابايت" and "2048 ميجابايت" reads "2.0 جيجابايت" instead of a figure in the wrong
 * unit. Digits stay Latin, as the rest of the app's figures are.
 */
object Numbers {

    /** A figure with its Arabic unit, in the largest unit that still reads naturally. */
    fun amount(value: Double, unit: DataUnit): String = when (unit) {
        DataUnit.GB -> oneDecimal(value) + " " + DataUnit.GB.label
        DataUnit.MB ->
            if (value >= 1024.0) oneDecimal(value / 1024.0) + " " + DataUnit.GB.label
            else whole(value) + " " + DataUnit.MB.label
        DataUnit.KB ->
            if (value >= 1024.0) oneDecimal(value / 1024.0) + " " + DataUnit.MB.label
            else whole(value) + " " + DataUnit.KB.label
        else -> whole(value) + " " + unit.label
    }

    /** A count with no unit, such as a used-up counter shown on its own. */
    fun count(value: Double): String = whole(value)

    /** One decimal place, which is what a converted data figure is worth reading at. */
    fun oneDecimal(value: Double): String = String.format(Locale.US, "%.1f", value)

    /** A whole figure with thousands grouped; a fraction keeps one decimal rather than being rounded away. */
    fun whole(value: Double): String =
        if (value == Math.rint(value)) String.format(Locale.US, "%,.0f", value)
        else String.format(Locale.US, "%.1f", value)
}
