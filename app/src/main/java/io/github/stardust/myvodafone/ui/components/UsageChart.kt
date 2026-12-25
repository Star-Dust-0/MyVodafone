package io.github.stardust.myvodafone.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.stardust.myvodafone.core.format.DataUnit
import io.github.stardust.myvodafone.core.format.Numbers
import io.github.stardust.myvodafone.core.theme.VfTheme
import io.github.stardust.myvodafone.data.local.history.DailyUsage
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * What the line spent on each of the last days, drawn as bars.
 *
 * <p>The bars run right to left: the oldest day of the week is at the right edge and the newest at
 * the left, which is the direction the rest of the page is read in. Each bar keeps its day
 * underneath, so a gap in the history is a gap and not a made-up figure.
 */
@Composable
fun UsageChart(
    points: List<DailyUsage>,
    unit: DataUnit,
    modifier: Modifier = Modifier
) {
    val bars = VfTheme.colors.accentInk
    val track = VfTheme.colors.soft
    val peak = points.maxOfOrNull { it.amount }?.takeIf { it > 0.0 } ?: 1.0
    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(modifier = Modifier.fillMaxWidth().height(96.dp)) {
            if (points.isEmpty()) return@Canvas
            val gap = size.width * 0.02f
            val slot = (size.width - gap * (points.size - 1)) / points.size
            val barWidth = slot * 0.56f
            for ((index, point) in points.withIndex()) {
                // The page reads right to left, so the oldest day sits at the right edge and the
                // newest at the left, which is the way a week is read here.
                val fromRight = index
                val left = size.width - (fromRight + 1) * slot - fromRight * gap + (slot - barWidth) / 2f
                val height = (point.amount / peak).toFloat().coerceIn(0.02f, 1f) * size.height
                drawRoundRect(
                    color = track,
                    topLeft = Offset(left, 0f),
                    size = Size(barWidth, size.height),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                )
                drawRoundRect(
                    color = bars,
                    topLeft = Offset(left, size.height - height),
                    size = Size(barWidth, height),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        // The row lays its children out right to left, and the bars put the oldest day on the right
        // edge, so the days are given oldest first for the labels to sit under their own bars.
        Row(modifier = Modifier.fillMaxWidth()) {
            for (point in points) {
                Text(
                    text = dayLabel(point.dateIso),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = VfTheme.colors.weak,
                    textAlign = TextAlign.Center
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = "أعلى يوم: " + Numbers.amount(peak, unit),
            style = MaterialTheme.typography.labelSmall,
            color = VfTheme.colors.weak
        )
    }
}

/** The day as a short name, so seven of them fit under the bars. */
private fun dayLabel(dateIso: String): String {
    return try {
        val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateIso)
        SimpleDateFormat("EE", Locale("ar")).format(parsed!!)
    } catch (unreadable: Exception) {
        dateIso.takeLast(2)
    }
}
