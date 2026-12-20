package io.github.stardust.myvodafone.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** The renewal date has to read the same whatever shape the operator's services send it in. */
public final class RenewalDateTest {

    private static Account accountWith(String endDateTime) {
        String usage = "[{\"@type\":\"FLEX\",\"bucket\":[{\"bucketBalance\":[{\"remainingValue\":"
                + "{\"amount\":2815,\"units\":\"FLEX\",\"validFor\":{\"endDateTime\":\"" + endDateTime + "\"}}}],"
                + "\"bucketCounter\":[{\"value\":{\"amount\":185}}]}]}]";
        return VodafoneClient.accountFrom(usage, "{\"PlanName\":\"Flex 70\",\"PlanMinutes\":3000}",
                "01012345678", "201012345678");
    }

    private static void assertReadsAsJanuary(String endDateTime) {
        Account account = accountWith(endDateTime);
        assertTrue("no bucket for " + endDateTime, account.hasBuckets());
        UsageBucket bucket = account.primaryBucket();
        assertEquals("renewal date for " + endDateTime, "15 يناير 2027", bucket.renewalDate);
        assertTrue("days for " + endDateTime, bucket.daysToRenewal > 0);
    }

    @Test public void theOffsetWithoutAColonIsRead() {
        assertReadsAsJanuary("2027-01-15T00:00:00.000+0000");
    }

    @Test public void anIsoOffsetWithAColonIsRead() {
        assertReadsAsJanuary("2027-01-15T00:00:00.000+00:00");
    }

    @Test public void aZuluSuffixIsRead() {
        assertReadsAsJanuary("2027-01-15T00:00:00.000Z");
    }

    @Test public void aDateWithoutTimeIsRead() {
        assertReadsAsJanuary("2027-01-15");
    }

    @Test public void aDotNetDateStampIsRead() {
        // 2027-01-15T00:00:00Z in milliseconds.
        assertReadsAsJanuary("/Date(1800000000000)/");
    }

    @Test public void aLocalTimeWithNoOffsetIsRead() {
        assertReadsAsJanuary("2027-01-15T00:00:00");
    }

    @Test public void aBrokenDateIsNotGuessedAt() {
        Account account = accountWith("not a date");
        UsageBucket bucket = account.primaryBucket();
        assertEquals("", bucket.renewalDate);
        assertEquals(0, bucket.daysToRenewal);
    }
}
