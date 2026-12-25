package io.github.stardust.myvodafone.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.stardust.myvodafone.core.theme.VfTheme

/**
 * The main allowance as a ring, with the figure in the middle.
 *
 * <p>Drawn from the top clockwise, or anticlockwise in a right-to-left layout so the ring fills the
 * way the page reads. The centre holds whatever the caller puts there, which is the remaining figure
 * and its unit on the home screen.
 */
@Composable
fun CircularUsageGauge(
    fraction: Float,
    modifier: Modifier = Modifier,
    diameter: Int = 132,
    strokeWidth: Int = 12,
    track: Color = VfTheme.colors.soft,
    contentDescription: String? = null,
    center: @Composable () -> Unit
) {
    val target = fraction.coerceIn(0f, 1f)
    val animated by animateFloatAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "gauge"
    )
    val color = when {
        target <= 0f -> VfTheme.colors.soft
        target < 0.15f -> VfTheme.colors.danger
        target < 0.40f -> VfTheme.colors.warning
        else -> MaterialTheme.colorScheme.primary
    }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(
        modifier = modifier
            .size(diameter.dp)
            .then(
                if (contentDescription == null) Modifier
                else Modifier.semantics { this.contentDescription = contentDescription }
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(diameter.dp)) {
            val stroke = strokeWidth.dp.toPx()
            // Half the stroke plus a hair: a round cap that touches the canvas edge is clipped by it.
            val inset = stroke / 2f + 1.dp.toPx()
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(
                color = track,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            val sweep = 360f * animated
            if (sweep <= 0f) return@Canvas
            // Start at twelve o'clock and run clockwise in LTR, anticlockwise in RTL.
            val start = if (rtl) 90f - sweep else -90f
            drawArc(
                color = color,
                startAngle = start,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }
        // The centre text is given the ring's inner width, so a long figure wraps or ellipsises
        // instead of running out over the stroke.
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size((diameter - strokeWidth * 2 - 12).dp)
        ) {
            androidx.compose.foundation.layout.Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                center()
            }
        }
    }
}

/** The share of the allowance left, as the gauge's own caption. */
@Composable
fun GaugePercent(fraction: Float, modifier: Modifier = Modifier) {
    Text(
        text = "${Math.round(fraction.coerceIn(0f, 1f) * 100)}%",
        style = MaterialTheme.typography.labelMedium,
        color = VfTheme.colors.weak,
        textAlign = TextAlign.Center,
        modifier = modifier
    )
}
