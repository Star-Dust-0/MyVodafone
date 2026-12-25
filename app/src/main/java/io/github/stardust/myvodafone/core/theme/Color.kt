package io.github.stardust.myvodafone.core.theme

import androidx.compose.ui.graphics.Color

/**
 * The operator's own palette: their red, on clean surfaces that keep the figures readable.
 *
 * <p>The light theme uses the brand red (#E60000) on near-white; the dark theme lifts it to #FF3B30,
 * because the brand red on black loses contrast and reads as a warning rather than a brand. The
 * support colours are the ones the screens already used, so nothing about the app's look changes
 * beyond the Material 3 surfaces.
 */
internal object VfPalette {
    // Light
    val LightPrimary = Color(0xFFE60000)
    val LightOnPrimary = Color(0xFFFFFFFF)
    val LightPrimaryContainer = Color(0xFFFCE5E5)
    val LightOnPrimaryContainer = Color(0xFFCD0000)
    val LightBackground = Color(0xFFF5F5F5)
    val LightSurface = Color(0xFFFDFDFD)
    val LightSurfaceVariant = Color(0xFFEEEEEE)
    val LightOnSurface = Color(0xFF101010)
    val LightOnSurfaceVariant = Color(0xFF69696F)
    val LightOutline = Color(0xFFE5E5E6)

    // Dark
    val DarkPrimary = Color(0xFFFF3B30)
    val DarkOnPrimary = Color(0xFFFFFFFF)
    val DarkPrimaryContainer = Color(0xFF391F20)
    val DarkOnPrimaryContainer = Color(0xFFFF8589)
    val DarkBackground = Color(0xFF030303)
    val DarkSurface = Color(0xFF1C1C1E)
    val DarkSurfaceVariant = Color(0xFF28282B)
    val DarkOnSurface = Color(0xFFF5F5F5)
    val DarkOnSurfaceVariant = Color(0xFFA6A6AC)
    val DarkOutline = Color(0xFF343436)
}

/** The colours the brand palette does not carry: how a figure is graded, and how a card is filled. */
data class VfColors(
    /** A card's fill, one step off the background. */
    val card: Color,
    /** A quiet fill for tags and icon bubbles. */
    val soft: Color,
    /** Secondary text: captions, units, timestamps. */
    val weak: Color,
    /** A hairline between rows inside a card. */
    val stroke: Color,
    /** The wash behind an accent tag or an icon bubble on the accent. */
    val accentWash: Color,
    /** Accent-coloured text that still reads on the wash. */
    val accentInk: Color,
    /** Between a quarter and a half left: worth noticing, not yet a warning. */
    val warning: Color,
    /** Under a quarter left: the figure turns to this. */
    val danger: Color,
    /** Healthy: enough left to not think about it. */
    val healthy: Color,
    /** The scrim a sheet or a dialog puts over the page. */
    val scrim: Color
)

internal val LightExtras = VfColors(
    card = VfPalette.LightSurface,
    soft = VfPalette.LightSurfaceVariant,
    weak = VfPalette.LightOnSurfaceVariant,
    stroke = VfPalette.LightOutline,
    accentWash = VfPalette.LightPrimaryContainer,
    accentInk = VfPalette.LightOnPrimaryContainer,
    warning = Color(0xFFF59E0B),
    danger = Color(0xFFDC2626),
    healthy = Color(0xFF15803D),
    scrim = Color(0x66000000)
)

internal val DarkExtras = VfColors(
    card = VfPalette.DarkSurface,
    soft = VfPalette.DarkSurfaceVariant,
    weak = VfPalette.DarkOnSurfaceVariant,
    stroke = VfPalette.DarkOutline,
    accentWash = VfPalette.DarkPrimaryContainer,
    accentInk = VfPalette.DarkOnPrimaryContainer,
    warning = Color(0xFFFBBF24),
    danger = Color(0xFFF87171),
    healthy = Color(0xFF4ADE80),
    scrim = Color(0x99000000)
)
