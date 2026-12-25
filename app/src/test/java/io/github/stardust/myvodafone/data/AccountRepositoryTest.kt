package io.github.stardust.myvodafone.data

import io.github.stardust.myvodafone.data.remote.AccountSource
import io.github.stardust.myvodafone.data.remote.VodafoneApiClient
import io.github.stardust.myvodafone.data.repository.AccountRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** One reading at a time, however many taps arrive. */
class AccountRepositoryTest {

    /** Answers only when the test opens the gate, and says when it was entered. */
    private class SlowSource : AccountSource {
        var calls = 0
        val entered = Channel<Unit>(Channel.UNLIMITED)
        var gate = CompletableDeferred<Unit>()

        override suspend fun refresh(credentials: Credentials): VodafoneApiClient.Outcome {
            calls++
            entered.send(Unit)
            gate.await()
            return VodafoneApiClient.Outcome(error = LoginError.NETWORK)
        }

        override suspend fun signIn(phone: String, password: String): VodafoneApiClient.Outcome =
            refresh(Credentials(phone, "", null, 0L))
    }

    private fun credentials() = Credentials("01012345678", "access", "refresh", 1_800_000_000_000L)

    @Test
    fun aSecondTapJoinsTheRefreshAlreadyRunning() {
        runBlocking {
            val source = SlowSource()
            val repository = AccountRepository(source, this)

            val first = repository.refresh(credentials())
            source.entered.receive()
            assertTrue(repository.busy())

            val second = repository.refresh(credentials())
            assertSame(first, second)
            assertEquals(1, source.calls)

            source.gate.complete(Unit)
            first.await()
            assertFalse(repository.busy())
        }
    }

    @Test
    fun aNewRefreshStartsOnceTheLastOneFinished() {
        runBlocking {
            val source = SlowSource()
            val repository = AccountRepository(source, this)

            val first = repository.refresh(credentials())
            source.entered.receive()
            source.gate.complete(Unit)
            first.await()

            source.gate = CompletableDeferred()
            val second = repository.refresh(credentials())
            source.entered.receive()
            assertNotSame(first, second)
            assertEquals(2, source.calls)
            source.gate.complete(Unit)
            second.await()
        }
    }

    @Test
    fun aDoubleTapOnSignInStartsOneChain() {
        runBlocking {
            val source = SlowSource()
            val repository = AccountRepository(source, this)

            val first = repository.signIn("01012345678", "secret")
            source.entered.receive()
            val second = repository.signIn("01012345678", "secret")

            assertSame(first, second)
            assertEquals(1, source.calls)
            source.gate.complete(Unit)
            first.await()
        }
    }
}
