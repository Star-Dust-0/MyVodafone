package io.github.stardust.myvodafone.core.format

/**
 * How long ago the figures were read, in Arabic, the way a person would say it.
 *
 * <p>A reading that has never happened says so rather than showing "منذ 0 دقيقة", which reads like a
 * figure that is current when there is no figure at all.
 */
object RelativeTime {

    @JvmStatic
    fun since(millis: Long, now: Long = System.currentTimeMillis()): String {
        if (millis <= 0L) return "لسه مفيش قراءة"
        val seconds = Math.max(0L, (now - millis) / 1000L)
        return when {
            seconds < 60L -> "دلوقتي"
            seconds < 3600L -> "من " + (seconds / 60L) + " دقيقة"
            seconds < 86_400L -> "من " + (seconds / 3600L) + " ساعة"
            seconds < 172_800L -> "من يوم"
            else -> "من " + (seconds / 86_400L) + " يوم"
        }
    }
}
