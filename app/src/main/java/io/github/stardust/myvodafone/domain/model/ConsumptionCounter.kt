package io.github.stardust.myvodafone.domain.model

import io.github.stardust.myvodafone.core.format.DataUnit
import io.github.stardust.myvodafone.core.format.Numbers

/**
 * A counter the site reports for what has been consumed from a bundle, with nothing left of it.
 *
 * <p>The portal sends these as ordinary buckets with {@code remaining == 0} and a used figure, for
 * things like the data and voice flexes spent out of the package. They are not allowances: there is
 * no quota to draw, and inventing a total equal to what was used produced a full bar and a "0 من 111"
 * that contradicted the plan tab. They are shown as a consumption figure and nothing more.
 */
data class ConsumptionCounter(
    val type: String,
    val titleAr: String,
    val unit: DataUnit,
    val used: Double,
    val renewalDate: String = ""
) {
    val unitLabel: String
        get() = unit.label

    /** "استهلكت 111 فليكس" - the only thing a counter has to say. */
    fun usedText(): String = "استهلكت " + Numbers.amount(used, unit)
}
