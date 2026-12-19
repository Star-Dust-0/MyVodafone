package io.github.stardust.myvodafone.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** The services tab shows the services the live report carries, and nothing it does not. */
public final class ServiceGroupsTest {

    private static String usage(String... entries) {
        StringBuilder out = new StringBuilder("[");
        for (int i = 0; i < entries.length; i++) {
            if (i > 0) out.append(',');
            out.append(entries[i]);
        }
        return out.append(']').toString();
    }

    private static String bucket(String type, long remaining, long used, String units) {
        return "{\"@type\":\"" + type + "\",\"bucket\":[{\"bucketBalance\":[{\"remainingValue\":"
                + "{\"amount\":" + remaining + ",\"units\":\"" + units + "\"}}],"
                + "\"bucketCounter\":[{\"value\":{\"amount\":" + used + "}}]}]}";
    }

    private static Account account(String... entries) {
        return VodafoneClient.accountFrom(usage(entries), "{\"PlanName\":\"Flex 70\",\"PlanMinutes\":3000}",
                "01012345678", "201012345678");
    }

    @Test public void aFlexLineGetsItsOwnServiceWithItsAllowance() {
        Account line = account(bucket("FLEX", 2884, 116, "FLEX"));
        assertEquals(1, ServiceGroups.carried(line).size());
        ServiceGroup flex = ServiceGroups.carried(line).get(0);
        assertEquals("FLEX", flex.key);
        assertEquals(1, flex.buckets.size());
        assertEquals(2884, flex.leading().remaining);
    }

    @Test public void internetAndMinutesLandUnderTheirOwnServices() {
        Account line = account(
                bucket("FLEX", 2884, 116, "FLEX"),
                bucket("MI", 2048, 1024, "MB"),
                bucket("VOICE", 120, 30, "MIN"));
        assertEquals(3, ServiceGroups.carried(line).size());
        assertEquals("DATA", ServiceGroups.carried(line).get(1).key);
        assertEquals("VOICE", ServiceGroups.carried(line).get(2).key);
    }

    @Test public void aCounterForAServiceTheLineDoesNotCarryIsNotAService() {
        // The portal sends these for products the line has not got: nothing remaining, nothing used.
        Account line = account(
                bucket("FLEX", 2884, 116, "FLEX"),
                bucket("OTHERS", 0, 0, "DataFlexes"));
        assertEquals(1, ServiceGroups.carried(line).size());
        assertEquals("FLEX", ServiceGroups.carried(line).get(0).key);
    }

    @Test public void anEmptyReadingCarriesNoServices() {
        Account line = account("{\"@type\":\"Tariff\",\"bucket\":[{\"bucketBalance\":[{\"remainingValue\":"
                + "{\"amount\":1.20,\"units\":\"LE\"}}]}]}");
        assertTrue(ServiceGroups.carried(line).isEmpty());
        assertTrue(ServiceGroups.absentOnPrepaid().contains("DSL"));
    }
}
