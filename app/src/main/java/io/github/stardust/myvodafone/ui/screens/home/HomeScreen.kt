package io.github.stardust.myvodafone.ui.screens.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.stardust.myvodafone.core.format.PhoneNumbers
import io.github.stardust.myvodafone.core.format.RelativeTime
import io.github.stardust.myvodafone.core.theme.VfTheme
import io.github.stardust.myvodafone.domain.model.AccountSnapshot
import io.github.stardust.myvodafone.domain.model.AllowanceForecast
import io.github.stardust.myvodafone.domain.model.QuotaBucket
import io.github.stardust.myvodafone.ui.components.AnimatedRtlProgressBar
import io.github.stardust.myvodafone.ui.components.CircularUsageGauge
import io.github.stardust.myvodafone.ui.components.GaugePercent
import io.github.stardust.myvodafone.ui.components.IconBubble
import io.github.stardust.myvodafone.ui.components.RowDivider
import io.github.stardust.myvodafone.ui.components.SectionTitle
import io.github.stardust.myvodafone.ui.components.StatusBadge
import io.github.stardust.myvodafone.ui.components.VfCard

/**
 * The home screen: which line this is, what is left of it, the balance, and the four things people
 * open the app to do.
 *
 * <p>One header carries the line, the plan badge and the last-updated stamp, so the same facts are
 * not repeated on three cards. The hero card leads with the allowance that matters for this kind of
 * line, and says how long it will last at the rate it is going.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    account: AccountSnapshot,
    lineLabel: String,
    busy: Boolean,
    linesCount: Int,
    onRefresh: () -> Unit,
    onSwitchLine: () -> Unit,
    onManagePlan: () -> Unit,
    onCharge: () -> Unit,
    onTransfer: () -> Unit,
    onNearestStore: () -> Unit,
    onOpenSite: () -> Unit,
    insets: PaddingValues = PaddingValues(0.dp)
) {
    val primary = account.primaryBucket()
    PullToRefreshBox(
        isRefreshing = busy,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp,
                top = insets.calculateTopPadding() + 8.dp,
                bottom = insets.calculateBottomPadding() + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Header(account, lineLabel, linesCount, busy, onRefresh, onSwitchLine) }
            item {
                if (primary == null) {
                    NoAllowanceCard(account)
                } else {
                    HeroCard(primary, onManagePlan)
                }
            }
            item { BalanceCard(account, onCharge) }
            item { SectionTitle("أهم الخدمات") }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Shortcut("تحديث البيانات", Icons.Filled.Refresh, Modifier.weight(1f), onRefresh)
                    Shortcut("تحويل الرصيد", Icons.Filled.SwapVert, Modifier.weight(1f), onTransfer)
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Shortcut("محدد الفروع", Icons.Filled.Store, Modifier.weight(1f), onNearestStore)
                    Shortcut("موقع ڤودافون", Icons.AutoMirrored.Filled.OpenInNew, Modifier.weight(1f), onOpenSite)
                }
            }
        }
    }
}

@Composable
private fun Header(
    account: AccountSnapshot,
    lineLabel: String,
    linesCount: Int,
    busy: Boolean,
    onRefresh: () -> Unit,
    onSwitchLine: () -> Unit
) {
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = lineLabel,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.width(8.dp))
                    // The plan badge appears once, here, and nowhere else on the screen.
                    StatusBadge(account.planName.ifBlank { "بدون باقة" })
                }
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = PhoneNumbers.format(account.phone),
                        style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Ltr),
                        color = VfTheme.colors.weak
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "آخر تحديث: " + RelativeTime.since(account.readAtMillis),
                        style = MaterialTheme.typography.labelSmall,
                        color = VfTheme.colors.weak
                    )
                }
            }
            if (linesCount > 1) {
                TextButton(onClick = onSwitchLine) { Text("الخطوط") }
            }
            IconButton(onClick = onRefresh, enabled = !busy) {
                if (busy) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Filled.Refresh, contentDescription = "تحديث")
                }
            }
        }
    }
}

@Composable
private fun HeroCard(bucket: QuotaBucket, onManagePlan: () -> Unit) {
    VfCard {
        Column(Modifier.padding(18.dp)) {
            Text("الباقة الحالية", style = MaterialTheme.typography.titleSmall, color = VfTheme.colors.weak)
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularUsageGauge(
                    fraction = bucket.progress(),
                    diameter = 136,
                    strokeWidth = 11,
                    contentDescription = bucket.remainingText() + " من " + bucket.totalText()
                ) {
                    // The number alone inside the ring; the unit reads next to it, so a long figure
                    // cannot run out over the stroke.
                    Text(
                        text = io.github.stardust.myvodafone.core.format.Numbers.whole(bucket.remaining),
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = bucket.unitLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = VfTheme.colors.weak,
                        maxLines = 1
                    )
                    GaugePercent(bucket.progress())
                }
                Column(Modifier.padding(start = 18.dp)) {
                    Text(
                        text = bucket.titleAr,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (bucket.negative()) "الاستهلاك أكتر من المتاح" else "من " + bucket.totalText(),
                        style = MaterialTheme.typography.bodySmall,
                        color = VfTheme.colors.weak
                    )
                    Spacer(Modifier.height(8.dp))
                    AllowanceForecast.sentence(bucket)?.let { sentence ->
                        Text(
                            text = sentence,
                            style = MaterialTheme.typography.bodySmall,
                            color = VfTheme.colors.weak
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            if (bucket.renewalDate.isBlank()) {
                Text(
                    "تاريخ التجديد مش ظاهر على حسابك",
                    style = MaterialTheme.typography.bodySmall,
                    color = VfTheme.colors.weak
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = bucket.daysToRenewal.toString() + " يوم على التجديد",
                        style = MaterialTheme.typography.bodySmall,
                        color = VfTheme.colors.weak,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = bucket.renewalDate,
                        style = MaterialTheme.typography.titleSmall
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            AnimatedRtlProgressBar(
                fraction = bucket.progress(),
                contentDescription = bucket.remainingText() + " من " + bucket.totalText()
            )
            Spacer(Modifier.height(16.dp))
            FilledTonalButton(onClick = onManagePlan, modifier = Modifier.fillMaxWidth()) {
                Text("إدارة الباقة")
            }
        }
    }
}

@Composable
private fun NoAllowanceCard(account: AccountSnapshot) {
    VfCard {
        Column(Modifier.padding(18.dp)) {
            Text("الباقة الحالية", style = MaterialTheme.typography.titleSmall, color = VfTheme.colors.weak)
            Spacer(Modifier.height(10.dp))
            Text("لا توجد باقة نشطة حالياً", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(6.dp))
            Text(
                text = "الحساب ده عليه رصيد بس، ومفيش باقة مسجّلة على الموقع.",
                style = MaterialTheme.typography.bodyMedium,
                color = VfTheme.colors.weak
            )
        }
    }
}

@Composable
private fun BalanceCard(account: AccountSnapshot, onCharge: () -> Unit) {
    VfCard {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("رصيدي", style = MaterialTheme.typography.bodyMedium, color = VfTheme.colors.weak)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = account.balance.ifBlank { "—" },
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = account.currency.ifBlank { "جنيه" },
                        style = MaterialTheme.typography.bodySmall,
                        color = VfTheme.colors.weak,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
            }
            FilledTonalButton(onClick = onCharge) { Text("شحن") }
        }
    }
}

@Composable
private fun Shortcut(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier, onClick: () -> Unit) {
    VfCard(modifier = modifier.clickable(onClick = onClick)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            IconBubble(icon, tint = MaterialTheme.colorScheme.primary, background = VfTheme.colors.accentWash, size = 42)
            Spacer(Modifier.height(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}
