package io.github.stardust.myvodafone.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import io.github.stardust.myvodafone.work.UsageSyncWorker

/** The widget's own refresh control: one read, in the background, then the widget redraws. */
class RefreshWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        UsageSyncWorker.refreshNow(context)
        AllowanceWidget().update(context, glanceId)
    }
}
