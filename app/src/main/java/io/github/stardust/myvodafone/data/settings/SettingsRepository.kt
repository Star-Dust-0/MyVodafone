package io.github.stardust.myvodafone.data.settings

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.stardust.myvodafone.core.theme.AppThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The choices the person made about how the app behaves, held in state and kept between launches.
 *
 * <p>The appearance is a [StateFlow] the theme reads, so changing it recomposes the app instead of
 * rebuilding the activity: v1.0.4 called `recreate()`, and the reading and the session went with it.
 */
class SettingsRepository(private val storage: Storage) {

    /** The small piece of storage this needs, so the behaviour can be tested without Android. */
    interface Storage {
        fun read(key: String): String?
        fun write(key: String, value: String)
    }

    private val _themeMode = MutableStateFlow(AppThemeMode.SYSTEM)
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    /** Whether the phone's own Material You colours replace the brand palette. */
    var dynamicColor by mutableStateOf(false)
        private set

    /** Whether a session is kept for the next launch. */
    var remember by mutableStateOf(true)
        private set

    /** Whether the app reads the figures again by itself. */
    var autoRefresh by mutableStateOf(true)
        private set

    /** Whether the app may say the two warnings: the allowance is nearly gone, the renewal is near. */
    var notifications by mutableStateOf(true)
        private set

    init {
        _themeMode.value = when (storage.read(KEY_THEME)) {
            AppThemeMode.LIGHT.name -> AppThemeMode.LIGHT
            AppThemeMode.DARK.name -> AppThemeMode.DARK
            else -> AppThemeMode.SYSTEM
        }
        dynamicColor = storage.read(KEY_DYNAMIC) == "true"
        remember = storage.read(KEY_REMEMBER) != "false"
        autoRefresh = storage.read(KEY_AUTO_REFRESH) != "false"
        notifications = storage.read(KEY_NOTIFICATIONS) != "false"
    }

    fun setThemeMode(mode: AppThemeMode) {
        _themeMode.value = mode
        storage.write(KEY_THEME, mode.name)
    }

    fun updateDynamicColor(enabled: Boolean) {
        dynamicColor = enabled
        storage.write(KEY_DYNAMIC, enabled.toString())
    }

    fun updateRemember(keep: Boolean) {
        remember = keep
        storage.write(KEY_REMEMBER, keep.toString())
    }

    fun updateAutoRefresh(enabled: Boolean) {
        autoRefresh = enabled
        storage.write(KEY_AUTO_REFRESH, enabled.toString())
    }

    fun updateNotifications(enabled: Boolean) {
        notifications = enabled
        storage.write(KEY_NOTIFICATIONS, enabled.toString())
    }

    /** When the app last asked GitHub for a release, so the quiet check runs about once a day. */
    fun lastUpdateCheckMillis(): Long = storage.read(KEY_UPDATE_CHECK)?.toLongOrNull() ?: 0L

    fun updateLastUpdateCheck(at: Long = System.currentTimeMillis()) {
        storage.write(KEY_UPDATE_CHECK, at.toString())
    }

    companion object {
        private const val PREFS = "settings"
        private const val KEY_THEME = "theme-mode"
        private const val KEY_DYNAMIC = "dynamic-color"
        private const val KEY_REMEMBER = "remember"
        private const val KEY_AUTO_REFRESH = "auto-refresh"
        private const val KEY_NOTIFICATIONS = "notifications"
        private const val KEY_UPDATE_CHECK = "last-update-check"

        @JvmStatic
        fun forContext(context: Context): SettingsRepository {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            return SettingsRepository(object : Storage {
                override fun read(key: String): String? = prefs.getString(key, null)
                override fun write(key: String, value: String) {
                    prefs.edit().putString(key, value).apply()
                }
            })
        }
    }
}
