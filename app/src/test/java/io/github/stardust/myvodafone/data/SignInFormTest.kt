package io.github.stardust.myvodafone.data

import io.github.stardust.myvodafone.data.remote.SignInForm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.util.Base64

/** The small parsing steps the sign-in chain depends on. */
class SignInFormTest {

    @Test
    fun readsTheFormsOwnAction() {
        val html = "<form id=\"kc-form-login\" action=\"https://web.vodafone.com.eg/auth/realms/vf-realm/" +
            "login-actions/authenticate?session_code=abc&amp;execution=xyz\" method=\"post\">"
        assertEquals(
            "https://web.vodafone.com.eg/auth/realms/vf-realm/login-actions/authenticate" +
                "?session_code=abc&execution=xyz",
            SignInForm.formAction(html)
        )
    }

    @Test
    fun findsNoActionInAPageWithoutOne() {
        assertNull(SignInForm.formAction("<html><body>no form here</body></html>"))
        assertNull(SignInForm.formAction(null))
    }

    @Test
    fun keepsTheHiddenFieldsAndDropsTheTypedOnes() {
        val html = "<form action=\"/login\">" +
            "<input type=\"hidden\" name=\"execution\" value=\"abc\"/>" +
            "<input type=\"hidden\" name=\"tab_id\" value=\"def\"/>" +
            "<input type=\"hidden\" name=\"username\" value=\"typed\"/>" +
            "<input type=\"text\" name=\"visible\" value=\"no\"/>" +
            "</form>"
        assertEquals("execution=abc&tab_id=def", SignInForm.hiddenFields(html))
    }

    @Test
    fun readsTheCodeFromTheRedirectOrThePage() {
        assertEquals(
            "XYZ",
            SignInForm.authorizationCode(
                "https://web.vodafone.com.eg/spa/myHome?state=abc&code=XYZ&session_state=1", ""
            )
        )
        assertEquals(
            "XYZ",
            SignInForm.authorizationCode(null, "<script>location.replace('/spa/myHome?code=XYZ')</script>")
        )
        assertNull(SignInForm.authorizationCode("https://web.vodafone.com.eg/spa/myHome?state=abc", ""))
    }

    @Test
    fun recognisesTheEdgesRejectionPage() {
        assertTrue(
            SignInForm.looksLikeEdgeRejection(
                "<html><body>The requested URL was rejected. Your support ID is: 12345</body></html>"
            )
        )
        assertTrue(SignInForm.looksLikeEdgeRejection("Access Denied"))
        assertFalse(SignInForm.looksLikeEdgeRejection("{\"usageConsumptionReport\":[]}"))
        assertFalse(SignInForm.looksLikeEdgeRejection(""))
    }

    @Test
    fun readsTheClaimsInsideTheToken() {
        val token = "header." + base64Url(
            "{\"userInfo\":{\"msisdn\":\"201012345678\",\"serviceClassCode\":\"233987\"}," +
                "\"ratePlanCode\":\"FLEX70\"}"
        ) + ".signature"
        assertEquals("201012345678", SignInForm.claim(token, "msisdn"))
        assertEquals("233987", SignInForm.claim(token, "serviceClassCode"))
        assertEquals("FLEX70", SignInForm.claim(token, "ratePlanCode"))
        assertNull(SignInForm.claim(token, "nothing"))
        assertNull(SignInForm.claim(null, "msisdn"))
        assertNull(SignInForm.claim("not-a-token", "msisdn"))
    }

    private fun base64Url(value: String): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray(StandardCharsets.UTF_8))
}
