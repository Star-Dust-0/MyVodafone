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
}
