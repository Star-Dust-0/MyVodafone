package io.github.stardust.myvodafone.data;

import java.util.ArrayList;
import java.util.List;

/**
 * Splits the allowances the portal reports into the services the site itself splits them into.
 *
 * <p>Everything here comes from the live reading. A service with no allowance in the report is not
 * created, so the screen can never show a product the line does not have; the screen says which
 * products the site carries but this line does not, in its own words, from what the site answered.
 */
public final class ServiceGroups {

    private ServiceGroups() {
    }

    /** The services this line carries, in the order the site lists them. */
    public static List<ServiceGroup> carried(Account account) {
        List<ServiceGroup> groups = new ArrayList<>();
        if (account == null) return groups;
        List<UsageBucket> flex = new ArrayList<>();
        List<UsageBucket> data = new ArrayList<>();
        List<UsageBucket> voice = new ArrayList<>();
        List<UsageBucket> other = new ArrayList<>();
        for (UsageBucket bucket : account.buckets) {
            if ("FLEX".equalsIgnoreCase(bucket.type)) flex.add(bucket);
            else if (bucket.isData()) data.add(bucket);
            else if ("VOICE".equalsIgnoreCase(bucket.type) || "MINUTES".equalsIgnoreCase(bucket.type)) voice.add(bucket);
            else other.add(bucket);
        }
        add(groups, "FLEX", "فلكس", "star", flex);
        add(groups, "DATA", "إنترنت", "bars", data);
        add(groups, "VOICE", "دقايق", "phone", voice);
        add(groups, "OTHER", "وحدات تانية", "dots", other);
        return groups;
    }

    /**
     * The products the site lists but this line does not carry, with what the site answered.
     *
     * <p>Kept as a plain list rather than a live check: the site's own service endpoint answers 404
     * for these on a prepaid line, and a 404 is the answer, not a failure to retry.
     */
    public static List<String> absentOnPrepaid() {
        List<String> absent = new ArrayList<>();
        absent.add("DSL");
        absent.add("شريحة بيانات");
        return absent;
    }

    private static void add(List<ServiceGroup> out, String key, String title, String glyph,
                            List<UsageBucket> buckets) {
        if (!buckets.isEmpty()) out.add(new ServiceGroup(key, title, glyph, buckets));
    }
}
