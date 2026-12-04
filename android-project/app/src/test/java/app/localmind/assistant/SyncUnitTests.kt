package app.localmind.assistant

import app.localmind.assistant.domain.sync.KindMerge
import app.localmind.assistant.domain.sync.PeerMemory
import app.localmind.assistant.domain.sync.SyncRec
import app.localmind.assistant.domain.sync.SyncRules
import app.localmind.assistant.domain.sync.SyncSet
import app.localmind.assistant.domain.sync.SyncSnapshot
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.SecureRandom

/** (1.89) Devices in step: merging, deletions, conflicts, rollback, and the pairing code. */
class SyncUnitTests {

    private fun rec(id: String, at: Long, text: String) = SyncRec(id, at, """{"id":"$id","text":"$text"}""")

    /** A device in the tests: its items and deletions, and its memory of the other device. */
    private class Dev {
        var items = listOf<SyncRec>()
        var tombs = mapOf<String, Long>()
        var lastRemote: Map<String, String>? = null
        var lastResult: Map<String, String>? = null
        var published = setOf<String>()

        fun publish(now: Long): SyncSet {
            tombs = SyncRules.localTombs(published, items.map { it.id }.toSet(), tombs, now)
            published = items.map { it.id }.toSet()
            return SyncSet(items, tombs)
        }

        fun merge(other: SyncSet, now: Long, copies: Boolean = true): KindMerge {
            tombs = SyncRules.localTombs(published, items.map { it.id }.toSet(), tombs, now)
            val m = SyncRules.mergeKind(items, tombs, other, lastRemote, lastResult, copies)
            items = m.items + m.copies.map { (id, r) -> r.copy(id = id) }
            tombs = m.tombs
            lastRemote = m.remoteHashes
            lastResult = items.associate { it.id to SyncRules.hash(it.body) }
            return m
        }

        fun text(id: String) = items.firstOrNull { it.id == id }?.body
    }

    /** Both devices publish and merge each other's, as the Lobster would carry them. */
    private fun round(a: Dev, b: Dev, now: Long) {
        val fromA = a.publish(now)
        val fromB = b.publish(now)
        a.merge(fromB, now)
        b.merge(fromA, now)
    }

    @Test
    fun newItemsTravelBothWays() {
        val a = Dev().apply { items = listOf(rec("n1", 1, "from a")) }
        val b = Dev().apply { items = listOf(rec("n2", 2, "from b")) }
        round(a, b, 10)
        assertEquals(setOf("n1", "n2"), a.items.map { it.id }.toSet())
        assertEquals(setOf("n1", "n2"), b.items.map { it.id }.toSet())
    }

    @Test
    fun anEditOnOneSideIsTakenAndNotUndoneByAPeerThatHasntCaughtUp() {
        val a = Dev().apply { items = listOf(rec("n1", 1, "v1")) }
        val b = Dev()
        round(a, b, 10)
        // a edits; b hasn't seen it yet and publishes its (old) copy: a must keep its edit.
        a.items = listOf(rec("n1", 20, "v2"))
        a.merge(b.publish(21), 21)
        assertEquals(rec("n1", 20, "v2").body, a.text("n1"))
        // Then b catches up.
        b.merge(a.publish(22), 22)
        assertEquals(rec("n1", 20, "v2").body, b.text("n1"))
    }

    @Test
    fun editsOnBothSidesKeepTheLaterAndOneCopyOfTheOther() {
        val a = Dev().apply { items = listOf(rec("n1", 1, "v1")) }
        val b = Dev()
        round(a, b, 10)
        a.items = listOf(rec("n1", 30, "a's edit"))
        b.items = listOf(rec("n1", 40, "b's edit"))
        round(a, b, 50)
        round(a, b, 60)
        // Both have b's (later) edit under the id, and the same single copy of a's.
        assertEquals(rec("n1", 40, "b's edit").body, a.text("n1"))
        assertEquals(a.items.map { it.id }.toSet(), b.items.map { it.id }.toSet())
        assertEquals(2, a.items.size)
        val copy = a.items.first { it.id != "n1" }
        assertTrue(copy.body.contains("a's edit"))
    }

    @Test
    fun aDeleteTravelsUnlessTheOtherSideEditedLater() {
        val a = Dev().apply { items = listOf(rec("n1", 1, "keep"), rec("n2", 1, "bye")) }
        val b = Dev()
        round(a, b, 10)
        a.items = a.items.filter { it.id != "n2" }
        round(a, b, 20)
        assertNull(b.text("n2"))
        assertTrue(b.tombs.containsKey("n2"))

        // b deletes n1 at 30, but a edited it at 35: the edit wins on both.
        b.items = emptyList()
        a.items = listOf(rec("n1", 35, "edited"))
        b.publish(30)
        round(a, b, 40)
        round(a, b, 45)
        assertEquals(rec("n1", 35, "edited").body, a.text("n1"))
        assertEquals(rec("n1", 35, "edited").body, b.text("n1"))
    }

    @Test
    fun oldDeletionsAreForgotten() {
        val day = 24 * 60 * 60 * 1000L
        val tombs = SyncRules.localTombs(setOf("a", "b"), setOf("b"), mapOf("old" to 0L), now = 100 * day)
        assertEquals(setOf("a"), tombs.keys)
    }

    @Test
    fun snapshotsAreCheckedBeforeMerging() {
        val me = SyncRules.newDeviceId()
        val peer = SyncRules.newDeviceId()
        assertTrue(SyncRules.isDeviceId(peer))
        val s = SyncSnapshot(device = peer, seq = 5, at = 1)
        assertTrue(SyncRules.accept(s, me, null))
        assertTrue(SyncRules.accept(s, me, PeerMemory(seq = 4)))
        // An older or the same snapshot put back is refused: no rolling a device back.
        assertFalse(SyncRules.accept(s, me, PeerMemory(seq = 5)))
        assertFalse(SyncRules.accept(s.copy(device = me), me, null))
        assertFalse(SyncRules.accept(s.copy(device = "../x"), me, null))
        assertFalse(SyncRules.accept(s.copy(v = 2), me, null))
    }

    @Test
    fun theCodeRoundTripsAndCatchesTypos() {
        repeat(50) {
            val secret = SyncRules.newSecret(SecureRandom())
            val code = SyncRules.code(secret)
            assertEquals(27 + 6, code.length)
            assertArrayEquals(secret, SyncRules.secretOf(code))
            assertArrayEquals(secret, SyncRules.secretOf(code.lowercase().replace(" ", "-")))
            assertArrayEquals(secret, SyncRules.secretOf(SyncRules.QR_PREFIX + code))
        }
        val code = SyncRules.code(ByteArray(16) { it.toByte() })
        val typo = code.replaceFirst(code[0], if (code[0] == 'A') 'B' else 'A')
        assertNull(SyncRules.secretOf(typo))
        assertNull(SyncRules.secretOf("too short"))
    }
}
