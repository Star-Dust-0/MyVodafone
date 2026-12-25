package io.github.stardust.myvodafone.domain.model

/**
 * The two things the app is allowed to interrupt a person about, and when.
 *
 * <p>Both are said once per bundle cycle: a line that has been under 15% for three days is still the
 * same warning, and a reminder every six hours would be noise rather than help. The key carries the
 * cycle, so the next cycle can speak again.
 */
object AllowanceAlerts {
    const val LOW_FRACTION = 0.15
    const val RENEWAL_DAYS = 2

    enum class Kind { LOW_ALLOWANCE, RENEWAL_SOON }

    data class Alert(
        val kind: Kind,
        val lineId: String,
        val key: String,
        val bucketTitle: String,
        val remainingText: String,
        val daysToRenewal: Int
    )

    /** The alerts due for one reading, leaving out the ones already said for this cycle. */
    fun due(account: AccountSnapshot, lineId: String, alreadySaid: Set<String>): List<Alert> {
        val alerts = ArrayList<Alert>()
        val primary = account.primaryBucket()
        if (primary != null && primary.total > 0.0) {
            val fraction = primary.remaining / primary.total
            if (fraction >= 0.0 && fraction < LOW_FRACTION) {
                val key = "$lineId:low:${primary.type}:${primary.renewalDate}"
                if (key !in alreadySaid) {
                    alerts.add(
                        Alert(
                            kind = Kind.LOW_ALLOWANCE,
                            lineId = lineId,
                            key = key,
                            bucketTitle = primary.titleAr,
                            remainingText = primary.remainingText(),
                            daysToRenewal = primary.daysToRenewal
                        )
                    )
                }
            }
        }
        val renewal = account.quotaBuckets.firstOrNull { it.daysToRenewal in 0..RENEWAL_DAYS && it.renewalDate.isNotBlank() }
        if (renewal != null) {
            val key = "$lineId:renewal:${renewal.renewalDate}"
            if (key !in alreadySaid) {
                alerts.add(
                    Alert(
                        kind = Kind.RENEWAL_SOON,
                        lineId = lineId,
                        key = key,
                        bucketTitle = renewal.titleAr,
                        remainingText = renewal.remainingText(),
                        daysToRenewal = renewal.daysToRenewal
                    )
                )
            }
        }
        return alerts
    }
}
