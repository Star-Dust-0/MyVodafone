package io.github.stardust.myvodafone.data;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Keeps the last reading so the app opens with figures instead of a spinner, and says how old they
 * are. The copy is cleared on sign-out.
 */
public final class AccountCache {
    /** The small piece of storage this needs, so the encoding can be tested without Android. */
    public interface Storage {
        String read();

        void write(String value);

        void clear();
    }

    private static final String PREFS = "account-cache";
    private static final String ENTRY = "last-reading";

    private final Storage storage;

    public AccountCache(Storage storage) {
        this.storage = storage;
    }

    public static AccountCache forContext(Context context) {
        final android.content.SharedPreferences prefs =
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return new AccountCache(new Storage() {
            @Override public String read() {
                return prefs.getString(ENTRY, null);
            }

            @Override public void write(String value) {
                prefs.edit().putString(ENTRY, value).apply();
            }

            @Override public void clear() {
                prefs.edit().remove(ENTRY).apply();
            }
        });
    }

    public Account load() {
        return decode(storage.read());
    }

    public void save(Account account) {
        if (account == null) {
            clear();
            return;
        }
        storage.write(encode(account));
    }

    public void clear() {
        storage.clear();
    }

    static String encode(Account account) {
        try {
            JSONObject json = new JSONObject();
            json.put("name", account.name == null ? "" : account.name);
            json.put("phone", account.phone == null ? "" : account.phone);
            json.put("plan", account.planName == null ? "" : account.planName);
            json.put("balance", account.balance == null ? "" : account.balance);
            json.put("currency", account.currency == null ? "" : account.currency);
            json.put("readAt", account.readAtMillis);
            JSONArray buckets = new JSONArray();
            for (UsageBucket bucket : account.buckets) {
                JSONObject item = new JSONObject();
                item.put("type", bucket.type);
                item.put("title", bucket.titleAr);
                item.put("unit", bucket.unitLabel);
                item.put("remaining", bucket.remaining);
                item.put("total", bucket.total);
                item.put("used", bucket.used);
                item.put("renewal", bucket.renewalDate);
                item.put("days", bucket.daysToRenewal);
                buckets.put(item);
            }
            json.put("buckets", buckets);
            return json.toString();
        } catch (Exception unwritable) {
            return null;
        }
    }

    static Account decode(String stored) {
        if (stored == null || stored.isEmpty()) return null;
        try {
            JSONObject json = new JSONObject(stored);
            List<UsageBucket> buckets = new ArrayList<>();
            JSONArray list = json.optJSONArray("buckets");
            for (int i = 0; list != null && i < list.length(); i++) {
                JSONObject item = list.optJSONObject(i);
                if (item == null) continue;
                buckets.add(new UsageBucket(item.optString("type", ""), item.optString("title", ""),
                        item.optString("unit", ""), item.optLong("remaining", 0), item.optLong("total", 0),
                        item.optLong("used", 0), item.optString("renewal", ""), item.optInt("days", 0)));
            }
            return new Account(emptyToNull(json.optString("name", "")), json.optString("phone", ""),
                    json.optString("plan", ""), json.optString("balance", ""), json.optString("currency", ""),
                    buckets, json.optLong("readAt", 0));
        } catch (Exception unreadable) {
            return null;
        }
    }

    private static String emptyToNull(String value) {
        return value == null || value.isEmpty() ? null : value;
    }
}
