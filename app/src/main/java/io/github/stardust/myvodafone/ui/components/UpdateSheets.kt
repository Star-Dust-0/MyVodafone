package io.github.stardust.myvodafone.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import io.github.stardust.myvodafone.R
import io.github.stardust.myvodafone.core.theme.VfTheme
import io.github.stardust.myvodafone.core.update.InstallLaunchResult
import io.github.stardust.myvodafone.core.update.UpdateState
import java.util.Locale

/**
 * Checking for, downloading and installing a new build of this app, in one sheet that always says
 * which of those it is doing: a spinner while the release API is asked, the notes when there is
 * something newer, a live bar while the APK comes down, and the hand-off to Android's installer.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateSheet(
    state: UpdateState,
    onCheck: () -> Unit,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstall: () -> InstallLaunchResult,
    onOpenReleases: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState()
    var permissionNeeded by remember { mutableStateOf(false) }
    // Opening the sheet is the request to look: an idle sheet asks once and then shows the answer.
    LaunchedEffect(Unit) { if (state is UpdateState.Idle) onCheck() }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 22.dp, end = 22.dp, bottom = 22.dp)
        ) {
            Text("تحديث التطبيق", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(16.dp))
            when (state) {
                is UpdateState.Idle, is UpdateState.Checking -> Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "جاري التحقق من التحديثات...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = VfTheme.colors.weak
                    )
                }

                is UpdateState.UpToDate -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = VfTheme.colors.healthy,
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                "أنت على أحدث إصدار",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                "الإصدار الحالي v${state.currentVersion}",
                                style = MaterialTheme.typography.bodySmall,
                                color = VfTheme.colors.weak
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = onCheck, modifier = Modifier.fillMaxWidth()) {
                        Text("فحص مرة أخرى")
                    }
                }

                is UpdateState.Available -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        VersionPill("v${state.currentVersion} → v${state.latestVersion}")
                        if (state.apkSizeBytes > 0) {
                            Spacer(Modifier.width(10.dp))
                            Text(
                                megabytes(state.apkSizeBytes),
                                style = MaterialTheme.typography.bodySmall,
                                color = VfTheme.colors.weak
                            )
                        }
                    }
                    if (state.releaseNotes.isNotBlank()) {
                        Spacer(Modifier.height(14.dp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 190.dp)
                                .clip(MaterialTheme.shapes.medium)
                                .background(VfTheme.colors.soft)
                                .padding(14.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            Text(
                                state.releaseNotes,
                                style = MaterialTheme.typography.bodySmall,
                                color = VfTheme.colors.weak
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = onDownload, modifier = Modifier.fillMaxWidth()) {
                        Text("تحميل وتثبيت")
                    }
                    TextButton(onClick = onOpenReleases, modifier = Modifier.fillMaxWidth()) {
                        Text("عرض على GitHub")
                    }
                }

                is UpdateState.Downloading -> {
                    Text(
                        "بينزل التحديث...",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(12.dp))
                    val progress = state.progress
                    if (progress == null) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(
                            progress = { progress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        megabytes(state.downloadedBytes) + " من " + megabytes(state.totalBytes),
                        style = MaterialTheme.typography.bodySmall,
                        color = VfTheme.colors.weak
                    )
                    Spacer(Modifier.height(16.dp))
                    TextButton(onClick = onCancelDownload, modifier = Modifier.fillMaxWidth()) {
                        Text("إلغاء التحميل")
                    }
                }

                is UpdateState.ReadyToInstall -> {
                    Text("التحديث جاهز للتثبيت", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "الإصدار الجديد v${state.latestVersion}. التطبيق هيتقفل ويتثبّت مكان القديم، وبياناتك وخطوطك بتفضل زي ما هي.",
                        style = MaterialTheme.typography.bodySmall,
                        color = VfTheme.colors.weak
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = { permissionNeeded = onInstall() == InstallLaunchResult.PermissionRequired },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("تثبيت الآن")
                    }
                    if (permissionNeeded) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "فعّل السماح بتثبيت التطبيقات من هذا المصدر ثم ارجع واضغط تثبيت.",
                            style = MaterialTheme.typography.bodySmall,
                            color = VfTheme.colors.warning
                        )
                    }
                }

                is UpdateState.Error -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .background(VfTheme.colors.soft)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            Icons.Filled.ErrorOutline,
                            contentDescription = null,
                            tint = VfTheme.colors.danger,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            state.message,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = onCheck, modifier = Modifier.fillMaxWidth()) {
                        Text("إعادة المحاولة")
                    }
                    TextButton(onClick = onOpenReleases, modifier = Modifier.fillMaxWidth()) {
                        Text("فتح صفحة الإصدارات على GitHub")
                    }
                }
            }
        }
    }
}

/**
 * What this app is, where it comes from, and the way to its own updates. It replaces the plain
 * about dialog: the version, the two pages that answer "what does it do with my data", and the one
 * button that actually updates the app.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutSheet(
    version: String,
    onCheckUpdates: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenGitHub: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 22.dp, end = 22.dp, bottom = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(R.drawable.ic_vodafone_logo),
                contentDescription = "Vodafone",
                modifier = Modifier.size(64.dp)
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "My Vodafone",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            VersionPill("v$version")
            Spacer(Modifier.height(14.dp))
            Text(
                "تطبيق غير رسمي بيقرا بيانات خطك من موقع ڤودافون مصر ويعرضها في مكان واحد. مش تابع " +
                    "لڤودافون ومش بديل عن موقعها، والجلسات بتتخزّن مشفّرة على الجهاز بس.",
                style = MaterialTheme.typography.bodyMedium,
                color = VfTheme.colors.weak,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(18.dp))
            Button(onClick = onCheckUpdates, modifier = Modifier.fillMaxWidth()) {
                Text("التحقق من التحديثات")
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                TextButton(onClick = onOpenPrivacy) { Text("المساعدة والخصوصية") }
                TextButton(onClick = onOpenGitHub) { Text("مستودع GitHub") }
            }
        }
    }
}

/** The small rounded tag that carries one version, or a move from one version to another. */
@Composable
private fun VersionPill(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(
            textDirection = TextDirection.Ltr,
            fontWeight = FontWeight.SemiBold
        ),
        color = VfTheme.colors.accentInk,
        modifier = Modifier
            .clip(CircleShape)
            .background(VfTheme.colors.accentWash)
            .padding(horizontal = 12.dp, vertical = 5.dp)
    )
}

/** A size in megabytes, the way a download is usually read. */
private fun megabytes(bytes: Long): String =
    String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
