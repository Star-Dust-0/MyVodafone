package io.github.stardust.myvodafone.data;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.CookieHandler;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

/**
 * Signs in to the operator's own site and reads the figures the dashboard shows.
 *
 * <p>Every call is read-only: the only request that is not a plain page read is the sign-in form
 * itself. Nothing here recharges, transfers, subscribes or changes anything on the account.
 */
public final class VodafoneClient {
    public static final class Result {
        public final Account account;
        public final LoginError error;
        public final String cookie;

        private Result(Account account, LoginError error, String cookie) {
            this.account = account;
            this.error = error;
            this.cookie = cookie;
        }

        static Result ok(Account account, String cookie) { return new Result(account, null, cookie); }

        static Result fail(LoginError error) { return new Result(null, error, null); }

        public boolean ok() { return account != null; }
    }

    /**
     * The site's own request shapes, taken from the captured sign-in flow.
     * Left empty until that capture lands: a guessed endpoint would either fail or look like a
     * credential collector, so the client refuses to send anything until these are real.
     */
    static final class Site {
        static final String LOGIN_URL = "";
        static final String DASHBOARD_URL = "";
        static final String NUMBER_FIELD = "";
        static final String PASSWORD_FIELD = "";

        static boolean configured() {
            return !LOGIN_URL.isEmpty() && !DASHBOARD_URL.isEmpty()
                    && !NUMBER_FIELD.isEmpty() && !PASSWORD_FIELD.isEmpty();
        }
    }

    private static final int TIMEOUT_MS = 20_000;
    private static final String BROWSER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126 Mobile Safari/537.36";

    /** False until the captured request shapes are filled in: nothing is sent before then. */
    public static boolean configured() { return Site.configured(); }

    public VodafoneClient() {
        CookieHandler.setDefault(new CookieManager(null, CookiePolicy.ACCEPT_ALL));
    }

    /** Signs in with the number and password the person typed, then reads the dashboard. */
    public Result signIn(String phone, String password) {
        if (!Site.configured()) return Result.fail(LoginError.SITE);
        try {
            String body = field(Site.NUMBER_FIELD, phone) + "&" + field(Site.PASSWORD_FIELD, password);
            Response login = send("POST", Site.LOGIN_URL, body);
            if (login.code >= 500) return Result.fail(LoginError.SERVER);
            if (login.code == 401 || login.code == 403) return Result.fail(LoginError.PASSWORD);
            if (login.code >= 400) return Result.fail(LoginError.SITE);
            String cookie = cookies(Site.LOGIN_URL);
            if (cookie == null || cookie.isEmpty()) return Result.fail(LoginError.PASSWORD);
            Result dashboard = readDashboard(phone, cookie);
            if (dashboard.ok()) return dashboard;
            // The site accepted the form but not the credentials: the dashboard came back signed out.
            return dashboard.error == LoginError.SITE ? Result.fail(LoginError.PASSWORD) : dashboard;
        } catch (IOException offline) {
            return Result.fail(LoginError.NETWORK);
        }
    }

    /** Reads the dashboard again with a stored session, so a returning person stays signed in. */
    public Result refresh(String phone, String cookie) {
        if (!Site.configured()) return Result.fail(LoginError.SITE);
        try {
            return readDashboard(phone, cookie);
        } catch (IOException offline) {
            return Result.fail(LoginError.NETWORK);
        }
    }

    private Result readDashboard(String phone, String cookie) throws IOException {
        Response page = send("GET", Site.DASHBOARD_URL, null);
        if (page.code >= 500) return Result.fail(LoginError.SERVER);
        if (page.code >= 400) return Result.fail(LoginError.SITE);
        Account account = DashboardParser.parse(page.body, phone);
        return account == null ? Result.fail(LoginError.SITE) : Result.ok(account, cookie);
    }

    private static final class Response {
        final int code;
        final String body;

        Response(int code, String body) {
            this.code = code;
            this.body = body;
        }
    }

    private Response send(String method, String url, String form) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        try {
            connection.setRequestMethod(method);
            connection.setInstanceFollowRedirects(true);
            connection.setConnectTimeout(TIMEOUT_MS);
            connection.setReadTimeout(TIMEOUT_MS);
            connection.setRequestProperty("User-Agent", BROWSER_AGENT);
            connection.setRequestProperty("Accept-Language", "ar-EG,ar;q=0.9");
            if (form != null) {
                byte[] payload = form.getBytes("UTF-8");
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
                connection.setFixedLengthStreamingMode(payload.length);
                try (OutputStream out = connection.getOutputStream()) {
                    out.write(payload);
                }
            }
            int code = connection.getResponseCode();
            InputStream stream = code >= 400 ? connection.getErrorStream() : connection.getInputStream();
            return new Response(code, read(stream));
        } finally {
            connection.disconnect();
        }
    }

    private static String read(InputStream stream) throws IOException {
        if (stream == null) return "";
        try (InputStream in = stream) {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[8192];
            int read;
            while ((read = in.read(chunk)) > 0) buffer.write(chunk, 0, read);
            return buffer.toString("UTF-8");
        }
    }

    private static String cookies(String url) {
        CookieHandler handler = CookieHandler.getDefault();
        if (!(handler instanceof CookieManager)) return null;
        StringBuilder joined = new StringBuilder();
        for (java.net.HttpCookie cookie : ((CookieManager) handler).getCookieStore().getCookies()) {
            if (cookie.getDomain() != null && !url.contains(cookie.getDomain())) continue;
            if (joined.length() > 0) joined.append("; ");
            joined.append(cookie.getName()).append('=').append(cookie.getValue());
        }
        return joined.toString();
    }

    private static String field(String name, String value) {
        try {
            return URLEncoder.encode(name, "UTF-8") + "=" + URLEncoder.encode(value, "UTF-8");
        } catch (java.io.UnsupportedEncodingException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
