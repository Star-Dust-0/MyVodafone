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

/** Saving, restoring and clearing the last reading. */
class AccountCacheTest {

    private class Memory : AccountCache.Storage {
        var value: String? = null
        override fun read(): String? = value
        override fun write(value: String) { this.value = value }
        override fun clear() { value = null }
    }

    private fun account() = AccountSnapshot(
        name = "حسابي",
        phone = "01012345678",
        planName = "فليكس 70",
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
        cache.save(account())

        val restored = cache.load()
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
    fun clearingRemovesTheReading() {
        val storage = Memory()
        val cache = AccountCache(storage)
        cache.save(account())
        cache.clear()
        assertNull(storage.read())
        assertNull(cache.load())
    }

    @Test
    fun anUnreadableCopyIsNoReading() {
        val storage = Memory()
        storage.value = "{not json"
        assertNull(AccountCache(storage).load())
        assertNull(AccountCache(Memory()).load())
    }
}
