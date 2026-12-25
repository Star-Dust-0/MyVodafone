package io.github.stardust.myvodafone.core.format

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** How long ago something was read, said the way a widget has room for. */
object Clock {
    fun since(millis: Long, now: Long = System.currentTimeMillis()): String {
        if (millis <= 0L) return "—"
        val minutes = ((now - millis) / 60_000L).coerceAtLeast(0L)
        return when {
            minutes < 1 -> "دلوقتي"
            minutes < 60 -> "$minutes دقيقة"
            minutes < 60 * 24 -> "${minutes / 60} ساعة"
            else -> SimpleDateFormat("d MMM", Locale("ar")).format(Date(millis))
        }
    }
}
