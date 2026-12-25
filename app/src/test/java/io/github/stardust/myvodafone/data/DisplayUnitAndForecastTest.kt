package io.github.stardust.myvodafone.data

import io.github.stardust.myvodafone.core.format.DataUnit
import io.github.stardust.myvodafone.domain.model.AllowanceForecast
import io.github.stardust.myvodafone.domain.model.QuotaBucket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** The unit a figure is written in, and when the forecast is allowed to speak at all. */
class DisplayUnitAndForecastTest {

    private fun data(remaining: Double, total: Double, unit: DataUnit = DataUnit.MB, days: Int = 37) =
        QuotaBucket(
            type = "MI",
            titleAr = "الإنترنت",
            unit = unit,
            remaining = remaining,
            total = total,
            used = total - remaining,
            renewalDate = "2027-02-01",
            daysToRenewal = days
        )

    @Test
    fun `a megabyte allowance of a gigabyte or more is written in gigabytes, tag and all`() {
        val bucket = data(remaining = 2048.0, total = 3072.0)
        assertEquals(DataUnit.GB, bucket.displayUnit)
        assertEquals("جيجابايت", bucket.unitLabel)
        assertEquals("2.0 جيجابايت", bucket.remainingText())
        assertEquals("3.0 جيجابايت", bucket.totalText())
        assertEquals("2", bucket.remainingNumber())
    }

    @Test
    fun `a megabyte allowance below a gigabyte stays in megabytes`() {
        val bucket = data(remaining = 500.0, total = 900.0)
        assertEquals(DataUnit.MB, bucket.displayUnit)
        assertEquals("ميجابايت", bucket.unitLabel)
        assertEquals("500 ميجابايت", bucket.remainingText())
    }

    @Test
    fun `a cycle that does not fit the assumed thirty days says nothing`() {
        assertNull(AllowanceForecast.daysLeft(data(remaining = 2048.0, total = 3072.0, days = 37)))
        assertNull(AllowanceForecast.sentence(data(remaining = 2048.0, total = 3072.0, days = 37)))
    }

    @Test
    fun `a cycle with a week behind it does speak`() {
        assertNotNull(AllowanceForecast.daysLeft(data(remaining = 2048.0, total = 3072.0, days = 23)))
    }
}
