package io.github.stardust.myvodafone

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.util.Log
import io.github.stardust.myvodafone.domain.model.AllowanceAlerts
import io.github.stardust.myvodafone.notifications.AllowanceNotifier
import io.github.stardust.myvodafone.widget.AllowanceWidgetReceiver
import io.github.stardust.myvodafone.work.UsageSyncWorker

/**
 * Debug builds only: the screen test's way in to the background read and the two warnings.
 *
 * <p>A release build only does these on its own schedule, which an emulator run cannot wait for. The
 * trigger arrives as an extra on the launch intent, because the activity is the one component the
 * test is already talking to; nothing test-shaped is in a release APK.
 */
object DemoTriggers {

    private const val TAG = "DemoTriggers"

    fun fire(context: Context, what: String?) {
        val notifier = AllowanceNotifier(context)
        Log.i(TAG, "trigger=" + what + " allowed=" + notifier.allowed())
        for (one in what.orEmpty().split(",")) {
            when (one.trim()) {
                "sync" -> UsageSyncWorker.refreshNow(context)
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
            }
        }
    }
}
