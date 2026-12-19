package io.github.stardust.myvodafone.data;

import android.webkit.CookieManager;

import java.net.CookieHandler;
import java.net.HttpCookie;
import java.net.CookieStore;

/**
 * Carries the cookies the app's own HTTP client holds into the WebView, so a page opened inside the
 * app starts from the same session instead of asking the person to sign in again.
 *
 * <p>The two stores are genuinely separate on Android: the app's client keeps its cookies in a
 * {@link java.net.CookieManager}, the WebView keeps its own. This copies one into the other for the
 * operator's domain and nothing else. It never invents a cookie and never touches a token: if the
 * client holds nothing for that domain, the page simply starts signed out and shows its own sign-in.
 */
public final class SessionCookies {

    private SessionCookies() {
    }

    /** Returns how many cookies were handed to the WebView, so a caller can say what happened. */
    public static int share(String domain) {
        CookieHandler handler = CookieHandler.getDefault();
        if (!(handler instanceof java.net.CookieManager)) return 0;
        CookieStore store = ((java.net.CookieManager) handler).getCookieStore();
        if (store == null) return 0;
        CookieManager web = CookieManager.getInstance();
        web.setAcceptCookie(true);
        int shared = 0;
        for (HttpCookie cookie : store.getCookies()) {
            String cookieDomain = cookie.getDomain();
            if (cookieDomain == null || !cookieDomain.toLowerCase().endsWith(domain)) continue;
            String path = cookie.getPath() == null || cookie.getPath().isEmpty() ? "/" : cookie.getPath();
            StringBuilder header = new StringBuilder();
            header.append(cookie.getName()).append('=').append(cookie.getValue());
            header.append("; path=").append(path);
            header.append("; domain=").append(cookieDomain);
            if (cookie.getSecure()) header.append("; secure");
            web.setCookie("https://" + cookieDomain + path, header.toString());
            shared++;
        }
        web.flush();
        return shared;
    }
}
