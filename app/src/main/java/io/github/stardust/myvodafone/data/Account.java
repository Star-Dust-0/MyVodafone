package io.github.stardust.myvodafone.data;

import java.util.Collections;
import java.util.List;

/** Live account figures read from the operator's own dashboard. */
public final class Account {
    public final String name;
    public final String phone;
    public final String planName;
    public final String balance;
    public final String currency;
    public final List<UsageBucket> buckets;
    /** When this reading was taken, so a cached copy can say how old it is. */
    public final long readAtMillis;

    public Account(String name, String phone, String planName, String balance, String currency,
                   List<UsageBucket> buckets, long readAtMillis) {
        this.name = name;
        this.phone = phone;
        this.planName = planName;
        this.balance = balance;
        this.currency = currency;
        this.buckets = buckets == null ? Collections.<UsageBucket>emptyList() : buckets;
        this.readAtMillis = readAtMillis;
    }

    public boolean hasBuckets() {
        return !buckets.isEmpty();
    }

    /** The allowance the home screen leads with: flexes first, otherwise the first one reported. */
    public UsageBucket primaryBucket() {
        for (UsageBucket bucket : buckets) {
            if ("FLEX".equalsIgnoreCase(bucket.type)) return bucket;
        }
        return buckets.isEmpty() ? null : buckets.get(0);
    }
}
