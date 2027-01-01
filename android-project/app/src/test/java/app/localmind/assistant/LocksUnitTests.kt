package app.localmind.assistant

import app.localmind.assistant.data.files.AuthKey
import app.localmind.assistant.data.files.Durable
import app.localmind.assistant.data.files.FileSealer
import app.localmind.assistant.data.files.KeyWrapper
import app.localmind.assistant.data.files.LockBox
import app.localmind.assistant.data.files.Locks
import app.localmind.assistant.data.files.Locks.Item
import app.localmind.assistant.data.files.Locks.Kind
import app.localmind.assistant.data.files.Sealed
import app.localmind.assistant.data.files.SealedBox
import app.localmind.assistant.domain.notes.Note
import app.localmind.assistant.ui.notes.withLocked
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.random.Random

/** Stands in for the Keystore's fingerprint key: [secure] whether there's a screen lock; taking it off loses the key. */
internal class FakeFinger : AuthKey {
    var secure = true
    private var key: SecretKey? = null
    fun screenLockOff() { key = null }
    override fun possible() = secure
    override fun toWrap(): Cipher {
        key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        return Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key) }
    }
    override fun toUnwrap(iv: ByteArray): Cipher =
        Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key ?: throw AuthKey.Gone(), GCMParameterSpec(128, iv)) }
}

/** (2.99) What you lock: closed without your finger, whole after it, and never lost in between. */
class LocksUnitTests {
    @get:Rule val tmp = TemporaryFolder()

    private object Vault : KeyWrapper {
        override fun wrap(key: ByteArray) = key.reversedArray()
        override fun unwrap(wrapped: ByteArray) = wrapped.reversedArray()
        override fun inHardware() = true
    }

    private lateinit var files: File
    private lateinit var home: File
    private val finger = FakeFinger()
    private var now = 1_000L

    @Before fun start() {
        files = tmp.newFolder("files"); home = File(tmp.root, "locks")
        Sealed.install(File(tmp.root, "seal"), Vault) {}
        Sealed.turnOn(everything = true)
        open()
    }

    @After fun end() {
        Locks.close()
        Sealed.install(File(tmp.root, "none"), Vault)
        Locks.install(tmp.newFolder(), File(tmp.root, "none2"), finger) { now }
    }

    /** As the app starting. */
    private fun open(files: File = this.files, home: File = this.home, finger: FakeFinger = this.finger) = Locks.install(files, home, finger) { now }
    private fun unlock() = Locks.finish(Locks.begin())
    private fun file(name: String, text: String) = File(files, name).apply { parentFile!!.mkdirs(); Durable.writeText(this, text); setLastModified(1_700_000_000_000) }
    private fun locked(f: File) = LockBox.isLocked(f.readBytes())

    private fun lockNote(id: String, text: String) {
        Locks.writeBody(Kind.NOTE, id, text)
        Locks.put(Item(Kind.NOTE, id, text, 5, paths = listOf(Locks.bodyPath(Kind.NOTE, id))))
    }

    @Test
    fun `a locked file opens as it was, for its own key only, and any change shows`() {
        val pair = LockBox.newPair()
        for (size in listOf(0, 1, 16, 4097, 700_001)) {
            val plain = Random(size).nextBytes(size)
            val out = LockBox.seal(pair.public, plain)
            assertEquals(size + LockBox.OVERHEAD, out.size)
            assertArrayEquals(plain, LockBox.open(pair.private, out))
        }
        val out = LockBox.seal(pair.public, "a private note".toByteArray())
        for (i in out.indices step 7) assertThrows(Exception::class.java) { LockBox.open(pair.private, out.copyOf().also { it[i] = (it[i] + 1).toByte() }) }
        assertThrows(Exception::class.java) { LockBox.open(pair.private, out.copyOf(out.size - 1)) }
        assertThrows(Exception::class.java) { LockBox.open(pair.private, LockBox.MARK) }
        assertThrows(Exception::class.java) { LockBox.open(LockBox.newPair().private, out) }
        assertFalse(SealedBox.isSealed(out))
    }

    @Test
    fun `it can be written without your finger, and read only with it`() {
        unlock()
        lockNote("n1", "The combination is 4-8-15")
        assertEquals("The combination is 4-8-15", Locks.readBody(Kind.NOTE, "n1"))
        Locks.close()
        assertThrows(Locks.LockedException::class.java) { Locks.readBody(Kind.NOTE, "n1") }
        lockNote("n1", "Changed as it closed")
        open()
        assertFalse(Locks.isOpen)
        assertEquals("Changed as it closed", Locks.item(Kind.NOTE, "n1")!!.title)
        assertThrows(Locks.LockedException::class.java) { Locks.readBody(Kind.NOTE, "n1") }
        unlock()
        assertEquals("Changed as it closed", Locks.readBody(Kind.NOTE, "n1"))
        // Nothing of it, its title included, is in the open anywhere.
        tmp.root.walkTopDown().filter { it.isFile }.forEach { assertFalse(it.name, it.readBytes().decodeToString().contains("Changed as")) }
    }

    @Test
    fun `no screen lock, no locks`() {
        finger.secure = false
        assertThrows(IllegalStateException::class.java) { Locks.begin() }
    }

    @Test
    fun `a minute's grace, whether the screen went off, the app was frozen, or you came back`() {
        unlock()
        Locks.left(); now += 59_000; Locks.back()
        assertTrue(Locks.isOpen)
        // Time in the app doesn't count, nor does the last time away.
        now += 600_000; Locks.left(); now += 30_000; Locks.back()
        assertTrue(Locks.isOpen)
        // Frozen: the timer never ran, and the clock decides before anything shows.
        Locks.left(); now += 60_000; Locks.back()
        assertFalse(Locks.isOpen)
        Locks.left(); now += 90_000; Locks.back()
        unlock()
        Locks.back()
        assertTrue(Locks.isOpen)
    }

    @Test
    fun `closing hands over the last words first, then lets go`() {
        unlock()
        val said = mutableListOf<String>()
        val off = Locks.beforeClose { said += "before ${Locks.isOpen}" }
        Locks.onClose { said += "after ${Locks.isOpen}" }
        Locks.close()
        Locks.close()
        assertEquals(listOf("before true", "after false"), said)
        off(); unlock(); Locks.close()
        assertEquals(listOf("before true", "after false", "after false"), said)
    }

    @Test
    fun `a folder is locked where it is, new files in it too, and given back whole`() {
        val a = file("writing/p1/project.json", "{the binder}")
        val b = file("writing/p1/docs/d1.md", "Chapter one")
        val other = file("writing/p10/docs/d1.md", "Not this one")
        unlock()
        Locks.put(Item(Kind.PROJECT, "p1", "A novel", 9, paths = listOf("writing/p1")))
        Locks.move("writing/p1", lock = true)
        assertTrue(locked(a) && locked(b)); assertFalse(locked(other))
        assertEquals(1_700_000_000_000, b.lastModified())
        val c = file("writing/p1/docs/d2.md", "Chapter two")
        assertTrue(locked(c))
        // Sealing everything again, or undoing it, leaves locked files as they are.
        runBlocking { FileSealer.goThrough(listOf(files)) { _, _ -> } }
        assertTrue(locked(a) && locked(c))
        Locks.close()
        assertThrows(Exception::class.java) { Sealed.readText(b) }
        // A move back needs it open, and changes nothing when it isn't.
        runCatching { Locks.move("writing/p1", lock = false) }
        assertTrue(locked(a) && locked(b) && locked(c))
        unlock()
        Locks.move("writing/p1", lock = false); Locks.drop(Kind.PROJECT, "p1")
        Locks.close()
        assertEquals(listOf("{the binder}", "Chapter one", "Chapter two"), listOf(a, b, c).map { Sealed.readText(it) })
        assertTrue(listOf(a, b, c).all { SealedBox.isSealed(it.readBytes()) })
    }

    @Test
    fun `a lock taken off while the file is being saved leaves it readable`() {
        val ink = file("ink/a.ink", "page 0")
        repeat(25) { round ->
            unlock()
            Locks.put(Item(Kind.NOTE, "a", "By hand", 9, paths = listOf("ink/a.ink")))
            Locks.move("ink/a.ink", lock = true)
            val saving = kotlin.concurrent.thread { repeat(20) { Durable.writeText(ink, "page $round.$it") } }
            val other = kotlin.concurrent.thread { repeat(5) { lockNote("b$it", "Another") } }
            Locks.release(Kind.NOTE, "a", listOf("ink/a.ink"))
            saving.join(); other.join()
            Locks.close()
            assertEquals("page $round.19", Sealed.readText(ink))
            assertNull(Locks.item(Kind.NOTE, "a"))
            assertEquals(5, Locks.status.value.items.size)
        }
        assertThrows(Locks.LockedException::class.java) { Locks.release(Kind.NOTE, "b1", listOf("locked/note/b1.json")) }
        assertTrue(Locks.isLocked(Kind.NOTE, "b1") && locked(File(files, "locked/note/b1.json")))
    }

    @Test
    fun `cut off half way, the next start finishes it without your finger`() {
        unlock()
        val a = file("writing/p1/project.json", "{the binder}")
        val b = file("writing/p1/docs/d1.md", "Chapter one")
        Locks.put(Item(Kind.PROJECT, "p1", "A novel", 9, paths = listOf("writing/p1")))
        open()
        Locks.tidy()
        assertTrue(locked(a) && locked(b))
        unlock()
        assertEquals("Chapter one", Sealed.readText(b))
    }

    @Test
    fun `the screen lock taken off - back with the copy, and plainly gone without`() {
        unlock(); lockNote("n1", "Kept")
        finger.screenLockOff(); open()
        unlock()
        assertEquals("Kept", Locks.readBody(Kind.NOTE, "n1"))
        open(); unlock()
        assertEquals("Kept", Locks.readBody(Kind.NOTE, "n1"))
        // Without the copy, only the finger.
        Locks.setInBackups(false)
        assertFalse(File(files, "locked/key").exists())
        open(); unlock()
        assertEquals("Kept", Locks.readBody(Kind.NOTE, "n1"))
        finger.screenLockOff(); open()
        assertTrue(assertThrows(IllegalStateException::class.java) { Locks.begin() }.message!!.contains("can't be opened any more"))
    }

    @Test
    fun `the copy goes only once the finger's key is known to open it`() {
        unlock(); lockNote("n1", "Kept")
        Locks.setInBackups(false)
        assertTrue(File(files, "locked/key").exists())
        open(); unlock()
        assertFalse(File(files, "locked/key").exists())
        Locks.setInBackups(true)
        assertTrue(SealedBox.isSealed(File(files, "locked/key").readBytes()))
        Locks.close()
        Locks.setInBackups(false)
        assertThrows(Locks.LockedException::class.java) { Locks.setInBackups(true) }
    }

    @Test
    fun `a backup carries them locked, to a device with no lock yet or one of its own`() {
        unlock(); lockNote("n1", "First"); lockNote("n2", "Second")
        val doc = file("writing/p1/docs/d1.md", "Chapter one")
        Locks.put(Item(Kind.PROJECT, "p1", "A novel", 9, paths = listOf("writing/p1"))); Locks.move("writing/p1", lock = true)
        assertTrue(locked(doc))
        Locks.close()
        val text = Locks.backupText()!!
        // Inside the backup's own password their titles show; their words don't, even there.
        assertFalse(text.contains("Chapter one"))

        // A new tablet: nothing locked before. Their key becomes its own, under its own finger.
        val files2 = tmp.newFolder("files2"); val finger2 = FakeFinger()
        open(files2, File(tmp.root, "l2"), finger2)
        assertEquals(2, Locks.restore(text) { it.id == "n2" })
        assertNull(Locks.item(Kind.NOTE, "n2"))
        assertFalse(Locks.isOpen)
        assertThrows(Locks.LockedException::class.java) { Locks.readBody(Kind.NOTE, "n1") }
        unlock()
        assertEquals("First", Locks.readBody(Kind.NOTE, "n1"))
        assertEquals("Chapter one", Sealed.readText(File(files2, "writing/p1/docs/d1.md")))
        assertEquals(1, Locks.restore(text) { false })

        // One with its own lock keeps its own key.
        val files3 = tmp.newFolder("files3")
        open(files3, File(tmp.root, "l3"), FakeFinger())
        unlock(); lockNote("mine", "Mine"); Locks.close()
        assertEquals(3, Locks.restore(text) { false })
        unlock()
        assertEquals(listOf("Mine", "First", "Second"), listOf("mine", "n1", "n2").map { Locks.readBody(Kind.NOTE, it) })
    }

    @Test
    fun `nothing is locked, or brought back locked, on a tablet that isn't sealed`() {
        unlock(); lockNote("n1", "First")
        val text = Locks.backupText()!!
        Sealed.install(File(tmp.root, "plain"), Vault) {}
        val files2 = tmp.newFolder("files2")
        open(files2, File(tmp.root, "l2"), FakeFinger())
        assertThrows(IllegalStateException::class.java) { Locks.restore(text) { false } }
        assertThrows(IllegalStateException::class.java) { Locks.begin() }
        assertEquals(0, files2.walkTopDown().count { it.isFile })
    }

    @Test
    fun `kept out of backups means out`() {
        unlock(); lockNote("n1", "First"); Locks.setInBackups(false)
        assertNull(Locks.backupText())
    }

    @Test
    fun `a crafted backup writes only where its items belong`() {
        unlock(); lockNote("n1", "First"); lockNote("bad", "Second")
        Locks.put(Item(Kind.PROJECT, "p1", "A novel", 9, paths = listOf("writing/p1")))
        file("writing/p1/docs/d1.md", "Chapter one")
        val text = Locks.backupText()!!
        val files2 = tmp.newFolder("files2")
        for ((from, to) in listOf(
            "writing/p1" to "writing/p2", "writing/p1/docs" to "writing/p1/../../../out", "\"writing/p1\"" to "\"../out\"",
            "locked/note/bad.json" to "notes.json", "\"bad\"" to "\"../bad\"", "locked/note/n1.json" to "locked/index.json"
        )) {
            val crafted = text.replace(from, to)
            assertFalse(crafted == text)
            files2.deleteRecursively(); files2.mkdirs()
            open(files2, File(tmp.root, "l-${to.hashCode()}"), FakeFinger())
            runCatching { Locks.restore(crafted) { false } }
            val wrote = files2.walkTopDown().filter { it.isFile }.map { it.relativeTo(files2).path }.toSet()
            assertEquals(to, emptySet<String>(), wrote - setOf("locked/index.json", "locked/key", "locked/note/n1.json", "locked/note/bad.json", "writing/p1/docs/d1.md"))
            assertFalse(File(tmp.root, "out").exists() || File(tmp.root.parentFile, "out").exists())
            // Its own list is still its own, whatever the backup called a file.
            assertTrue(!File(files2, "locked/index.json").exists() || SealedBox.isSealed(File(files2, "locked/index.json").readBytes()))
        }
    }

    @Test
    fun `undoing sealing waits for the locks to come off, and leaves no key behind`() {
        unlock(); lockNote("n1", "First")
        assertThrows(IllegalStateException::class.java) { Locks.forgetKeys() }
        Locks.drop(Kind.NOTE, "n1"); Locks.body(Kind.NOTE, "n1").delete()
        Locks.forgetKeys()
        assertFalse(File(files, "locked/key").exists() || File(home, "private").exists() || File(home, "public").exists())
        // And locking can start again.
        unlock(); lockNote("n2", "Again"); open(); unlock()
        assertEquals("Again", Locks.readBody(Kind.NOTE, "n2"))
    }

    @Test
    fun `titles can be hidden while it's closed, and locked notes sit by date`() {
        unlock(); lockNote("n1", "Passport\nnumber")
        assertEquals("Passport", Locks.item(Kind.NOTE, "n1")!!.title)
        Locks.setHideTitles(true)
        fun title() = Locks.status.value.let { it.titleOf(it.items.single()) }
        assertEquals("Passport", title())
        Locks.close()
        assertEquals("Locked note", title())
        val notes = listOf(Note("p", "pinned", 1, pinned = true), Note("c", "c", 9), Note("a", "a", 2))
        assertEquals(notes.map { it.id }, withLocked(notes, emptyList()).map { it.key })
        assertEquals(listOf("lp", "p", "c", "l", "a"), withLocked(notes, listOf(Item(Kind.NOTE, "l", "", 5), Item(Kind.NOTE, "lp", "", 3, pinned = true))).map { it.key })
        // One in both for a moment, as it's locked, is there once: twice would close the app.
        assertEquals(listOf("p", "c", "a"), withLocked(notes, listOf(Item(Kind.NOTE, "a", "", 2))).map { it.key })
    }
}
