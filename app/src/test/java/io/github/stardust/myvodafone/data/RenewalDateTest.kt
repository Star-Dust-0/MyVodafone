package io.github.stardust.myvodafone.data.parser

import io.github.stardust.myvodafone.domain.model.AccountSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The renewal date has to read the same whatever shape the operator's services send it in. */
class RenewalDateTest {

    private fun accountWith(endDateTime: String): AccountSnapshot {
        val usage = "[{\"@type\":\"FLEX\",\"bucket\":[{\"bucketBalance\":[{\"remainingValue\":" +
            "{\"amount\":2815,\"units\":\"FLEX\",\"validFor\":{\"endDateTime\":\"$endDateTime\"}}}]," +
            "\"bucketCounter\":[{\"value\":{\"amount\":185}}]}]}]"
        return DashboardParser.parse(usage, "{\"PlanName\":\"Flex 70\",\"PlanMinutes\":3000}",
            "01012345678", "201012345678", null)!!
    }

    private fun assertReadsAsJanuary(endDateTime: String) {
        val account = accountWith(endDateTime)
        assertTrue("no bucket for $endDateTime", account.hasBuckets())
        val bucket = account.primaryBucket()!!
        assertEquals("renewal date for $endDateTime", "15 يناير 2027", bucket.renewalDate)
        assertTrue("days for $endDateTime", bucket.daysToRenewal > 0)
    }

    @Test
    fun theOffsetWithoutAColonIsRead() = assertReadsAsJanuary("2027-01-15T00:00:00.000+0000")

    @Test
    fun anIsoOffsetWithAColonIsRead() = assertReadsAsJanuary("2027-01-15T00:00:00.000+00:00")

    @Test
    fun aZuluSuffixIsRead() = assertReadsAsJanuary("2027-01-15T00:00:00.000Z")

    @Test
    fun aDateWithoutTimeIsRead() = assertReadsAsJanuary("2027-01-15")

    @Test
    fun aDotNetDateStampIsRead() = assertReadsAsJanuary("/Date(1800000000000)/")

    @Test
    fun aLocalTimeWithNoOffsetIsRead() = assertReadsAsJanuary("2027-01-15T00:00:00")

    @Test
    fun aBrokenDateIsNotGuessedAt() {
        val bucket = accountWith("not a date").primaryBucket()!!
        assertEquals("", bucket.renewalDate)
        assertEquals(0, bucket.daysToRenewal)
    }

    @Test
    fun consumptionIsReadFromTheSamePayload() {
        val bucket = accountWith("2027-01-15T00:00:00.000+00:00").primaryBucket()!!
        assertEquals("185 فليكس", bucket.usedText())
        assertEquals(185.0, bucket.used, 0.001)
        assertEquals(3000.0, bucket.total, 0.001)
        assertTrue(bucket.usedProgress() > 0.06f && bucket.usedProgress() < 0.07f)
    }

    @Test
    fun aBundleWithNothingUsedAndNothingLeftIsNotAService() {
        val usage = "[{\"@type\":\"OTHERS\",\"bucket\":[{\"bucketBalance\":[{\"remainingValue\":" +
            "{\"amount\":0,\"units\":\"DataFlexes\"}}],\"bucketCounter\":[{\"value\":{\"amount\":0}}]}]}]"
        val account = DashboardParser.parse(usage, null, "01012345678", null, null)
        // Nothing left, nothing used and no allowance behind it: not an allowance, not consumption.
        assertEquals(null, account)
    }
}
