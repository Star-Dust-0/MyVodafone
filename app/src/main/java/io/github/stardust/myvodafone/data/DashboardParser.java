package io.github.stardust.myvodafone.data;

import org.json.JSONObject;

/**
 * Turns the dashboard the site returns into {@link Account} figures.
 *
 * <p>The field names come from the captured response and stay empty until that capture lands, so
 * this never invents a number: with no field names it reports the page as unreadable instead.
 */
final class DashboardParser {
    static final String PLAN_NAME = "";
    static final String REMAINING = "";
    static final String TOTAL = "";
    static final String UNIT_LABEL = "";
    static final String RENEWAL_DATE = "";
    static final String DAYS_TO_RENEWAL = "";
    static final String BALANCE = "";
    static final String CURRENCY = "";
    static final String CUSTOMER_NAME = "";

    private DashboardParser() {
    }

    static Account parse(String body, String phone) {
        if (body == null || body.isEmpty() || PLAN_NAME.isEmpty()) return null;
        try {
            JSONObject json = new JSONObject(body);
            String plan = text(json, PLAN_NAME);
            long remaining = number(json, REMAINING);
            long total = number(json, TOTAL);
            if (plan == null || total <= 0) return null;
            return new Account(
                    text(json, CUSTOMER_NAME),
                    phone,
                    plan,
                    orEmpty(text(json, UNIT_LABEL)),
                    remaining,
                    total,
                    orEmpty(text(json, RENEWAL_DATE)),
                    (int) number(json, DAYS_TO_RENEWAL),
                    orEmpty(text(json, BALANCE)),
                    orEmpty(text(json, CURRENCY)));
        } catch (Exception unreadable) {
            return null;
        }
    }

    private static String text(JSONObject json, String key) {
        if (key.isEmpty()) return null;
        String value = json.optString(key, null);
        return value == null || value.isEmpty() ? null : value;
    }

    private static long number(JSONObject json, String key) {
        if (key.isEmpty()) return 0;
        return json.optLong(key, 0);
    }

    private static String orEmpty(String value) { return value == null ? "" : value; }
}
