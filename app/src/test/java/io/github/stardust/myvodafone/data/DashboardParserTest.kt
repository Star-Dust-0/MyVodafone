package io.github.stardust.myvodafone.data.parser

import io.github.stardust.myvodafone.core.format.DataUnit
import io.github.stardust.myvodafone.domain.model.LineType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The shapes the operator's own dashboard answers with, one per kind of line. */
class DashboardParserTest {

    private fun entry(type: String, remaining: String, units: String, used: String?, validFor: String? = null): String {
        val validity = if (validFor == null) "" else ",\"validFor\":{\"endDateTime\":\"$validFor\"}"
        val counter = if (used == null) "" else ",\"bucketCounter\":[{\"value\":{\"amount\":$used}}]"
        return "{\"@type\":\"$type\",\"bucket\":[{\"bucketBalance\":[{\"remainingValue\":" +
            "{\"amount\":$remaining,\"units\":\"$units\"$validity}}]$counter}]}"
    }

    private fun report(vararg entries: String) = entries.joinToString(",", "[", "]")

    private val flexAndMoney = report(
        entry("FLEX", "2849", "FLEX", "1", "2027-01-20T00:00:00.000+0000"),
        "{\"@type\":\"Tariff\",\"bucket\":[{\"bucketBalance\":[{\"remainingValue\":" +
            "{\"amount\":5.0,\"units\":\"LE\"}}]}]}"
    )
    private val plan = "{\"PlanName\":\"فليكس 70\",\"PlanMinutes\":2850}"

    @Test
    fun readsAFlexLine() {
        val account = DashboardParser.parse(flexAndMoney, plan, "01012345678", "201012345678", "FLEX70")
        assertNotNull(account)
        assertEquals("فليكس 70", account!!.planName)
        assertEquals(1, account.quotaBuckets.size)
        val flex = account.quotaBuckets[0]
        assertEquals("FLEX", flex.type)
        assertEquals("فليكسات", flex.titleAr)
        assertEquals(2849.0, flex.remaining, 0.001)
        assertEquals(2850.0, flex.total, 0.001)
        assertEquals(1.0, flex.used, 0.001)
        assertEquals("20 يناير 2027", flex.renewalDate)
        assertEquals("5", account.balance)
        assertEquals("جنيه", account.currency)
        assertEquals(LineType.FLEX, account.lineType)
    }

    @Test
    fun readsAnInternetOnlyLine() {
        val body = report(entry("MI", "15360", "MB", null))
        val account = DashboardParser.parse(body, null, "01012345678", null, "RED")!!
        assertEquals(1, account.quotaBuckets.size)
        val data = account.quotaBuckets[0]
        assertEquals("الإنترنت", data.titleAr)
        assertEquals("15.0 جيجابايت", data.remainingText())
        assertEquals("RED", account.planName)
        assertTrue(account.balance.isEmpty())
        // Internet with no voice or flex allowance is a data SIM, not a prepaid phone line.
        assertEquals(LineType.DATA_SIM, account.lineType)
    }

    @Test
    fun keepsAFractionalGigabyteFromADataLine() {
        // A data line reports 12.5 GB; the old build divided it by 1024 again and showed a tenth of it.
        val account = DashboardParser.parse(report(entry("MI", "12.5", "GB", "3.5")), null, "01012345678", null, null)!!
        val bucket = account.quotaBuckets[0]
        assertEquals(DataUnit.GB, bucket.unit)
        assertEquals(12.5, bucket.remaining, 0.001)
        assertEquals("12.5 جيجابايت", bucket.remainingText())
        assertEquals("16.0 جيجابايت", bucket.totalText())
    }

    @Test
    fun readsMegabytesAsGigabytesOnceTheyReachOneThousandAndTwentyFour() {
        val account = DashboardParser.parse(report(entry("MI", "2048", "MB", null)), null, "01012345678", null, null)!!
        assertEquals("2.0 جيجابايت", account.quotaBuckets[0].remainingText())
        assertEquals("2.0 جيجابايت", account.quotaBuckets[0].totalText())
    }

    @Test
    fun readsAPrepaidLineWithOnlyABalance() {
        val body = report("{\"@type\":\"Tariff\",\"bucket\":[{\"bucketBalance\":[{\"remainingValue\":" +
            "{\"amount\":12.5,\"units\":\"LE\"}}]}]}")
        val account = DashboardParser.parse(body, null, "01012345678", null, null)!!
        assertTrue(account.quotaBuckets.isEmpty())
        assertFalse(account.hasBuckets())
        assertEquals("12.50", account.balance)
        assertEquals("جنيه", account.currency)
        assertNull(account.primaryBucket())
        assertEquals(LineType.PREPAID_BALANCE_ONLY, account.lineType)
    }

    @Test
    fun keepsEveryBucketOfOneEntry() {
        val body = report("{\"@type\":\"MI\",\"bucket\":[" +
            "{\"bucketBalance\":[{\"remainingValue\":{\"amount\":100,\"units\":\"MB\"}}]}," +
            "{\"bucketBalance\":[{\"remainingValue\":{\"amount\":2048,\"units\":\"MB\"}}]}]}")
        val account = DashboardParser.parse(body, null, "01012345678", null, null)!!
        assertEquals(2, account.quotaBuckets.size)
    }

    @Test
    fun aDataSimLeadsWithItsLargestAllowance() {
        val body = report("{\"@type\":\"MI\",\"bucket\":[" +
            "{\"bucketBalance\":[{\"remainingValue\":{\"amount\":5.0,\"units\":\"GB\"}}]}," +
            "{\"bucketBalance\":[{\"remainingValue\":{\"amount\":20.0,\"units\":\"GB\"}}]}]}")
        val account = DashboardParser.parse(body, null, "01012345678", null, null)!!
        assertEquals(LineType.DATA_SIM, account.lineType)
        assertEquals(20.0, account.primaryBucket()!!.total, 0.001)
    }

    @Test
    fun refusesAnEmptyOrBrokenReport() {
        assertNull(DashboardParser.parse("", null, "01012345678", null, null))
        assertNull(DashboardParser.parse(null, null, "01012345678", null, null))
        assertNull(DashboardParser.parse("{not json", null, "01012345678", null, null))
        assertNull(DashboardParser.parse("[]", null, "01012345678", null, null))
        assertNull(DashboardParser.parse("[{\"@type\":\"FLEX\"}]", null, "01012345678", null, null))
    }

    @Test
    fun readsTheCountersThePortalReallySends() {
        val body = report(
            entry("OTHERS", "10", "DataFlexes", "5"),
            entry("OTHERS", "20", "VoiceFlexes", "5")
        )
        val account = DashboardParser.parse(body, null, "01012345678", null, null)!!
        assertEquals(2, account.quotaBuckets.size)
        assertEquals("فليكسات إنترنت", account.quotaBuckets[0].titleAr)
        assertEquals("فليكس", account.quotaBuckets[0].unitLabel)
        assertEquals("فليكسات مكالمات", account.quotaBuckets[1].titleAr)
    }

    @Test
    fun aBundleWithNothingLeftIsConsumptionNotAnAllowance() {
        // Exactly what his line returns for the flexes he has spent: nothing left, 111 used.
        val body = report(
            entry("FLEX", "2815", "FLEX", "185", "2027-01-15T00:00:00.000+00:00"),
            entry("OTHERS", "0", "DataFlexes", "111", "2027-01-15T00:00:00.000+00:00"),
            entry("OTHERS", "0", "VoiceFlexes", "73", "2027-01-15T00:00:00.000+00:00")
        )
        val account = DashboardParser.parse(body, "{\"PlanName\":\"Flex 70\",\"PlanMinutes\":3000}",
            "01012345678", null, null)!!
        assertEquals(1, account.quotaBuckets.size)
        assertEquals(2, account.counters.size)
        assertEquals("فليكسات إنترنت", account.counters[0].titleAr)
        assertEquals("استهلكت 111 فليكس", account.counters[0].usedText())
        // No invented total and no full bar: a counter has nothing to draw.
        assertEquals(111.0, account.counters[0].used, 0.001)
    }

    @Test
    fun anUnknownTypeStaysReadable() {
        val body = "{\"@type\":\"SOMETHING_NEW\",\"name\":\"باقة إضافية\",\"bucket\":[{\"bucketBalance\":" +
            "[{\"remainingValue\":{\"amount\":5,\"units\":\"SOMETHING_NEW\"}}]," +
            "\"bucketCounter\":[{\"value\":{\"amount\":3}}]}]}"
        val account = DashboardParser.parse(report(body), null, "01012345678", null, null)!!
        val bucket = account.quotaBuckets[0]
        assertFalse(bucket.titleAr.isEmpty())
        assertNotEquals("OTHERS", bucket.titleAr)
    }

    @Test
    fun countersWithoutAQuotaAreNotServices() {
        // Exactly what his line returns: flexes with a quota, plus two counters for services he does
        // not carry, which arrive as OTHERS with a deficit and no quota at all.
        val body = report(
            entry("FLEX", "2884", "FLEX", "116", "2027-01-20T00:00:00.000+0000"),
            entry("OTHERS", "-49", "DataFlexes", "49"),
            entry("OTHERS", "-66", "VoiceFlexes", "66")
        )
        val account = DashboardParser.parse(body, "{\"PlanName\":\"Flex 70\",\"PlanMinutes\":3000}",
            "01012345678", null, null)!!
        assertEquals(1, account.quotaBuckets.size)
        assertEquals("فليكسات", account.quotaBuckets[0].titleAr)
        assertEquals(2884.0, account.quotaBuckets[0].remaining, 0.001)
        assertTrue(account.counters.isEmpty())
    }

    @Test
    fun anOverspentServiceWithAQuotaStays() {
        val account = DashboardParser.parse(report(entry("MI", "-49", "MB", "149")), null, "01012345678", null, null)!!
        assertEquals(1, account.quotaBuckets.size)
        val bucket = account.quotaBuckets[0]
        assertTrue(bucket.negative())
        assertEquals(0f, bucket.progress(), 0.001f)
        assertEquals("\u200E−49 ميجابايت", bucket.remainingText())
    }

    @Test
    fun aDataSimWithANumericRatePlanCodeNamesItsLineInsteadOfTheCode() {
        // Exactly what his data line sends: no plan record, and "1101" as the rate plan code in the
        // token, which the header used to print as the plan's name.
        val account = DashboardParser.parse(report(entry("MI", "21504", "MB", null)), "", "01012345678", "201012345678", "1101")!!
        assertEquals(LineType.DATA_SIM, account.lineType)
        assertEquals("خط داتا", account.planName)
    }

    @Test
    fun aNumericPlanNameInTheRecordIsNotShownEither() {
        val account = DashboardParser.parse(
            report(entry("MI", "21504", "MB", null)), "{\"PlanName\":\"1101\"}", "01012345678", null, null
        )!!
        assertEquals("خط داتا", account.planName)
    }

    @Test
    fun thePlanNameIsReadFromWhicheverFieldCarriesIt() {
        val body = report(entry("MI", "21504", "MB", null))
        assertEquals("داتا 20 جيجا", DashboardParser.parse(body, "{\"PlanNameAr\":\"داتا 20 جيجا\"}", "01012345678", null, "1101")!!.planName)
        assertEquals("داتا 20 جيجا", DashboardParser.parse(body, "{\"planName\":\"داتا 20 جيجا\"}", "01012345678", null, "1101")!!.planName)
        assertEquals("داتا 20 جيجا", DashboardParser.parse(body, "{\"name\":\"داتا 20 جيجا\"}", "01012345678", null, "1101")!!.planName)
    }

    @Test
    fun thePlanNameFallsBackToTheNameInsideTheUsageReport() {
        val body = report("{\"@type\":\"MI\",\"bucket\":[{\"name\":\"باقة داتا 20 جيجا\"," +
            "\"bucketBalance\":[{\"remainingValue\":{\"amount\":21504,\"units\":\"MB\"}}]}]}")
        val account = DashboardParser.parse(body, "", "01012345678", null, "1101")!!
        assertEquals("باقة داتا 20 جيجا", account.planName)
    }

    @Test
    fun aGenericTypeCodeIsNotAName() {
        val body = report("{\"@type\":\"MI\",\"name\":\"MI\",\"bucket\":[{\"bucketBalance\":" +
            "[{\"remainingValue\":{\"amount\":21504,\"units\":\"MB\"}}]}]}")
        val account = DashboardParser.parse(body, "", "01012345678", null, "1101")!!
        assertEquals("خط داتا", account.planName)
    }

    @Test
    fun aDataSimCountingInMegabytesReadsAsGigabytes() {
        val account = DashboardParser.parse(report(entry("MI", "21504", "MB", null)), null, "01012345678", null, null)!!
        val bucket = account.quotaBuckets[0]
        assertEquals(DataUnit.MB, bucket.unit)
        assertEquals("21.0 جيجابايت", bucket.remainingText())
        assertEquals("21.0 جيجابايت", bucket.totalText())
        assertEquals("21.0", bucket.remainingNumber())
        assertEquals("جيجابايت", bucket.unitLabel)
    }

    @Test
    fun theSpellingsOfTheSameUnitAreRead() {
        for (spelling in arrayOf("MegaBytes", "Megabyte", "MBs", "MByte", "mega")) {
            val account = DashboardParser.parse(report(entry("MI", "21504", spelling, null)), null, "01012345678", null, null)!!
            assertEquals("unit $spelling", DataUnit.MB, account.quotaBuckets[0].unit)
            assertEquals("figure $spelling", "21.0 جيجابايت", account.quotaBuckets[0].remainingText())
        }
        for (spelling in arrayOf("GigaBytes", "GBs", "gbyte")) {
            val account = DashboardParser.parse(report(entry("MI", "21", spelling, null)), null, "01012345678", null, null)!!
            assertEquals("unit $spelling", DataUnit.GB, account.quotaBuckets[0].unit)
        }
        for (spelling in arrayOf("KiloBytes", "KBs", "kbyte")) {
            val account = DashboardParser.parse(report(entry("MI", "512", spelling, null)), null, "01012345678", null, null)!!
            assertEquals("unit $spelling", DataUnit.KB, account.quotaBuckets[0].unit)
        }
    }

    @Test
    fun aDataKindWithNoUnitIsMegabytes() {
        val body = report("{\"@type\":\"DATA_SIM\",\"bucket\":[{\"bucketBalance\":" +
            "[{\"remainingValue\":{\"amount\":21504}}]}]}")
        val account = DashboardParser.parse(body, null, "01012345678", null, null)!!
        assertEquals(DataUnit.MB, account.quotaBuckets[0].unit)
        assertEquals("21.0 جيجابايت", account.quotaBuckets[0].remainingText())
    }

    @Test
    fun aDataSimCountingInKilobytesReadsAsGigabytes() {
        val account = DashboardParser.parse(report(entry("MI", "22020096", "KB", null)), null, "01012345678", null, null)!!
        val bucket = account.quotaBuckets[0]
        assertEquals(DataUnit.KB, bucket.unit)
        assertEquals(DataUnit.GB, bucket.displayUnit)
        assertEquals("21.0 جيجابايت", bucket.remainingText())
        assertEquals("21.0 جيجابايت", bucket.totalText())
    }

    @Test
    fun aUsedFigureInAnotherUnitIsConvertedBeforeTheTotal() {
        // 21,504 MB left and 3 GB used is 24 GB of allowance, not 21,507 MB of it.
        val body = report("{\"@type\":\"MI\",\"bucket\":[{" +
            "\"bucketBalance\":[{\"remainingValue\":{\"amount\":21504,\"units\":\"MB\"}}]," +
            "\"bucketCounter\":[{\"value\":{\"amount\":3,\"units\":\"GB\"}}]}]}")
        val account = DashboardParser.parse(body, null, "01012345678", null, null)!!
        val bucket = account.quotaBuckets[0]
        assertEquals(3072.0, bucket.used, 0.001)
        assertEquals(24576.0, bucket.total, 0.001)
        assertEquals("24.0 جيجابايت", bucket.totalText())
        assertEquals("3.0 جيجابايت", bucket.usedText())
    }

    @Test
    fun aCounterWithNoUnitIsReadInItsBalanceUnit() {
        val body = report("{\"@type\":\"MI\",\"bucket\":[{" +
            "\"bucketBalance\":[{\"remainingValue\":{\"amount\":20,\"units\":\"GB\"}}]," +
            "\"bucketCounter\":[{\"value\":{\"amount\":4}}]}]}")
        val bucket = DashboardParser.parse(body, null, "01012345678", null, null)!!.quotaBuckets[0]
        assertEquals(4.0, bucket.used, 0.001)
        assertEquals(24.0, bucket.total, 0.001)
    }

    @Test
    fun takesThePlanFromAList() {
        val account = DashboardParser.parse(flexAndMoney, "[$plan]", "01012345678", null, null)!!
        assertEquals("فليكس 70", account.planName)
    }

    @Test
    fun aNegativeAllowanceIsKeptAndSaidInWordsRatherThanDrawn() {
        val account = DashboardParser.parse(
            report(entry("MI", "-49", "MB", "149")), null, "01012345678", null, null
        )!!
        val bucket = account.quotaBuckets.first()
        assertTrue(bucket.negative())
        assertEquals(-49.0, bucket.remaining, 0.001)
        // The minus is written as a left-to-right mark plus the sign, so the figure does not flip
        // inside an Arabic sentence.
        assertTrue(bucket.remainingText().startsWith("\u200E−"))
        assertEquals(0f, bucket.progress())
    }
}
