package io.github.stardust.myvodafone.data

import io.github.stardust.myvodafone.core.security.MultiSessionStore
import io.github.stardust.myvodafone.core.security.SecretBox
import io.github.stardust.myvodafone.domain.model.LineType
import io.github.stardust.myvodafone.domain.model.SavedLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

/** Several lines, one active, and the session v1.0.4 left behind. */
class MultiSessionStoreTest {

    /** Stands in for the keystore, which a plain JVM test does not have. */
    private class PlainBox : SecretBox {
        override fun seal(plain: String): String =
            Base64.getEncoder().encodeToString(plain.toByteArray(Charsets.UTF_8))

        override fun open(stored: String): String? = try {
            String(Base64.getDecoder().decode(stored), Charsets.UTF_8)
        } catch (unreadable: Exception) {
            null
        }

        override fun reset() = Unit
    }

    private class Memory : MultiSessionStore.Storage {
        var value: String? = null
        override fun read(): String? = value
        override fun write(value: String) { this.value = value }
        override fun clear() { value = null }
    }

    private fun line(phone: String, label: String = "خطي") = SavedLine(
        id = phone,
        label = label,
        phone = phone,
        accessToken = "access-$phone",
        refreshToken = "refresh-$phone",
        expiresAt = 1_800_000_000_000L,
        lineType = LineType.FLEX,
        addedAt = 1_700_000_000_000L
    )

    /** The payload v1.0.4 wrote, sealed the same way it sealed it. */
    private fun legacySession(phone: String, box: SecretBox = PlainBox()): String =
        box.seal("{\"phone\":\"$phone\",\"access\":\"old-access\",\"refresh\":\"old-refresh\",\"expires\":1790000000000}")!!

    @Test
    fun keepsEveryLineAndWhichOneIsShown() {
        val storage = Memory()
        val store = MultiSessionStore(storage, PlainBox())
        store.saveLine(line("01011111111", "خطي"))
        store.saveLine(line("01022222222", "شريحة الداتا"))

        val restored = MultiSessionStore(storage, PlainBox()).load()
        assertEquals(2, restored.lines.size)
        assertEquals("01022222222", restored.activeLineId)
        assertEquals("شريحة الداتا", MultiSessionStore(storage, PlainBox()).active()!!.label)
    }

    @Test
    fun savingTheSameLineAgainReplacesIt() {
        val storage = Memory()
        val store = MultiSessionStore(storage, PlainBox())
        store.saveLine(line("01011111111"))
        store.saveLine(line("01011111111").renewed("new-access", "new-refresh", 1_900_000_000_000L))

        val snapshot = store.load()
        assertEquals(1, snapshot.lines.size)
        assertEquals("new-access", snapshot.lines[0].accessToken)
        assertEquals(1_900_000_000_000L, snapshot.lines[0].expiresAt)
    }

    @Test
    fun removingTheShownLineFallsBackToTheOtherOne() {
        val storage = Memory()
        val store = MultiSessionStore(storage, PlainBox())
        store.saveLine(line("01011111111"))
        store.saveLine(line("01022222222"))

        val after = store.remove("01022222222")
        assertEquals(1, after.lines.size)
        assertEquals("01011111111", after.activeLineId)
        assertNull(store.remove("01011111111").activeLineId)
    }

    @Test
    fun carriesTheSessionV1SavedSoNoOneSignsInAgain() {
        val storage = Memory()
        val store = MultiSessionStore(storage, PlainBox())
        var forgotten = false

        val migrated = store.migrateFromV1IfNeeded(
            legacy = { legacySession("01012345678") },
            forget = { forgotten = true }
        )

        assertTrue(migrated)
        assertTrue(forgotten)
        val snapshot = store.load()
        assertEquals(1, snapshot.lines.size)
        assertEquals("01012345678", snapshot.lines[0].phone)
        assertEquals("old-access", snapshot.lines[0].accessToken)
        assertEquals("old-refresh", snapshot.lines[0].refreshToken)
        assertEquals("01012345678", snapshot.activeLineId)
    }

    @Test
    fun migrationLeavesANewerSessionAlone() {
        val storage = Memory()
        val store = MultiSessionStore(storage, PlainBox())
        store.saveLine(line("01012345678"))

        val migrated = store.migrateFromV1IfNeeded(legacy = { legacySession("01012345678") })

        assertFalse(migrated)
        assertEquals(1, store.load().lines.size)
        assertEquals("access-01012345678", store.load().lines[0].accessToken)
    }

    @Test
    fun nothingToMigrateIsNotAFailure() {
        val storage = Memory()
        val store = MultiSessionStore(storage, PlainBox())
        var forgotten = false

        val migrated = store.migrateFromV1IfNeeded(legacy = { null }, forget = { forgotten = true })

        assertFalse(migrated)
        assertFalse(forgotten)
        assertTrue(store.load().lines.isEmpty())
    }

    @Test
    fun anUnreadableLegacyPayloadIsNotGuessedAt() {
        val storage = Memory()
        val store = MultiSessionStore(storage, PlainBox())
        assertFalse(store.migrateFromV1IfNeeded(legacy = { "not-a-sealed-value" }))
        assertTrue(store.load().lines.isEmpty())
    }

    @Test
    fun anUnreadableStoreIsNoLines() {
        val storage = Memory()
        storage.value = "%%%not sealed%%%"
        assertTrue(MultiSessionStore(storage, PlainBox()).load().lines.isEmpty())
        assertNotNull(MultiSessionStore(Memory(), PlainBox()).load())
    }
}
