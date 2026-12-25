package io.github.stardust.myvodafone.data

import io.github.stardust.myvodafone.core.format.DataUnit
import io.github.stardust.myvodafone.domain.model.AccountSnapshot
import io.github.stardust.myvodafone.domain.model.AllowanceAlerts
import io.github.stardust.myvodafone.domain.model.LineType
import io.github.stardust.myvodafone.domain.model.QuotaBucket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AllowanceAlertsTest {

    private fun bucket(remaining: Double, total: Double, days: Int = 10, renewal: String = "2027-01-15") =
        QuotaBucket(
            type = "FLEX",
            titleAr = "فليكسات",
            unit = DataUnit.FLEX,
            remaining = remaining,
            total = total,
            used = total - remaining,
            renewalDate = renewal,
            daysToRenewal = days
        )

    private fun account(vararg buckets: QuotaBucket) = AccountSnapshot(
        name = null,
        phone = "01012345678",
        planName = "Flex 70",
        balance = "1.20",
        currency = "جنيه",
        quotaBuckets = buckets.toList(),
        counters = emptyList(),
        lineType = LineType.FLEX,
        readAtMillis = 0L
    )

    @Test
    fun `a data line leads with its largest allowance, whatever unit each one is reported in`() {
        val gigabytes = QuotaBucket("MI", "الإنترنت", DataUnit.GB, 12.5, 20.0, 7.5)
        val megabytes = QuotaBucket("MI", "الإنترنت", DataUnit.MB, 2048.0, 3072.0, 1024.0)
        val reading = AccountSnapshot(
            name = null, phone = "01098765432", planName = "Data SIM 20", balance = "0", currency = "جنيه",
            quotaBuckets = listOf(megabytes, gigabytes), counters = emptyList(),
            lineType = LineType.DATA_SIM, readAtMillis = 0L
        )
        assertEquals(DataUnit.GB, reading.primaryBucket()!!.unit)
    }

    @Test
    fun `under fifteen percent is one warning`() {
        val alerts = AllowanceAlerts.due(account(bucket(remaining = 100.0, total = 1000.0)), "line", emptySet())
        assertEquals(1, alerts.size)
        assertEquals(AllowanceAlerts.Kind.LOW_ALLOWANCE, alerts.first().kind)
    }

    @Test
    fun `above fifteen percent says nothing`() {
        val alerts = AllowanceAlerts.due(account(bucket(remaining = 400.0, total = 1000.0)), "line", emptySet())
        assertTrue(alerts.isEmpty())
    }

    @Test
    fun `the same warning is not repeated in the same cycle`() {
        val reading = account(bucket(remaining = 100.0, total = 1000.0))
        val first = AllowanceAlerts.due(reading, "line", emptySet())
        val said = first.map { it.key }.toSet()
        assertTrue(AllowanceAlerts.due(reading, "line", said).isEmpty())
    }

    @Test
    fun `a renewal within two days is its own warning`() {
        val alerts = AllowanceAlerts.due(account(bucket(remaining = 900.0, total = 1000.0, days = 2)), "line", emptySet())
        assertEquals(listOf(AllowanceAlerts.Kind.RENEWAL_SOON), alerts.map { it.kind })
    }

    @Test
    fun `a renewal further away says nothing`() {
        val alerts = AllowanceAlerts.due(account(bucket(remaining = 900.0, total = 1000.0, days = 9)), "line", emptySet())
        assertTrue(alerts.isEmpty())
    }

    @Test
    fun `both warnings can be due at once, and each keeps its own key`() {
        val alerts = AllowanceAlerts.due(
            account(bucket(remaining = 50.0, total = 1000.0, days = 1)),
            "line",
            emptySet()
        )
        assertEquals(2, alerts.size)
        assertEquals(2, alerts.map { it.key }.toSet().size)
    }
}
