package io.github.stardust.myvodafone.ui.screens.more

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.stardust.myvodafone.core.format.PhoneNumbers
import io.github.stardust.myvodafone.core.theme.AppThemeMode
import io.github.stardust.myvodafone.core.theme.VfTheme
import io.github.stardust.myvodafone.domain.model.AccountSnapshot
import io.github.stardust.myvodafone.domain.model.SavedLine
import io.github.stardust.myvodafone.ui.components.IconBubble
import io.github.stardust.myvodafone.ui.components.ListRow
import io.github.stardust.myvodafone.ui.components.RowDivider
import io.github.stardust.myvodafone.ui.components.SectionTitle
import io.github.stardust.myvodafone.ui.components.StatusBadge
import io.github.stardust.myvodafone.ui.components.VfCard

/**
 * The more tab: the lines the app keeps, how the app looks and behaves, and the way out.
 *
 * <p>The appearance is three chips that change the theme where it stands. Nothing here rebuilds the
 * activity, so switching to the dark theme no longer costs the reading or the session.
 */
@Composable
fun MoreScreen(
    account: AccountSnapshot?,
    lines: List<SavedLine>,
    activeId: String?,
    themeMode: AppThemeMode,
    dynamicColor: Boolean,
    autoRefresh: Boolean,
    diagnostics: String,
    version: String,
    /** A newer release is out: a dot on the row, never a dialog nobody asked for. */
    updateBadge: Boolean = false,
    onRefresh: () -> Unit,
    onOpenSite: () -> Unit,
    onNearestStore: () -> Unit,
    onSelectLine: (String) -> Unit,
    onRemoveLine: (String) -> Unit,
    onAddLine: () -> Unit,
    onThemeMode: (AppThemeMode) -> Unit,
    onDynamicColor: (Boolean) -> Unit,
    onAutoRefresh: (Boolean) -> Unit,
    notifications: Boolean,
    onNotifications: (Boolean) -> Unit,
    onPinWidget: (() -> Unit)? = null,
    onPrivacy: () -> Unit,
    onAbout: () -> Unit,
    onCheckUpdate: () -> Unit,
    onSignOut: () -> Unit,
    insets: PaddingValues = PaddingValues(0.dp)
) {
    val context = LocalContext.current
    var confirmingSignOut by remember { mutableStateOf(false) }
    // A line's delete is a tap away from a thumb resting on the row, so it asks first.
    var confirmingRemoval by remember { mutableStateOf<SavedLine?>(null) }
    // The diagnostics card is long and only interesting when something went wrong: the row opens it.
    var showDiagnostics by remember { mutableStateOf(false) }
    val removing = confirmingRemoval
    if (removing != null) {
        AlertDialog(
            onDismissRequest = { confirmingRemoval = null },
            title = { Text("حذف الخط؟") },
            text = {
                Text(
                    (removing.label.ifBlank { PhoneNumbers.format(removing.phone) }) +
                        " هيتشال من التطبيق، وجلسته هتتقفل."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmingRemoval = null
                    onRemoveLine(removing.id)
                }) { Text("حذف") }
            },
            dismissButton = {
                TextButton(onClick = { confirmingRemoval = null }) { Text("إلغاء") }
            }
        )
    }
    if (confirmingSignOut) {
        AlertDialog(
            onDismissRequest = { confirmingSignOut = false },
            title = { Text("تسجيل الخروج") },
            text = { Text("هل تريد تسجيل الخروج؟ هتحتاج تدخل رقمك وكلمة المرور تاني.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmingSignOut = false
                    onSignOut()
                }) { Text("تسجيل الخروج") }
            },
            dismissButton = {
                TextButton(onClick = { confirmingSignOut = false }) { Text("إلغاء") }
            }
        )
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp,
            top = insets.calculateTopPadding() + 8.dp,
            bottom = insets.calculateBottomPadding() + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { AccountCard(account, lines.firstOrNull { it.id == activeId }) }
        item { SectionTitle("خطوطك") }
        item {
            VfCard {
                for ((index, line) in lines.withIndex()) {
                    if (index > 0) RowDivider()
                    LineRow(
                        line = line,
                        active = line.id == activeId,
                        onSelect = { onSelectLine(line.id) },
                        onCopy = { copyNumber(context, line.phone) },
                        onRemove = { confirmingRemoval = line }
                    )
                }
                if (lines.isNotEmpty()) RowDivider()
                ListRow(Icons.Filled.Add, "إضافة خط جديد", onClick = onAddLine)
            }
        }
        item { SectionTitle("إدارة الحساب") }
        item {
            VfCard {
                ListRow(Icons.Filled.Refresh, "تحديث البيانات الآن", onClick = onRefresh)
                RowDivider()
                ListRow(Icons.AutoMirrored.Filled.OpenInNew, "فتح حسابي على موقع ڤودافون", onClick = onOpenSite)
                RowDivider()
                ListRow(Icons.Filled.Store, "أقرب فرع ڤودافون", onClick = onNearestStore)
            }
        }
        item { SectionTitle("مظهر التطبيق") }
        item {
            VfCard {
                Column(Modifier.padding(16.dp)) {
                    Text("المظهر", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeChip("حسب النظام", themeMode == AppThemeMode.SYSTEM) { onThemeMode(AppThemeMode.SYSTEM) }
                        ThemeChip("فاتح", themeMode == AppThemeMode.LIGHT) { onThemeMode(AppThemeMode.LIGHT) }
                        ThemeChip("غامق", themeMode == AppThemeMode.DARK) { onThemeMode(AppThemeMode.DARK) }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("ألوان النظام", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "استخدام ألوان الشاشة الرئيسية بدل ألوان ڤودافون",
                                style = MaterialTheme.typography.labelSmall,
                                color = VfTheme.colors.weak
                            )
                        }
                        Switch(checked = dynamicColor, onCheckedChange = onDynamicColor)
                    }
                }
            }
        }
        item { SectionTitle("التحديث والتنبيهات") }
        item {
            VfCard {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("تحديث تلقائي", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "قراءة البيانات من غير ما تفتحها بنفسك",
                            style = MaterialTheme.typography.labelSmall,
                            color = VfTheme.colors.weak
                        )
                    }
                    Switch(checked = autoRefresh, onCheckedChange = onAutoRefresh)
                }
                RowDivider()
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("تنبيهات الباقة", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "تنبيه قبل ما الباقة تخلص وقبل التجديد",
                            style = MaterialTheme.typography.labelSmall,
                            color = VfTheme.colors.weak
                        )
                    }
                    Switch(checked = notifications, onCheckedChange = onNotifications)
                }
            }
        }
        if (onPinWidget != null) {
            item { SectionTitle("ويدجت الباقة") }
            item {
                VfCard {
                    ListRow(
                        Icons.Filled.Widgets,
                        "تثبيت ويدجت الباقة",
                        subtitle = "بيانات تجريبية، من غير تسجيل دخول",
                        onClick = onPinWidget
                    )
                }
            }
        }
        item { SectionTitle("التطبيق") }
        item {
            VfCard {
                ListRow(Icons.Filled.Shield, "المساعدة والخصوصية", onClick = onPrivacy)
                RowDivider()
                ListRow(Icons.Filled.Star, "عن التطبيق والإصدار", trailing = version, onClick = onAbout)
                RowDivider()
                ListRow(
                    Icons.Filled.SystemUpdate,
                    "تحديث التطبيق",
                    subtitle = if (updateBadge) "تحديث جديد متاح" else "التحقق من وجود إصدار جديد",
                    badge = updateBadge,
                    onClick = onCheckUpdate
                )
                if (diagnostics.isNotBlank()) {
                    RowDivider()
                    ListRow(
                        Icons.Filled.Info,
                        "تشخيص آخر اتصال",
                        subtitle = if (showDiagnostics) "اضغط للإخفاء" else "اضغط للعرض",
                        onClick = { showDiagnostics = !showDiagnostics }
                    )
                }
                RowDivider()
                ListRow(
                    Icons.Filled.Delete,
                    "تسجيل الخروج",
                    tint = MaterialTheme.colorScheme.primary,
                    onClick = { confirmingSignOut = true }
                )
            }
        }
        if (diagnostics.isNotBlank() && showDiagnostics) {
            item {
                VfCard {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "تشخيص آخر اتصال",
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f)
                            )
                            // The card is the one place the redacted shape of the payload can leave the
                            // app, so the copy is next to it instead of a long-press nobody finds.
                            TextButton(onClick = { copyDiagnostics(context, diagnostics) }) {
                                Text("نسخ التشخيص")
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        // Selectable, so the redacted shape of the payload can be copied out whole
                        // instead of being read off the screen and typed again.
                        SelectionContainer {
                            Text(
                                text = diagnostics,
                                style = MaterialTheme.typography.labelSmall,
                                color = VfTheme.colors.weak
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountCard(account: AccountSnapshot?, line: SavedLine?) {
    VfCard {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconBubble(Icons.Filled.Person, size = 46)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp)
            ) {
                Text(
                    text = line?.label ?: "حسابي",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = PhoneNumbers.format(account?.phone ?: line?.phone),
                    style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Ltr),
                    color = VfTheme.colors.weak
                )
            }
            if (account != null && account.planName.isNotBlank()) StatusBadge(account.planName)
        }
    }
}

@Composable
private fun LineRow(
    line: SavedLine,
    active: Boolean,
    onSelect: () -> Unit,
    onCopy: () -> Unit,
    onRemove: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(line.label, style = MaterialTheme.typography.titleMedium)
                if (active) {
                    Spacer(Modifier.width(8.dp))
                    StatusBadge("المعروض")
                }
            }
            Spacer(Modifier.height(3.dp))
            Text(
                PhoneNumbers.format(line.phone),
                style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Ltr),
                color = VfTheme.colors.weak
            )
        }
        if (!active) {
            TextButton(onClick = onSelect) { Text("عرض") }
        }
        IconButton(onClick = onCopy) {
            Icon(Icons.Filled.ContentCopy, contentDescription = "نسخ الرقم", tint = VfTheme.colors.weak)
        }
        IconButton(onClick = onRemove) {
            Icon(Icons.Filled.Delete, contentDescription = "حذف الخط", tint = VfTheme.colors.weak)
        }
    }
}

@Composable
private fun ThemeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(selected = selected, onClick = onClick, label = { Text(label) })
}

private fun copyNumber(context: Context, phone: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("رقم الخط", phone))
}

private fun copyDiagnostics(context: Context, diagnostics: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("تشخيص آخر اتصال", diagnostics))
}
