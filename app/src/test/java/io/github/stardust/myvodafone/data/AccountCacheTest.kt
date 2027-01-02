package io.github.stardust.myvodafone.data.local

import io.github.stardust.myvodafone.core.format.DataUnit
import io.github.stardust.myvodafone.domain.model.AccountSnapshot
import io.github.stardust.myvodafone.domain.model.ConsumptionCounter
import io.github.stardust.myvodafone.domain.model.LineType
import io.github.stardust.myvodafone.domain.model.QuotaBucket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Saving, restoring, isolating and clearing the last reading of each line. */
class AccountCacheTest {

    private class Memory : AccountCache.Storage {
        val entries = LinkedHashMap<String, String>()
        override fun read(key: String): String? = entries[key]
        override fun write(key: String, value: String) { entries[key] = value }
        override fun clear(key: String) { entries.remove(key) }
        override fun keys(): Set<String> = entries.keys.toSet()
    }

    private fun account(phone: String = "01012345678", plan: String = "فليكس 70") = AccountSnapshot(
        name = "حسابي",
        phone = phone,
        planName = plan,
        balance = "5",
        currency = "جنيه",
        quotaBuckets = listOf(
            QuotaBucket("FLEX", "فليكسات", DataUnit.FLEX, 2849.0, 2850.0, 1.0, "20 يناير 2027", 26, 2850.0),
            QuotaBucket("MI", "الإنترنت", DataUnit.GB, 12.5, 20.0, 7.5, "20 يناير 2027", 26)
        ),
        counters = listOf(ConsumptionCounter("OTHERS", "فليكسات إنترنت", DataUnit.FLEX, 111.0, "20 يناير 2027")),
        lineType = LineType.FLEX,
        readAtMillis = 1_700_000_000_000L
    )

    @Test
    fun savesAndRestoresEveryFigure() {
        val storage = Memory()
        val cache = AccountCache(storage)
        cache.save("01012345678", account())

        val restored = cache.load("01012345678")
        assertNotNull(restored)
        restored!!
        assertEquals("01012345678", restored.phone)
        assertEquals("فليكس 70", restored.planName)
        assertEquals("5", restored.balance)
        assertEquals("جنيه", restored.currency)
        assertEquals(1_700_000_000_000L, restored.readAtMillis)
        assertEquals(LineType.FLEX, restored.lineType)
        assertEquals(2, restored.quotaBuckets.size)
        assertEquals("الإنترنت", restored.quotaBuckets[1].titleAr)
        // The decimal part of a data line has to survive the round trip.
        assertEquals(12.5, restored.quotaBuckets[1].remaining, 0.001)
        assertEquals(20.0, restored.quotaBuckets[1].total, 0.001)
        assertEquals("20 يناير 2027", restored.quotaBuckets[1].renewalDate)
        assertEquals(26, restored.quotaBuckets[1].daysToRenewal)
        assertEquals(1, restored.counters.size)
        assertEquals(111.0, restored.counters[0].used, 0.001)
    }

    @Test
    fun oneLinesReadingDoesNotOverwriteAnother() {
        val storage = Memory()
        val cache = AccountCache(storage)
        cache.save("01012345678", account("01012345678", "فليكس 70"))
        cache.save("01098765432", account("01098765432", "باقة داتا"))

        // v2.1.0 kept one reading under one key, so the second line replaced the first and every
        // switch began from an empty screen.
        assertEquals("فليكس 70", cache.load("01012345678")?.planName)
        assertEquals("باقة داتا", cache.load("01098765432")?.planName)
    }

    @Test
    fun clearingOneLineLeavesTheOthers() {
        val storage = Memory()
        val cache = AccountCache(storage)
        cache.save("01012345678", account("01012345678", "فليكس 70"))
        cache.save("01098765432", account("01098765432", "باقة داتا"))

        cache.clear("01012345678")

        assertNull(cache.load("01012345678"))
        assertNotNull(cache.load("01098765432"))
    }

    @Test
    fun aSignOutClearsEveryReading() {
        val storage = Memory()
        val cache = AccountCache(storage)
        cache.save("01012345678", account())
        cache.save("01098765432", account("01098765432"))
        storage.write("last-reading", AccountCache.encode(account("01011111111"))!!)

        cache.clearAll()

        assertNull(cache.load("01012345678"))
        assertNull(cache.load("01098765432"))
        assertNull(cache.load(null))
        assertEquals(0, storage.keys().size)
    }

    @Test
    fun theReadingV210LeftIsStillReadable() {
        val storage = Memory()
        // The key v2.1.0 wrote: one reading, no line id.
        storage.write("last-reading", AccountCache.encode(account("01011111111", "فليكس 100"))!!)

        val restored = AccountCache(storage).load(null)

        assertEquals("01011111111", restored?.phone)
        assertEquals("فليكس 100", restored?.planName)
    }

    @Test
    fun savingNothingForALineForgetsThatLine() {
        val storage = Memory()
        val cache = AccountCache(storage)
        cache.save("01012345678", account())

        cache.save("01012345678", null)

        assertNull(cache.load("01012345678"))
    }

    @Test
    fun anUnreadableCopyIsNoReading() {
        val storage = Memory()
        storage.write("last-reading:01012345678", "{not json")
        assertNull(AccountCache(storage).load("01012345678"))
        assertNull(AccountCache(Memory()).load("01012345678"))
    }
}
