package io.github.stardust.myvodafone.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.stardust.myvodafone.core.security.MultiSessionStore
import io.github.stardust.myvodafone.data.Credentials
import io.github.stardust.myvodafone.data.local.AccountCache
import io.github.stardust.myvodafone.data.local.AlertMemory
import io.github.stardust.myvodafone.data.local.WidgetSnapshot
import io.github.stardust.myvodafone.data.local.WidgetStore
import io.github.stardust.myvodafone.data.local.history.UsageHistoryRepository
import io.github.stardust.myvodafone.data.remote.VodafoneApiClient
import io.github.stardust.myvodafone.data.repository.AccountRepository
import io.github.stardust.myvodafone.data.settings.SettingsRepository
import io.github.stardust.myvodafone.domain.model.AllowanceAlerts
import io.github.stardust.myvodafone.notifications.AllowanceNotifier
import androidx.glance.appwidget.updateAll
import io.github.stardust.myvodafone.widget.AllowanceWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.util.concurrent.TimeUnit

/**
 * Reads every saved line in the background, keeps today's figures in the history, refreshes the
 * widgets, and says the two warnings when they are due.
 *
 * <p>It runs on the constraints the plan asks for, and it never writes to the account: the only calls
 * are the same reads the screens make. A line that fails does not stop the others, and a run where
 * every line failed is retried later rather than treated as done.
 */
class UsageSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        val store = MultiSessionStore.forContext(context)
        val lines = store.load().lines
        if (lines.isEmpty()) return Result.success()

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val repository = AccountRepository(VodafoneApiClient(), scope)
        val cache = AccountCache.forContext(context)
        val history = UsageHistoryRepository.forContext(context)
        val widgets = WidgetStore.forContext(context)
        val memory = AlertMemory.forContext(context)
        val settings = SettingsRepository.forContext(context)
        val notifier = AllowanceNotifier(context)
        notifier.ensureChannel()

        val outcomes = coroutineScope {
            lines.map { line ->
                async {
                    line to repository.refresh(
                        Credentials(line.phone, line.accessToken, line.refreshToken, line.expiresAt)
                    ).await()
                }
            }.awaitAll()
        }

        var failures = 0
        for ((line, outcome) in outcomes) {
            val account = outcome.account
            if (account == null) {
                failures++
                continue
            }
            val renewed = outcome.credentials
            if (renewed != null) {
                store.saveLine(
                    line.copy(
                        accessToken = renewed.accessToken,
                        refreshToken = renewed.refreshToken ?: line.refreshToken,
                        expiresAt = renewed.expiresAt,
                        lineType = account.lineType
                    )
                )
            }
            cache.save(account)
            history.record(line.id, account)
            widgets.save(line.id, WidgetSnapshot.of(line.label, account))
            if (settings.notifications) {
                for (alert in AllowanceAlerts.due(account, line.id, memory.said())) {
                    notifier.post(alert)
                    memory.remember(alert.key)
                }
            }
        }
        AllowanceWidget().updateAll(context)
        return if (failures == lines.size) Result.retry() else Result.success()
    }

    companion object {
        const val INTERVAL_HOURS = 6L
        const val WORK_NAME = "usage-sync"

        /** The six-hourly read, scheduled once and kept across launches. */
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<UsageSyncWorker>(INTERVAL_HOURS, TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .setRequiresBatteryNotLow(true)
                        .build()
                )
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        /** One read now, for the widget's own refresh control. */
        fun refreshNow(context: Context) {
            WorkManager.getInstance(context)
                .enqueue(OneTimeWorkRequestBuilder<UsageSyncWorker>().build())
        }
    }
}
