package io.github.stardust.myvodafone.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.stardust.myvodafone.core.theme.VfTheme

/** A small filled label: the plan name, a unit, or a state. */
@Composable
fun StatusBadge(
    text: String,
    modifier: Modifier = Modifier,
    background: Color = VfTheme.colors.accentWash,
    contentColor: Color = VfTheme.colors.accentInk
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = contentColor,
        maxLines = 1,
        modifier = modifier
            .background(background, RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    )
}
