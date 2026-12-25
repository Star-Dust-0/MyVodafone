package io.github.stardust.myvodafone.core.format

/**
 * Egyptian mobile numbers the way a person reads them: 010 1234 5678.
 *
 * <p>The operator answers with an 11-digit local number, or with the country code in front of it.
 * Either shape is shown grouped, and anything else is left exactly as it arrived rather than being
 * cut to fit a pattern it does not match.
 */
object PhoneNumbers {

    /** The grouped local form, or the number untouched when it is not an Egyptian mobile. */
    @JvmStatic
    fun format(raw: String?): String {
        val digits = (raw ?: "").filter { it.isDigit() }
        val local = when {
            digits.length == 12 && digits.startsWith("20") -> "0" + digits.substring(2)
            digits.length == 11 && digits.startsWith("0") -> digits
            else -> return raw ?: ""
        }
        return local.substring(0, 3) + " " + local.substring(3, 7) + " " + local.substring(7)
    }

    /** True for a number the app can sign in with. */
    @JvmStatic
    fun isMobile(raw: String?): Boolean = (raw ?: "").trim().matches(Regex("01\\d{9}"))
}
