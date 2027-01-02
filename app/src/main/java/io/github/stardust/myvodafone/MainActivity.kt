package io.github.stardust.myvodafone

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.stardust.myvodafone.core.theme.MyVodafoneTheme
import io.github.stardust.myvodafone.data.settings.SettingsRepository
import io.github.stardust.myvodafone.notifications.AllowanceNotifier
import io.github.stardust.myvodafone.ui.DashboardViewModel
import io.github.stardust.myvodafone.ui.navigation.AppNavHost
import io.github.stardust.myvodafone.work.UsageSyncWorker

/**
 * The whole app is one Compose tree.
 *
 * <p>v1.0.4 was a 921-line activity that rebuilt every screen by hand; this holds the theme, the
 * right-to-left direction, the navigation, the background read and the notification channel, and
 * nothing else. Edge to edge is on, and the screens respect the system bars themselves, so the
 * figures are never drawn under the status bar.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (BuildConfig.DEBUG) {
            // Debug builds only: the screen test picks the fixtures it wants to photograph.
            intent?.getStringExtra("demo_variant")?.let { DemoData.useVariant(it) }
            // The screen test's way in to the background read, the two warnings and the widget pin.
            // Posted after the activity is on screen: the launcher only answers a pin request from
            // an activity that is actually in front of the person.
            intent?.getStringExtra("demo_trigger")?.let { trigger ->
                window.decorView.postDelayed({ DemoTriggers.fire(this, trigger) }, 1200)
            }
        }
        // The six-hourly read is scheduled once and kept across launches, and the channel exists
        // before anything posts to it. Whether it is scheduled at all is the person's choice in المزيد:
        // turning the automatic read off has to cancel the work, not only record a preference.
        if (SettingsRepository.forContext(this).autoRefresh) {
            UsageSyncWorker.schedule(this)
        } else {
            UsageSyncWorker.cancel(this)
        }
        AllowanceNotifier(this).ensureChannel()
        askForNotificationPermission()
        setContent {
            val viewModel: DashboardViewModel = viewModel()
            val mode by viewModel.preferences.themeMode.collectAsStateWithLifecycle()
            MyVodafoneTheme(mode = mode, dynamicColor = viewModel.preferences.dynamicColor) {
                // Arabic first: the whole tree reads right to left, so no screen reverses anything itself.
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        AppNavHost(viewModel)
                    }
                }
            }
        }
    }

    /** Android 13 and later: the two allowance warnings are only posted if this is granted. */
    private fun askForNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            return
        }
        requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFICATIONS)
    }

    private companion object {
        const val REQUEST_NOTIFICATIONS = 1001
    }
}
