package io.github.stardust.myvodafone.core.security

import io.github.stardust.myvodafone.domain.model.LineType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The saved numbers index, tested without a device: the codec, the order the sign-in screen draws,
 * and the two edits the manage sheet makes.
 */
class SavedAccountsIndexTest {

    /** An index over a string held in memory, so every method runs as it does on the phone. */
    private class InMemory(private var stored: String? = null) : SavedAccountsIndex.Storage {
        override fun read(): String? = stored
        override fun write(value: String) {
            stored = value
        }
    }

    private fun meta(id: String, label: String, used: Long, type: LineType = LineType.FLEX) =
        SavedAccountMeta(id = id, phone = id, label = label, lineType = type, lastUsedMillis = used)

    @Test
    fun theListSurvivesTheRoundTrip() {
        val items = listOf(
            meta("01012345678", "خطي", 5L),
            meta("01098765432", "شريحة الداتا", 9L, LineType.DATA_SIM)
        )
        val decoded = SavedAccountsIndex.decode(SavedAccountsIndex.encode(items))
        assertEquals(items.size, decoded.size)
        assertEquals("01098765432", decoded.first().id)
        assertEquals(LineType.DATA_SIM, decoded.first().lineType)
        assertEquals("شريحة الداتا", decoded.first().label)
    }

    @Test
    fun theMostRecentlyUsedNumberComesFirst() {
        val items = listOf(meta("01000000001", "أ", 10L), meta("01000000002", "ب", 30L), meta("01000000003", "ج", 20L))
        val decoded = SavedAccountsIndex.decode(SavedAccountsIndex.encode(items))
        assertEquals(listOf("01000000002", "01000000003", "01000000001"), decoded.map { it.id })
    }

    @Test
    fun signingInAgainKeepsTheNameThePersonGave() {
        val storage = InMemory()
        val index = SavedAccountsIndex(storage)
        index.upsert("01012345678", "راوتر البيت", LineType.FLEX, now = 1L)
        val after = index.upsert("01012345678", "", LineType.DATA_SIM, now = 2L)
        assertEquals(1, after.size)
        assertEquals("راوتر البيت", after.first().label)
        assertEquals(LineType.DATA_SIM, after.first().lineType)
        assertEquals(2L, after.first().lastUsedMillis)
    }

    @Test
    fun aNumberWithTheCountryCodeIsTheSameNumber() {
        val storage = InMemory()
        val index = SavedAccountsIndex(storage)
        index.upsert("01012345678", "خطي", LineType.FLEX, now = 1L)
        val after = index.upsert("+20 101 234 5678", "خطي", LineType.FLEX, now = 2L)
        assertEquals(1, after.size)
        assertEquals("01012345678", after.first().id)
    }

    @Test
    fun renamingChangesTheNameAndNothingElse() {
        val storage = InMemory()
        val index = SavedAccountsIndex(storage)
        index.upsert("01012345678", "خطي", LineType.FLEX, now = 1L)
        val after = index.rename("01012345678", "الشريحة الأساسية")
        assertEquals("الشريحة الأساسية", after.first().label)
        assertEquals(1L, after.first().lastUsedMillis)
    }

    @Test
    fun removingDropsOnlyThatNumber() {
        val storage = InMemory()
        val index = SavedAccountsIndex(storage)
        index.upsert("01000000001", "أ", LineType.FLEX, now = 1L)
        index.upsert("01000000002", "ب", LineType.FLEX, now = 2L)
        val after = index.remove("01000000001")
        assertEquals(listOf("01000000002"), after.map { it.id })
        assertEquals(listOf("01000000002"), index.list().map { it.id })
    }

    @Test
    fun touchingANumberMovesItToTheTop() {
        val storage = InMemory()
        val index = SavedAccountsIndex(storage)
        index.upsert("01000000001", "أ", LineType.FLEX, now = 1L)
        index.upsert("01000000002", "ب", LineType.FLEX, now = 2L)
        val after = index.touch("01000000001", now = 50L)
        assertEquals("01000000001", after.first().id)
    }

    @Test
    fun aBrokenFileDoesNotCostTheWholeList() {
        assertTrue(SavedAccountsIndex.decode(null).isEmpty())
        assertTrue(SavedAccountsIndex.decode("").isEmpty())
        assertTrue(SavedAccountsIndex.decode("{\"items\":[").isEmpty())
        // One unreadable entry is skipped; the readable one is still there.
        val partly = """[{"id":"","phone":""},{"id":"01012345678","phone":"01012345678","label":"خطي","lineType":"FLEX","lastUsed":3}]"""
        val decoded = SavedAccountsIndex.decode(partly)
        assertEquals(1, decoded.size)
        assertEquals("01012345678", decoded.first().id)
        assertEquals(LineType.FLEX, decoded.first().lineType)
    }
}
