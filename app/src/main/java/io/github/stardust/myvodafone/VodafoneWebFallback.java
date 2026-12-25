package io.github.stardust.myvodafone;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.net.URLDecoder;

import io.github.stardust.myvodafone.domain.model.AccountSnapshot;
import io.github.stardust.myvodafone.data.VodafoneClient;

/**
 * Signs in through the site's own page inside a WebView, for when the site's edge refuses the
 * app's plain HTTP requests. Nothing is typed into the page by the app: the person signs in there
 * themselves, and a small read-only hook passes the dashboard's own JSON to the parser.
 *
 * <p>The view is locked to https on web.vodafone.com.eg, file and content access are off, mixed
 * content is refused, and the only thing exposed to page scripts is the two capture methods below.
 */
final class VodafoneWebFallback {
    interface Listener {
        void onAccount(AccountSnapshot account);

        void onProblem(String message);
    }

    private static final String START_URL = "https://web.vodafone.com.eg/spa/myHome";
    private static final String HOST_SUFFIX = "vodafone.com.eg";

    private final Activity activity;
    private final Listener listener;
    private final String typedPhone;
    private final WebView web;
    private String planBody = "";
    private boolean delivered;

    VodafoneWebFallback(Activity activity, String typedPhone, Listener listener) {
        this.activity = activity;
        this.typedPhone = typedPhone;
        this.listener = listener;
        web = new WebView(activity);
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setGeolocationEnabled(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        if (Build.VERSION.SDK_INT >= 26) settings.setSafeBrowsingEnabled(true);
        CookieManager cookies = CookieManager.getInstance();
        cookies.setAcceptCookie(true);
        cookies.setAcceptThirdPartyCookies(web, true);
        web.addJavascriptInterface(new Bridge(), "VFHost");
        web.setWebViewClient(new Client());
    }

    WebView view() {
        return web;
    }

    void load() {
        web.loadUrl(START_URL);
    }

    void destroy() {
        web.removeJavascriptInterface("VFHost");
        web.stopLoading();
        web.destroy();
    }

    /** Installed before the page's own scripts run, so both transports are covered. */
    private static final String HOOK = "(function(){"
            + "if(window.__vfHook)return;window.__vfHook=true;"
            + "function grab(url,text){try{url=String(url||'');"
            + "if(url.indexOf('usageConsumptionReport')>=0){VFHost.onUsage(url,String(text||''));}"
            + "else if(url.indexOf('VodafoneDDLRecordRest')>=0){VFHost.onPlan(String(text||''));}"
            + "}catch(e){}}"
            + "if(window.fetch){var f=window.fetch;window.fetch=function(){var a=arguments;"
            + "return f.apply(this,a).then(function(r){try{grab(r.url,'');r.clone().text().then(function(t){grab(r.url,t);});}catch(e){}return r;});};}"
            + "var o=XMLHttpRequest.prototype.open,s=XMLHttpRequest.prototype.send;"
            + "XMLHttpRequest.prototype.open=function(m,u){this.__vfUrl=u;return o.apply(this,arguments);};"
            + "XMLHttpRequest.prototype.send=function(){var x=this;"
            + "x.addEventListener('load',function(){try{grab(x.__vfUrl,x.responseText);}catch(e){}});"
            + "return s.apply(this,arguments);};"
            + "})();";

    private final class Client extends WebViewClient {
        @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            Uri url = request.getUrl();
            if (url != null && "https".equals(url.getScheme()) && isSite(url)) return false;
            try {
                activity.startActivity(new Intent(Intent.ACTION_VIEW, url));
            } catch (Exception noBrowser) {
                // Nothing to open it with; the sign-in page itself still works.
            }
            return true;
        }

        @Override public void onPageStarted(WebView view, String url, android.graphics.Bitmap icon) {
            view.evaluateJavascript(HOOK, null);
        }

        @Override public void onPageFinished(WebView view, String url) {
            view.evaluateJavascript(HOOK, null);
        }

        @Override public void onReceivedError(WebView view, WebResourceRequest request, android.webkit.WebResourceError error) {
            if (request.isForMainFrame()) {
                listener.onProblem("الصفحة مش راضية تفتح. اتأكد من الاتصال وجرب تاني.");
            }
        }
    }

    private static boolean isSite(Uri url) {
        String host = url.getHost();
        return host != null && (host.equals(HOST_SUFFIX) || host.endsWith("." + HOST_SUFFIX));
    }

    /** The page-facing side: two captures, nothing else. */
    private final class Bridge {
        @JavascriptInterface
        public void onUsage(String url, String body) {
            if (body == null || body.trim().isEmpty()) return;
            final String msisdn = query(url, "bucket.product.publicIdentifier");
            deliver(body, msisdn);
        }

        @JavascriptInterface
        public void onPlan(String body) {
            if (body != null && !body.trim().isEmpty()) planBody = body;
        }
    }

    private void deliver(final String usage, final String msisdn) {
        activity.runOnUiThread(() -> {
            if (delivered) return;
            AccountSnapshot account = VodafoneClient.accountFrom(usage, planBody, typedPhone, msisdn);
            if (account == null) {
                listener.onProblem("الصفحة فتحت بس شكل بيانات الحساب اتغيّر ومش قادرين نقراه.");
                return;
            }
            delivered = true;
            listener.onAccount(account);
        });
    }

    private static String query(String url, String key) {
        if (url == null) return null;
        int start = url.indexOf('?');
        if (start < 0) return null;
        for (String pair : url.substring(start + 1).split("&")) {
            int equals = pair.indexOf('=');
            if (equals <= 0) continue;
            if (!pair.substring(0, equals).equals(key)) continue;
            try {
                return URLDecoder.decode(pair.substring(equals + 1), "UTF-8");
            } catch (Exception undecodable) {
                return pair.substring(equals + 1);
            }
        }
        return null;
    }
}
