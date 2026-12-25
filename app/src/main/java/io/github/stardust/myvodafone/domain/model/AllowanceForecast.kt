package io.github.stardust.myvodafone.domain.model

/**
 * How long the allowance will last at the rate it is going.
 *
 * <p>The report gives what is left, what has been used and when the bundle renews, not when it
 * started. A cycle is therefore taken as 30 days, which is the operator's own billing cycle, and the
 * rate is what has been used across the days of it that have passed. When there is nothing to divide
 * by, the answer is nothing rather than a made-up number.
 */
object AllowanceForecast {

    const val CYCLE_DAYS = 30

    /** Days the allowance still covers at the current rate, or null when the reading cannot say. */
    @JvmStatic
    fun daysLeft(bucket: QuotaBucket): Int? {
        if (bucket.total <= 0.0 || bucket.used <= 0.0) return null
        if (bucket.daysToRenewal <= 0) return null
        val elapsed = (CYCLE_DAYS - bucket.daysToRenewal).coerceAtLeast(1)
        val perDay = bucket.used / elapsed
        if (perDay <= 0.0) return null
        // A bundle that will outlast its own cycle cannot cover more days than the cycle has left:
        // "152 days" beside "20 days to renewal" is two answers to the same question.
        return Math.max(0, Math.floor(bucket.remaining / perDay).toInt())
            .coerceAtMost(bucket.daysToRenewal)
    }

    /** The same answer as a sentence, or null when there is nothing worth saying. */
    @JvmStatic
    fun sentence(bucket: QuotaBucket): String? {
        val days = daysLeft(bucket) ?: return null
        return when {
            days <= 0 -> "بمعدلك الحالي الباقة خلصت"
            days >= bucket.daysToRenewal -> "الباقة تكفيك لحد التجديد"
            else -> "بمعدلك الحالي تكفيك $days يوم"
        }
    }
}
