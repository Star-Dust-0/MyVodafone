package io.github.stardust.myvodafone.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import io.github.stardust.myvodafone.core.theme.VfTheme

/** A card: the app's one surface for a group of figures or a group of rows. */
@Composable
fun VfCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = VfTheme.colors.card,
        tonalElevation = 0.dp
    ) {
        Column(content = content)
    }
}

/** The heading above a group of cards. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = VfTheme.colors.weak,
        modifier = modifier.padding(start = 6.dp, end = 6.dp, top = 18.dp, bottom = 8.dp)
    )
}

/** One row inside a card: an icon, a title, an optional line under it and an optional trailing value. */
@Composable
fun ListRow(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: String? = null,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    /** A small dot after the title: something is waiting behind this row, and nothing interrupts. */
    badge: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick == null) Modifier else Modifier.clickable { onClick() })
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBubble(icon)
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 14.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = tint)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = VfTheme.colors.weak
                )
            }
        }
        if (badge) {
            Box(
                modifier = Modifier
                    .padding(start = 8.dp)
                    .size(8.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape)
            )
        }
        if (trailing != null) {
            Text(
                trailing,
                style = MaterialTheme.typography.bodyMedium,
                color = VfTheme.colors.weak,
                modifier = Modifier.padding(start = 10.dp)
            )
        }
    }
}

/** The round quiet square an icon sits in, on cards and in rows. */
@Composable
fun IconBubble(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    tint: Color = VfTheme.colors.weak,
    background: Color = VfTheme.colors.soft,
    size: Int = 40
) {
    Box(
        modifier = modifier
            .size(size.dp)
            .background(background, RoundedCornerShape((size / 2).dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size((size * 0.5f).dp))
    }
}

/** A hairline between rows. */
@Composable
fun RowDivider() {
    HorizontalDivider(color = VfTheme.colors.stroke, thickness = 0.5.dp)
}

/** A row of tags, wrapping onto a second line when they do not fit. */
@Composable
fun TagRow(vararg tags: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (tag in tags) {
            if (tag.isNotBlank()) StatusBadge(tag)
        }
    }
}

/** A small circle standing in for a brand mark. */
@Composable
fun Dot(color: Color, size: Int = 8) {
    Box(
        Modifier
            .size(size.dp)
            .background(color, CircleShape)
    )
}
