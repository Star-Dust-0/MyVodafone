package io.github.stardust.myvodafone.data;

/** Live account figures read from the operator's own dashboard. */
public final class Account {
    public final String name;
    public final String phone;
    public final String planName;
    public final String unitLabel;
    public final long remainingUnits;
    public final long totalUnits;
    public final String renewalDate;
    public final int daysToRenewal;
    public final String balance;
    public final String currency;

    public Account(String name, String phone, String planName, String unitLabel, long remainingUnits,
                   long totalUnits, String renewalDate, int daysToRenewal, String balance, String currency) {
        this.name = name;
        this.phone = phone;
        this.planName = planName;
        this.unitLabel = unitLabel;
        this.remainingUnits = remainingUnits;
        this.totalUnits = totalUnits;
        this.renewalDate = renewalDate;
        this.daysToRenewal = daysToRenewal;
        this.balance = balance;
        this.currency = currency;
    }

    /** How full the remaining-units bar should be, clamped to a drawable range. */
    public float progress() {
        if (totalUnits <= 0) return 0f;
        return Math.max(0f, Math.min(1f, remainingUnits / (float) totalUnits));
    }
}
