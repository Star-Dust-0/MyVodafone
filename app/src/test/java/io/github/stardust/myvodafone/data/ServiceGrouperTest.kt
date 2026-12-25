package io.github.stardust.myvodafone.data.parser

import io.github.stardust.myvodafone.domain.model.AccountSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The services tab shows the services the live report carries, and nothing it does not. */
class ServiceGrouperTest {

    private fun entry(type: String, remaining: String, used: String?, units: String): String {
        val counter = if (used == null) "" else ",\"bucketCounter\":[{\"value\":{\"amount\":$used}}]"
        return "{\"@type\":\"$type\",\"bucket\":[{\"bucketBalance\":[{\"remainingValue\":" +
            "{\"amount\":$remaining,\"units\":\"$units\"}}]$counter}]}"
    }

    private fun account(vararg entries: String): AccountSnapshot =
        DashboardParser.parse(entries.joinToString(",", "[", "]"),
            "{\"PlanName\":\"Flex 70\",\"PlanMinutes\":3000}", "01012345678", "201012345678", null)!!

    @Test
    fun aFlexLineGetsItsOwnServiceWithItsAllowance() {
        val line = account(entry("FLEX", "2884", "116", "FLEX"))
        val groups = ServiceGrouper.groups(line)
        assertEquals(1, groups.size)
        assertEquals("FLEX", groups[0].key)
        assertEquals(1, groups[0].buckets.size)
        assertEquals(2884.0, groups[0].leading()!!.remaining, 0.001)
    }

    @Test
    fun internetAndMinutesLandUnderTheirOwnServices() {
        val line = account(
            entry("FLEX", "2884", "116", "FLEX"),
            entry("MI", "2048", "1024", "MB"),
            entry("VOICE", "120", "30", "MIN")
        )
        val groups = ServiceGrouper.groups(line)
        assertEquals(3, groups.size)
        assertEquals("DATA", groups[1].key)
        assertEquals("VOICE", groups[2].key)
    }

    @Test
    fun aCounterForAServiceTheLineDoesNotCarryIsNotAService() {
        // The portal sends these for products the line has not got: nothing remaining, nothing used.
        val line = account(
            entry("FLEX", "2884", "116", "FLEX"),
            entry("OTHERS", "0", "0", "DataFlexes")
        )
        val groups = ServiceGrouper.groups(line)
        assertEquals(1, groups.size)
        assertEquals("FLEX", groups[0].key)
    }

    @Test
    fun consumptionSitsUnderTheSameServiceAsThePlanTabShows() {
        val line = account(
            entry("FLEX", "2815", "185", "FLEX"),
            entry("OTHERS", "0", "111", "DataFlexes")
        )
        val flex = ServiceGrouper.groups(line).first { it.key == "FLEX" }
        assertEquals(1, flex.buckets.size)
        assertEquals(1, flex.counters.size)
        assertEquals("استهلكت 111 فليكس", flex.counters[0].usedText())
    }

    @Test
    fun anEmptyReadingCarriesNoServices() {
        val line = account("{\"@type\":\"Tariff\",\"bucket\":[{\"bucketBalance\":[{\"remainingValue\":" +
            "{\"amount\":1.20,\"units\":\"LE\"}}]}]}")
        assertTrue(ServiceGrouper.groups(line).isEmpty())
    }
}
