package app.localmind.assistant

import app.localmind.assistant.domain.sync.KindMerge
import app.localmind.assistant.domain.sync.PeerMemory
import app.localmind.assistant.domain.sync.SyncRec
import app.localmind.assistant.domain.sync.SyncRules
import app.localmind.assistant.domain.sync.SyncSet
import app.localmind.assistant.domain.sync.SyncSnapshot
import app.localmind.assistant.domain.sync.SyncState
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
            val m = SyncRules.mergeKind(items, tombs, other, lastRemote, lastResult, copies, now)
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

    // --- (2.95.9) from the outside review ---

    private val me = "a".repeat(16)
    private val peer = "b".repeat(16)
    private val day = 24L * 60 * 60 * 1000
    /** A date past the clock floor, so another device's dates are judged. */
    private val today = SyncRules.CLOCK_FLOOR + 30 * day

    private fun hashes(vararg r: SyncRec) = mapOf("notes" to r.associate { it.id to SyncRules.hash(it.body) })

    @Test
    fun aChangeThatCouldntBeSavedIsTakenNextTime() {
        val old = rec("n1", 1, "old")
        val new = rec("n1", 2, "new")
        val before = SyncState(peers = mapOf(peer to PeerMemory(seq = 4, remote = hashes(old), result = hashes(old))))
        val merged = SyncState(peers = mapOf(peer to PeerMemory(seq = 5, remote = hashes(new), result = hashes(new))))
        val snap = SyncSnapshot(device = peer, seq = 5, at = 2, kinds = mapOf("notes" to SyncSet(listOf(new))))

        // Remembered as taken though it wasn't saved: refused from then on, and if sent again, ignored.
        val lost = merged.peers.getValue(peer)
        assertFalse(SyncRules.accept(snap, me, lost))
        val ignored = SyncRules.mergeKind(listOf(old), emptyMap(), snap.kinds.getValue("notes"), lost.remote["notes"], lost.result["notes"], true, today)
        assertEquals(old.body, ignored.items.single().body)

        // Held: read again, and taken.
        val held = SyncRules.hold(before, merged, setOf("notes")).peers.getValue(peer)
        assertTrue(SyncRules.accept(snap, me, held))
        val taken = SyncRules.mergeKind(listOf(old), emptyMap(), snap.kinds.getValue("notes"), held.remote["notes"], held.result["notes"], true, today)
        assertEquals(new.body, taken.items.single().body)
        assertTrue(taken.copies.isEmpty())
    }

    @Test
    fun onlyTheKindThatFailedIsHeld() {
        val a = mapOf("x" to "1")
        val b = mapOf("x" to "2")
        val quiet = "c".repeat(16)
        val before = SyncState(peers = mapOf(peer to PeerMemory(seq = 4, remote = mapOf("notes" to a), result = mapOf("notes" to a)), quiet to PeerMemory(seq = 9)))
        val after = SyncState(peers = mapOf(
            peer to PeerMemory(seq = 5, remote = mapOf("notes" to b, "cards" to b), result = mapOf("notes" to b, "cards" to b)), quiet to PeerMemory(seq = 9)))
        assertEquals(after, SyncRules.hold(before, after, emptySet()))
        val held = SyncRules.hold(before, after, setOf("notes"))
        val p = held.peers.getValue(peer)
        assertEquals(4L, p.seq)
        assertEquals(a, p.remote["notes"])
        assertEquals(b, p.remote["cards"])
        assertEquals(PeerMemory(seq = 9), held.peers.getValue(quiet))
        // A peer met for the first time: that kind is as if never seen.
        val first = SyncRules.hold(SyncState(), after, setOf("notes")).peers.getValue(peer)
        assertEquals(0L, first.seq)
        assertNull(first.remote["notes"])
    }

    @Test
    fun aDeletionFromAClockSetYearsAheadIsForgottenInTime() {
        val far = today + 3650 * day
        val first = SyncRules.mergeKind(emptyList(), emptyMap(), SyncSet(tombs = mapOf("n1" to far)), emptyMap(), emptyMap(), true, today)
        assertEquals(today, first.tombs["n1"])
        // Sent again later: still counted from when it was first seen.
        val again = SyncRules.mergeKind(emptyList(), first.tombs, SyncSet(tombs = mapOf("n1" to far)), emptyMap(), emptyMap(), true, today + 5 * day)
        assertEquals(today, again.tombs["n1"])
        assertTrue(SyncRules.localTombs(emptySet(), emptySet(), again.tombs, today + 91 * day).isEmpty())
        // One already kept with such a date, on this device, comes right too.
        assertEquals(mapOf("n1" to today), SyncRules.localTombs(emptySet(), emptySet(), mapOf("n1" to far), today))
    }

    @Test
    fun aDeviceWhoseOwnClockIsWrongDoesntRedateOthersDeletions() {
        val good = today
        val m = SyncRules.mergeKind(emptyList(), emptyMap(), SyncSet(tombs = mapOf("n1" to good)), emptyMap(), emptyMap(), true, 5 * day)
        assertEquals(good, m.tombs["n1"])
        assertEquals(mapOf("n1" to good), SyncRules.localTombs(emptySet(), emptySet(), m.tombs, 5 * day))
    }

    @Test
    fun deletionsAreHeldToTheSameLimitsAsItems() {
        fun snap(tombs: Map<String, Long>) = SyncSnapshot(device = peer, seq = 5, at = 2, kinds = mapOf("notes" to SyncSet(tombs = tombs)))
        val many = (0..SyncRules.MAX_ITEMS).associate { "t$it" to today + it }
        assertTrue(SyncRules.accept(snap(mapOf("n1" to 1L)), me, null))
        assertFalse(SyncRules.accept(snap(many), me, null))
        assertFalse(SyncRules.accept(snap(mapOf("x".repeat(129) to 1L)), me, null))
        assertFalse(SyncRules.accept(snap(mapOf(" " to 1L)), me, null))
        // What this device keeps, and sends, always fits: the oldest go.
        val kept = SyncRules.localTombs(emptySet(), emptySet(), many, today)
        assertEquals(SyncRules.MAX_ITEMS, kept.size)
        assertFalse("t0" in kept)
        assertTrue(SyncRules.accept(snap(kept), me, null))
    }
}
