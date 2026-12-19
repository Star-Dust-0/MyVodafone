package io.github.stardust.myvodafone.data;

import android.util.Base64;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UnsupportedEncodingException;
import java.net.CookieHandler;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Signs in to the operator's own identity service the way the site's own page does, and reads the
 * figures its dashboard shows.
 *
 * <p>The site disables the direct password grant for this client, so the flow is the browser one:
 * an authorization request, the login form it returns, the form post with the number and password,
 * then the code exchanged for tokens. One cookie jar is shared across every step, because the
 * identity service binds the form to the session cookie its own first response set.
 *
 * <p>Every call is read-only; nothing here recharges, transfers, subscribes or changes anything.
 */
public final class VodafoneClient {
    /** One request in the sign-in chain, kept so a failure can be reported precisely. */
    public static final class Step {
        public final String name;
        public final int status;
        public final String url;
        public final String note;

        Step(String name, int status, String url, String note) {
            this.name = name;
            this.status = status;
            this.url = url;
            this.note = note;
        }

        public String render() {
            return name + ": " + (status == 0 ? "no response" : String.valueOf(status))
                    + " · " + url + (note.isEmpty() ? "" : " · " + note);
        }
    }

    /** The record of one sign-in attempt: statuses and URLs, never the password or any token. */
    public static final class Diagnostics {
        public final List<Step> steps = new ArrayList<>();
        public boolean blocked;

        void add(String name, Response response) {
            steps.add(new Step(name, response.code, describe(response.url),
                    response.code == 0 ? response.note : note(response)));
            if (response.code == 555 || response.code == 403) blocked = true;
        }

        void addNote(String name, String note) {
            steps.add(new Step(name, 0, "", note));
        }

        public String render() {
            StringBuilder out = new StringBuilder();
            for (Step step : steps) {
                if (out.length() > 0) out.append('\n');
                out.append(step.render());
            }
            return out.toString();
        }

        /** URL without query values: the parameter names still help, the session code is not logged. */
        private static String describe(String url) {
            if (url == null) return "";
            int query = url.indexOf('?');
            if (query < 0) return url;
            StringBuilder shown = new StringBuilder(url.substring(0, query)).append('?');
            String[] pairs = url.substring(query + 1).split("&");
            for (int i = 0; i < pairs.length; i++) {
                if (i > 0) shown.append('&');
                int equals = pairs[i].indexOf('=');
                shown.append(equals < 0 ? pairs[i] : pairs[i].substring(0, equals) + "=…");
            }
            return shown.toString();
        }

        private static String note(Response response) {
            StringBuilder note = new StringBuilder();
            if (response.contentType != null && !response.contentType.isEmpty()) {
                note.append(response.contentType.replace("; charset=utf-8", ""));
            }
            if (response.code >= 300 && response.code < 400 && response.location != null) {
                if (note.length() > 0) note.append(", ");
                note.append("redirect");
            }
            if (looksLikeEdgeRejection(response.body)) {
                if (note.length() > 0) note.append(", ");
                note.append("edge rejection page");
            }
            return note.toString();
        }
    }

    public static final class Result {
        public final Account account;
        public final LoginError error;
        public final Credentials credentials;
        public final Diagnostics diagnostics;

        private Result(Account account, LoginError error, Credentials credentials, Diagnostics diagnostics) {
            this.account = account;
            this.error = error;
            this.credentials = credentials;
            this.diagnostics = diagnostics;
        }

        static Result ok(Account account, Credentials credentials, Diagnostics diagnostics) {
            return new Result(account, null, credentials, diagnostics);
        }

        static Result fail(LoginError error, Diagnostics diagnostics) {
            return new Result(null, error, null, diagnostics);
        }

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
    private static final String SITE_ORIGIN = "https://web.vodafone.com.eg";
    private static final int TIMEOUT_MS = 25_000;
    /** A page that answers with something huge cannot be allowed to fill the phone's memory. */
    private static final int MAX_BODY_BYTES = 2 * 1024 * 1024;
    private static final String BROWSER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; SM-S721B) AppleWebKit/537.36 (KHTML, like Gecko) "
                    + "Chrome/126.0.0.0 Mobile Safari/537.36";

    private static final Pattern FORM = Pattern.compile(
            "<form[^>]*id=\"kc-form-login\"[^>]*action=\"([^\"]+)\"", Pattern.CASE_INSENSITIVE);
    private static final Pattern ANY_FORM = Pattern.compile(
            "<form[^>]*action=\"([^\"]+)\"[^>]*>", Pattern.CASE_INSENSITIVE);
    private static final Pattern INPUT = Pattern.compile("<input([^>]*)>", Pattern.CASE_INSENSITIVE);
    private static final Pattern NAME = Pattern.compile("name=\"([^\"]*)\"", Pattern.CASE_INSENSITIVE);
    private static final Pattern VALUE = Pattern.compile("value=\"([^\"]*)\"", Pattern.CASE_INSENSITIVE);
    private static final Pattern TYPE = Pattern.compile("type=\"([^\"]*)\"", Pattern.CASE_INSENSITIVE);
    private static final Pattern CODE = Pattern.compile("[?&]code=([^&\"'#\\s]+)");
    private static final Pattern ERROR_TEXT = Pattern.compile(
            "kc-error-message|invalid username or password|invalid_grant|"
                    + "خطأ في اسم المستخدم|اسم المستخدم أو كلمة المرور غير صحيحة|بيانات الدخول غير صحيحة",
            Pattern.CASE_INSENSITIVE);

    /** Parses a dashboard the WebView fallback captured, so both routes read figures the same way. */
    public static Account accountFrom(String usageJson, String planJson, String phone, String msisdn) {
        return DashboardParser.parse(usageJson, planJson, phone, msisdn, null);
    }

    /** True once the request shapes below are real; the client sends nothing before that. */
    public static boolean configured() { return true; }

    /** One jar per process, installed once: the identity service binds its login form to its cookie. */
    private static CookieManager jar;

    public VodafoneClient() {
        synchronized (VodafoneClient.class) {
            if (jar == null) {
                jar = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
                CookieHandler.setDefault(jar);
            }
        }
    }

    /** Drops every cookie the site set, for a sign-out. */
    public static void forgetSession() {
        synchronized (VodafoneClient.class) {
            jar = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
            CookieHandler.setDefault(jar);
        }
    }

    public Result signIn(String phone, String password) {
        Diagnostics diag = new Diagnostics();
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

            Response login = follow("GET", authorize, null, null, diag, "authorize");
            if (login.code == 0) return Result.fail(LoginError.NETWORK, diag);
            if (login.code == 555 || login.code == 403 || looksLikeEdgeRejection(login.body)) {
                diag.blocked = true;
                return Result.fail(LoginError.BLOCKED, diag);
            }
            if (login.code >= 500) return Result.fail(LoginError.SERVER, diag);
            String action = formAction(login.body);
            if (action == null) {
                diag.addNote("login form", "no form action in the page that came back");
                return Result.fail(LoginError.SITE, diag);
            }
            diag.addNote("login form", "action found" + (login.body.contains("credentialId")
                    ? ", with credentialId" : ""));

            String form = formBody(hiddenFields(login.body),
                    "username=" + enc(phone), "password=" + enc(password));
            Response posted = send("POST", action, form, null, false);
            diag.add("form post", posted);
            if (posted.code == 0) return Result.fail(LoginError.NETWORK, diag);
            if (posted.code == 555 || posted.code == 403 || looksLikeEdgeRejection(posted.body)) {
                diag.blocked = true;
                return Result.fail(LoginError.BLOCKED, diag);
            }
            if (posted.code >= 500) return Result.fail(LoginError.SERVER, diag);

            String code = authorizationCode(posted);
            if (code == null) {
                String body = posted.body == null ? "" : posted.body;
                if (looksLikeLostSession(posted, body)) {
                    diag.addNote("code", "the posted form was not matched to a session");
                    return Result.fail(LoginError.SESSION, diag);
                }
                // A rejected pair comes back as the login page again, with no redirect.
                boolean rejected = ERROR_TEXT.matcher(body).find()
                        || (posted.code == 200 && posted.location == null && formAction(body) != null);
                diag.addNote("code", rejected ? "the form came back with a sign-in error" : "no code in the reply");
                return Result.fail(rejected ? LoginError.PASSWORD : LoginError.SITE, diag);
            }
            diag.addNote("code", "authorization code received");

            Response token = send("POST", TOKEN_URL,
                    "grant_type=authorization_code"
                            + "&code=" + enc(code)
                            + "&redirect_uri=" + enc(REDIRECT_URI)
                            + "&client_id=" + enc(CLIENT_ID)
                            + "&code_verifier=" + verifier,
                    null, true);
            diag.add("token exchange", token);
            Credentials credentials = credentialsFrom(token, phone);
            if (credentials == null) {
                // The password step already produced a code, so a refusal here is the exchange, not the password.
                diag.addNote("token exchange", "no access token in the reply");
                return Result.fail(token.code >= 500 ? LoginError.SERVER : LoginError.SITE, diag);
            }
            return readAccount(credentials, diag);
        } catch (IOException offline) {
            diag.addNote("connection", offline.getClass().getSimpleName());
            return Result.fail(LoginError.NETWORK, diag);
        } catch (Exception unexpected) {
            diag.addNote("unexpected", unexpected.getClass().getSimpleName());
            return Result.fail(LoginError.SITE, diag);
        }
    }

    /** Reads the figures again with a stored session, refreshing the token when it has aged out. */
    public Result refresh(Credentials credentials) {
        Diagnostics diag = new Diagnostics();
        try {
            Credentials current = credentials;
            if (current.expired() && current.refreshToken != null) {
                Response token = send("POST", TOKEN_URL,
                        "grant_type=refresh_token&refresh_token=" + enc(current.refreshToken)
                                + "&client_id=" + enc(CLIENT_ID), null, true);
                diag.add("token refresh", token);
                Credentials renewed = credentialsFrom(token, current.phone);
                if (renewed == null) {
                    return Result.fail(token.code == 400 || token.code == 401
                            ? LoginError.PASSWORD : LoginError.SERVER, diag);
                }
                current = renewed;
            }
            Result result = readAccount(current, diag);
            if (result.error == LoginError.PASSWORD && current.refreshToken != null) {
                Response token = send("POST", TOKEN_URL,
                        "grant_type=refresh_token&refresh_token=" + enc(current.refreshToken)
                                + "&client_id=" + enc(CLIENT_ID), null, true);
                diag.add("token refresh", token);
                Credentials renewed = credentialsFrom(token, current.phone);
                if (renewed == null) return Result.fail(LoginError.PASSWORD, diag);
                return readAccount(renewed, diag);
            }
            return result;
        } catch (IOException offline) {
            diag.addNote("connection", offline.getClass().getSimpleName());
            return Result.fail(LoginError.NETWORK, diag);
        } catch (Exception unexpected) {
            diag.addNote("unexpected", unexpected.getClass().getSimpleName());
            return Result.fail(LoginError.SITE, diag);
        }
    }

    private Result readAccount(Credentials credentials, Diagnostics diag) throws Exception {
        String msisdn = claim(credentials.accessToken, "msisdn");
        String serviceClass = claim(credentials.accessToken, "serviceClassCode");
        String ratePlan = claim(credentials.accessToken, "ratePlanCode");
        // The account identifiers live inside the token's userInfo object; the typed number is the fallback.
        if (msisdn == null) msisdn = credentials.phone;
        if (msisdn == null) {
            diag.addNote("token claims", "no msisdn in the token and no number to fall back on");
            return Result.fail(LoginError.SITE, diag);
        }

        // The edge insists on a specific header set for these calls; try the closest-to-the-page shape
        // first and step through the remaining ordinary variants, recording each answer.
        Response usage = null;
        String[] variants = {"page", "page+origin", "page+typed-number", "page+no-content-type"};
        for (int i = 0; i < variants.length; i++) {
            Map<String, String> headers = dataHeaders(credentials.accessToken, msisdn, variants[i], credentials.phone);
            String number = variants[i].endsWith("typed-number") ? credentials.phone : msisdn;
            usage = send("GET", USAGE_URL
                    + "?bucket.product.publicIdentifier=" + enc(number) + "&@type=aggregated", null, headers, true);
            diag.add("usage report (" + variants[i] + ")", usage);
            diag.addNote("request headers", usage.sent);
            diag.addNote("msisdn", shape(number));
            if (usage.code != 555 && usage.code != 403 && !looksLikeEdgeRejection(usage.body)) break;
            if (i == variants.length - 1) {
                diag.blocked = true;
                return Result.fail(LoginError.BLOCKED, diag);
            }
        }
        if (usage == null) return Result.fail(LoginError.NETWORK, diag);
        if (usage.code == 0) return Result.fail(LoginError.NETWORK, diag);
        if (usage.code == 401) return Result.fail(LoginError.PASSWORD, diag);
        if (usage.code >= 500) return Result.fail(LoginError.SERVER, diag);
        if (usage.code >= 400) return Result.fail(LoginError.SITE, diag);

        String planBody = "";
        if (serviceClass != null) {
            Map<String, String> planHeaders = new LinkedHashMap<>();
            planHeaders.put("Accept", "application/json");
            planHeaders.put("Referer", SITE_ORIGIN + "/spa/myHome");
            planHeaders.put("Origin", SITE_ORIGIN);
            // The plan record is optional: the versioned path first, then the plain one, and a miss is fine.
            Response plan = send("GET", PLAN_URL + enc(serviceClass) + PLAN_VERSION, null, planHeaders, true);
            diag.add("plan record", plan);
            if (plan.code == 200) {
                planBody = plan.body;
            } else {
                Response plain = send("GET", PLAN_URL + enc(serviceClass), null, planHeaders, true);
                diag.add("plan record (no version)", plain);
                if (plain.code == 200) planBody = plain.body;
            }
        }

        Account account = DashboardParser.parse(usage.body, planBody, credentials.phone, msisdn, ratePlan);
        if (account == null) {
            diag.addNote("figures", "the usage report did not contain the expected entries");
            return Result.fail(LoginError.SITE, diag);
        }
        return Result.ok(account, credentials, diag);
    }

    /** The ordinary header set a page on the site sends with one of these calls. */
    private static Map<String, String> dataHeaders(String token, String msisdn, String variant, String typed) {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Authorization", "Bearer " + token);
        headers.put("msisdn", variant.endsWith("typed-number") && typed != null ? typed : msisdn);
        headers.put("clientId", "WebsiteConsumer");
        headers.put("Accept", "application/json");
        headers.put("Referer", SITE_ORIGIN + "/spa/myHome");
        headers.put("Accept-Language", "ar-EG,ar;q=0.9,en;q=0.8");
        if (!variant.endsWith("no-content-type")) headers.put("Content-Type", "application/json");
        if (variant.contains("origin")) headers.put("Origin", SITE_ORIGIN);
        return headers;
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
        final String url;
        final String contentType;
        final String note;
        final String sent;

        Response(int code, String body, String location, String url, String contentType, String note,
                 String sent) {
            this.code = code;
            this.body = body;
            this.location = location;
            this.url = url;
            this.contentType = contentType;
            this.note = note;
            this.sent = sent;
        }
    }

    /** Follows redirects by hand so every hop is recorded and the code can be read from Location. */
    private Response follow(String method, String url, String form, Map<String, String> headers,
                            Diagnostics diag, String label) throws IOException {
        Response response = send(method, url, form, headers, false);
        int hop = 1;
        while (response.code >= 300 && response.code < 400 && response.location != null && hop <= 5) {
            String next = resolve(response.url, response.location);
            response = send("GET", next, null, headers, false);
            hop++;
        }
        diag.add(label, response);
        return response;
    }

    private Response send(String method, String url, String form, Map<String, String> headers,
                          boolean followRedirects) throws IOException {
        HttpURLConnection connection;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
        } catch (IOException unreachable) {
            return new Response(0, "", null, url, null, unreachable.getClass().getSimpleName(), "");
        }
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
            String sent = describeRequest(connection);
            int code = connection.getResponseCode();
            InputStream stream = code >= 400 ? connection.getErrorStream() : connection.getInputStream();
            return new Response(code, read(stream), connection.getHeaderField("Location"), url,
                    connection.getHeaderField("Content-Type"), "", sent);
        } catch (IOException offline) {
            return new Response(0, "", null, url, null, offline.getClass().getSimpleName(), "");
        } finally {
            connection.disconnect();
        }
    }

    /** The headers this request actually carries, with the token and the number reduced to their shape. */
    private static String describeRequest(HttpURLConnection connection) {
        StringBuilder out = new StringBuilder();
        try {
            for (Map.Entry<String, List<String>> header : connection.getRequestProperties().entrySet()) {
                String name = header.getKey();
                String value = header.getValue() == null || header.getValue().isEmpty()
                        ? "" : header.getValue().get(0);
                if ("Authorization".equalsIgnoreCase(name)) {
                    value = value.startsWith("Bearer ") ? "Bearer …" : "…";
                } else if ("msisdn".equalsIgnoreCase(name)) {
                    value = shape(value);
                }
                if (out.length() > 0) out.append(" | ");
                out.append(name).append(": ").append(value);
            }
        } catch (Exception unavailable) {
            return "headers unavailable";
        }
        return out.toString();
    }

    /** A description of the number's form without printing it. */
    private static String shape(String number) {
        if (number == null) return "none";
        String prefix = number.startsWith("20") ? "20" : number.startsWith("0") ? "0" : "other";
        return number.length() + " digits starting " + prefix;
    }

    private static String resolve(String base, String location) {
        try {
            return new URL(new URL(base), location).toString();
        } catch (Exception malformed) {
            return location;
        }
    }

    private static String read(InputStream stream) throws IOException {
        if (stream == null) return "";
        try (InputStream in = stream) {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[8192];
            int count;
            while ((count = in.read(chunk)) > 0) {
                int room = MAX_BODY_BYTES - buffer.size();
                if (room <= 0) break;
                buffer.write(chunk, 0, Math.min(count, room));
            }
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

    private static String formBody(String... parts) {
        StringBuilder body = new StringBuilder();
        for (String part : parts) {
            if (part == null || part.isEmpty()) continue;
            if (body.length() > 0) body.append('&');
            body.append(part);
        }
        return body.toString();
    }

    private static String hiddenFields(String html) {
        StringBuilder fields = new StringBuilder();
        Matcher inputs = INPUT.matcher(html == null ? "" : html);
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

    /** Their edge answers a refused client with an HTML rejection page, not a clean status. */
    private static boolean looksLikeEdgeRejection(String body) {
        if (body == null || body.isEmpty()) return false;
        String lower = body.toLowerCase();
        return lower.contains("request rejected")
                || lower.contains("the requested url was rejected")
                || lower.contains("support id")
                || lower.contains("access denied")
                || (lower.contains("<html") && lower.contains("blocked"));
    }

    private static String claim(String jwt, String name) {
        if (jwt == null) return null;
        String[] parts = jwt.split("\\.");
        if (parts.length < 2) return null;
        try {
            byte[] payload = Base64.decode(parts[1], Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
            JSONObject json = new JSONObject(new String(payload, StandardCharsets.UTF_8));
            // The account identifiers are nested in userInfo; a few are also top level.
            JSONObject info = json.optJSONObject("userInfo");
            if (info != null) {
                String nested = info.optString(name, null);
                if (nested != null && !nested.isEmpty()) return nested;
            }
            String value = json.optString(name, null);
            return value == null || value.isEmpty() ? null : value;
        } catch (Exception unreadable) {
            return null;
        }
    }

    /** A posted form that no longer matches the session cookie comes back as their own error page. */
    private static boolean looksLikeLostSession(Response posted, String body) {
        if (posted.code != 400 && posted.code != 403) return false;
        String lower = body.toLowerCase();
        return lower.contains("it's not you")
                || lower.contains("its not you")
                || lower.contains("cookie")
                || lower.contains("oops");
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
