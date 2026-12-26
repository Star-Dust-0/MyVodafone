package io.github.stardust.myvodafone.data

import io.github.stardust.myvodafone.data.remote.RedactedPayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The payload summary has to explain the shape of a reading without carrying anything that
 * identifies the line: it is meant to be copied out of the diagnostics dialog and pasted into a bug
 * report, which is exactly the place a number or a token must never reach.
 */
class PayloadDiagnosticsTest {

    private val report =
        "[{\"@type\":\"MI\",\"bucket\":[{\"bucketBalance\":[{\"remainingValue\":{\"amount\":21504.0," +
            "\"units\":\"MegaBytes\",\"validFor\":{\"endDateTime\":\"2027-01-15T00:00:00.000+0000\"}}}]," +
            "\"bucketCounter\":[{\"value\":{\"amount\":3.0,\"units\":\"GB\"}}]," +
            "\"product\":{\"name\":\"MI\",\"publicIdentifier\":\"201012345678\"}}]}]"

    @Test
    fun theShapeOfTheReportIsKept() {
        val summary = RedactedPayload.summarize(report)
        assertTrue(summary, summary.contains("@type=\"MI\""))
        assertTrue(summary, summary.contains("units=\"MegaBytes\""))
        assertTrue(summary, summary.contains("validFor="))
        assertTrue(summary, summary.contains("endDateTime=\"2027-01-15T00:00:00.000+0000\""))
        assertTrue(summary, summary.contains("amount=21504"))
        assertTrue(summary, summary.contains("[1]"))
    }

    @Test
    fun nothingThatIdentifiesTheLineSurvives() {
        val summary = RedactedPayload.summarize(report)
        assertFalse(summary, summary.contains("201012345678"))
        assertTrue(summary, summary.contains("publicIdentifier=\u27E8redacted\u27E9"))
    }

    @Test
    fun aTokenIsReplacedByItsKeyNeverByItsValue() {
        val token = "eyJhbGciOiJSUzI1NiIsInR5cCI6IkpXVCJ9.eyJleHAiOjE3NjcyMjU2MDB9"
        val summary = RedactedPayload.summarize("{\"access_token\":\"$token\",\"expires_in\":3600}")
        assertFalse(summary, summary.contains(token))
        assertTrue(summary, summary.contains("access_token=\u27E8redacted\u27E9"))
        assertTrue(summary, summary.contains("expires_in=3600"))
    }

    @Test
    fun aBareNumberAnywhereIsReplacedByItsShape() {
        val summary = RedactedPayload.summarize("{\"msisdn\":\"201012345678\",\"label\":\"201012345678\"}")
        assertFalse(summary, summary.contains("201012345678"))
        assertTrue(summary, summary.contains("\u27E8number\u27E9"))
    }

    @Test
    fun aBodyThatIsNotJsonIsCountedNotCopied() {
        val summary = RedactedPayload.summarize("<html>Your line 01012345678 is blocked</html>")
        assertTrue(summary, summary.startsWith("not JSON"))
        assertFalse(summary, summary.contains("01012345678"))
        assertEquals("empty", RedactedPayload.summarize(""))
    }
}
