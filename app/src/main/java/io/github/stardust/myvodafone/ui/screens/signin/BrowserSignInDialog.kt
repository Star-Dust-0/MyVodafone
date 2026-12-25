package io.github.stardust.myvodafone.ui.screens.signin

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.stardust.myvodafone.VodafoneWebFallback
import io.github.stardust.myvodafone.core.theme.VfTheme
import io.github.stardust.myvodafone.domain.model.AccountSnapshot

/**
 * The site's own page inside a dialog, for when its edge refuses the app's own requests.
 *
 * <p>Nothing is typed by the app: the person signs in on the operator's page, the page's own answer is
 * read, and whatever session it captured is kept so a refresh works afterwards.
 */
@Composable
fun BrowserSignInDialog(
    phone: String,
    onAccount: (AccountSnapshot) -> Unit,
    onSession: (io.github.stardust.myvodafone.data.Credentials) -> Unit,
    onProblem: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val accountCallback by rememberUpdatedState(onAccount)
    val sessionCallback by rememberUpdatedState(onSession)
    val problemCallback by rememberUpdatedState(onProblem)
    val activity = remember(context) { context as? android.app.Activity }

    if (activity == null) return
    val fallback = remember(activity, phone) {
        VodafoneWebFallback(
            activity,
            phone,
            object : VodafoneWebFallback.Listener {
                override fun onAccount(account: AccountSnapshot) = accountCallback(account)
                override fun onProblem(message: String) = problemCallback(message)
            },
            null,
            VodafoneWebFallback.SessionSink { credentials -> sessionCallback(credentials) }
        )
    }
    DisposableEffect(fallback) {
        fallback.load()
        onDispose { fallback.destroy() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize()) {
                androidx.compose.foundation.layout.Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, top = 8.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    Text(
                        text = "الدخول عبر متصفح التطبيق",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onDismiss) { Text("إغلاق") }
                }
                Text(
                    text = "سجّل دخولك هنا زي الموقع بالظبط. التطبيق هيقرأ بيانات حسابك أول ما الصفحة تفتحها، " +
                        "وكلمة المرور بتتكتب على صفحة ڤودافون نفسها.",
                    style = MaterialTheme.typography.bodySmall,
                    color = VfTheme.colors.weak,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { fallback.view() }
                )
            }
        }
    }
}
