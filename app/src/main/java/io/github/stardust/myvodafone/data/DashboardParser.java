package io.github.stardust.myvodafone.data;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.TimeUnit;

/**
 * Turns the usage report and the plan record into the figures the screens show.
 *
 * <p>The shapes here come from a real read of the account: a six-entry usage array keyed by
 * {@code @type}, where {@code FLEX} carries the remaining allowance and the renewal date and
 * {@code Tariff} carries the money balance, plus a plan record that carries the plan name and the
 * total allowance. Anything missing is reported as unreadable rather than guessed.
 */
final class DashboardParser {
    private static final String[] MONTHS = {
            "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
            "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
    };

    private DashboardParser() {
    }

    static Account parse(String usageJson, String planJson, String phone, String msisdn, String ratePlan) {
        if (usageJson == null || usageJson.isEmpty()) return null;
        try {
            JSONArray usage = new JSONArray(usageJson);
            JSONObject flex = entry(usage, "FLEX");
            if (flex == null) return null;
            JSONObject flexBucket = first(flex.optJSONArray("bucket"));
            if (flexBucket == null) return null;
            JSONObject remainingValue = value(first(flexBucket.optJSONArray("bucketBalance")), "remainingValue");
            if (remainingValue == null) return null;

            long remaining = Math.round(remainingValue.optDouble("amount", 0));
            long used = 0;
            JSONObject counter = first(flexBucket.optJSONArray("bucketCounter"));
            if (counter != null) {
                JSONObject value = counter.optJSONObject("value");
                if (value != null) used = Math.round(value.optDouble("amount", 0));
            }

            JSONObject plan = planRecord(planJson);
            String planName = plan == null ? null : plan.optString("PlanName", null);
            if (planName == null || planName.isEmpty()) planName = ratePlan == null ? "" : ratePlan;
            long allowance = plan == null ? 0 : Math.round(plan.optDouble("PlanMinutes", 0));
            long total = allowance > 0 ? allowance : remaining + Math.max(0, used);

            String renewal = "";
            Date renewalDate = null;
            JSONObject validFor = remainingValue.optJSONObject("validFor");
            if (validFor != null) {
                renewalDate = date(validFor.optString("endDateTime", null));
                if (renewalDate != null) renewal = format(renewalDate);
            }
            int days = renewalDate == null ? 0 : (int) Math.max(0,
                    TimeUnit.MILLISECONDS.toDays(renewalDate.getTime() - System.currentTimeMillis()));

            String balance = "";
            String currency = "";
            JSONObject tariff = entry(usage, "Tariff");
            if (tariff != null) {
                JSONObject tariffBucket = first(tariff.optJSONArray("bucket"));
                JSONObject tariffBalance = tariffBucket == null ? null
                        : first(tariffBucket.optJSONArray("bucketBalance"));
                JSONObject money = value(tariffBalance, "remainingValue");
                if (money != null) {
                    balance = trim(money.optDouble("amount", 0));
                    currency = "LE".equalsIgnoreCase(money.optString("units", "")) ? "جنيه" : money.optString("units", "");
                }
            }

            String number = msisdn == null || msisdn.isEmpty() ? phone : msisdn;
            String units = remainingValue.optString("units", "FLEX");
            return new Account(null, number, planName, unitLabel(units), remaining, total, renewal, days,
                    balance, currency);
        } catch (Exception unreadable) {
            return null;
        }
    }

    private static String unitLabel(String units) {
        if ("FLEX".equalsIgnoreCase(units)) return "فليكس";
        return units == null || units.isEmpty() ? "فليكس" : units;
    }

    private static JSONObject entry(JSONArray usage, String type) {
        for (int i = 0; i < usage.length(); i++) {
            JSONObject item = usage.optJSONObject(i);
            if (item != null && type.equals(item.optString("@type"))) return item;
        }
        return null;
    }

    private static JSONObject first(JSONArray array) {
        return array == null || array.length() == 0 ? null : array.optJSONObject(0);
    }

    private static JSONObject value(JSONObject bucket, String key) {
        return bucket == null ? null : bucket.optJSONObject(key);
    }

    /** The plan record arrives either as one object or as a list holding it. */
    private static JSONObject planRecord(String body) {
        if (body == null || body.isEmpty()) return null;
        try {
            if (body.trim().startsWith("[")) {
                JSONArray list = new JSONArray(body);
                for (int i = 0; i < list.length(); i++) {
                    JSONObject item = list.optJSONObject(i);
                    if (item != null && item.has("PlanName")) return item;
                }
                return first(list);
            }
            return new JSONObject(body);
        } catch (Exception unreadable) {
            return null;
        }
    }

    private static Date date(String value) {
        if (value == null || value.length() < 10) return null;
        String[] patterns = {"yyyy-MM-dd'T'HH:mm:ss.SSSZ", "yyyy-MM-dd'T'HH:mm:ssZ", "yyyy-MM-dd"};
        for (String pattern : patterns) {
            try {
                SimpleDateFormat format = new SimpleDateFormat(pattern, Locale.US);
                format.setTimeZone(TimeZone.getTimeZone("UTC"));
                return format.parse(value);
            } catch (Exception next) {
                // Try the next shape.
            }
        }
        return null;
    }

    private static String format(Date date) {
        java.util.Calendar calendar = java.util.Calendar.getInstance();
        calendar.setTime(date);
        return calendar.get(java.util.Calendar.DAY_OF_MONTH) + " "
                + MONTHS[calendar.get(java.util.Calendar.MONTH)] + " "
                + calendar.get(java.util.Calendar.YEAR);
    }

    private static String trim(double amount) {
        if (amount == Math.rint(amount)) return String.valueOf((long) amount);
        return String.format(Locale.US, "%.2f", amount);
    }
}
