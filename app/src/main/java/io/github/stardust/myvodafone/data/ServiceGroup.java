package io.github.stardust.myvodafone.data;

import java.util.Collections;
import java.util.List;

/**
 * One service the line carries, with the allowances the portal reports under it.
 *
 * <p>The site splits a prepaid line into product tabs (flexes, internet, roaming and so on). This is
 * the same split, built only from what the live report contains: a group exists because the report
 * carried allowances of that kind, never because the app expects it to.
 */
public final class ServiceGroup {
    /** The operator's own product code, kept so a new one shows up instead of disappearing. */
    public final String key;
    public final String title;
    public final String glyph;
    public final List<UsageBucket> buckets;

    public ServiceGroup(String key, String title, String glyph, List<UsageBucket> buckets) {
        this.key = key;
        this.title = title;
        this.glyph = glyph;
        this.buckets = buckets == null ? Collections.<UsageBucket>emptyList() : buckets;
    }

    /** How much is left across every allowance under this service, in that service's own unit. */
    public UsageBucket leading() {
        return buckets.isEmpty() ? null : buckets.get(0);
    }
}
