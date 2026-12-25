package io.github.stardust.myvodafone.ui.screens.site

import android.content.Intent
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.viewinterop.AndroidView

/**
 * The operator's own site inside the app, for everything that writes to the account: a recharge, a
 * balance transfer, a plan change.
 *
 * <p>The app never performs those calls itself. The view is locked to https on the operator's domain,
 * anything else opens in the phone's browser, and the page keeps its own history so Back goes back a
 * page before it closes the screen. When the screen closes after a visit to a page that changes the
 * account, the dashboard reads itself again.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SiteWebViewScreen(
    startUrl: String,
    title: String,
    onClose: (visitedPaths: Set<String>) -> Unit
) {
    val context = LocalContext.current
    var progress by remember { mutableStateOf(0) }
    var pageTitle by remember { mutableStateOf(title) }
    var canGoBack by remember { mutableStateOf(false) }
    val visited = remember { linkedSetOf<String>() }
    val webRef = remember { arrayOfNulls<WebView>(1) }

    fun close() = onClose(visited.toSet())

    BackHandler {
        val web = webRef[0]
        if (web != null && web.canGoBack()) web.goBack() else close()
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Text(pageTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                    navigationIcon = {
                        IconButton(onClick = {
                            val web = webRef[0]
                            if (web != null && web.canGoBack()) web.goBack() else close()
                        }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                        }
                    },
                    actions = {
                        IconButton(onClick = { webRef[0]?.reload() }) {
                            Icon(Icons.Filled.Refresh, contentDescription = "إعادة تحميل")
                        }
                    }
                )
                if (progress in 1..99) {
                    LinearProgressIndicator(
                        progress = { progress / 100f },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    ) { padding ->
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            factory = { viewContext ->
                WebView(viewContext).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView, newProgress: Int) {
                            progress = newProgress
                        }

                        override fun onReceivedTitle(view: WebView, newTitle: String?) {
                            if (!newTitle.isNullOrBlank()) pageTitle = newTitle
                        }
                    }
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            val url = request.url ?: return false
                            if (isSite(url)) {
                                // The operator's own pages hand back a plain-http address on their way
                                // through a redirect. Loading it here keeps the flow inside the app, and
                                // the address is upgraded first so nothing is sent in the clear.
                                if ("http" == url.scheme) {
                                    view.loadUrl(url.buildUpon().scheme("https").build().toString())
                                    return true
                                }
                                return "https" != url.scheme
                            }
                            // A web address outside the operator's domain belongs to the phone's browser;
                            // anything else the page tries (about:, data:, intent:) is ignored rather
                            // than handed to an app that would open over this screen.
                            if (url.scheme == "https" || url.scheme == "http") {
                                runCatching { viewContext.startActivity(Intent(Intent.ACTION_VIEW, url)) }
                            }
                            return true
                        }

                        override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                            canGoBack = view.canGoBack()
                            url?.let { recordVisit(it, visited) }
                        }
                    }
                    loadUrl(startUrl)
                    webRef[0] = this
                }
            }
        )
    }
}

/** True for the operator's own hosts, and nothing else. */
private fun isSite(url: Uri): Boolean {
    val host = url.host ?: return false
    return host == SITE_SUFFIX || host.endsWith(".$SITE_SUFFIX")
}

private fun recordVisit(url: String, visited: MutableSet<String>) {
    val path = Uri.parse(url).path ?: return
    visited.add(path)
}

private const val SITE_SUFFIX = "vodafone.com.eg"
