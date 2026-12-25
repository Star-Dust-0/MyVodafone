package io.github.stardust.myvodafone.ui.screens.plan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.stardust.myvodafone.core.format.DataUnit
import io.github.stardust.myvodafone.core.format.Numbers
import io.github.stardust.myvodafone.core.theme.VfTheme
import io.github.stardust.myvodafone.data.local.history.DailyUsage
import io.github.stardust.myvodafone.domain.model.AccountSnapshot
import io.github.stardust.myvodafone.domain.model.ConsumptionCounter
import io.github.stardust.myvodafone.domain.model.QuotaBucket
import io.github.stardust.myvodafone.ui.components.AnimatedRtlProgressBar
import io.github.stardust.myvodafone.ui.components.ListRow
import io.github.stardust.myvodafone.ui.components.RowDivider
import io.github.stardust.myvodafone.ui.components.SectionTitle
import io.github.stardust.myvodafone.ui.components.StatusBadge
import io.github.stardust.myvodafone.ui.components.UsageChart
import io.github.stardust.myvodafone.ui.components.VfCard

/**
 * The plan tab: every allowance the line really has, then what has been spent out of the bundles.
 *
 * <p>An allowance gets a card with a bar, because there is a quota to draw. A counter gets a line of
 * text and no bar, because there is nothing to draw: v1.0.4 showed those as "0 من 111" with a full
 * bar, which said the opposite of what the plan tab said a screen earlier.
 */
@Composable
fun PlanScreen(
    account: AccountSnapshot,
    onManagePlan: () -> Unit,
    insets: PaddingValues = PaddingValues(0.dp),
    history: List<DailyUsage> = emptyList(),
    average: Double? = null,
    unit: DataUnit? = null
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
        if (account.quotaBuckets.isEmpty() && account.counters.isEmpty()) {
            item {
                VfCard {
                    Column(Modifier.padding(18.dp)) {
                        Text("لا توجد باقة نشطة حالياً", style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "الحساب ده عليه رصيد بس، ومفيش باقة مسجّلة عليه.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = VfTheme.colors.weak
                        )
                    }
                }
            }
        }
        if (account.quotaBuckets.isNotEmpty()) {
            item { SectionTitle("باقاتك النشطة") }
            items(account.quotaBuckets) { bucket ->
                AllowanceCard(bucket)
            }
        }
        if (history.isNotEmpty() && unit != null) {
            item { SectionTitle("استهلاكك آخر ٧ أيام") }
            item { UsageHistoryCard(history, average, unit) }
        }
        if (account.counters.isNotEmpty()) {
            item { SectionTitle("تفصيل الاستهلاك") }
            item {
                VfCard {
                    for ((index, counter) in account.counters.withIndex()) {
                        if (index > 0) RowDivider()
                        CounterRow(counter)
                    }
                }
            }
        }
        item { SectionTitle("نظام الحساب") }
        item {
            VfCard {
                ListRow(Icons.Filled.Info, "نظام الحساب", trailing = account.planName)
                if (account.balance.isNotBlank()) {
                    RowDivider()
                    ListRow(
                        Icons.Filled.AccountBalanceWallet,
                        "الرصيد",
                        trailing = account.balance + " " + account.currency.ifBlank { "جنيه" }
                    )
                }
            }
        }
        item {
            FilledTonalButton(onClick = onManagePlan, modifier = Modifier.fillMaxWidth()) {
                Text("إدارة الباقة على موقع ڤودافون")
            }
        }
    }
}

/** The last week of readings as bars, with the daily average the forecast is built on. */
@Composable
private fun UsageHistoryCard(points: List<DailyUsage>, average: Double?, unit: DataUnit) {
    VfCard {
        Column(Modifier.padding(18.dp)) {
            Text(
                text = if (average == null) "لسه بنجمع أرقام الأيام اللي فاتت"
                else "بتستهلك " + Numbers.amount(average, unit) + " في اليوم في المتوسط",
                style = MaterialTheme.typography.titleSmall
            )
            Spacer(Modifier.height(14.dp))
            UsageChart(points = points, unit = unit)
        }
    }
}

@Composable
private fun AllowanceCard(bucket: QuotaBucket) {
    VfCard {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = bucket.titleAr,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                StatusBadge(bucket.unitLabel)
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = bucket.remainingText(),
                style = MaterialTheme.typography.displaySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (bucket.negative()) "الاستهلاك أكتر من المتاح" else "من " + bucket.totalText(),
                style = MaterialTheme.typography.bodySmall,
                color = VfTheme.colors.weak
            )
            Spacer(Modifier.height(14.dp))
            AnimatedRtlProgressBar(
                fraction = bucket.progress(),
                contentDescription = bucket.remainingText() + " من " + bucket.totalText()
            )
            if (bucket.renewalDate.isNotBlank()) {
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "التجديد بعد " + bucket.daysToRenewal + " يوم",
                        style = MaterialTheme.typography.bodySmall,
                        color = VfTheme.colors.weak,
                        modifier = Modifier.weight(1f)
                    )
                    Text(bucket.renewalDate, style = MaterialTheme.typography.titleSmall)
                }
            }
        }
    }
}

@Composable
private fun CounterRow(counter: ConsumptionCounter) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 13.dp)) {
        Text(counter.titleAr, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(3.dp))
        Text(
            text = counter.usedText(),
            style = MaterialTheme.typography.bodyMedium,
            color = VfTheme.colors.weak
        )
    }
}
