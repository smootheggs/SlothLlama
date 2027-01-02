package app.localmind.assistant

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.localmind.assistant.data.files.Locks
import app.localmind.assistant.data.files.Sealed
import app.localmind.assistant.data.files.KeyWrapper
import app.localmind.assistant.data.tools.NotesStore
import app.localmind.assistant.domain.notes.CheckItem
import app.localmind.assistant.domain.notes.DayNotes
import app.localmind.assistant.domain.notes.Note
import app.localmind.assistant.domain.notes.NoteHistory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

/** (3.0.7) Earlier copies of notes, and deleted ones, in the app's own store. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class ScreenCheckKept {
    private object Vault : KeyWrapper {
        override fun wrap(key: ByteArray) = key
        override fun unwrap(wrapped: ByteArray) = wrapped
        override fun inHardware() = true
    }

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val day = 86_400_000L
    private val long = "Ten men making pins. " + "word ".repeat(60)

    @Before fun begin() {
        Sealed.install(File(context.noBackupFilesDir, "seal"), Vault) {}
        Locks.install(context.filesDir, File(context.noBackupFilesDir, "locks"), FakeFinger()) { 0 }
    }

    private fun NotesStore.add(n: Note) { mergeBackup(kotlinx.serialization.json.Json.encodeToString(kotlinx.serialization.builtins.ListSerializer(Note.serializer()), listOf(n))) }
    private val file get() = File(context.filesDir, "notes/deleted.json")

    @Test
    fun `a copy is kept, looked at after a restart, and restored`() {
        var notes = NotesStore(context)
        val old = System.currentTimeMillis() - 3 * day
        notes.add(Note("a", "Pins\n48,000 a day", old, old, pinned = true, checklist = listOf(CheckItem("Read on"))))
        notes.save(notes.get("a")!!.copy(text = "Pins\na lot"))
        // Typing on: not a copy at each pause.
        for (w in listOf("a lot of", "a lot of pins")) notes.save(notes.get("a")!!.copy(text = "Pins\n$w"))
        assertEquals(listOf("Pins\n48,000 a day"), notes.copies("a").map { it.text })
        // Most of it gone at once, a moment later: kept.
        notes.save(notes.get("a")!!.copy(text = long)); notes.save(notes.get("a")!!.copy(text = "oops"))
        assertEquals(listOf(NoteText(long), "Pins\n48,000 a day"), notes.copies("a").map { it.text })
        notes = NotesStore(context)
        val first = notes.copies("a").last()
        assertEquals(old, first.at)
        notes.bringBack("a", first)
        val n = notes.get("a")!!
        assertEquals("Pins\n48,000 a day", n.text); assertTrue(n.pinned); assertEquals(old, n.createdAt)
        assertEquals("what it was is kept too, so restoring can be undone", "oops", notes.copies("a").first().text)
        // A pin isn't a change to keep.
        val count = notes.copies("a").size
        notes.setPinned("a", false)
        assertEquals(count, notes.copies("a").size)
    }

    private fun NoteText(s: String) = s.trim()

    @Test
    fun `deleted, it waits, comes back, and goes in the end`() {
        var notes = NotesStore(context)
        val n = notes.add(long); val other = notes.add("Milk")
        notes.save(n.copy(text = "short"))
        assertEquals(n.id, notes.remove(n.id))
        assertNull(notes.get(n.id)); assertTrue(notes.search("short").isEmpty())
        notes.ensureSaved()
        notes = NotesStore(context)
        assertEquals(listOf("short"), notes.deleted.value.map { it.note.text })
        val before = System.currentTimeMillis()
        assertEquals(n.id, notes.putBack(n.id))
        assertTrue("newer than its deletion, so your other devices take it back", notes.get(n.id)!!.updatedAt >= before)
        assertEquals(1, notes.copies(n.id).size); assertTrue(notes.deleted.value.isEmpty())
        // Taken back as soon as it was made: nothing waits.
        notes.remove(other.id, keep = false); assertTrue(notes.deleted.value.isEmpty())
        // Thirty days on, both it and its copies are gone at the next start; twenty-nine, and it's still there.
        notes.remove(n.id); notes.ensureSaved()
        fun age(days: Int) = file.writeText(Regex("\"at\":(\\d+)\\}\\]$").replace(file.readText()) { m -> "\"at\":${System.currentTimeMillis() - days * day}}]" })
        age(29)
        notes = NotesStore(context); notes.ensureSaved()
        assertEquals(1, notes.deleted.value.size); assertEquals(1, notes.copies(n.id).size)
        age(30)
        notes = NotesStore(context); notes.ensureSaved()
        assertTrue(notes.deleted.value.isEmpty()); notes.ensureSaved(); assertFalse(file.exists())
        assertFalse(File(context.filesDir, "notes/history/${n.id}.json").exists())
    }

    @Test
    fun `a day's note, written again after it was deleted`() {
        val notes = NotesStore(context); val today = LocalDate.now(); val id = DayNotes.id(today)
        notes.changeDay(today) { it.copy(text = "first") }
        notes.remove(id)
        notes.changeDay(today) { it.copy(text = "second") }
        val back = notes.putBack(id)!!
        assertEquals(setOf("first", "second"), notes.notes.value.map { it.text }.toSet())
        assertEquals("second", notes.get(id)!!.text); assertEquals("first", notes.get(back)!!.text)
        // Deleted twice over: one entry, and what it was is in its history.
        notes.remove(id); notes.changeDay(today) { it.copy(text = "third") }; notes.remove(id)
        assertEquals(listOf("third"), notes.deleted.value.map { it.note.text }); assertEquals(listOf("second"), notes.copies(id).map { it.text })
    }

    @Test
    fun `another device's deletion leaves nothing behind, and its changes are kept`() {
        val notes = NotesStore(context)
        val n = notes.add("words " + long); notes.save(n.copy(text = "short"))
        val seen = notes.get(n.id)!!
        notes.applySync(emptyList(), setOf(n.id), mapOf(n.id to seen.updatedAt))
        assertNull(notes.get(n.id)); assertTrue(notes.deleted.value.isEmpty()); assertTrue(notes.copies(n.id).isEmpty())
        val old = System.currentTimeMillis() - day
        notes.add(Note("b", "mine", old, old))
        notes.applySync(listOf(Note("b", "theirs", old, old + 5)), emptySet(), mapOf("b" to old))
        assertEquals("theirs", notes.get("b")!!.text)
        assertEquals(listOf("mine" to "before a change from another device"), notes.copies("b").map { it.text to it.why })
    }

    @Test
    fun `backups carry both`() {
        val notes = NotesStore(context)
        val a = notes.add(long); notes.save(a.copy(text = "short"))
        val b = notes.add("gone"); notes.remove(b.id)
        val backup = notes.backupText() to notes.keptText()
        File(context.filesDir, "notes").deleteRecursively(); File(context.filesDir, "notes").mkdirs()
        val fresh = NotesStore(context)
        assertTrue(fresh.notes.value.isEmpty())
        fresh.mergeBackup(backup.first); fresh.mergeKept(backup.second); fresh.mergeKept(backup.second)
        assertEquals(1, fresh.copies(a.id).size); assertEquals(listOf("gone"), fresh.deleted.value.map { it.note.text })
        // One crafted to be written somewhere else isn't a path.
        val crafted = """{"deleted":[{"note":{"id":"../../evil","text":"x","createdAt":1},"at":${System.currentTimeMillis()}}],"history":{"../../evil":[{"at":1,"text":"y"}]}}"""
        fresh.mergeKept(crafted)
        assertEquals(1, fresh.copies("../../evil").size)
        assertTrue(File(context.filesDir, "notes/history").listFiles()!!.all { NoteHistory.fileName("../../evil") == it.name || it.name == "${a.id}.json" })
        assertFalse(context.filesDir.parentFile!!.walkTopDown().any { it.name.startsWith("evil") })
        // A file that can't be read is set aside, and then no handwriting is taken for left over.
        fresh.ensureSaved(); file.writeText("{broken")
        assertNull(NotesStore(context).inkNamed())
        assertTrue(File(context.filesDir, "notes/deleted.unreadable.json").exists())
    }
}
