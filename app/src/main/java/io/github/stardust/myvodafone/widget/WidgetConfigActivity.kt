package io.github.stardust.myvodafone.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import io.github.stardust.myvodafone.core.security.MultiSessionStore
import io.github.stardust.myvodafone.core.theme.MyVodafoneTheme
import io.github.stardust.myvodafone.domain.model.SavedLine
import io.github.stardust.myvodafone.ui.components.ListRow
import io.github.stardust.myvodafone.ui.components.VfCard
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SimCard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Asked once, when a widget is dropped on the home screen: which line should it show.
 *
 * <p>The choice is kept in the widget's own state, so two widgets on the same screen can show two
 * different lines. Cancelling leaves the widget unplaced, which is what Android expects.
 */
class WidgetConfigActivity : ComponentActivity() {

    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        widgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(RESULT_CANCELED)

        val lines = MultiSessionStore.forContext(this).load().lines
        setContent {
            MyVodafoneTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Chooser(lines) { line -> bind(line) }
                }
            }
        }
    }

    private fun bind(line: SavedLine) {
        val id = widgetId
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        CoroutineScope(Dispatchers.Main).launch {
            val manager = GlanceAppWidgetManager(this@WidgetConfigActivity)
            val glanceId = manager.getGlanceIdBy(id)
            updateAppWidgetState(this@WidgetConfigActivity, glanceId) { prefs ->
                prefs[stringPreferencesKey("line")] = line.id
            }
            AllowanceWidget().update(this@WidgetConfigActivity, glanceId)
            setResult(
                RESULT_OK,
                Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            )
            finish()
        }
    }
}

@Composable
private fun Chooser(lines: List<SavedLine>, onPick: (SavedLine) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("الويدجت يعرض أنهي خط؟", style = MaterialTheme.typography.headlineSmall)
        }
        items(lines) { line ->
            VfCard {
                ListRow(
                    icon = Icons.Filled.SimCard,
                    title = line.label,
                    subtitle = line.phone,
                    onClick = { onPick(line) }
                )
            }
        }
        if (lines.isEmpty()) {
            item { Text("مفيش خطوط محفوظة. سجّل الدخول في التطبيق الأول.") }
        }
    }
}
