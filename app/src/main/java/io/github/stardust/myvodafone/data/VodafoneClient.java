package io.github.stardust.myvodafone.data;

import android.util.Base64;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UnsupportedEncodingException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Signs in to the operator's own identity service the way the site's own page does, and reads the
 * figures its dashboard shows.
 *
 * <p>The site disables the direct password grant for this client, so the flow is the browser one:
 * an authorization request, the login form it returns, the form post with the number and password,
 * then the code exchanged for tokens. Every call is read-only; nothing here recharges, transfers,
 * subscribes or changes anything on the account.
 */
public final class VodafoneClient {
    public static final class Result {
        public final Account account;
        public final LoginError error;
        public final Credentials credentials;

        private Result(Account account, LoginError error, Credentials credentials) {
            this.account = account;
            this.error = error;
            this.credentials = credentials;
        }

        static Result ok(Account account, Credentials credentials) {
            return new Result(account, null, credentials);
        }

        static Result fail(LoginError error) { return new Result(null, error, null); }

        public boolean ok() { return account != null; }
    }

    private static final String REALM = "https://web.vodafone.com.eg/auth/realms/vf-realm";
    private static final String AUTHORIZE_URL = REALM + "/protocol/openid-connect/auth";
    private static final String TOKEN_URL = REALM + "/protocol/openid-connect/token";
    private static final String CLIENT_ID = "website";
    private static final String REDIRECT_URI = "https://web.vodafone.com.eg/spa/myHome";
    private static final String USAGE_URL =
            "https://web.vodafone.com.eg/services/dxl/usage/usageConsumptionReport";
    private static final String PLAN_URL =
            "https://web.vodafone.com.eg/o/VodafoneDDLRecordRest/records/get/en/233987/PlanID/";
    private static final String PLAN_VERSION = "?v=26.12.17.1_production";
    private static final int TIMEOUT_MS = 25_000;
    private static final String BROWSER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; SM-S721B) AppleWebKit/537.36 (KHTML, like Gecko) "
                    + "Chrome/126.0.0.0 Mobile Safari/537.36";

    private static final Pattern FORM = Pattern.compile(
            "<form[^>]*id=\"kc-form-login\"[^>]*action=\"([^\"]+)\"", Pattern.CASE_INSENSITIVE);
    private static final Pattern ANY_FORM = Pattern.compile(
            "<form[^>]*action=\"([^\"]+)\"[^>]*>", Pattern.CASE_INSENSITIVE);
    private static final Pattern HIDDEN = Pattern.compile(
            "<input([^>]*)>", Pattern.CASE_INSENSITIVE);
    private static final Pattern NAME = Pattern.compile("name=\"([^\"]*)\"", Pattern.CASE_INSENSITIVE);
    private static final Pattern VALUE = Pattern.compile("value=\"([^\"]*)\"", Pattern.CASE_INSENSITIVE);
    private static final Pattern TYPE = Pattern.compile("type=\"([^\"]*)\"", Pattern.CASE_INSENSITIVE);
    private static final Pattern CODE = Pattern.compile("[?&]code=([^&\"'#\\s]+)");

    /** True once the request shapes below are real; the client sends nothing before that. */
    public static boolean configured() { return true; }

    public Result signIn(String phone, String password) {
        try {
            String verifier = randomVerifier();
            String state = randomVerifier();
            String authorize = AUTHORIZE_URL
                    + "?client_id=" + enc(CLIENT_ID)
                    + "&redirect_uri=" + enc(REDIRECT_URI)
                    + "&response_type=code&scope=openid"
                    + "&code_challenge=" + challenge(verifier)
                    + "&code_challenge_method=S256"
                    + "&state=" + state;
            Response login = send("GET", authorize, null, null, false);
            if (login.code >= 500) return Result.fail(LoginError.SERVER);
            String action = formAction(login.body);
            if (action == null) return Result.fail(LoginError.SITE);

            String form = hiddenFields(login.body)
                    + "&username=" + enc(phone)
                    + "&password=" + enc(password);
            Response posted = send("POST", action, form, null, false);
            if (posted.code >= 500) return Result.fail(LoginError.SERVER);

            String code = authorizationCode(posted);
            if (code == null) {
                return Result.fail(looksLikeRejection(posted.body) ? LoginError.PASSWORD : LoginError.SITE);
            }

            Response token = send("POST", TOKEN_URL,
                    "grant_type=authorization_code"
                            + "&code=" + enc(code)
                            + "&redirect_uri=" + enc(REDIRECT_URI)
                            + "&client_id=" + enc(CLIENT_ID)
                            + "&code_verifier=" + verifier,
                    null, true);
            Credentials credentials = credentialsFrom(token, phone);
            if (credentials == null) {
                return Result.fail(token.code == 400 || token.code == 401
                        ? LoginError.PASSWORD : LoginError.SERVER);
            }
            return readAccount(credentials);
        } catch (IOException offline) {
            return Result.fail(LoginError.NETWORK);
        } catch (Exception unexpected) {
            return Result.fail(LoginError.SITE);
        }
    }

    /** Reads the figures again with a stored session, refreshing the token when it has aged out. */
    public Result refresh(Credentials credentials) {
        try {
            Credentials current = credentials;
            if (current.expired()) {
                Response token = send("POST", TOKEN_URL,
                        "grant_type=refresh_token&refresh_token=" + enc(current.refreshToken)
                                + "&client_id=" + enc(CLIENT_ID), null, true);
                Credentials renewed = credentialsFrom(token, current.phone);
                if (renewed == null) {
                    return Result.fail(token.code == 400 || token.code == 401
                            ? LoginError.PASSWORD : LoginError.SERVER);
                }
                current = renewed;
            }
            Result result = readAccount(current);
            if (result.error == LoginError.PASSWORD && current.refreshToken != null) {
                // A token the site no longer honours: try the refresh path once before giving up.
                Response token = send("POST", TOKEN_URL,
                        "grant_type=refresh_token&refresh_token=" + enc(current.refreshToken)
                                + "&client_id=" + enc(CLIENT_ID), null, true);
                Credentials renewed = credentialsFrom(token, current.phone);
                if (renewed == null) return Result.fail(LoginError.PASSWORD);
                return readAccount(renewed);
            }
            return result;
        } catch (IOException offline) {
            return Result.fail(LoginError.NETWORK);
        } catch (Exception unexpected) {
            return Result.fail(LoginError.SITE);
        }
    }

    private Result readAccount(Credentials credentials) throws Exception {
        String msisdn = claim(credentials.accessToken, "msisdn");
        String serviceClass = claim(credentials.accessToken, "serviceClassCode");
        String ratePlan = claim(credentials.accessToken, "ratePlanCode");
        if (msisdn == null) return Result.fail(LoginError.SITE);

        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Authorization", "Bearer " + credentials.accessToken);
        headers.put("msisdn", msisdn);
        headers.put("clientId", "WebsiteConsumer");
        headers.put("Accept", "application/json");

        Response usage = send("GET", USAGE_URL
                + "?bucket.product.publicIdentifier=" + enc(msisdn) + "&@type=aggregated", null, headers, true);
        if (usage.code == 401) return Result.fail(LoginError.PASSWORD);
        if (usage.code == 555 || usage.code == 403) return Result.fail(LoginError.SITE);
        if (usage.code >= 500) return Result.fail(LoginError.SERVER);
        if (usage.code >= 400) return Result.fail(LoginError.SITE);

        String planBody = "";
        if (serviceClass != null) {
            Response plan = send("GET", PLAN_URL + enc(serviceClass) + PLAN_VERSION, null, null, true);
            if (plan.code == 200) planBody = plan.body;
        }

        Account account = DashboardParser.parse(usage.body, planBody, credentials.phone, msisdn, ratePlan);
        return account == null ? Result.fail(LoginError.SITE) : Result.ok(account, credentials);
    }

    private static Credentials credentialsFrom(Response token, String phone) {
        if (token.code != 200) return null;
        try {
            JSONObject json = new JSONObject(token.body);
            String access = json.optString("access_token", null);
            if (access == null || access.isEmpty()) return null;
            long expires = System.currentTimeMillis() + json.optLong("expires_in", 3600) * 1000L;
            return new Credentials(phone, access, json.optString("refresh_token", null), expires);
        } catch (Exception notJson) {
            return null;
        }
    }

    private static final class Response {
        final int code;
        final String body;
        final String location;

        Response(int code, String body, String location) {
            this.code = code;
            this.body = body;
            this.location = location;
        }
    }

    private Response send(String method, String url, String form, Map<String, String> headers,
                          boolean followRedirects) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        try {
            connection.setRequestMethod(method);
            connection.setInstanceFollowRedirects(followRedirects);
            connection.setConnectTimeout(TIMEOUT_MS);
            connection.setReadTimeout(TIMEOUT_MS);
            connection.setRequestProperty("User-Agent", BROWSER_AGENT);
            connection.setRequestProperty("Accept-Language", "ar-EG,ar;q=0.9,en;q=0.8");
            if (headers != null) {
                for (Map.Entry<String, String> header : headers.entrySet()) {
                    connection.setRequestProperty(header.getKey(), header.getValue());
                }
            }
            if (form != null) {
                byte[] payload = form.getBytes(StandardCharsets.UTF_8);
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
                connection.setFixedLengthStreamingMode(payload.length);
                try (OutputStream out = connection.getOutputStream()) {
                    out.write(payload);
                }
            }
            int code = connection.getResponseCode();
            InputStream stream = code >= 400 ? connection.getErrorStream() : connection.getInputStream();
            return new Response(code, read(stream), connection.getHeaderField("Location"));
        } finally {
            connection.disconnect();
        }
    }

    private static String read(InputStream stream) throws IOException {
        if (stream == null) return "";
        try (InputStream in = stream) {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[8192];
            int count;
            while ((count = in.read(chunk)) > 0) buffer.write(chunk, 0, count);
            return buffer.toString("UTF-8");
        }
    }

    /** The login form's own action URL, so the post goes where the site's page would send it. */
    private static String formAction(String html) {
        if (html == null) return null;
        Matcher login = FORM.matcher(html);
        if (login.find()) return unescape(login.group(1));
        Matcher any = ANY_FORM.matcher(html);
        while (any.find()) {
            String action = unescape(any.group(1));
            if (action.contains("login-actions")) return action;
        }
        return null;
    }

    private static String hiddenFields(String html) {
        StringBuilder fields = new StringBuilder();
        Matcher inputs = HIDDEN.matcher(html == null ? "" : html);
        while (inputs.find()) {
            String attributes = inputs.group(1);
            Matcher type = TYPE.matcher(attributes);
            if (!type.find() || !"hidden".equalsIgnoreCase(type.group(1))) continue;
            Matcher name = NAME.matcher(attributes);
            if (!name.find()) continue;
            Matcher value = VALUE.matcher(attributes);
            String field = name.group(1);
            if ("username".equals(field) || "password".equals(field)) continue;
            if (fields.length() > 0) fields.append('&');
            fields.append(enc(field)).append('=').append(enc(value.find() ? unescape(value.group(1)) : ""));
        }
        return fields.toString();
    }

    private static String authorizationCode(Response posted) {
        if (posted.location != null) {
            Matcher match = CODE.matcher(posted.location);
            if (match.find()) return match.group(1);
        }
        Matcher match = CODE.matcher(posted.body == null ? "" : posted.body);
        return match.find() ? match.group(1) : null;
    }

    private static boolean looksLikeRejection(String body) {
        if (body == null) return false;
        String lower = body.toLowerCase();
        return lower.contains("kc-error-message")
                || lower.contains("invalid username or password")
                || lower.contains("invalid_grant")
                || body.contains("اسم المستخدم أو كلمة المرور غير صحيحة")
                || body.contains("بيانات الدخول غير صحيحة");
    }

    private static String claim(String jwt, String name) {
        if (jwt == null) return null;
        String[] parts = jwt.split("\\.");
        if (parts.length < 2) return null;
        try {
            byte[] payload = Base64.decode(parts[1], Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
            JSONObject json = new JSONObject(new String(payload, StandardCharsets.UTF_8));
            String value = json.optString(name, null);
            return value == null || value.isEmpty() ? null : value;
        } catch (Exception unreadable) {
            return null;
        }
    }

    private static String randomVerifier() {
        byte[] bytes = new byte[48];
        new SecureRandom().nextBytes(bytes);
        return Base64.encodeToString(bytes, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
    }

    private static String challenge(String verifier) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
        return Base64.encodeToString(digest, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
    }

    private static String unescape(String value) {
        return value.replace("&amp;", "&");
    }

    private static String enc(String value) {
        try {
            return URLEncoder.encode(value == null ? "" : value, "UTF-8");
        } catch (UnsupportedEncodingException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
