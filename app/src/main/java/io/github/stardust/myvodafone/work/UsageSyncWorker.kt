package io.github.stardust.myvodafone.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.stardust.myvodafone.core.security.MultiSessionStore
import io.github.stardust.myvodafone.data.Credentials
import io.github.stardust.myvodafone.data.LoginError
import io.github.stardust.myvodafone.data.local.AccountCache
import io.github.stardust.myvodafone.data.local.AlertMemory
import io.github.stardust.myvodafone.data.local.WidgetSnapshot
import io.github.stardust.myvodafone.data.local.WidgetStore
import io.github.stardust.myvodafone.data.local.history.UsageHistoryRepository
import io.github.stardust.myvodafone.data.remote.VodafoneApiClient
import io.github.stardust.myvodafone.data.settings.SettingsRepository
import io.github.stardust.myvodafone.domain.model.AllowanceAlerts
import io.github.stardust.myvodafone.notifications.AllowanceNotifier
import androidx.glance.appwidget.updateAll
import io.github.stardust.myvodafone.widget.AllowanceWidget
import java.util.concurrent.TimeUnit

/**
 * Reads every saved line in the background, keeps today's figures in the history, refreshes the
 * widgets, and says the two warnings when they are due.
 *
 * <p>It runs on the constraints the plan asks for, and it never writes to the account: the only calls
 * are the same reads the screens make.
 *
 * <p>v2.1.0 read the lines concurrently through one [AccountRepository], which de-duplicates a second
 * ask into the answer of the first: every line after the first was handed line one's reading, and line
 * one's tokens were written over every other line's entry. Each line is read here on its own, one
 * after another, with its own client and its own cookie jar, and only its own reading is saved under
 * its own key.
 *
 * <p>A line whose session has ended is not a failure to retry: its dead token and its reading go, the
 * number stays saved, and the run carries on with the rest. Only a run where every line failed for a
 * reason that may pass is asked for again.
 */
class UsageSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        val settings = SettingsRepository.forContext(context)
        // The switch in المزيد means something: with the automatic read turned off, only a read the
        // person asked for - the widget's own refresh control - starts one.
        val manual = inputData.getBoolean(KEY_MANUAL, false)
        if (!settings.autoRefresh && !manual) return Result.success()

        val store = MultiSessionStore.forContext(context)
        val lines = store.load().lines
        if (lines.isEmpty()) return Result.success()

        val cache = AccountCache.forContext(context)
        val history = UsageHistoryRepository.forContext(context)
        val widgets = WidgetStore.forContext(context)
        val memory = AlertMemory.forContext(context)
        val notifier = AllowanceNotifier(context)
        notifier.ensureChannel()

        var read = 0
        var transientFailures = 0

        for (line in lines) {
            // Its own client per line: the cookie jar, the token and the cookies the site sets belong
            // to this line, and nothing that belongs to one line can be read with another's session.
            val outcome = VodafoneApiClient().refresh(
                Credentials(line.phone, line.accessToken, line.refreshToken, line.expiresAt)
            )
            val account = outcome.account
            if (account == null) {
                if (outcome.error == LoginError.SESSION_EXPIRED) {
                    // The session is over. Nothing about retrying brings it back, so the line leaves
                    // the store with its reading, and the number stays in the saved index.
                    store.remove(line.id)
                    cache.clear(line.id)
                    widgets.remove(line.id)
                } else {
                    transientFailures++
                }
                continue
            }
            read++
            val renewed = outcome.credentials
            if (renewed != null) {
                // In place: a background read must not change which line the app is showing.
                store.updateLine(
                    line.copy(
                        accessToken = renewed.accessToken,
                        refreshToken = renewed.refreshToken ?: line.refreshToken,
                        expiresAt = renewed.expiresAt,
                        lineType = account.lineType
                    )
                )
            }
            // Each reading is saved under its own line's key, so a run cannot overwrite another line.
            cache.save(line.id, account)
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
        // A run where every line failed for a reason that may pass is worth asking for again; one
        // where a line's session ended is not, and a run that read anything has done its job.
        return if (read == 0 && transientFailures == lines.size) Result.retry() else Result.success()
    }

    companion object {
        const val INTERVAL_HOURS = 6L
        const val WORK_NAME = "usage-sync"

        /** Set when a person asked for this read, so it runs even with the automatic read turned off. */
        const val KEY_MANUAL = "manual"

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

        /** Stops the six-hourly read: what turning the automatic read off means. */
        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }

        /** One read now, for the widget's own refresh control. */
        fun refreshNow(context: Context) {
            WorkManager.getInstance(context)
                .enqueue(
                    OneTimeWorkRequestBuilder<UsageSyncWorker>()
                        .setInputData(Data.Builder().putBoolean(KEY_MANUAL, true).build())
                        .build()
                )
        }
    }
}
