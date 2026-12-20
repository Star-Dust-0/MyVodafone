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
            // The quota is what the counter has used plus what is left, even when that is negative.
            long total = remaining + Math.max(0, used);
            if (remaining >= 0 && "FLEX".equalsIgnoreCase(type) && plan != null) {
                long allowance = Math.round(plan.optDouble("PlanMinutes", 0));
                if (allowance > 0) total = allowance;
            }
            if (remaining >= 0 && total < remaining) total = remaining;
            // The portal sends a counter for services the line does not carry at all: it has no quota
            // (nothing remaining, nothing used) and no allowance behind it. Those are not services to
            // show. A real allowance always has a quota, even when nothing of it is left.
            if (total <= 0) continue;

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
            out.add(new UsageBucket(type, title(type, units, name(entry, bucket)), unitLabel(type, units),
                    remaining, total, used, renewal, days));
        }
    }

    /**
     * The Arabic name for an allowance. The portal reports both the allowance kind in {@code @type}
     * and the counter's own name in {@code units}, and some lines arrive as {@code OTHERS} with the
     * real name in the counter - so the counter's name is used before falling back to a generic one.
     */
    private static String title(String type, String units, String bucketName) {
        String kind = type == null ? "" : type.trim();
        if ("FLEX".equalsIgnoreCase(kind) || "FLEXES".equalsIgnoreCase(kind)) return "فليكسات";
        if ("DATAFLEXES".equalsIgnoreCase(kind) || "DATA_FLEXES".equalsIgnoreCase(kind)) return "فليكسات إنترنت";
        if ("VOICEFLEXES".equalsIgnoreCase(kind) || "VOICE_FLEXES".equalsIgnoreCase(kind)) return "فليكسات مكالمات";
        if ("MI".equalsIgnoreCase(kind) || "DATA".equalsIgnoreCase(kind) || "INTERNET".equalsIgnoreCase(kind)) {
            return "الإنترنت";
        }
        if ("VOICE".equalsIgnoreCase(kind) || "MINUTES".equalsIgnoreCase(kind)) return "الدقائق";
        if ("SMS".equalsIgnoreCase(kind)) return "الرسائل";
        String fromCounter = arabicForCounter(units);
        if (fromCounter != null) return fromCounter;
        if (bucketName != null && !bucketName.isEmpty()) return bucketName;
        return kind.isEmpty() || "OTHERS".equalsIgnoreCase(kind) ? "وحدات أخرى" : kind;
    }

    /** The counter's own name, when it is one the portal actually uses, as an Arabic title. */
    private static String arabicForCounter(String units) {
        if (units == null) return null;
        String name = units.trim();
        if ("DATAFLEXES".equalsIgnoreCase(name)) return "فليكسات إنترنت";
        if ("VOICEFLEXES".equalsIgnoreCase(name)) return "فليكسات مكالمات";
        if ("FLEX".equalsIgnoreCase(name) || "FLEXES".equalsIgnoreCase(name)) return "فليكسات";
        if ("MI".equalsIgnoreCase(name) || "DATA".equalsIgnoreCase(name)) return "الإنترنت";
        if ("VOICE".equalsIgnoreCase(name) || "MINUTES".equalsIgnoreCase(name)) return "الدقائق";
        if ("SMS".equalsIgnoreCase(name)) return "الرسائل";
        return null;
    }

    /** A name the bucket itself carries, when the report includes one. */
    private static String name(JSONObject entry, JSONObject bucket) {
        String[] keys = {"name", "bucketName", "usageType", "description", "title"};
        for (String key : keys) {
            String value = bucket.optString(key, "");
            if (value.isEmpty()) value = entry.optString(key, "");
            if (!value.isEmpty() && !"OTHERS".equalsIgnoreCase(value)) return value;
        }
        return null;
    }

    private static String unitLabel(String type, String units) {
        if ("FLEX".equalsIgnoreCase(type)) return "فليكس";
        if ("VOICE".equalsIgnoreCase(type) || "MINUTES".equalsIgnoreCase(type)) return "دقيقة";
        if ("SMS".equalsIgnoreCase(type)) return "رسالة";
        if ("MI".equalsIgnoreCase(type) || "DATA".equalsIgnoreCase(type) || "INTERNET".equalsIgnoreCase(type)) {
            return "GB".equalsIgnoreCase(units) ? "جيجابايت" : "ميجابايت";
        }
        String name = units == null ? "" : units.trim();
        // A counter named like a kind of flex is counted in flexes, whatever @type said.
        if (name.toLowerCase(Locale.US).contains("flex")) return "فليكس";
        if ("MB".equalsIgnoreCase(name)) return "ميجابايت";
        if ("GB".equalsIgnoreCase(name)) return "جيجابايت";
        if ("MIN".equalsIgnoreCase(name) || "MINUTES".equalsIgnoreCase(name) || "VOICE".equalsIgnoreCase(name)) {
            return "دقيقة";
        }
        if ("SMS".equalsIgnoreCase(name)) return "رسالة";
        return name.isEmpty() ? "وحدة" : name;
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

    /**
     * Reads the renewal date whatever shape the operator sends.
     *
     * <p>The same field arrives as {@code 2027-01-15T00:00:00.000+0000} on one line and as an
     * ISO-8601 offset with a colon, a bare date, a {@code Z} suffix or a {@code /Date(…)/} stamp on
     * another. One pattern that only fits the first shape left a live package reading "0 days", so
     * every known shape is tried and the value is normalised before parsing rather than guessed at.
     */
    private static Date date(String value) {
        if (value == null) return null;
        String text = value.trim();
        if (text.length() < 8) return null;

        // "/Date(1767225600000+0000)/" and its shorter forms.
        if (text.startsWith("/Date(") && text.endsWith(")/")) {
            String digits = text.substring(6, text.length() - 2);
            int cut = digits.length();
            for (int i = 1; i < digits.length(); i++) {
                char c = digits.charAt(i);
                if (c == '+' || c == '-') {
                    cut = i;
                    break;
                }
            }
            try {
                return new Date(Long.parseLong(digits.substring(0, cut)));
            } catch (NumberFormatException notAnEpoch) {
                return null;
            }
        }

        // A bare epoch in seconds or milliseconds.
        if (text.matches("\\d{10,13}")) {
            long epoch = Long.parseLong(text);
            return new Date(text.length() <= 10 ? epoch * 1000L : epoch);
        }

        // Normalise the offset so one set of patterns covers "+0000", "+00:00", "Z" and a space
        // before the offset, all of which the operator's own services use.
        String normalised = text.replace(' ', 'T');
        int timeStart = normalised.indexOf('T');
        if (timeStart > 0) {
            String head = normalised.substring(0, timeStart);
            String tail = normalised.substring(timeStart + 1);
            if (tail.endsWith("Z") || tail.endsWith("z")) {
                tail = tail.substring(0, tail.length() - 1) + "+0000";
            }
            int plus = Math.max(tail.lastIndexOf('+'), tail.lastIndexOf('-'));
            if (plus > 0) {
                String zone = tail.substring(plus);
                String clock = tail.substring(0, plus);
                zone = zone.replace(":", "");
                if (zone.length() == 3) zone = zone + "00";
                if (zone.length() == 5) {
                    tail = clock + zone;
                }
            }
            normalised = head + "T" + tail;
        }

        String[] patterns = {
                "yyyy-MM-dd'T'HH:mm:ss.SSSZ", "yyyy-MM-dd'T'HH:mm:ssZ",
                "yyyy-MM-dd'T'HH:mmZ", "yyyy-MM-dd'T'HH:mm:ss.SSS",
                "yyyy-MM-dd'T'HH:mm:ss", "yyyy-MM-dd", "yyyy/MM/dd", "dd/MM/yyyy"
        };
        for (String pattern : patterns) {
            try {
                SimpleDateFormat format = new SimpleDateFormat(pattern, Locale.US);
                format.setLenient(false);
                format.setTimeZone(TimeZone.getTimeZone("UTC"));
                return format.parse(normalised);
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
