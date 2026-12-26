package io.github.stardust.myvodafone;

import io.github.stardust.myvodafone.domain.model.AccountSnapshot;
import io.github.stardust.myvodafone.data.parser.DashboardParser;

/**
 * Debug-only fixtures: lets the screens be exercised on an emulator without a real account.
 * The figures are shaped exactly like the portal's own report, and two variants are served: the
 * payload the portal really returns for his line, counters for services it does not carry included,
 * and the same line without them.
 */
public final class DemoData {
    /** The payload the portal actually returns for his line, counters for services he has not got included. */
    private static final String USAGE_WITH_UNSUBSCRIBED = "["
            + "{\"@type\":\"FLEX\",\"bucket\":[{\"bucketBalance\":[{\"remainingValue\":"
            + "{\"amount\":2815,\"units\":\"FLEX\",\"validFor\":{\"endDateTime\":\"2027-01-15T00:00:00.000+00:00\"}}}],"
            + "\"bucketCounter\":[{\"value\":{\"amount\":185}}]}]},"
            + "{\"@type\":\"OTHERS\",\"bucket\":[{\"bucketBalance\":[{\"remainingValue\":"
            + "{\"amount\":0,\"units\":\"DataFlexes\",\"validFor\":{\"endDateTime\":\"2027-01-15T00:00:00.000+00:00\"}}}],"
            + "\"bucketCounter\":[{\"value\":{\"amount\":111}}]}]},"
            + "{\"@type\":\"OTHERS\",\"bucket\":[{\"bucketBalance\":[{\"remainingValue\":"
            + "{\"amount\":0,\"units\":\"VoiceFlexes\",\"validFor\":{\"endDateTime\":\"2027-01-15T00:00:00.000+00:00\"}}}],"
            + "\"bucketCounter\":[{\"value\":{\"amount\":73}}]}]},"
            + "{\"@type\":\"Tariff\",\"bucket\":[{\"bucketBalance\":[{\"remainingValue\":"
            + "{\"amount\":1.20,\"units\":\"LE\"}}]}]}"
            + "]";
    /** The same line without the counters for services it does not carry. */
    private static final String USAGE_SUBSCRIBED = "["
            + "{\"@type\":\"FLEX\",\"bucket\":[{\"bucketBalance\":[{\"remainingValue\":"
            + "{\"amount\":2815,\"units\":\"FLEX\",\"validFor\":{\"endDateTime\":\"2027-01-15T00:00:00.000+00:00\"}}}],"
            + "\"bucketCounter\":[{\"value\":{\"amount\":185}}]}]},"
            + "{\"@type\":\"Tariff\",\"bucket\":[{\"bucketBalance\":[{\"remainingValue\":"
            + "{\"amount\":1.20,\"units\":\"LE\"}}]}]}"
            + "]";
    /** A data SIM: internet only, in fractions of a gigabyte, with no flex or voice allowance at all. */
    private static final String USAGE_DATA_SIM = "["
            + "{\"@type\":\"MI\",\"bucket\":[{\"bucketBalance\":[{\"remainingValue\":"
            + "{\"amount\":12.5,\"units\":\"GB\",\"validFor\":{\"endDateTime\":\"2027-02-01T00:00:00.000+00:00\"}}}],"
            + "\"bucketCounter\":[{\"value\":{\"amount\":7.5}}]}]},"
            + "{\"@type\":\"MI\",\"bucket\":[{\"bucketBalance\":[{\"remainingValue\":"
            + "{\"amount\":2048,\"units\":\"MB\",\"validFor\":{\"endDateTime\":\"2027-02-01T00:00:00.000+00:00\"}}}],"
            + "\"bucketCounter\":[{\"value\":{\"amount\":1024}}]}]},"
            + "{\"@type\":\"Tariff\",\"bucket\":[{\"bucketBalance\":[{\"remainingValue\":"
            + "{\"amount\":0.0,\"units\":\"LE\"}}]}]}"
            + "]";
    private static final String PLAN = "{\"PlanName\":\"Flex 70\",\"PlanMinutes\":3000}";
    private static final String PLAN_DATA_SIM = "{\"PlanName\":\"Data SIM 20\",\"PlanMinutes\":0}";
    private static String variant = "unsubscribed";

    /**
     * Debug only: "subscribed" serves the same line without the counters it does not carry, and
     * "data_sim" serves a data SIM with fractional gigabytes, so the data screens can be exercised
     * on an emulator without a real line.
     */
    public static void useVariant(String name) {
        if ("subscribed".equals(name)) variant = "subscribed";
        else if ("data_sim".equals(name)) variant = "data_sim";
        else variant = "unsubscribed";
    }

    private DemoData() {
    }

    public static boolean enabled() {
        return true;
    }

    public static AccountSnapshot account() {
        if ("data_sim".equals(variant)) {
            return DashboardParser.parse(USAGE_DATA_SIM, PLAN_DATA_SIM, "01000000000", "201000000000", null);
        }
        String usage = "subscribed".equals(variant) ? USAGE_SUBSCRIBED : USAGE_WITH_UNSUBSCRIBED;
        return DashboardParser.parse(usage, PLAN, "01000000000", "201000000000", null);
    }
}
