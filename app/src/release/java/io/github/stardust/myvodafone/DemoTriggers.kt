package io.github.stardust.myvodafone

import android.content.Context

/**
 * Release builds have no test triggers: the debug source set holds the real one, and this keeps the
 * call site in [MainActivity] compiling without putting anything test-shaped in a shipped APK.
 */
object DemoTriggers {
    @Suppress("UNUSED_PARAMETER")
    fun fire(context: Context, what: String?) {
        // Nothing to fire in a release build.
    }
}
