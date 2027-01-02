package io.github.stardust.myvodafone.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import androidx.datastore.preferences.core.Preferences
import io.github.stardust.myvodafone.MainActivity
import io.github.stardust.myvodafone.core.format.Clock
import io.github.stardust.myvodafone.core.security.MultiSessionStore
import io.github.stardust.myvodafone.data.local.WidgetSnapshot
import io.github.stardust.myvodafone.data.local.WidgetStore

/**
 * The allowance on the home screen: the line's own figures, in a small and a medium size.
 *
 * <p>Each widget remembers which line it shows, so a phone line and a data SIM can sit side by side.
 * The medium size adds the balance, when it was last read, and a control that reads it again.
 */
class AllowanceWidget : GlanceAppWidget() {

    override val stateDefinition = PreferencesGlanceStateDefinition

    override val sizeMode: SizeMode = SizeMode.Responsive(setOf(SMALL, MEDIUM))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val store = WidgetStore.forContext(context)
        val fallback = MultiSessionStore.forContext(context).load().activeLineId
        provideContent {
            val chosen = currentState<Preferences>()[LINE_KEY] ?: fallback
            val snapshot = store.snapshot(chosen)
            val medium = LocalSize.current.width >= MEDIUM.width
            WidgetBody(snapshot, medium)
        }
    }

    @Composable
    private fun WidgetBody(snapshot: WidgetSnapshot?, medium: Boolean) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(ColorProvider(Color(0xFFF7F3F2)))
                .padding(12.dp)
                .clickable(actionStartActivity<MainActivity>()),
            verticalAlignment = Alignment.Top
        ) {
            if (snapshot == null) {
                Text(
                    text = "سجّل دخولك من التطبيق لعرض باقتك",
                    style = TextStyle(color = ColorProvider(VfRed), fontSize = 14.sp, fontWeight = FontWeight.Medium)
                )
                return@Column
            }
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = snapshot.label,
                    style = TextStyle(color = ColorProvider(VfRed), fontSize = 13.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1
                )
                Spacer(GlanceModifier.width(6.dp))
                Text(
                    text = snapshot.title,
                    style = TextStyle(color = ColorProvider(VfGrey), fontSize = 12.sp),
                    maxLines = 1
                )
            }
            Spacer(GlanceModifier.height(4.dp))
            Text(
                text = snapshot.remainingText,
                style = TextStyle(color = ColorProvider(VfInk), fontSize = if (medium) 22.sp else 18.sp, fontWeight = FontWeight.Bold),
                maxLines = 1
            )
            Spacer(GlanceModifier.height(8.dp))
            LinearProgressIndicator(
                progress = snapshot.progress.coerceIn(0f, 1f),
                modifier = GlanceModifier.fillMaxWidth().height(6.dp),
                color = ColorProvider(VfRed),
                backgroundColor = ColorProvider(Color(0xFFE4D9D7))
            )
            Spacer(GlanceModifier.height(6.dp))
            Text(
                text = if (snapshot.daysToRenewal > 0) "${snapshot.daysToRenewal} يوم على التجديد" else snapshot.renewalText,
                style = TextStyle(color = ColorProvider(VfGrey), fontSize = 12.sp),
                maxLines = 1
            )
            if (medium) {
                Spacer(GlanceModifier.height(4.dp))
                Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (snapshot.balanceText.isNotBlank()) {
                        Text(
                            text = "الرصيد " + snapshot.balanceText,
                            style = TextStyle(color = ColorProvider(VfInk), fontSize = 12.sp),
                            maxLines = 1
                        )
                    }
                    Spacer(GlanceModifier.width(8.dp))
                    Text(
                        text = "آخر تحديث " + Clock.since(snapshot.updatedAt),
                        style = TextStyle(color = ColorProvider(VfGrey), fontSize = 11.sp),
                        maxLines = 1
                    )
                }
                Spacer(GlanceModifier.height(6.dp))
                Text(
                    text = "تحديث",
                    modifier = GlanceModifier
                        .clickable(actionRunCallback<RefreshWidgetAction>())
                        .background(ColorProvider(VfRed))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    style = TextStyle(color = ColorProvider(Color.White), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                )
            }
        }
    }

    companion object {
        val LINE_KEY = stringPreferencesKey("line")
        val SMALL = DpSize(110.dp, 110.dp)
        val MEDIUM = DpSize(250.dp, 110.dp)
        private val VfRed = Color(0xFFE60000)
        private val VfInk = Color(0xFF1A1A1A)
        private val VfGrey = Color(0xFF6B6B70)
    }
}

/** The receiver Android needs to know this widget exists. */
class AllowanceWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = AllowanceWidget()
}
