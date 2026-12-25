package io.github.stardust.myvodafone

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import io.github.stardust.myvodafone.core.theme.MyVodafoneTheme
import io.github.stardust.myvodafone.ui.DashboardViewModel
import io.github.stardust.myvodafone.ui.navigation.AppNavHost

/**
 * The whole app is one Compose tree.
 *
 * <p>v1.0.4 was a 921-line activity that rebuilt every screen by hand; this holds the theme, the
 * right-to-left direction and the navigation, and nothing else. Edge to edge is on, and the screens
 * respect the system bars themselves, so the figures are never drawn under the status bar.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (BuildConfig.DEBUG) {
            // Debug builds only: the screen test picks the fixtures it wants to photograph.
            intent?.getStringExtra("demo_variant")?.let { DemoData.useVariant(it) }
        }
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
}
