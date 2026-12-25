package io.github.stardust.myvodafone.data

import io.github.stardust.myvodafone.data.local.history.DailyUsage
import io.github.stardust.myvodafone.data.local.history.UsageSnapshotRow
import io.github.stardust.myvodafone.data.local.history.UsageStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UsageStatsTest {

    private fun row(day: String, used: Double, remaining: Double = 0.0) = UsageSnapshotRow(
        lineId = "line",
        dateIso = day,
        bucketType = "FLEX",
        remaining = remaining,
        used = used,
        total = used + remaining,
        recordedAt = 0L
    )

    @Test
    fun `the difference between two days is that day's consumption`() {
        val points = UsageStats.daily(
            listOf(row("2026-12-23", 100.0), row("2026-12-24", 130.0), row("2026-12-25", 150.0)),
            today = "2026-12-25"
        )
        assertEquals(listOf("2026-12-24" to 30.0, "2026-12-25" to 20.0), points.map { it.dateIso to it.amount })
    }

    @Test
    fun `a missing day is spread over the days it covers, not drawn as one spike`() {
        val points = UsageStats.daily(
            listOf(row("2026-12-22", 100.0), row("2026-12-25", 160.0)),
            today = "2026-12-25"
        )
        assertEquals(1, points.size)
        assertEquals(20.0, points.first().amount, 0.001)
    }

    @Test
    fun `a counter that goes backwards is a renewed bundle`() {
        val points = UsageStats.daily(
            listOf(row("2026-12-24", 500.0), row("2026-12-25", 10.0)),
            today = "2026-12-25"
        )
        assertEquals(10.0, points.first().amount, 0.001)
    }

    @Test
    fun `only the last week is drawn`() {
        val rows = (1..20).map { day -> row("2026-12-" + day.toString().padStart(2, '0'), day * 10.0) }
        val points = UsageStats.daily(rows, today = "2026-12-20")
        assertEquals(7, points.size)
        assertEquals("2026-12-14", points.first().dateIso)
        assertEquals("2026-12-20", points.last().dateIso)
    }

    @Test
    fun `the average is the mean of the days that have a figure`() {
        val average = UsageStats.average(listOf(DailyUsage("2026-12-24", 30.0), DailyUsage("2026-12-25", 20.0)))
        assertEquals(25.0, average!!, 0.001)
    }

    @Test
    fun `a week of bars needs the day before the window`() {
        // Eight days of readings: seven of them can be measured against the day before, so the
        // seven-day chart really carries seven bars.
        val rows = (14..21).map { day -> row("2026-12-" + day, day * 10.0) }
        val points = UsageStats.daily(rows, today = "2026-12-21")
        assertEquals(7, points.size)
        assertEquals("2026-12-15", points.first().dateIso)
        assertEquals("2026-12-21", points.last().dateIso)
    }

    @Test
    fun `nothing recorded means no average and no bars`() {
        assertNull(UsageStats.average(UsageStats.daily(emptyList(), today = "2026-12-25")))
        assertEquals(emptyList<DailyUsage>(), UsageStats.daily(emptyList(), today = "2026-12-25"))
    }
}
