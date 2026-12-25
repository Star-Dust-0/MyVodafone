package io.github.stardust.myvodafone.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.stardust.myvodafone.core.theme.VfTheme

/**
 * What the dashboard shows while the first reading is on its way: the shape of the cards, quietly
 * breathing, instead of a spinner on an empty page.
 */
@Composable
fun DashboardShimmer(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val shift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100),
            repeatMode = RepeatMode.Restart
        ),
        label = "shift"
    )
    val base = VfTheme.colors.soft
    val highlight = VfTheme.colors.card
    val brush = Brush.linearGradient(
        colors = listOf(base, highlight, base),
        start = androidx.compose.ui.geometry.Offset(shift * 900f - 450f, 0f),
        end = androidx.compose.ui.geometry.Offset(shift * 900f + 450f, 450f)
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        ShimmerCard(brush) {
            Box(Modifier.size(120.dp).clip(RoundedCornerShape(60.dp)).background(brush))
            Column(Modifier.padding(start = 18.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Bar(brush, 150.dp, 20.dp)
                Bar(brush, 100.dp, 14.dp)
                Bar(brush, 130.dp, 14.dp)
            }
        }
        ShimmerCard(brush) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Bar(brush, 120.dp, 16.dp)
                Bar(brush, 180.dp, 26.dp)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.weight(1f).height(86.dp).clip(RoundedCornerShape(26.dp)).background(brush))
            Box(Modifier.weight(1f).height(86.dp).clip(RoundedCornerShape(26.dp)).background(brush))
        }
    }
}

@Composable
private fun ShimmerCard(brush: Brush, content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = VfTheme.colors.card),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(18.dp)) { content() }
    }
}

@Composable
private fun Bar(brush: Brush, width: androidx.compose.ui.unit.Dp, height: androidx.compose.ui.unit.Dp) {
    Box(
        Modifier
            .size(width, height)
            .clip(RoundedCornerShape(8.dp))
            .background(brush)
    )
}
