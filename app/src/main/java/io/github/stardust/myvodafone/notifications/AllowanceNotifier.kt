package io.github.stardust.myvodafone.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import io.github.stardust.myvodafone.MainActivity
import io.github.stardust.myvodafone.R
import io.github.stardust.myvodafone.domain.model.AllowanceAlerts

/**
 * The two warnings the app may post, on its own channel, and only when the person allowed it.
 *
 * <p>Android 13 and later need `POST_NOTIFICATIONS`; without it nothing is posted and nothing else
 * changes. The notification opens the app, and carries no figures beyond the allowance it is about.
 */
class AllowanceNotifier(private val context: Context) {

    fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.alerts_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.alerts_channel_description)
        }
        manager.createNotificationChannel(channel)
    }

    fun allowed(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun post(alert: AllowanceAlerts.Alert) {
        if (!allowed()) return
        ensureChannel()
        val title: String
        val body: String
        when (alert.kind) {
            AllowanceAlerts.Kind.LOW_ALLOWANCE -> {
                title = context.getString(R.string.alert_low_title)
                body = context.getString(
                    R.string.alert_low_body,
                    alert.bucketTitle,
                    alert.remainingText
                )
            }
            AllowanceAlerts.Kind.RENEWAL_SOON -> {
                title = context.getString(R.string.alert_renewal_title)
                body = if (alert.daysToRenewal <= 1) {
                    context.getString(R.string.alert_renewal_body_tomorrow, alert.bucketTitle)
                } else {
                    context.getString(R.string.alert_renewal_body, alert.bucketTitle, alert.daysToRenewal)
                }
            }
        }
        val open = PendingIntent.getActivity(
            context,
            alert.key.hashCode(),
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_allowance)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.notify(alert.key.hashCode(), notification)
    }

    companion object {
        const val CHANNEL_ID = "allowance-alerts"
    }
}
