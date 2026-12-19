package io.github.stardust.myvodafone.data;

import java.util.Locale;

/** One allowance the account reports: flexes, internet, minutes or messages. */
public final class UsageBucket {
    /** The operator's own type code, kept so a new one can be shown rather than dropped. */
    public final String type;
    public final String titleAr;
    public final String unitLabel;
    public final long remaining;
    public final long total;
    public final long used;
    public final String renewalDate;
    public final int daysToRenewal;

    public UsageBucket(String type, String titleAr, String unitLabel, long remaining, long total, long used,
                       String renewalDate, int daysToRenewal) {
        this.type = type;
        this.titleAr = titleAr;
        this.unitLabel = unitLabel;
        this.remaining = remaining;
        this.total = total;
        this.used = used;
        this.renewalDate = renewalDate;
        this.daysToRenewal = daysToRenewal;
    }

    /** How full the remaining bar should be, clamped to a drawable range. */
    public float progress() {
        if (total <= 0) return 0f;
        return Math.max(0f, Math.min(1f, remaining / (float) total));
    }

    public boolean isData() {
        return "MI".equalsIgnoreCase(type) || "DATA".equalsIgnoreCase(type) || "INTERNET".equalsIgnoreCase(type);
    }

    /** The remaining amount with the unit it is counted in, megabytes shown as gigabytes once they reach 1024. */
    public String remainingText() {
        if (isData() && remaining >= 1024) {
            return String.format(Locale.US, "%.1f جيجابايت", remaining / 1024f);
        }
        return format(remaining) + " " + unitLabel;
    }

    public String totalText() {
        if (isData() && total >= 1024) {
            return String.format(Locale.US, "%.1f جيجابايت", total / 1024f);
        }
        return format(total) + " " + unitLabel;
    }

    public static String format(long value) {
        return String.format(Locale.US, "%,d", value);
    }
}
