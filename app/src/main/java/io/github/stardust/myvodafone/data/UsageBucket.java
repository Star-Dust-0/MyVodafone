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
        if (total <= 0 || remaining <= 0) return 0f;
        return Math.max(0f, Math.min(1f, remaining / (float) total));
    }

    /** False when there is no allowance to draw a fraction of: a negative or empty balance. */
    public boolean hasTotal() {
        return total > 0 && remaining >= 0;
    }

    /** True when the account is over its allowance, which the screens say in words, not as a bar. */
    public boolean negative() {
        return remaining < 0;
    }

    public boolean isData() {
        return "MI".equalsIgnoreCase(type) || "DATA".equalsIgnoreCase(type) || "INTERNET".equalsIgnoreCase(type);
    }

    /** The remaining amount with the unit it is counted in, megabytes shown as gigabytes once they reach 1024. */
    public String remainingText() {
        // The mark before the digits keeps the minus on the left in a right-to-left line.
        if (remaining < 0) return "\u200E−" + format(Math.abs(remaining)) + " " + unitLabel;
        if (isData() && remaining >= 1024) {
            return String.format(Locale.US, "%.1f جيجابايت", remaining / 1024f);
        }
        return format(remaining) + " " + unitLabel;
    }

    /** What has been consumed, in the same unit and shape as the remaining figure. */
    public String usedText() {
        if (isData() && used >= 1024) {
            return String.format(Locale.US, "%.1f جيجابايت", used / 1024f);
        }
        return format(used) + " " + unitLabel;
    }

    /** How full the consumption bar should be: the part of the allowance already used. */
    public float usedProgress() {
        if (total <= 0 || used <= 0) return 0f;
        return Math.max(0f, Math.min(1f, used / (float) total));
    }

    /**
     * False for a sub-bundle that has nothing to say: no quota, or nothing used and nothing left.
     * The portal sends those for products the line has not got, and a card reading "0 من 111" is
     * worse than no card at all.
     */
    public boolean applicable() {
        return total > 0 && (used > 0 || remaining > 0);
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
