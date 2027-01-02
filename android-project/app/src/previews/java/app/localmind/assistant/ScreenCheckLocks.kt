package app.localmind.assistant

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.localmind.assistant.data.attachments.AttachmentStore
import app.localmind.assistant.data.chat.ChatLocks
import app.localmind.assistant.data.files.KeyWrapper
import app.localmind.assistant.data.files.LockBox
import app.localmind.assistant.data.files.Locks
import app.localmind.assistant.data.files.Locks.Kind
import app.localmind.assistant.data.files.Sealed
import app.localmind.assistant.data.ink.InkStore
import app.localmind.assistant.data.local.ConversationEntity
import app.localmind.assistant.data.local.LocalMindDatabase
import app.localmind.assistant.data.local.MessageEntity
import app.localmind.assistant.data.meaning.ChatBusy
import app.localmind.assistant.data.tools.NotesStore
import app.localmind.assistant.data.write.WritingStore
import app.localmind.assistant.domain.attachments.Attachments
import app.localmind.assistant.domain.notes.Note
import app.localmind.assistant.domain.write.Binder
import app.localmind.assistant.domain.write.BinderNode
import app.localmind.assistant.domain.write.Shape
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.SQLiteMode
import java.io.File

/** (2.99) Notes, chats and Write projects locked in the app's own stores, with the fingerprint stood in for. */
@RunWith(RobolectricTestRunner::class)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class)
class ScreenCheckLocks {
    private object Vault : KeyWrapper {
        override fun wrap(key: ByteArray) = key.reversedArray()
        override fun unwrap(wrapped: ByteArray) = wrapped.reversedArray()
        override fun inHardware() = true
    }

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val seal = File(context.noBackupFilesDir, "seal")
    private val finger = FakeFinger()
    private var now = 1_000L

    private fun start() { Sealed.install(seal, Vault) {}; Locks.install(context.filesDir, File(context.noBackupFilesDir, "locks"), finger) { now } }
    private fun unlock() = Locks.finish(Locks.begin())
    private fun later(what: String, done: () -> Boolean) {
        repeat(150) { if (done()) return; Thread.sleep(30) }
        throw AssertionError("$what never happened")
    }
    private fun anywhere(words: String) = context.filesDir.walkTopDown().filter { it.isFile }.any { it.readBytes().decodeToString().contains(words) }
    private fun lockedFile(path: String) = File(context.filesDir, path).let { it.isFile && LockBox.isLocked(it.readBytes()) }

    @Before fun begin() { start(); Sealed.turnOn(everything = true) }
    @After fun end() { Locks.close(); ChatBusy.end(); seal.deleteRecursively(); start() }

    @Test
    fun `a typed note`() {
        var notes = NotesStore(context)
        val other = notes.add("Milk, eggs")
        val n = notes.add("Passport number\nX1234567")
        unlock()
        notes.lock(n.id)
        assertEquals(listOf(other.id), notes.notes.value.map { it.id })
        assertTrue(notes.search("passport").isEmpty())
        assertEquals("Passport number", Locks.item(Kind.NOTE, n.id)!!.title)
        assertTrue(lockedFile("locked/note/${n.id}.json"))
        assertEquals("Passport number\nX1234567", notes.get(n.id)!!.text)
        // Typed as it closes: kept, and not readable.
        notes.save(notes.get(n.id)!!.copy(text = "Passport number\nY7654321"))
        Locks.close()
        notes.save(n.copy(text = "New passport\nZ1"))
        assertNull(notes.get(n.id))
        // The same note from another device, or an old backup, doesn't bring a plain one back.
        notes.applySync(listOf(n), emptySet(), emptyMap())
        assertEquals(listOf(other.id), notes.notes.value.map { it.id })
        start()
        notes = NotesStore(context)
        assertEquals(listOf(other.id), notes.notes.value.map { it.id })
        assertNull(notes.get(n.id))
        unlock()
        assertEquals("New passport\nZ1", notes.get(n.id)!!.text)
        // Deleted, and Undo: locked again.
        val gone = notes.remove(n.id)!!
        assertNull(Locks.item(Kind.NOTE, n.id)); assertFalse(File(context.filesDir, "locked/note/${n.id}.json").exists())
        assertEquals("waiting, and still locked", listOf(gone), Locks.status.value.gone(Kind.NOTE).map { it.id })
        assertTrue(Locks.status.value.of(Kind.NOTE).isEmpty() && lockedFile("locked/note/$gone.json"))
        assertEquals(n.id, notes.putBack(gone))
        assertEquals(1, notes.notes.value.size)
        assertEquals("New passport\nZ1", notes.get(n.id)!!.text)
        // The lock off: an ordinary note, after a restart too.
        notes.unlock(n.id)
        Locks.close(); start()
        notes = NotesStore(context)
        assertEquals("New passport\nZ1", notes.get(n.id)!!.text)
        assertEquals(2, notes.notes.value.size)
        assertFalse(File(context.filesDir, "locked/note/${n.id}.json").exists())
    }

    /** (3.0.7) Nothing of a locked note is left readable by its earlier copies, nor by its being deleted. */
    @Test
    fun `a locked note's copies, and one deleted`() {
        val notes = NotesStore(context)
        val long = "Zanzibar account " + "9".repeat(200)
        val n = notes.add(long)
        notes.save(n.copy(text = "short"))
        assertEquals(listOf(long), notes.copies(n.id).map { it.text })
        val file = "notes/history/${n.id}.json"
        unlock()
        notes.lock(n.id)
        assertTrue("its copies are locked with it", lockedFile(file))
        assertEquals(listOf(long), notes.copies(n.id).map { it.text })
        // A copy kept while it's locked is locked as it's written.
        notes.save(notes.get(n.id)!!.copy(text = "other words " + "8".repeat(200))); notes.save(notes.get(n.id)!!.copy(text = "few"))
        assertEquals(2, notes.copies(n.id).size); assertTrue(lockedFile(file))
        assertFalse("and never in an ordinary part of a backup", notes.keptText().contains("anzibar"))
        val key = notes.remove(n.id)!!
        assertFalse(notes.keptText().contains("few"))
        Locks.close()
        assertFalse(anywhere("anzibar"))
        // Closed, nothing of it can be read, and nothing is lost by trying.
        assertTrue(runCatching { notes.copies(n.id) }.exceptionOrNull() is Locks.LockedException)
        assertTrue(runCatching { notes.putBack(key) }.exceptionOrNull() is Locks.LockedException)
        assertEquals(1, Locks.status.value.gone(Kind.NOTE).size)
        unlock()
        assertEquals(n.id, notes.putBack(key))
        assertEquals("few", notes.get(n.id)!!.text); assertEquals(2, notes.copies(n.id).size)
        // For good: no file of it stays.
        notes.forget(notes.remove(n.id)!!)
        assertTrue(Locks.status.value.items.isEmpty())
        assertFalse(File(context.filesDir, file).exists()); assertEquals(0, File(context.filesDir, "locked/note").listFiles()!!.size)
        // The lock off: its copies are ordinary again.
        val m = notes.add(long); notes.save(m.copy(text = "short")); notes.ensureSaved(); notes.lock(m.id); notes.unlock(m.id)
        Locks.close()
        assertEquals(listOf(long), notes.copies(m.id).map { it.text })
    }

    @Test
    fun `a handwritten note, its pages with it`() = runBlocking {
        val notes = NotesStore(context); val ink = InkStore(context)
        val doc = ink.blank(); ink.save(doc)
        later("its pages' file") { File(context.filesDir, "ink/${doc.id}.ink").isFile }
        val n = Note("hand", "", 5, ink = doc.id)
        notes.save(n)
        unlock(); notes.lock(n.id)
        assertTrue(lockedFile("ink/${doc.id}.ink"))
        assertNotNull(ink.load(doc.id))
        Locks.close()
        assertNull(ink.load(doc.id))
        assertNull(ink.unreadable(doc.id))
        // Tidying leaves pages no listed note names.
        File(context.filesDir, "ink/${doc.id}.ink").setLastModified(1)
        ink.sweep(emptySet())
        assertTrue(lockedFile("ink/${doc.id}.ink"))
        assertFalse(ink.backupText().contains(doc.id))
        // Written as it closes: on the disk, locked, and out of the memory.
        ink.save(doc.copy(updatedAt = 77))
        later("the last save") { runBlocking { ink.load(doc.id) } == null }
        unlock()
        assertEquals(77L, ink.load(doc.id)!!.updatedAt)
        notes.unlock(n.id)
        Locks.close()
        assertFalse(lockedFile("ink/${doc.id}.ink"))
        assertNotNull(InkStore(context).load(doc.id))
        Unit
    }

    private fun message(id: String, chat: String, text: String, at: Long) = MessageEntity(
        id = id, conversationId = chat, role = "USER", content = text, status = "COMPLETE", errorCode = null, parentMessageId = null, modelIdUsed = null,
        personaIdUsed = null, isCloudResponse = false, promptTokens = 0, completionTokens = 0, generationSpeedTps = 0f, createdAt = at, updatedAt = at
    )

    @Test
    fun `a chat, put away as it closes and after being killed open`() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, LocalMindDatabase::class.java).allowMainThreadQueries().build()
        val dao = db.dao()
        dao.upsertConversation(ConversationEntity("c1", "Salary talk", "p", "m", "So far", null, false, 1, 5))
        dao.upsertConversation(ConversationEntity("c2", "Weather", "p", "m", null, null, false, 1, 6))
        dao.insertMessage(message("m1", "c1", "What should I ask for?", 1)); dao.insertMessage(message("m2", "c1", "More", 2)); dao.insertMessage(message("m3", "c2", "Rain?", 3))
        val whole = dao.getConversationById("c1") to dao.getMessagesForConversation("c1")
        val locks = ChatLocks(db, dao)
        unlock(); locks.lock("c1")
        assertEquals(listOf("c2"), dao.getAllConversations().map { it.id }); assertEquals(listOf("m3"), dao.getAllMessages().map { it.id })
        assertEquals("Salary talk", Locks.item(Kind.CHAT, "c1")!!.title)
        assertFalse(anywhere("What should I ask"))

        locks.bringOut("c1")
        assertEquals(whole, dao.getConversationById("c1") to dao.getMessagesForConversation("c1"))
        // A reply being written is let finish before it's put away.
        ChatBusy.begin()
        Locks.close()
        Thread.sleep(200)
        dao.insertMessage(message("m4", "c1", "The end of the reply", 4))
        assertNotNull(dao.getConversationById("c1"))
        ChatBusy.end()
        later("the chat put away") { runBlocking { dao.getConversationById("c1") } == null }

        // Killed with it open: the next start puts away what it had by then, with no finger.
        unlock(); locks.bringOut("c1")
        assertEquals(3, dao.getMessagesForConversation("c1").size)
        dao.insertMessage(message("m5", "c1", "After", 5))
        start()
        locks.putAway()
        assertNull(dao.getConversationById("c1"))
        unlock(); locks.bringOut("c1")
        assertEquals(listOf("m1", "m2", "m4", "m5"), dao.getMessagesForConversation("c1").map { it.id })
        // Open again before it could be put away: it stays.
        locks.putAway()
        assertNotNull(dao.getConversationById("c1"))
        locks.unlock("c1")
        Locks.close(); locks.putAway()
        assertNotNull(dao.getConversationById("c1")); assertFalse(Locks.isLocked(Kind.CHAT, "c1"))
        db.close()
    }

    @Test
    fun `a chat's photos are locked with it, and not taken for left behind`() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, LocalMindDatabase::class.java).allowMainThreadQueries().build()
        val name = "photo-1a2b.jpg"
        val photo = File(context.filesDir, "attachments/$name").apply { parentFile!!.mkdirs(); writeBytes(ByteArray(5000) { it.toByte() }); setLastModified(1) }
        db.dao().upsertConversation(ConversationEntity("c1", "With a photo", "p", "m", null, null, false, 1, 5))
        db.dao().insertMessage(message("m1", "c1", Attachments.photoLine(name) + "Look at this", 1))
        // What a message says is a photo isn't always one.
        db.dao().insertMessage(message("m2", "c1", Attachments.photoLine(".."), 2))
        val beside = File(context.filesDir, "notes/other.json").apply { parentFile!!.mkdirs(); writeText("{}") }
        val locks = ChatLocks(db, db.dao())
        unlock(); locks.lock("c1"); Locks.close()
        assertTrue(LockBox.isLocked(photo.readBytes()))
        assertEquals("{}", beside.readText())
        AttachmentStore(context, db.dao(), app.localmind.assistant.data.ocr.TextReader(context)).cleanUp()
        assertTrue(photo.exists())
        unlock(); locks.unlock("c1"); Locks.close()
        assertEquals(5000, Sealed.readBytes(photo).size)
        db.close()
    }

    @Test
    fun `a project, its last words kept as it closes`() = runBlocking {
        fun firstDoc(n: List<BinderNode>): String? = n.firstNotNullOfOrNull { x -> if (x.isDocument) x.id else firstDoc(x.children) }
        var store = WritingStore(context).apply { load() }
        val p = store.create("A memoir", Shape.entries.first()); val other = store.create("An essay", Shape.entries.first())
        val doc = firstDoc(p.roots)!!
        store.saveText(p.id, doc, "The first line.")
        unlock()
        store.saveLater(p.id, doc, "The first line, mended.")
        store.lock(p.id); Locks.close()
        assertEquals(listOf(other.id), store.projects.value.map { it.id })
        assertTrue(File(context.filesDir, "writing/${p.id}").walkTopDown().filter { it.isFile }.all { LockBox.isLocked(it.readBytes()) })
        assertFalse(store.backupText().contains(p.id))
        assertTrue(runCatching { store.bringOut(p.id) }.isFailure)

        unlock(); store.bringOut(p.id)
        assertEquals("The first line, mended.", store.text(p.id, doc))
        // As the page does when it's told the lock is about to close.
        val off = Locks.beforeClose { store.saveLater(p.id, doc, "Five words typed just now"); store.updateLater(p.id) { it.copy(title = "A life", updatedAt = it.updatedAt + 1) } }
        Locks.close(); off()
        later("the project leaving the list") { store.get(p.id) == null }
        assertEquals("A life", Locks.item(Kind.PROJECT, p.id)!!.title)

        start()
        store = WritingStore(context).apply { load() }
        assertEquals(listOf(other.id), store.projects.value.map { it.id })
        unlock(); store.bringOut(p.id)
        assertEquals("Five words typed just now", store.text(p.id, doc))
        assertEquals(5, Binder.find(store.get(p.id)!!, doc)!!.words)
        store.unlock(p.id); Locks.close()
        Thread.sleep(200)
        assertEquals(2, WritingStore(context).apply { load() }.projects.value.size)
    }
}
