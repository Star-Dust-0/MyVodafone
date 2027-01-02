package io.github.stardust.myvodafone.ui

import io.github.stardust.myvodafone.core.security.MultiSessionStore
import io.github.stardust.myvodafone.core.security.SavedAccountMeta
import io.github.stardust.myvodafone.core.security.SavedAccountsIndex
import io.github.stardust.myvodafone.data.LoginError
import io.github.stardust.myvodafone.data.local.AccountCache
import io.github.stardust.myvodafone.domain.model.SavedLine

/**
 * What a failed refresh means for the screen, decided apart from Android so it can be tested.
 *
 * <p>Two failures look alike in the client and are nothing alike to the person:
 *
 * <ul>
 *   <li>the session is over - the token aged out, the refresh was refused, the read was refused as
 *       unauthenticated. Only that line's dead token and reading go; the number stays saved, the other
 *       lines keep their sessions, and the app moves to the sign-in screen with the number filled in.
 *   <li>the failure is transient - offline, the operator's server, the edge refusing the client. The
 *       last reading stays on screen, because it is still the best answer available, and the screen
 *       says so in a line the person can dismiss and retry.
 * </ul>
 */
object SessionLifecycle {

    /** How old a reading has to be before coming back to the app is worth a fresh read. */
    const val RESUME_REFRESH_MIN_AGE_MS = 5 * 60 * 1000L

    /** What one expired session left behind: the state to show, and whose session it was. */
    data class Expiry(
        val state: DashboardViewModel.UiState,
        val expiredLine: SavedAccountMeta?
    )

    /**
     * Forgets one ended session and says so.
     *
     * <p>Only the expired line is touched: its token leaves [MultiSessionStore], its reading leaves
     * [cache], and its entry in [index] stays exactly where it was, so the number is still on the
     * sign-in screen and signing in again needs a password and nothing else. Every other line keeps
     * its session.
     */
    fun expire(
        current: DashboardViewModel.UiState,
        lineId: String?,
        store: MultiSessionStore,
        index: SavedAccountsIndex,
        cache: AccountCache,
        diagnostics: String = ""
    ): Expiry {
        val meta = lineId?.let { id -> index.list().firstOrNull { it.id == id } }
        if (lineId != null) {
            store.remove(lineId)
            cache.clear(lineId)
        }
        val snapshot = store.load()
        return Expiry(
            state = current.copy(
                account = null,
                lines = snapshot.lines,
                activeLineId = snapshot.activeLineId,
                busy = false,
                firstLoad = false,
                failure = LoginError.SESSION_EXPIRED,
                refreshFailure = null,
                expiredLine = meta,
                sessionInvalidatedCount = current.sessionInvalidatedCount + 1,
                diagnostics = diagnostics
            ),
            expiredLine = meta
        )
    }

    /**
     * Keeps the last reading when the failure was not the session's fault.
     *
     * <p>With no reading to keep, the failure is the screen: there is nothing to show and the person
     * needs to know why.
     */
    fun afterTransientFailure(
        current: DashboardViewModel.UiState,
        error: LoginError,
        diagnostics: String = ""
    ): DashboardViewModel.UiState =
        if (current.account == null) {
            current.copy(
                busy = false,
                firstLoad = false,
                failure = error,
                diagnostics = diagnostics
            )
        } else {
            current.copy(
                busy = false,
                firstLoad = false,
                refreshFailure = error,
                diagnostics = diagnostics
            )
        }

    /**
     * Whether coming back to the app should read again.
     *
     * <p>Opening the app the next morning from the recent list does not run the launch code, so the
     * only thing that notices a session died overnight is this check: an old reading, or a token that
     * has already expired, is worth one read. A person who turned the automatic read off keeps the
     * reading they have until they ask for a new one.
     */
    fun shouldRefreshOnResume(
        current: DashboardViewModel.UiState,
        activeLine: SavedLine?,
        autoRefresh: Boolean,
        now: Long = System.currentTimeMillis()
    ): Boolean {
        if (!autoRefresh) return false
        if (!current.signedIn || current.busy) return false
        val account = current.account ?: return true
        if (now - account.readAtMillis >= RESUME_REFRESH_MIN_AGE_MS) return true
        return activeLine != null && now > activeLine.expiresAt - 60_000L
    }
}
