package io.github.stardust.myvodafone.data.repository

import io.github.stardust.myvodafone.data.Credentials
import io.github.stardust.myvodafone.data.remote.AccountSource
import io.github.stardust.myvodafone.data.remote.VodafoneApiClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async

/**
 * The one place a reading is asked for.
 *
 * <p>A refresh takes seconds, and the refresh button, the pull gesture and the resume handler all
 * reach it. Rather than let three requests race and overwrite each other, a second ask while one is
 * running is handed the same result, and a new request only starts once the previous one has
 * finished. The screens read one answer per refresh, not whichever reply arrived last.
 */
class AccountRepository(
    private val source: AccountSource,
    private val scope: CoroutineScope
) {
    private val lock = Any()
    private var inFlight: Deferred<VodafoneApiClient.Outcome>? = null

    /** Starts a refresh, or joins the one already running. */
    fun refresh(credentials: Credentials): Deferred<VodafoneApiClient.Outcome> = synchronized(lock) {
        val running = inFlight
        if (running != null && running.isActive) return running
        val job = scope.async(start = CoroutineStart.LAZY) { source.refresh(credentials) }
        inFlight = job
        job.invokeOnCompletion {
            synchronized(lock) {
                if (inFlight === job) inFlight = null
            }
        }
        job.start()
        job
    }

    /** Signs in, guarded the same way so a double tap cannot start two sign-in chains. */
    fun signIn(phone: String, password: String): Deferred<VodafoneApiClient.Outcome> = synchronized(lock) {
        val running = inFlight
        if (running != null && running.isActive) return running
        val job = scope.async(start = CoroutineStart.LAZY) { source.signIn(phone, password) }
        inFlight = job
        job.invokeOnCompletion {
            synchronized(lock) {
                if (inFlight === job) inFlight = null
            }
        }
        job.start()
        job
    }

    /** True while a reading is on its way, so a screen can say so instead of starting another. */
    fun busy(): Boolean = synchronized(lock) { inFlight?.isActive == true }
}
