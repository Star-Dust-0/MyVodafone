package io.github.stardust.myvodafone

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import io.github.stardust.myvodafone.domain.model.AllowanceAlerts
import io.github.stardust.myvodafone.notifications.AllowanceNotifier
import io.github.stardust.myvodafone.widget.AllowanceWidgetReceiver
import io.github.stardust.myvodafone.work.UsageSyncWorker

/**
 * Debug builds only: the screen test's way in to the background read and the two warnings.
 *
 * <p>A release build only does these on its own schedule, which an emulator run cannot wait for. This
 * receiver exists in the debug source set alone, so nothing test-shaped is in a release APK.
 */
class DemoTriggers : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val notifier = AllowanceNotifier(context)
        val what = intent?.getStringExtra("what")
        Log.i(TAG, "trigger=" + what + " allowed=" + notifier.allowed())
        when (what) {
            "sync" -> UsageSyncWorker.refreshNow(context)
            "widget" -> if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                val manager = AppWidgetManager.getInstance(context)
                val supported = manager.isRequestPinAppWidgetSupported
                val asked = manager.requestPinAppWidget(
                    ComponentName(context, AllowanceWidgetReceiver::class.java),
                    null,
                    null
                )
                Log.i(TAG, "pin supported=" + supported + " asked=" + asked)
            }
            "low" -> notifier.post(
                AllowanceAlerts.Alert(
                    kind = AllowanceAlerts.Kind.LOW_ALLOWANCE,
                    lineId = "demo",
                    key = "demo:low",
                    bucketTitle = "فليكسات",
                    remainingText = "300 فليكس",
                    daysToRenewal = 9
                )
            )
            "renewal" -> notifier.post(
                AllowanceAlerts.Alert(
                    kind = AllowanceAlerts.Kind.RENEWAL_SOON,
                    lineId = "demo",
                    key = "demo:renewal",
                    bucketTitle = "فليكسات",
                    remainingText = "2,815 فليكس",
                    daysToRenewal = 2
                )
            )
        }
    }

    private companion object {
        const val TAG = "DemoTriggers"
    }
}
