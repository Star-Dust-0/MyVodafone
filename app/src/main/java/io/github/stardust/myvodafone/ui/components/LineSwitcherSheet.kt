package io.github.stardust.myvodafone.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.stardust.myvodafone.core.theme.VfTheme
import io.github.stardust.myvodafone.domain.model.SavedLine

/**
 * The quick switch between the lines the app is signed in to: the phone, a data SIM, the router at
 * home. One tap changes which one the screens are reading.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LineSwitcherSheet(
    lines: List<SavedLine>,
    activeId: String?,
    onSelect: (SavedLine) -> Unit,
    onAddLine: () -> Unit,
    onDismiss: () -> Unit
) {
    val state = rememberModalBottomSheetState()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state) {
        Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            Text(
                text = "خطوطك",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp)
            )
            for (line in lines) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelect(line) }
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(line.label, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = line.phone,
                            style = MaterialTheme.typography.bodySmall,
                            color = VfTheme.colors.weak
                        )
                    }
                    if (line.id == activeId) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = "الخط المعروض",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                HorizontalDivider(color = VfTheme.colors.stroke)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onAddLine() }
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "إضافة خط جديد",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 12.dp)
                )
            }
        }
    }
}
