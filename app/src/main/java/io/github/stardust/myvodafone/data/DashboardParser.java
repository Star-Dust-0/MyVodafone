package io.github.stardust.myvodafone.data;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.TimeUnit;

/**
 * Turns the usage report and the plan record into the figures the screens show.
 *
 * <p>The usage report is a list keyed by {@code @type}: {@code FLEX} for flexes, {@code MI} for
 * internet, {@code VOICE} for minutes, {@code SMS} for messages and {@code Tariff} for the money
 * balance. Each allowance entry carries its own bucket list, so every bucket in the report becomes
 * a row on the plan screen. Nothing here invents a figure: an allowance the report does not carry is
 * simply absent, and the reading only fails when the report carries neither an allowance nor a
 * balance.
 */
final class DashboardParser {
    private static final String[] MONTHS = {
            "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
            "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
    };

    private DashboardParser() {
    }

    static Account parse(String usageJson, String planJson, String phone, String msisdn, String ratePlan) {
        if (usageJson == null || usageJson.trim().isEmpty()) return null;
        JSONArray usage;
        try {
            usage = new JSONArray(usageJson);
        } catch (Exception unreadable) {
            return null;
        }
        JSONObject plan = planRecord(planJson);
        String planName = planName(plan, ratePlan);

        List<UsageBucket> buckets = new ArrayList<>();
        String balance = "";
        String currency = "";
        try {
            for (int i = 0; i < usage.length(); i++) {
                JSONObject entry = usage.optJSONObject(i);
                if (entry == null) continue;
                String type = entry.optString("@type", "");
                if ("Tariff".equalsIgnoreCase(type)) {
                    JSONObject money = money(entry);
                    if (money != null) {
                        balance = trim(money.optDouble("amount", 0));
                        currency = currency(money.optString("units", ""));
                    }
                    continue;
                }
                collect(entry, type, plan, buckets);
            }
        } catch (Exception unreadable) {
            return null;
        }
        if (buckets.isEmpty() && balance.isEmpty()) return null;
        String number = msisdn == null || msisdn.isEmpty() ? phone : msisdn;
        return new Account(null, number, planName, balance, currency, buckets, System.currentTimeMillis());
    }

    /** Every bucket inside one allowance entry becomes its own row. */
    private static void collect(JSONObject entry, String type, JSONObject plan, List<UsageBucket> out) {
        JSONArray list = entry.optJSONArray("bucket");
        if (list == null) return;
        for (int i = 0; i < list.length(); i++) {
            JSONObject bucket = list.optJSONObject(i);
            if (bucket == null) continue;
            JSONObject remainingValue = value(first(bucket.optJSONArray("bucketBalance")), "remainingValue");
            if (remainingValue == null) continue;
            long remaining = Math.round(remainingValue.optDouble("amount", 0));
            long used = 0;
            JSONObject counter = first(bucket.optJSONArray("bucketCounter"));
            if (counter != null) {
                JSONObject counterValue = counter.optJSONObject("value");
                if (counterValue != null) used = Math.round(counterValue.optDouble("amount", 0));
            }
            long total = remaining + Math.max(0, used);
            if ("FLEX".equalsIgnoreCase(type) && plan != null) {
                long allowance = Math.round(plan.optDouble("PlanMinutes", 0));
                if (allowance > 0) total = allowance;
            }
            if (total < remaining) total = remaining;

            String renewal = "";
            int days = 0;
            JSONObject validFor = remainingValue.optJSONObject("validFor");
            if (validFor != null) {
                Date end = date(validFor.optString("endDateTime", null));
                if (end != null) {
                    renewal = format(end);
                    days = (int) Math.max(0, TimeUnit.MILLISECONDS.toDays(end.getTime() - System.currentTimeMillis()));
                }
            }
            String units = remainingValue.optString("units", "");
            out.add(new UsageBucket(type, title(type), unitLabel(type, units), remaining, total, used, renewal, days));
        }
    }

    private static String title(String type) {
        if (type == null) return "الباقة";
        if ("FLEX".equalsIgnoreCase(type)) return "فليكسات";
        if ("MI".equalsIgnoreCase(type) || "DATA".equalsIgnoreCase(type) || "INTERNET".equalsIgnoreCase(type)) {
            return "الإنترنت";
        }
        if ("VOICE".equalsIgnoreCase(type) || "MINUTES".equalsIgnoreCase(type)) return "الدقائق";
        if ("SMS".equalsIgnoreCase(type)) return "الرسائل";
        return type;
    }

    private static String unitLabel(String type, String units) {
        if ("FLEX".equalsIgnoreCase(type)) return "فليكس";
        if ("VOICE".equalsIgnoreCase(type) || "MINUTES".equalsIgnoreCase(type)) return "دقيقة";
        if ("SMS".equalsIgnoreCase(type)) return "رسالة";
        if ("MI".equalsIgnoreCase(type) || "DATA".equalsIgnoreCase(type) || "INTERNET".equalsIgnoreCase(type)) {
            if ("GB".equalsIgnoreCase(units)) return "جيجابايت";
            return "ميجابايت";
        }
        return units == null || units.isEmpty() ? "وحدة" : units;
    }

    /** The money balance inside a Tariff entry. */
    private static JSONObject money(JSONObject tariff) {
        JSONObject bucket = first(tariff.optJSONArray("bucket"));
        JSONObject balance = first(bucket == null ? null : bucket.optJSONArray("bucketBalance"));
        return value(balance, "remainingValue");
    }

    private static String currency(String units) {
        if (units == null || units.isEmpty()) return "جنيه";
        if ("LE".equalsIgnoreCase(units) || "EGP".equalsIgnoreCase(units)) return "جنيه";
        return units;
    }

    private static String planName(JSONObject plan, String ratePlan) {
        String name = plan == null ? null : plan.optString("PlanName", null);
        if (name == null || name.isEmpty()) name = ratePlan == null ? "" : ratePlan;
        return name;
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
