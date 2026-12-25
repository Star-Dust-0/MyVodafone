package io.github.stardust.myvodafone.ui.screens.services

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
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.stardust.myvodafone.core.theme.VfTheme
import io.github.stardust.myvodafone.data.parser.ServiceGrouper
import io.github.stardust.myvodafone.domain.model.AccountSnapshot
import io.github.stardust.myvodafone.domain.model.ServiceGroup
import io.github.stardust.myvodafone.ui.components.ListRow
import io.github.stardust.myvodafone.ui.components.RowDivider
import io.github.stardust.myvodafone.ui.components.SectionTitle
import io.github.stardust.myvodafone.ui.components.StatusBadge
import io.github.stardust.myvodafone.ui.components.VfCard

/**
 * The services tab: the line's services grouped the way the site groups them, then the actions that
 * happen on the site itself.
 *
 * <p>Everything here comes from the live reading, grouped by the same rule the plan tab uses, so the
 * two tabs cannot disagree. Nothing is listed that the report did not carry: the old build printed
 * "شريحة بيانات غير متاحة" on a real data SIM, which is exactly the kind of claim a reading cannot
 * support.
 */
@Composable
fun ServicesScreen(
    account: AccountSnapshot,
    onCharge: () -> Unit,
    onTransfer: () -> Unit,
    onNearestStore: () -> Unit,
    onFamilySharing: () -> Unit,
    insets: PaddingValues = PaddingValues(0.dp)
) {
    val groups = ServiceGrouper.groups(account)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp,
            top = insets.calculateTopPadding() + 8.dp,
            bottom = insets.calculateBottomPadding() + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { SectionTitle("خدمات خطك") }
        if (groups.isEmpty()) {
            item {
                VfCard {
                    Column(Modifier.padding(18.dp)) {
                        Text("مفيش خدمات مسجّلة على الخط ده", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "الموقع مردّش بأي باقة أو رصيد للخط ده لحد دلوقتي.",
                            style = MaterialTheme.typography.bodySmall,
                            color = VfTheme.colors.weak
                        )
                    }
                }
            }
        }
        items(groups) { group -> GroupCard(group) }
        if (account.balance.isNotBlank()) {
            item {
                VfCard {
                    ListRow(
                        Icons.Filled.AccountBalanceWallet,
                        "رصيد الشحن",
                        trailing = account.balance + " " + account.currency.ifBlank { "جنيه" }
                    )
                }
            }
        }
        item { SectionTitle("على موقع ڤودافون") }
        item {
            VfCard {
                ListRow(Icons.Filled.CreditCard, "شحن الرصيد", subtitle = "ببطاقة أو بكارت شحن، جوه التطبيق", onClick = onCharge)
                RowDivider()
                ListRow(Icons.Filled.SwapVert, "تحويل الرصيد", subtitle = "لحد 50 جنيه في المرة، بتكلفة 2% بحد أدني 0.20 جنيه", onClick = onTransfer)
                RowDivider()
                ListRow(Icons.Filled.Store, "محدد الفروع", subtitle = "على الموقع", onClick = onNearestStore)
                RowDivider()
                ListRow(Icons.Filled.Group, "مشاركة العائلة", subtitle = "على الموقع", onClick = onFamilySharing)
            }
        }
    }
}

@Composable
private fun GroupCard(group: ServiceGroup) {
    VfCard {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(group.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        }
        for (bucket in group.buckets) {
            RowDivider()
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = bucket.titleAr,
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(Modifier.padding(3.dp))
                        // Named, so a remaining figure here is never read as consumption.
                        StatusBadge("المتبقي")
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = if (bucket.negative()) "الاستهلاك أكتر من المتاح" else "من " + bucket.totalText(),
                        style = MaterialTheme.typography.labelSmall,
                        color = VfTheme.colors.weak
                    )
                }
                Text(
                    text = bucket.remainingText(),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (bucket.negative()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                )
            }
        }
        for (counter in group.counters) {
            RowDivider()
            Text(
                text = counter.usedText(),
                style = MaterialTheme.typography.bodyMedium,
                color = VfTheme.colors.weak,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 11.dp)
            )
        }
    }
}
