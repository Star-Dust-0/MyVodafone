package io.github.stardust.myvodafone.data

import io.github.stardust.myvodafone.data.remote.VodafoneApiClient
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What a stored session that the operator no longer accepts turns into.
 *
 * <p>v2.1.0 answered every one of these with PASSWORD, which tells the person they typed something
 * wrong: they typed nothing, and nothing they could type would help. The distinction the app now draws
 * is between the session being over (sign in again) and everything else (try again, or use the browser).
 *
 * <p>The client is given an [OkHttpClient] whose interceptor answers from a table, so no test here
 * reaches the network and every call that was made is visible.
 */
class VodafoneApiClientRefreshTest {

    private data class Answer(val code: Int, val body: String = "")

    /** Answers from a table instead of the network, and records the calls it was asked to make. */
    private class Wire(private val answer: (Request) -> Answer) {
        val calls = ArrayList<String>()

        val client: OkHttpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val request = chain.request()
                calls.add(request.method + " " + request.url.encodedPath)
                val reply = answer(request)
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(reply.code)
                    .message("answer")
                    .body(reply.body.toResponseBody(JSON))
                    .build()
            }
            .build()

        fun callsTo(path: String): Int = calls.count { it.contains(path) }
    }

    private fun client(answer: (Request) -> Answer): Pair<VodafoneApiClient, Wire> {
        val wire = Wire(answer)
        return VodafoneApiClient(client = wire.client) to wire
    }

    private fun future(): Long = System.currentTimeMillis() + 3_600_000L

    @Test
    fun anAgedTokenWithNothingToRenewItIsTheSessionWithoutACall() = runBlocking {
        val (api, wire) = client { Answer(200) }

        val outcome = api.refresh(Credentials(PHONE, "stale", null, 0L))

        assertEquals(LoginError.SESSION_EXPIRED, outcome.error)
        // Nothing to ask: a token that has aged out and cannot be renewed is already answered.
        assertTrue("no request should have been made, but: " + wire.calls, wire.calls.isEmpty())
    }

    @Test
    fun aRefusedRefreshIsTheSessionNotThePassword() = runBlocking {
        val (api, wire) = client { Answer(400, """{"error":"invalid_grant"}""") }

        val outcome = api.refresh(Credentials(PHONE, "stale", "refresh", 0L))

        assertEquals(LoginError.SESSION_EXPIRED, outcome.error)
        assertEquals(1, wire.calls.size)
        assertTrue(wire.calls[0].contains("openid-connect/token"))
        // The read is not attempted: the token was refused before it could be used.
        assertEquals(0, wire.callsTo("usageConsumptionReport"))
    }

    @Test
    fun aRefusedRefreshWithAnInvalidGrantIsTheSession() = runBlocking {
        val (api, _) = client { Answer(401, """{"error":"invalid_grant","error_description":"Token is not active"}""") }

        val outcome = api.refresh(Credentials(PHONE, "stale", "refresh", 0L))

        assertEquals(LoginError.SESSION_EXPIRED, outcome.error)
    }

    @Test
    fun aReadRefusedAsUnauthenticatedIsTheSession() = runBlocking {
        val (api, wire) = client { request ->
            when {
                request.url.encodedPath.contains("usageConsumptionReport") -> Answer(401)
                request.url.encodedPath.contains("openid-connect/token") -> Answer(400)
                else -> Answer(404)
            }
        }

        val outcome = api.refresh(Credentials(PHONE, "token", "refresh", future()))

        assertEquals(LoginError.SESSION_EXPIRED, outcome.error)
        // One refused read, then the one exchange that could have saved it.
        assertEquals(1, wire.callsTo("usageConsumptionReport"))
        assertEquals(1, wire.callsTo("openid-connect/token"))
    }

    @Test
    fun aRetryThatIsStillRefusedIsTheSession() = runBlocking {
        val (api, wire) = client { request ->
            when {
                request.url.encodedPath.contains("usageConsumptionReport") -> Answer(401)
                request.url.encodedPath.contains("openid-connect/token") ->
                    Answer(200, """{"access_token":"renewed","refresh_token":"r2","expires_in":3600}""")
                else -> Answer(404)
            }
        }

        val outcome = api.refresh(Credentials(PHONE, "token", "refresh", future()))

        assertEquals(LoginError.SESSION_EXPIRED, outcome.error)
        assertEquals(2, wire.callsTo("usageConsumptionReport"))
        assertEquals(1, wire.callsTo("openid-connect/token"))
    }

    @Test
    fun theEdgeRefusingTheClientIsBlockedAndNotAnEndedSession() = runBlocking {
        val (api, wire) = client { request ->
            when {
                request.url.encodedPath.contains("usageConsumptionReport") -> Answer(403)
                else -> Answer(404)
            }
        }

        val outcome = api.refresh(Credentials(PHONE, "token", "refresh", future()))

        assertEquals(LoginError.BLOCKED, outcome.error)
        // A wall is not a dead session: no token exchange, so nothing is signed out over it.
        assertEquals(0, wire.callsTo("openid-connect/token"))
    }

    private companion object {
        const val PHONE = "01012345678"
        val JSON = "application/json".toMediaType()
    }
}
