package io.github.stardust.myvodafone.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/** The small parsing steps the sign-in chain depends on. */
public class VodafoneClientTest {
    @Test public void readsTheFormsOwnAction() {
        String html = "<form id=\"kc-form-login\" action=\"https://web.vodafone.com.eg/auth/realms/vf-realm/"
                + "login-actions/authenticate?session_code=abc&amp;execution=xyz\" method=\"post\">";
        assertEquals("https://web.vodafone.com.eg/auth/realms/vf-realm/login-actions/authenticate"
                + "?session_code=abc&execution=xyz", VodafoneClient.formAction(html));
    }

    @Test public void findsNoActionInAPageWithoutOne() {
        assertNull(VodafoneClient.formAction("<html><body>no form here</body></html>"));
        assertNull(VodafoneClient.formAction(null));
    }

    @Test public void keepsTheHiddenFieldsAndDropsTheTypedOnes() {
        String html = "<form action=\"/login\">"
                + "<input type=\"hidden\" name=\"execution\" value=\"abc\"/>"
                + "<input type=\"hidden\" name=\"tab_id\" value=\"def\"/>"
                + "<input type=\"hidden\" name=\"username\" value=\"typed\"/>"
                + "<input type=\"text\" name=\"visible\" value=\"no\"/>"
                + "</form>";
        assertEquals("execution=abc&tab_id=def", VodafoneClient.hiddenFields(html));
    }

    @Test public void readsTheCodeFromTheRedirectOrThePage() {
        assertEquals("XYZ", VodafoneClient.authorizationCode(
                "https://web.vodafone.com.eg/spa/myHome?state=abc&code=XYZ&session_state=1", ""));
        assertEquals("XYZ", VodafoneClient.authorizationCode(null,
                "<script>location.replace('/spa/myHome?code=XYZ')</script>"));
        assertNull(VodafoneClient.authorizationCode("https://web.vodafone.com.eg/spa/myHome?state=abc", ""));
    }

    @Test public void recognisesTheEdgesRejectionPage() {
        assertTrue(VodafoneClient.looksLikeEdgeRejection(
                "<html><body>The requested URL was rejected. Your support ID is: 12345</body></html>"));
        assertTrue(VodafoneClient.looksLikeEdgeRejection("Access Denied"));
        assertFalse(VodafoneClient.looksLikeEdgeRejection("{\"usageConsumptionReport\":[]}"));
        assertFalse(VodafoneClient.looksLikeEdgeRejection(""));
    }

    @Test public void readsTheClaimsInsideTheToken() {
        String token = "header." + base64Url("{\"userInfo\":{\"msisdn\":\"201012345678\",\"serviceClassCode\":\"233987\"},"
                + "\"ratePlanCode\":\"FLEX70\"}") + ".signature";
        assertEquals("201012345678", VodafoneClient.claim(token, "msisdn"));
        assertEquals("233987", VodafoneClient.claim(token, "serviceClassCode"));
        assertEquals("FLEX70", VodafoneClient.claim(token, "ratePlanCode"));
        assertNull(VodafoneClient.claim(token, "nothing"));
        assertNull(VodafoneClient.claim(null, "msisdn"));
        assertNull(VodafoneClient.claim("not-a-token", "msisdn"));
    }

    private static String base64Url(String value) {
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
