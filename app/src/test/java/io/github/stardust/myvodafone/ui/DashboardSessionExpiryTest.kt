package io.github.stardust.myvodafone.ui

import io.github.stardust.myvodafone.core.security.MultiSessionStore
import io.github.stardust.myvodafone.core.security.SavedAccountsIndex
import io.github.stardust.myvodafone.core.security.SecretBox
import io.github.stardust.myvodafone.data.LoginError
import io.github.stardust.myvodafone.data.local.AccountCache
import io.github.stardust.myvodafone.domain.model.AccountSnapshot
import io.github.stardust.myvodafone.domain.model.LineType
import io.github.stardust.myvodafone.domain.model.SavedLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

/**
 * What an ended session does to the app, and what a passing failure must not do.
 *
 * <p>The bug this covers: a refused refresh left the person on a stale dashboard with no word about
 * it, and the only way out was a manual sign-out. The fix has to be narrow in both directions - the
 * ended line leaves, and nothing else does; a failure that may pass keeps the reading that is already
 * on screen.
 */
class DashboardSessionExpiryTest {

    private class PlainBox : SecretBox {
        override fun seal(plain: String): String =
            Base64.getEncoder().encodeToString(plain.toByteArray(Charsets.UTF_8))

        override fun open(stored: String): String? = try {
            String(Base64.getDecoder().decode(stored), Charsets.UTF_8)
        } catch (unreadable: Exception) {
            null
        }

        override fun reset() = Unit
    }

    private class StoreMemory : MultiSessionStore.Storage {
        var value: String? = null
        override fun read(): String? = value
        override fun write(value: String) { this.value = value }
        override fun clear() { value = null }
    }

    private class IndexMemory : SavedAccountsIndex.Storage {
        var value: String? = null
        override fun read(): String? = value
        override fun write(value: String) { this.value = value }
    }

    private class CacheMemory : AccountCache.Storage {
        val entries = LinkedHashMap<String, String>()
        override fun read(key: String): String? = entries[key]
        override fun write(key: String, value: String) { entries[key] = value }
        override fun clear(key: String) { entries.remove(key) }
        override fun keys(): Set<String> = entries.keys.toSet()
    }

    private val first = "01012345678"
    private val second = "01098765432"

    private fun line(phone: String, label: String, expiresAt: Long = Long.MAX_VALUE) = SavedLine(
        id = phone,
        label = label,
        phone = phone,
        accessToken = "access-$phone",
        refreshToken = "refresh-$phone",
        expiresAt = expiresAt,
        lineType = LineType.FLEX,
        addedAt = 1L
    )

    private fun account(phone: String, readAt: Long = 1_000L) = AccountSnapshot(
        name = null,
        phone = phone,
        planName = "فليكس 70",
        balance = "5",
        currency = "جنيه",
        quotaBuckets = emptyList(),
        counters = emptyList(),
        lineType = LineType.FLEX,
        readAtMillis = readAt
    )

    private class Fixture {
        val storeMemory = StoreMemory()
        val store = MultiSessionStore(storeMemory, PlainBox())
        val index = SavedAccountsIndex(IndexMemory())
        val cache = AccountCache(CacheMemory())
    }

    @Test
    fun anEndedSessionTakesOnlyThatLinesToken() {
        val fixture = Fixture()
        fixture.store.save(
            MultiSessionStore.Snapshot(listOf(line(first, "خطي"), line(second, "راوتر البيت")), first)
        )
        fixture.index.upsert(first, "خطي", LineType.FLEX)
        fixture.index.upsert(second, "راوتر البيت", LineType.DATA_SIM)
        fixture.cache.save(first, account(first))
        fixture.cache.save(second, account(second))

        val current = DashboardViewModel.UiState(
            account = account(first),
            lines = listOf(line(first, "خطي"), line(second, "راوتر البيت")),
            activeLineId = first,
            busy = true,
            firstLoad = false,
            savedAccounts = fixture.index.list()
        )

        val expiry = SessionLifecycle.expire(current, first, fixture.store, fixture.index, fixture.cache)

        // The screen says what happened, and it is the session's own message.
        assertEquals(LoginError.SESSION_EXPIRED, expiry.state.failure)
        assertNull(expiry.state.account)
        assertFalse(expiry.state.busy)
        assertEquals(1, expiry.state.sessionInvalidatedCount)

        // The sign-in screen knows which number to fill in and what it was called.
        assertEquals(first, expiry.expiredLine?.id)
        assertEquals("خطي", expiry.expiredLine?.label)

        // Only the ended line's token went: the other line is still signed in.
        assertEquals(listOf(second), fixture.store.load().lines.map { it.id })
        // The number stays saved, so signing in again is a password and nothing else.
        assertEquals(2, fixture.index.list().size)
        assertTrue(fixture.index.list().any { it.id == first })

        // And its reading went with it, while the healthy line keeps its own.
        assertNull(fixture.cache.load(first))
        assertNotNull(fixture.cache.load(second))
    }

    @Test
    fun theInvalidationCountOnlyMovesForward() {
        val fixture = Fixture()
        fixture.store.save(MultiSessionStore.Snapshot(listOf(line(first, "خطي")), first))
        fixture.index.upsert(first, "خطي", LineType.FLEX)
        val current = DashboardViewModel.UiState(
            account = account(first),
            lines = listOf(line(first, "خطي")),
            activeLineId = first,
            firstLoad = false,
            sessionInvalidatedCount = 4
        )

        val expiry = SessionLifecycle.expire(current, first, fixture.store, fixture.index, fixture.cache)

        assertEquals(5, expiry.state.sessionInvalidatedCount)
        assertTrue(fixture.store.load().lines.isEmpty())
    }

    @Test
    fun aTransientFailureKeepsTheReadingOnScreen() {
        val current = DashboardViewModel.UiState(
            account = account(first),
            lines = listOf(line(first, "خطي")),
            activeLineId = first,
            busy = true,
            firstLoad = false
        )

        for (error in listOf(LoginError.NETWORK, LoginError.SERVER, LoginError.BLOCKED, LoginError.SITE)) {
            val next = SessionLifecycle.afterTransientFailure(current, error)

            // The last reading is still the best answer there is, so it stays.
            assertNotNull("$error should not clear the reading", next.account)
            assertEquals(error, next.refreshFailure)
            // And it does not become the sign-in screen's error.
            assertNull(next.failure)
            assertFalse(next.busy)
            // Nothing was signed out over it.
            assertEquals(0, next.sessionInvalidatedCount)
        }
    }

    @Test
    fun aTransientFailureWithNothingToShowIsTheScreen() {
        val next = SessionLifecycle.afterTransientFailure(DashboardViewModel.UiState(), LoginError.SERVER)

        assertNull(next.account)
        assertEquals(LoginError.SERVER, next.failure)
        assertNull(next.refreshFailure)
        assertFalse(next.firstLoad)
    }

    @Test
    fun comingBackToAnOldReadingReadsAgain() {
        val now = 10_000_000L
        val active = line(first, "خطي", expiresAt = now + 3_600_000L)
        val fresh = DashboardViewModel.UiState(
            account = account(first, readAt = now - 1_000L),
            lines = listOf(active),
            activeLineId = first
        )

        assertFalse(SessionLifecycle.shouldRefreshOnResume(fresh, active, autoRefresh = true, now = now))

        val old = fresh.copy(account = account(first, readAt = now - SessionLifecycle.RESUME_REFRESH_MIN_AGE_MS - 1))
        assertTrue(SessionLifecycle.shouldRefreshOnResume(old, active, autoRefresh = true, now = now))

        // The switch in المزيد wins over everything else.
        assertFalse(SessionLifecycle.shouldRefreshOnResume(old, active, autoRefresh = false, now = now))

        // A token that has already expired is worth one read even if the figures are recent.
        val stale = line(first, "خطي", expiresAt = now - 1_000L)
        assertTrue(SessionLifecycle.shouldRefreshOnResume(fresh, stale, autoRefresh = true, now = now))
    }
}
