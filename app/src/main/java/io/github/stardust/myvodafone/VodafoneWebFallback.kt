package io.github.stardust.myvodafone

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import io.github.stardust.myvodafone.core.format.PhoneNumbers
import io.github.stardust.myvodafone.core.security.MultiSessionStore
import io.github.stardust.myvodafone.data.Credentials
import io.github.stardust.myvodafone.data.Jwt
import io.github.stardust.myvodafone.data.parser.DashboardParser
import io.github.stardust.myvodafone.domain.model.AccountSnapshot
import io.github.stardust.myvodafone.domain.model.LineType
import io.github.stardust.myvodafone.domain.model.SavedLine
import org.json.JSONObject
import java.net.URLDecoder

/**
 * Signs in through the site's own page inside a WebView, for when the site's edge refuses the app's
 * plain HTTP requests. Nothing is typed into the page by the app: the person signs in there
 * themselves, and a small read-only hook passes the dashboard's own JSON to the parser.
 *
 * <p>The view is locked to https on web.vodafone.com.eg, file and content access are off, mixed
 * content is refused, and the only things exposed to page scripts are the capture methods below.
 *
 * <p>v1.0.4 read the dashboard but threw the session away, so the next refresh asked the person to
 * sign in again. This one keeps it: the hook also watches the identity service's own token response
 * (and the page's storage, where the site keeps a token), and the tokens are handed to
 * [MultiSessionStore] so a refresh or a later launch works without signing in again. The cookies the
 * page sets stay in the WebView's own store, and [io.github.stardust.myvodafone.core.network.SharedCookieJar]
 * reads them from there before every request, so both routes share one session.
 */
class VodafoneWebFallback(
    private val activity: Activity,
    private val typedPhone: String,
    private val listener: Listener,
    private val sessions: MultiSessionStore? = null,
    private val onSession: SessionSink? = null
) {

    /** What the screen does when the dashboard has been read. */
    interface Listener {
        fun onAccount(account: AccountSnapshot)
        fun onProblem(message: String)
    }

    /** Where a captured session goes, so a refresh after the page sign-in still works. */
    fun interface SessionSink {
        fun onSession(credentials: Credentials)
    }

    private val web: WebView = WebView(activity)
    private var planBody = ""
    private var delivered = false

    /** The number the usage report was asked for, which is the line the page is reading. */
    private var lastMsisdn: String? = null

    /** A session the page handed over before its number was known. */
    private var captured: Captured? = null

    init {
        val settings: WebSettings = web.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.setGeolocationEnabled(false)
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        if (Build.VERSION.SDK_INT >= 26) settings.safeBrowsingEnabled = true
        val cookies = CookieManager.getInstance()
        cookies.setAcceptCookie(true)
        cookies.setAcceptThirdPartyCookies(web, true)
        web.addJavascriptInterface(Bridge(), BRIDGE_NAME)
        web.webViewClient = Client()
    }

    fun view(): WebView = web

    fun load() {
        web.loadUrl(START_URL)
    }

    fun destroy() {
        web.removeJavascriptInterface(BRIDGE_NAME)
        web.stopLoading()
        web.destroy()
    }

    /**
     * Installed before the page's own scripts run, so every transport the site uses is covered: fetch,
     * XHR, and the identity service's token endpoint, whose reply carries the tokens themselves.
     */
    private val hook: String
        get() = "(function(){" +
            "if(window.__vfHook)return;window.__vfHook=true;" +
            "function grab(url,text){try{url=String(url||'');" +
            "if(url.indexOf('usageConsumptionReport')>=0){$BRIDGE_NAME.onUsage(url,String(text||''));}" +
            "else if(url.indexOf('VodafoneDDLRecordRest')>=0){$BRIDGE_NAME.onPlan(String(text||''));}" +
            "else if(url.indexOf('/protocol/openid-connect/token')>=0){$BRIDGE_NAME.onToken(String(text||''));}" +
            "}catch(e){}}" +
            "function scan(){try{var out={};" +
            "[window.localStorage,window.sessionStorage].forEach(function(s){if(!s)return;" +
            "for(var i=0;i<s.length;i++){var k=s.key(i);if(!k)continue;var v=s.getItem(k);" +
            "if(!v)continue;if(v.indexOf('access_token')>=0||k.indexOf('access_token')>=0){" +
            "out[k]=v;}}});" +
            "if(Object.keys(out).length){$BRIDGE_NAME.onStored(JSON.stringify(out));}}catch(e){}}" +
            "if(window.fetch){var f=window.fetch;window.fetch=function(){var a=arguments;" +
            "return f.apply(this,a).then(function(r){try{grab(r.url,'');r.clone().text().then(function(t){grab(r.url,t);});}catch(e){}return r;});};}" +
            "var o=XMLHttpRequest.prototype.open,s=XMLHttpRequest.prototype.send;" +
            "XMLHttpRequest.prototype.open=function(m,u){this.__vfUrl=u;return o.apply(this,arguments);};" +
            "XMLHttpRequest.prototype.send=function(){var x=this;" +
            "x.addEventListener('load',function(){try{grab(x.__vfUrl,x.responseText);}catch(e){}});" +
            "return s.apply(this,arguments);};" +
            "window.addEventListener('load',scan);setTimeout(scan,1500);setTimeout(scan,4000);" +
            "})();"

    private inner class Client : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val url = request.url ?: return false
            if (isSite(url)) {
                // The operator's own pages hand back a plain-http address on their way through a
                // redirect. Loading it here keeps the sign-in flow inside the app, and the address is
                // upgraded first so nothing is sent in the clear.
                if ("http" == url.scheme) {
                    view.loadUrl(url.buildUpon().scheme("https").build().toString())
                    return true
                }
                return "https" != url.scheme
            }
            try {
                activity.startActivity(Intent(Intent.ACTION_VIEW, url))
            } catch (noBrowser: Exception) {
                // Nothing to open it with; the sign-in page itself still works.
            }
            return true
        }

        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
            view.evaluateJavascript(hook, null)
        }

        override fun onPageFinished(view: WebView, url: String?) {
            view.evaluateJavascript(hook, null)
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError?) {
            if (request.isForMainFrame) {
                listener.onProblem("الصفحة مش راضية تفتح. اتأكد من الاتصال وجرب تاني.")
            }
        }
    }

    /** The page-facing side: three captures, nothing else. */
    private inner class Bridge {

        @JavascriptInterface
        fun onUsage(url: String?, body: String?) {
            if (body.isNullOrBlank()) return
            deliver(body, query(url, "bucket.product.publicIdentifier"))
        }

        @JavascriptInterface
        fun onPlan(body: String?) {
            if (!body.isNullOrBlank()) planBody = body
        }

        /** The identity service's token reply, or a token the page kept in its storage. */
        @JavascriptInterface
        fun onToken(body: String?) {
            if (body.isNullOrBlank()) return
            val access = runCatching { JSONObject(body).optString("access_token", "") }.getOrDefault("")
            if (access.isEmpty()) return
            val refresh = runCatching { JSONObject(body).optString("refresh_token", "") }.getOrDefault("")
            val lifetime = runCatching { JSONObject(body).optLong("expires_in", 3600L) }.getOrDefault(3600L)
            keep(access, refresh.ifEmpty { null }, System.currentTimeMillis() + lifetime * 1000L)
        }

        @JavascriptInterface
        fun onStored(body: String?) {
            if (body.isNullOrBlank()) return
            runCatching {
                val json = JSONObject(body)
                val keys = json.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val value = json.optString(key, "")
                    val access = if (value.startsWith("{")) {
                        JSONObject(value).optString("access_token", "")
                    } else {
                        value
                    }
                    if (access.isEmpty()) continue
                    val refresh = if (value.startsWith("{")) {
                        JSONObject(value).optString("refresh_token", "").ifEmpty { null }
                    } else {
                        null
                    }
                    keep(access, refresh, System.currentTimeMillis() + 3600_000L)
                }
            }
        }
    }

    /**
     * Keeps a captured session so the refresh and the next launch work without signing in again.
     *
     * <p>A line is keyed by its number, so the session waits here until that number is known: what
     * the person typed, the token's own `msisdn`, or the number the report was asked for. v2.0.0
     * saved it under whatever had been typed, which on a first sign-in through this page was nothing,
     * and the saved line then carried an empty id and an empty number.
     */
    private fun keep(access: String, refresh: String?, expires: Long) {
        captured = Captured(access, refresh, expires)
        emit()
    }

    /** Hands the captured session on once the line's number is known. */
    private fun emit() {
        val session = captured ?: return
        val phone = resolvedPhone(session.access)
        if (phone.isEmpty()) return
        captured = null
        activity.runOnUiThread {
            sessions?.let { store ->
                val label = store.active()?.label ?: "خطي"
                store.saveLine(
                    SavedLine(
                        id = phone,
                        label = label,
                        phone = phone,
                        accessToken = session.access,
                        refreshToken = session.refresh,
                        expiresAt = session.expires,
                        lineType = LineType.FLEX,
                        addedAt = System.currentTimeMillis()
                    )
                )
            }
            onSession?.onSession(Credentials(phone, session.access, session.refresh, session.expires))
        }
    }

    /**
     * The number this line belongs to, in the one shape the store keys lines by: what was typed when
     * it is a real mobile number, otherwise the token's own claim, otherwise the number the report
     * named. Anything else is no number at all, and a line is never saved without one.
     */
    private fun resolvedPhone(access: String): String {
        for (candidate in arrayOf(typedPhone, Jwt.claim(access, "msisdn"), lastMsisdn)) {
            val local = localNumber(candidate)
            if (PhoneNumbers.isMobile(local)) return local
        }
        return ""
    }

    /** 201XXXXXXXXX and 01XXXXXXXXX are the same line; the store may hold only one of them. */
    private fun localNumber(raw: String?): String {
        val digits = (raw ?: "").filter { it.isDigit() }
        return if (digits.length == 12 && digits.startsWith("20")) "0" + digits.substring(2) else digits
    }

    private class Captured(val access: String, val refresh: String?, val expires: Long)

    private fun deliver(usage: String, msisdn: String?) {
        if (!msisdn.isNullOrEmpty()) lastMsisdn = msisdn
        // The report can arrive before the token, so a session already captured is saved now that
        // its number is known.
        emit()
        activity.runOnUiThread {
            if (delivered) return@runOnUiThread
            val account = DashboardParser.parse(usage, planBody, typedPhone, msisdn, null)
            if (account == null) {
                listener.onProblem("الصفحة فتحت بس شكل بيانات الحساب اتغيّر ومش قادرين نقراه.")
                return@runOnUiThread
            }
            delivered = true
            listener.onAccount(account)
        }
    }

    private fun isSite(url: Uri): Boolean {
        val host = url.host ?: return false
        return host == HOST_SUFFIX || host.endsWith(".$HOST_SUFFIX")
    }

    private fun query(url: String?, key: String): String? {
        if (url == null) return null
        val start = url.indexOf('?')
        if (start < 0) return null
        for (pair in url.substring(start + 1).split("&")) {
            val equals = pair.indexOf('=')
            if (equals <= 0) continue
            if (pair.substring(0, equals) != key) continue
            return try {
                URLDecoder.decode(pair.substring(equals + 1), "UTF-8")
            } catch (undecodable: Exception) {
                pair.substring(equals + 1)
            }
        }
        return null
    }

    companion object {
        private const val START_URL = "https://web.vodafone.com.eg/spa/myHome"
        private const val HOST_SUFFIX = "vodafone.com.eg"

        /** The name the page calls, and the one the ProGuard rule keeps. */
        private const val BRIDGE_NAME = "VFHost"
    }
}
