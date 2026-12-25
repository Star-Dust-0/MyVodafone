package io.github.stardust.myvodafone.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.os.Build

/**
 * Asks the launcher to put the allowance widget on the home screen.
 *
 * <p>Pinning is the launcher's own flow: it asks the person to confirm, then opens the widget's line
 * picker, and the widget is placed. It needs a launcher that supports pinning (Android 8 and later
 * with the standard launcher), and it is asked from an activity that is in front, which is why the
 * control that calls this lives on a screen rather than at launch.
 */
object WidgetPin {
    fun request(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val manager = AppWidgetManager.getInstance(context) ?: return false
        if (!manager.isRequestPinAppWidgetSupported) return false
        return manager.requestPinAppWidget(
            ComponentName(context, AllowanceWidgetReceiver::class.java),
            null,
            null
        )
    }

    fun supported(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val manager = AppWidgetManager.getInstance(context) ?: return false
        return manager.isRequestPinAppWidgetSupported
    }
}
