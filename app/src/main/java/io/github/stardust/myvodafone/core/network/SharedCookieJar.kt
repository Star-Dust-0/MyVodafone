package io.github.stardust.myvodafone.core.network

import android.webkit.CookieManager
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

/**
 * One cookie store shared by the app's HTTP client and the WebView.
 *
 * <p>Android keeps the two apart: OkHttp has its own jar and the WebView has its own store. The
 * operator's identity service binds a sign-in to the cookies it set, so a page opened inside the app
 * and a request the app makes on its own have to see the same session. This jar writes every cookie
 * the client receives into the WebView's store and reads the WebView's cookies back before each
 * request, in both directions, for the operator's domain only.
 */
class SharedCookieJar(
    private val domain: String = DEFAULT_DOMAIN,
    private val web: CookieManager? = runCatching { CookieManager.getInstance() }.getOrNull()
) : CookieJar {

    private val jar = HashMap<String, MutableList<Cookie>>()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        synchronized(jar) {
            val list = jar.getOrPut(url.host) { ArrayList() }
            for (cookie in cookies) {
                list.removeAll { it.name == cookie.name && it.path == cookie.path }
                list.add(cookie)
            }
        }
        val manager = web ?: return
        manager.setAcceptCookie(true)
        for (cookie in cookies) {
            manager.setCookie(url.toString(), cookie.toString())
        }
        manager.flush()
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val stored = synchronized(jar) { jar[url.host]?.toList() ?: emptyList() }
        val fromWeb = cookiesFromWeb(url)
        val merged = LinkedHashMap<String, Cookie>()
        for (cookie in stored) merged[cookie.name + "|" + cookie.path] = cookie
        for (cookie in fromWeb) merged[cookie.name + "|" + cookie.path] = cookie
        return merged.values.filter { it.matches(url) }
    }

    /** Every cookie the WebView holds for this URL, so a page sign-in carries into the client. */
    fun cookiesFromWeb(url: HttpUrl): List<Cookie> {
        val manager = web ?: return emptyList()
        val header = runCatching { manager.getCookie(url.toString()) }.getOrNull() ?: return emptyList()
        val out = ArrayList<Cookie>()
        for (pair in header.split(';')) {
            val text = pair.trim()
            val equals = text.indexOf('=')
            if (equals <= 0) continue
            val name = text.substring(0, equals)
            val value = text.substring(equals + 1)
            out.add(
                Cookie.Builder()
                    .name(name)
                    .value(value)
                    .domain(url.host)
                    .path("/")
                    .build()
            )
        }
        return out
    }

    /** Copies the client's cookies for the operator's domain into the WebView. */
    fun shareWithWeb(url: HttpUrl = "https://$domain".toHttpUrl()) {
        saveFromResponse(url, loadForRequest(url))
    }

    fun clear() {
        synchronized(jar) { jar.clear() }
        val manager = web ?: return
        manager.removeAllCookies(null)
        manager.flush()
    }

    companion object {
        const val DEFAULT_DOMAIN = "vodafone.com.eg"
    }
}
