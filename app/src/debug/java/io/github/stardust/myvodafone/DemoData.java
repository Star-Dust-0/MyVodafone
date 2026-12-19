package io.github.stardust.myvodafone;

import io.github.stardust.myvodafone.data.Account;
import io.github.stardust.myvodafone.data.VodafoneClient;

/**
 * Debug-only fixtures: lets the screens be exercised on an emulator without a real account.
 * The figures are shaped exactly like the portal's own report, including an allowance reported as
 * OTHERS with a counter name, and a line that has gone over its allowance, so the screens are seen
 * with the awkward shapes and not only with tidy ones.
 */
public final class DemoData {
    private static final String USAGE = "["
            + "{\"@type\":\"FLEX\",\"bucket\":[{\"bucketBalance\":[{\"remainingValue\":"
            + "{\"amount\":2884,\"units\":\"FLEX\",\"validFor\":{\"endDateTime\":\"2027-01-20T00:00:00.000+0000\"}}}],"
            + "\"bucketCounter\":[{\"value\":{\"amount\":116}}]}]},"
            + "{\"@type\":\"OTHERS\",\"bucket\":[{\"bucketBalance\":[{\"remainingValue\":"
            + "{\"amount\":-49,\"units\":\"DataFlexes\",\"validFor\":{\"endDateTime\":\"2027-01-20T00:00:00.000+0000\"}}}],"
            + "\"bucketCounter\":[{\"value\":{\"amount\":49}}]}]},"
            + "{\"@type\":\"OTHERS\",\"bucket\":[{\"bucketBalance\":[{\"remainingValue\":"
            + "{\"amount\":-66,\"units\":\"VoiceFlexes\",\"validFor\":{\"endDateTime\":\"2027-01-20T00:00:00.000+0000\"}}}],"
            + "\"bucketCounter\":[{\"value\":{\"amount\":66}}]}]},"
            + "{\"@type\":\"Tariff\",\"bucket\":[{\"bucketBalance\":[{\"remainingValue\":"
            + "{\"amount\":1.20,\"units\":\"LE\"}}]}]}"
            + "]";
    private static final String PLAN = "{\"PlanName\":\"Flex 70\",\"PlanMinutes\":3000}";

    private DemoData() {
    }

    public static boolean enabled() {
        return true;
    }

    public static Account account() {
        return VodafoneClient.accountFrom(USAGE, PLAN, "01012345678", "201012345678");
    }
}
