package io.github.stardust.myvodafone.data.parser

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Reads the renewal date whatever shape the operator sends.
 *
 * <p>The same field arrives as {@code 2027-01-15T00:00:00.000+0000} on one line and as an ISO-8601
 * offset with a colon, a bare date, a {@code Z} suffix or a {@code /Date(…)/} stamp on another. One
 * pattern that only fits the first shape left a live package reading "0 days", so every known shape
 * is tried and the value is normalised before parsing rather than guessed at. Times are normalised to
 * Africa/Cairo, the operator's own timezone, so "days left" counts in the day the person is living in.
 */
object RenewalDateParser {
    private val MONTHS = arrayOf(
        "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
        "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
    )
    private val PATTERNS = arrayOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSSZ", "yyyy-MM-dd'T'HH:mm:ssZ",
        "yyyy-MM-dd'T'HH:mmZ", "yyyy-MM-dd'T'HH:mm:ss.SSS",
        "yyyy-MM-dd'T'HH:mm:ss", "yyyy-MM-dd", "yyyy/MM/dd", "dd/MM/yyyy"
    )

    fun zone(): TimeZone = TimeZone.getTimeZone("Africa/Cairo")

    /** The instant the value describes, or null when it is not a date this build knows. */
    fun parse(value: String?): Date? {
        if (value == null) return null
        val text = value.trim()
        if (text.length < 8) return null

        // "/Date(1767225600000+0000)/" and its shorter forms.
        if (text.startsWith("/Date(") && text.endsWith(")/")) {
            val digits = text.substring(6, text.length - 2)
            var cut = digits.length
            for (i in 1 until digits.length) {
                val c = digits[i]
                if (c == '+' || c == '-') {
                    cut = i
                    break
                }
            }
            return digits.substring(0, cut).toLongOrNull()?.let { Date(it) }
        }

        // A bare epoch in seconds or milliseconds.
        if (text.matches(Regex("\\d{10,13}"))) {
            val epoch = text.toLong()
            return Date(if (text.length <= 10) epoch * 1000L else epoch)
        }

        // Normalise the offset so one set of patterns covers "+0000", "+00:00", "Z" and a space before it.
        var normalised = text.replace(' ', 'T')
        val timeStart = normalised.indexOf('T')
        if (timeStart > 0) {
            val head = normalised.substring(0, timeStart)
            var tail = normalised.substring(timeStart + 1)
            if (tail.endsWith("Z") || tail.endsWith("z")) {
                tail = tail.substring(0, tail.length - 1) + "+0000"
            }
            val plus = maxOf(tail.lastIndexOf('+'), tail.lastIndexOf('-'))
            if (plus > 0) {
                var zone = tail.substring(plus).replace(":", "")
                val clock = tail.substring(0, plus)
                if (zone.length == 3) zone += "00"
                if (zone.length == 5) tail = clock + zone
            }
            normalised = head + "T" + tail
        }

        for (pattern in PATTERNS) {
            try {
                val format = SimpleDateFormat(pattern, Locale.US)
                format.isLenient = false
                format.timeZone = TimeZone.getTimeZone("UTC")
                return format.parse(normalised)
            } catch (next: Exception) {
                // Try the next shape.
            }
        }
        return null
    }

    /** "20 يناير 2027", in the operator's own timezone. */
    fun format(date: Date): String {
        val calendar = Calendar.getInstance(zone())
        calendar.time = date
        return calendar.get(Calendar.DAY_OF_MONTH).toString() + " " +
            MONTHS[calendar.get(Calendar.MONTH)] + " " +
            calendar.get(Calendar.YEAR)
    }

    /** Whole days from now until the date, never negative. */
    fun daysUntil(date: Date, now: Long = System.currentTimeMillis()): Int =
        Math.max(0, java.util.concurrent.TimeUnit.MILLISECONDS.toDays(date.time - now)).toInt()
}
