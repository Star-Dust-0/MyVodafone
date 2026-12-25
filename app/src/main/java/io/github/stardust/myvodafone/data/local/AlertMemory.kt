package io.github.stardust.myvodafone.data.local

import android.content.Context
import android.content.SharedPreferences

/**
 * Which warnings have already been said, per bundle cycle.
 *
 * <p>Kept on the phone rather than in memory: the background sync runs in its own process-less
 * worker, and a warning it posted yesterday must not be posted again today.
 */
class AlertMemory private constructor(private val prefs: SharedPreferences) {

    fun said(): Set<String> = prefs.getStringSet(KEY, emptySet()) ?: emptySet()

    fun remember(key: String) {
        val next = said() + key
        prefs.edit().putStringSet(KEY, next).apply()
    }

    fun forgetAll() {
        prefs.edit().remove(KEY).apply()
    }

    companion object {
        private const val PREFS = "alerts"
        private const val KEY = "said"

        @Volatile
        private var instance: AlertMemory? = null

        @JvmStatic
        fun forContext(context: Context): AlertMemory = instance ?: synchronized(this) {
            instance ?: AlertMemory(
                context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            ).also { instance = it }
        }
    }
}
