package io.github.stardust.myvodafone.core.format

/**
 * The unit an allowance is counted in, as the site names it.
 *
 * <p>Kept apart from the Arabic label so the figure and its unit are formatted from one place: the
 * dashboard sends gigabytes, megabytes, kilobytes, flexes, minutes and pounds, and each one has to
 * come out at the size a person reads it in.
 */
enum class DataUnit(val label: String) {
    GB("جيجابايت"),
    MB("ميجابايت"),
    KB("كيلوبايت"),
    FLEX("فليكس"),
    MINUTE("دقيقة"),
    MESSAGE("رسالة"),
    MONEY("جنيه"),
    UNKNOWN("وحدة");

    val isData: Boolean
        get() = this == GB || this == MB || this == KB

    /**
     * The size in megabytes, so two allowances reported in different units can be compared.
     *
     * <p>The site reports one bundle in gigabytes and the next in megabytes on the same line; adding
     * or ranking those figures without converting them ranks 3,072 megabytes above 20 gigabytes.
     */
    fun inMegabytes(value: Double): Double = when (this) {
        GB -> value * 1024.0
        MB -> value
        KB -> value / 1024.0
        else -> value
    }
}
