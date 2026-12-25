package io.github.stardust.myvodafone.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.stardust.myvodafone.core.theme.VfTheme

/**
 * The allowance bar: it fills from the right, because that is where a right-to-left reader starts.
 *
 * <p>The colour says how much is left rather than how much is used: plenty is the brand colour, a
 * quarter to a half is amber, and under a quarter turns to the warning red. The fill animates once
 * when the figure arrives, so a refresh reads as a change rather than a jump.
 */
@Composable
fun AnimatedRtlProgressBar(
    fraction: Float,
    modifier: Modifier = Modifier,
    track: Color = VfTheme.colors.soft,
    contentDescription: String? = null
) {
    val target = fraction.coerceIn(0f, 1f)
    val animated by animateFloatAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "allowance"
    )
    val color = when {
        target <= 0f -> VfTheme.colors.soft
        target < 0.15f -> VfTheme.colors.danger
        target < 0.40f -> VfTheme.colors.warning
        else -> MaterialTheme.colorScheme.primary
    }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(8.dp)
            .then(
                if (contentDescription == null) Modifier
                else Modifier.semantics { this.contentDescription = contentDescription }
            )
    ) {
        val radius = CornerRadius(size.height / 2f, size.height / 2f)
        drawRoundRect(color = track, cornerRadius = radius)
        val filled = size.width * animated
        if (filled <= 0f) return@Canvas
        // Right to left: the bar grows from the right edge towards the left.
        val left = if (rtl) size.width - filled else 0f
        drawRoundRect(
            color = color,
            topLeft = Offset(left, 0f),
            size = Size(filled, size.height),
            cornerRadius = radius
        )
    }
}
