package io.github.stardust.myvodafone.data.local

import android.content.Context
import android.content.SharedPreferences
import io.github.stardust.myvodafone.domain.model.AccountSnapshot
import org.json.JSONObject

/** The few figures a widget draws, flattened so the widget never has to read a session or a token. */
data class WidgetSnapshot(
    val label: String,
    val phone: String,
    val title: String,
    val remainingText: String,
    val progress: Float,
    val daysToRenewal: Int,
    val renewalText: String,
    val balanceText: String,
    val updatedAt: Long
) {
    fun toJson(): String = JSONObject().apply {
        put("label", label)
        put("phone", phone)
        put("title", title)
        put("remaining", remainingText)
        put("progress", progress.toDouble())
        put("days", daysToRenewal)
        put("renewal", renewalText)
        put("balance", balanceText)
        put("updated", updatedAt)
    }.toString()

    companion object {
        fun from(json: String?): WidgetSnapshot? {
            if (json.isNullOrBlank()) return null
            return try {
                val o = JSONObject(json)
                WidgetSnapshot(
                    label = o.optString("label"),
                    phone = o.optString("phone"),
                    title = o.optString("title"),
                    remainingText = o.optString("remaining"),
                    progress = o.optDouble("progress", 0.0).toFloat(),
                    daysToRenewal = o.optInt("days", 0),
                    renewalText = o.optString("renewal"),
                    balanceText = o.optString("balance"),
                    updatedAt = o.optLong("updated", 0L)
                )
            } catch (unreadable: Exception) {
                null
            }
        }

        fun of(label: String, account: AccountSnapshot, at: Long = System.currentTimeMillis()): WidgetSnapshot {
            val primary = account.primaryBucket()
            return WidgetSnapshot(
                label = label.ifBlank { "خطي" },
                phone = account.phone,
                title = primary?.titleAr ?: "الرصيد",
                remainingText = primary?.remainingText() ?: account.balance,
                progress = primary?.progress() ?: 0f,
                daysToRenewal = primary?.daysToRenewal ?: 0,
                renewalText = primary?.renewalDate ?: "",
                balanceText = if (account.balance.isBlank()) "" else account.balance + " " + account.currency.ifBlank { "جنيه" },
                updatedAt = at
            )
        }
    }
}

/**
 * Which line each widget shows, and the last figures read for it.
 *
 * <p>The choice is kept per widget id, so a phone widget and a data-SIM widget can sit next to each
 * other and each reads its own line.
 */
class WidgetStore private constructor(private val prefs: SharedPreferences) {

    fun bind(widgetId: Int, lineId: String?) {
        prefs.edit().apply {
            if (lineId == null) remove(KEY_BINDING + widgetId) else putString(KEY_BINDING + widgetId, lineId)
        }.apply()
    }

    fun lineFor(widgetId: Int): String? = prefs.getString(KEY_BINDING + widgetId, null)

    fun save(lineId: String, snapshot: WidgetSnapshot) {
        prefs.edit().putString(KEY_DATA + lineId, snapshot.toJson()).apply()
    }

    fun snapshot(lineId: String?): WidgetSnapshot? {
        if (lineId.isNullOrBlank()) return null
        return WidgetSnapshot.from(prefs.getString(KEY_DATA + lineId, null))
    }

    /**
     * Forgets one line's figures, so a widget bound to it stops drawing a session that is over.
     *
     * <p>The binding stays: the widget still belongs to that line, and it says so plainly until the
     * line is signed in to again.
     */
    fun remove(lineId: String) {
        if (lineId.isBlank()) return
        prefs.edit().remove(KEY_DATA + lineId).apply()
    }

    /** Forgets every line's figures: what a sign-out does. */
    fun removeAll() {
        val edit = prefs.edit()
        for (key in prefs.all.keys) {
            if (key.startsWith(KEY_DATA)) edit.remove(key)
        }
        edit.apply()
    }

    /** The line a widget draws: the one it is bound to, or the one the app last showed. */
    fun resolvedLine(widgetId: Int, fallback: String?): String? = lineFor(widgetId) ?: fallback

    companion object {
        private const val PREFS = "widgets"
        private const val KEY_BINDING = "widget-line:"
        private const val KEY_DATA = "widget-data:"

        @Volatile
        private var instance: WidgetStore? = null

        @JvmStatic
        fun forContext(context: Context): WidgetStore = instance ?: synchronized(this) {
            instance ?: WidgetStore(
                context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            ).also { instance = it }
        }
    }
}
