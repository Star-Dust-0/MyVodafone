package io.github.stardust.myvodafone.core.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext

/** Which appearance the person chose. */
enum class AppThemeMode { SYSTEM, LIGHT, DARK }

private val LocalVfColors = staticCompositionLocalOf { LightExtras }

/** The colours Material 3 does not name, reachable from any screen. */
object VfTheme {
    val colors: VfColors
        @Composable
        @ReadOnlyComposable
        get() = LocalVfColors.current
}

private val LightScheme = lightColorScheme(
    primary = VfPalette.LightPrimary,
    onPrimary = VfPalette.LightOnPrimary,
    primaryContainer = VfPalette.LightPrimaryContainer,
    onPrimaryContainer = VfPalette.LightOnPrimaryContainer,
    secondary = VfPalette.LightOnPrimaryContainer,
    onSecondary = VfPalette.LightOnPrimary,
    background = VfPalette.LightBackground,
    onBackground = VfPalette.LightOnSurface,
    surface = VfPalette.LightSurface,
    onSurface = VfPalette.LightOnSurface,
    surfaceVariant = VfPalette.LightSurfaceVariant,
    onSurfaceVariant = VfPalette.LightOnSurfaceVariant,
    outline = VfPalette.LightOutline,
    outlineVariant = VfPalette.LightOutline,
    error = LightExtras.danger,
    onError = VfPalette.LightOnPrimary
)

private val DarkScheme = darkColorScheme(
    primary = VfPalette.DarkPrimary,
    onPrimary = VfPalette.DarkOnPrimary,
    primaryContainer = VfPalette.DarkPrimaryContainer,
    onPrimaryContainer = VfPalette.DarkOnPrimaryContainer,
    secondary = VfPalette.DarkOnPrimaryContainer,
    onSecondary = VfPalette.DarkBackground,
    background = VfPalette.DarkBackground,
    onBackground = VfPalette.DarkOnSurface,
    surface = VfPalette.DarkSurface,
    onSurface = VfPalette.DarkOnSurface,
    surfaceVariant = VfPalette.DarkSurfaceVariant,
    onSurfaceVariant = VfPalette.DarkOnSurfaceVariant,
    outline = VfPalette.DarkOutline,
    outlineVariant = VfPalette.DarkOutline,
    error = DarkExtras.danger,
    onError = VfPalette.DarkBackground
)

/**
 * The app's theme, applied from state rather than by recreating the activity.
 *
 * <p>v1.0.4 called `recreate()` when the appearance changed, which tore the activity down and lost
 * the reading and the sign-in session. Here the mode is a value the theme recomposes from, so the
 * change is instant and nothing else is disturbed.
 */
@Composable
fun MyVodafoneTheme(
    mode: AppThemeMode = AppThemeMode.SYSTEM,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val dark = when (mode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }
    val context = LocalContext.current
    val scheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> DarkScheme
        else -> LightScheme
    }
    val extras = if (dark) DarkExtras else LightExtras
    CompositionLocalProvider(LocalVfColors provides extras) {
        MaterialTheme(
            colorScheme = scheme,
            typography = VfTypography,
            shapes = VfShapes,
            content = content
        )
    }
}
