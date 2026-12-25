package io.github.stardust.myvodafone.data

import io.github.stardust.myvodafone.data.remote.VodafoneApiClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLDecoder

/**
 * The two form bodies the sign-in chain posts: the login form and the token exchange.
 *
 * <p>Both are built as text whose values are already percent-encoded, so the encoding is asserted as
 * a round trip: what the identity service decodes has to be exactly what the person typed. A percent
 * sign encoded twice is the difference between a correct password and "wrong password".
 */
class VodafoneApiClientEncodingTest {

    private val redirectUri = "https://web.vodafone.com.eg/spa/myHome"

    @Test
    fun thePasswordIsEncodedOnceAndDecodesBackAsTyped() {
        val password = "aB@12#34&+5=%\$ x/!"
        val body = VodafoneApiClient.formBodyOf(
            "username=" + VodafoneApiClient.enc("201000000000") +
                "&password=" + VodafoneApiClient.enc(password)
        )

        assertEquals("password", body.encodedName(1))
        // One pass only: the body carries what enc() produced, not a re-encoding of it.
        assertEquals(VodafoneApiClient.enc(password), body.encodedValue(1))
        assertEquals(password, decode(body.encodedValue(1)))
        assertTrue(body.encodedValue(1).contains("%40"))
        assertFalse(body.encodedValue(1).contains("%2540"))
    }

    @Test
    fun theTokenExchangeAsksForTheSameRedirectUriItSentTheFirstTime() {
        val body = VodafoneApiClient.formBodyOf(
            "grant_type=authorization_code" +
                "&code=" + VodafoneApiClient.enc("code-123_ABC") +
                "&redirect_uri=" + VodafoneApiClient.enc(redirectUri) +
                "&client_id=" + VodafoneApiClient.enc("website") +
                "&code_verifier=" + VodafoneApiClient.enc("verifier-value")
        )

        val redirect = body.encodedValue(2)
        assertEquals("https%3A%2F%2Fweb.vodafone.com.eg%2Fspa%2FmyHome", redirect)
        assertEquals(redirectUri, decode(redirect))
        assertFalse(redirect.contains("%253A"))
        assertFalse(redirect.contains("%252F"))
    }

    @Test
    fun theFormPostCarriesNoHeaderTheSiteDoesNotRead() {
        val client = VodafoneApiClient()
        val request = client.requestOf(
            "GET",
            "https://web.vodafone.com.eg/services/dxl/usage/usageConsumptionReport" +
                "?bucket.product.publicIdentifier=" + VodafoneApiClient.enc("01000000000") + "&@type=aggregated",
            null,
            mapOf("Accept" to "application/json")
        )

        assertNotNull(request)
        assertNull(request!!.header("X-No-Redirect"))
        // Following a redirect is the client's own property now, not a header nothing reads.
        assertTrue(client.redirectClient.followRedirects)
        assertTrue(client.redirectClient.followSslRedirects)
        assertFalse(VodafoneApiClient.defaultClient(io.github.stardust.myvodafone.core.network.SharedCookieJar()).followRedirects)
    }

    private fun decode(value: String): String = URLDecoder.decode(value, "UTF-8")
}
