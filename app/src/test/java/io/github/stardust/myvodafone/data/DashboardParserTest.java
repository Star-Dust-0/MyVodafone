package io.github.stardust.myvodafone.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** The shapes the operator's own dashboard answers with, one per kind of line. */
public class DashboardParserTest {
    private static final String FLEX_AND_MONEY = "["
            + "{\"@type\":\"FLEX\",\"bucket\":[{\"bucketBalance\":[{\"remainingValue\":"
            + "{\"amount\":2849,\"units\":\"FLEX\",\"validFor\":{\"endDateTime\":\"2027-01-20T00:00:00.000+0000\"}}}],"
            + "\"bucketCounter\":[{\"value\":{\"amount\":1}}]}]},"
            + "{\"@type\":\"Tariff\",\"bucket\":[{\"bucketBalance\":[{\"remainingValue\":"
            + "{\"amount\":5.0,\"units\":\"LE\"}}]}]}"
            + "]";
    private static final String PLAN = "{\"PlanName\":\"فليكس 70\",\"PlanMinutes\":2850}";

    @Test public void readsAFlexLine() {
        Account account = DashboardParser.parse(FLEX_AND_MONEY, PLAN, "01012345678", "201012345678", "FLEX70");
        assertNotNull(account);
        assertEquals("فليكس 70", account.planName);
        assertEquals(1, account.buckets.size());
        UsageBucket flex = account.buckets.get(0);
        assertEquals("FLEX", flex.type);
        assertEquals("فليكسات", flex.titleAr);
        assertEquals(2849, flex.remaining);
        assertEquals(2850, flex.total);
        assertEquals(1, flex.used);
        assertEquals("20 يناير 2027", flex.renewalDate);
        assertEquals("5", account.balance);
        assertEquals("جنيه", account.currency);
    }

    @Test public void readsAnInternetOnlyLine() {
        String body = "[{\"@type\":\"MI\",\"bucket\":[{\"bucketBalance\":[{\"remainingValue\":"
                + "{\"amount\":15360,\"units\":\"MB\"}}]}]}]";
        Account account = DashboardParser.parse(body, null, "01012345678", null, "RED");
        assertNotNull(account);
        assertEquals(1, account.buckets.size());
        UsageBucket data = account.buckets.get(0);
        assertEquals("الإنترنت", data.titleAr);
        assertEquals("15.0 جيجابايت", data.remainingText());
        assertEquals("RED", account.planName);
        assertTrue(account.balance.isEmpty());
    }

    @Test public void readsAPrepaidLineWithOnlyABalance() {
        String body = "[{\"@type\":\"Tariff\",\"bucket\":[{\"bucketBalance\":[{\"remainingValue\":"
                + "{\"amount\":12.5,\"units\":\"LE\"}}]}]}]";
        Account account = DashboardParser.parse(body, null, "01012345678", null, null);
        assertNotNull(account);
        assertTrue(account.buckets.isEmpty());
        assertFalse(account.hasBuckets());
        assertEquals("12.50", account.balance);
        assertEquals("جنيه", account.currency);
        assertNull(account.primaryBucket());
    }

    @Test public void keepsEveryBucketOfOneEntry() {
        String body = "[{\"@type\":\"MI\",\"bucket\":["
                + "{\"bucketBalance\":[{\"remainingValue\":{\"amount\":100,\"units\":\"MB\"}}]},"
                + "{\"bucketBalance\":[{\"remainingValue\":{\"amount\":2048,\"units\":\"MB\"}}]}]}]";
        Account account = DashboardParser.parse(body, null, "01012345678", null, null);
        assertNotNull(account);
        assertEquals(2, account.buckets.size());
    }

    @Test public void refusesAnEmptyOrBrokenReport() {
        assertNull(DashboardParser.parse("", null, "01012345678", null, null));
        assertNull(DashboardParser.parse(null, null, "01012345678", null, null));
        assertNull(DashboardParser.parse("{not json", null, "01012345678", null, null));
        assertNull(DashboardParser.parse("[]", null, "01012345678", null, null));
        assertNull(DashboardParser.parse("[{\"@type\":\"FLEX\"}]", null, "01012345678", null, null));
    }

    @Test public void readsTheCountersThePortalReallySends() {
        String body = "[{\"@type\":\"OTHERS\",\"bucket\":[{\"bucketBalance\":[{\"remainingValue\":"
                + "{\"amount\":10,\"units\":\"DataFlexes\"}}],\"bucketCounter\":[{\"value\":{\"amount\":5}}]}]},"
                + "{\"@type\":\"OTHERS\",\"bucket\":[{\"bucketBalance\":[{\"remainingValue\":"
                + "{\"amount\":20,\"units\":\"VoiceFlexes\"}}],\"bucketCounter\":[{\"value\":{\"amount\":5}}]}]}]";
        Account account = DashboardParser.parse(body, null, "01012345678", null, null);
        assertNotNull(account);
        assertEquals(2, account.buckets.size());
        assertEquals("فليكسات إنترنت", account.buckets.get(0).titleAr);
        assertEquals("فليكس", account.buckets.get(0).unitLabel);
        assertEquals("فليكسات مكالمات", account.buckets.get(1).titleAr);
    }

    @Test public void anUnknownTypeStaysReadable() {
        String body = "[{\"@type\":\"SOMETHING_NEW\",\"name\":\"باقة إضافية\",\"bucket\":[{\"bucketBalance\":"
                + "[{\"remainingValue\":{\"amount\":5,\"units\":\"SOMETHING_NEW\"}}],"
                + "\"bucketCounter\":[{\"value\":{\"amount\":3}}]}]}]";
        Account account = DashboardParser.parse(body, null, "01012345678", null, null);
        assertNotNull(account);
        UsageBucket bucket = account.buckets.get(0);
        assertFalse(bucket.titleAr.isEmpty());
        assertNotEquals("OTHERS", bucket.titleAr);
    }

    @Test public void countersWithoutAQuotaAreNotServices() {
        // Exactly what his line returns: flexes with a quota, plus two counters for services he does
        // not carry, which arrive as OTHERS with a deficit and no quota at all.
        String body = "[{\"@type\":\"FLEX\",\"bucket\":[{\"bucketBalance\":[{\"remainingValue\":"
                + "{\"amount\":2884,\"units\":\"FLEX\",\"validFor\":{\"endDateTime\":\"2027-01-20T00:00:00.000+0000\"}}}],"
                + "\"bucketCounter\":[{\"value\":{\"amount\":116}}]}]},"
                + "{\"@type\":\"OTHERS\",\"bucket\":[{\"bucketBalance\":[{\"remainingValue\":"
                + "{\"amount\":-49,\"units\":\"DataFlexes\"}}],\"bucketCounter\":[{\"value\":{\"amount\":49}}]}]},"
                + "{\"@type\":\"OTHERS\",\"bucket\":[{\"bucketBalance\":[{\"remainingValue\":"
                + "{\"amount\":-66,\"units\":\"VoiceFlexes\"}}],\"bucketCounter\":[{\"value\":{\"amount\":66}}]}]}]";
        Account account = DashboardParser.parse(body, "{\"PlanName\":\"Flex 70\",\"PlanMinutes\":3000}",
                "01012345678", null, null);
        assertNotNull(account);
        assertEquals(1, account.buckets.size());
        assertEquals("فليكسات", account.buckets.get(0).titleAr);
        assertEquals(2884, account.buckets.get(0).remaining);
    }

    @Test public void anOverspentServiceWithAQuotaStays() {
        String body = "[{\"@type\":\"MI\",\"bucket\":[{\"bucketBalance\":[{\"remainingValue\":"
                + "{\"amount\":-49,\"units\":\"MB\"}}],\"bucketCounter\":[{\"value\":{\"amount\":149}}]}]}]";
        Account account = DashboardParser.parse(body, null, "01012345678", null, null);
        assertNotNull(account);
        assertEquals(1, account.buckets.size());
        UsageBucket bucket = account.buckets.get(0);
        assertTrue(bucket.negative());
        assertEquals(0f, bucket.progress(), 0.001f);
        assertEquals("\u200E−49 ميجابايت", bucket.remainingText());
    }

    @Test public void takesThePlanFromAList() {
        Account account = DashboardParser.parse(FLEX_AND_MONEY, "[" + PLAN + "]", "01012345678", null, null);
        assertNotNull(account);
        assertEquals("فليكس 70", account.planName);
    }
}
