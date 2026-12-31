package app.localmind.assistant

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import app.localmind.assistant.data.edition.StoryPictures
import app.localmind.assistant.data.files.FileSealer
import app.localmind.assistant.data.files.KeyWrapper
import app.localmind.assistant.data.files.Sealed
import app.localmind.assistant.data.files.SealedBox
import app.localmind.assistant.data.ink.InkStore
import app.localmind.assistant.data.later.ReadingList
import app.localmind.assistant.data.study.StudyBook
import app.localmind.assistant.data.tools.NotesStore
import app.localmind.assistant.data.tutor.MistakeLog
import app.localmind.assistant.data.voice.RecordingStore
import app.localmind.assistant.data.write.WritingStore
import app.localmind.assistant.domain.music.Song
import app.localmind.assistant.domain.voice.Recordings
import app.localmind.assistant.domain.write.Shape
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * (2.97) The app's own stores on sealed files: kept plain, sealed, opened again after a restart, and
 * met with the key gone. With the Keystore stood in for, as the JVM has none.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ScreenCheckSealed {
    private class Vault(val opens: Boolean) : KeyWrapper {
        override fun wrap(key: ByteArray) = key.reversedArray()
        override fun unwrap(wrapped: ByteArray) = if (opens) wrapped.reversedArray() else error("no answer")
        override fun inHardware() = true
    }

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val home = File(context.noBackupFilesDir, "seal")
    private val folders = FileSealer.YOURS.map { File(context.filesDir, it) }

    private fun reopen(keyOpens: Boolean = true) = Sealed.install(home, Vault(keyOpens)) {}
    private fun files() = folders.flatMap { it.walk().filter { f -> f.isFile && f.name != "progress.json" }.toList() }
    private fun later(what: String, done: () -> Boolean) {
        repeat(100) { if (done()) return; Thread.sleep(30) }
        throw AssertionError("$what never happened")
    }

    @After fun end() { home.deleteRecursively(); reopen() }

    @Test
    fun `the real stores, sealed, reopened, and with the key gone`() = runBlocking {
        reopen()
        // As an older version kept them.
        val notes = NotesStore(context)
        val first = notes.add("Gold swap: roll the near leg 🦥")
        later("the note's file") { File(context.filesDir, "notes/notes.json").isFile }
        val writing = WritingStore(context).apply { load() }
        val project = writing.create("The long essay", Shape.entries.first())
        val doc = "d".let {
            fun first(n: List<app.localmind.assistant.domain.write.BinderNode>): String? = n.firstNotNullOfOrNull { x -> if (x.children.isEmpty()) x.id else first(x.children) }
            first(project.roots.first().children)!!
        }
        writing.saveText(project.id, doc, "First line.")
        val shelf = ReadingList(context)
        val page = shelf.keepText("A page", "https://example.com/a", "Its words.")
        val ink = InkStore(context)
        val drawing = ink.blank()
        ink.save(drawing)
        later("the drawing's file") { File(context.filesDir, "ink/${drawing.id}.ink").isFile }
        val jpeg = ByteArrayOutputStream().also { o ->
            Bitmap.createBitmap(200, 120, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(200, 40, 40)) }.compress(Bitmap.CompressFormat.JPEG, 90, o)
        }.toByteArray()
        val pictures = File(context.filesDir, "editions/pics")
        assertEquals("p~1.jpg", StoryPictures(pictures).keep("p~1.jpg", jpeg))
        val study = StudyBook(context)
        study.countNew("2026-12-31", 3)
        val studied = study.backupText()

        Sealed.turnOn()
        assertEquals(emptyList<String>(), FileSealer.goThrough(folders) { _, _ -> })
        files().forEach { assertTrue("${it.path} isn't sealed", SealedBox.isSealed(it.readBytes())) }
        assertTrue(files().size >= 7)

        // Written while sealed: a recording under way, a mistake, more of each.
        notes.add("Second note")
        writing.saveText(project.id, doc, "First line. Second line.")
        val recording = RecordingStore(context)
        val meta = recording.begin("en")
        val sound = recording.hold(meta.id, 0, FloatArray(16_000) { 0.25f })!!
        assertEquals(0.25f, recording.samples(sound, 16_000)!![9], 0.001f)
        recording.written(meta.id, Recordings.Piece(0, 1000, "Hello there"), sound)

        reopen()
        suspend fun allThere() {
            later("both notes") { NotesStore(context).notes.value.size == 2 }
            assertEquals(first.text, NotesStore(context).get(first.id)!!.text)
            val w = WritingStore(context).apply { load() }
            assertEquals("The long essay", w.get(project.id)!!.title)
            assertEquals("First line. Second line.", w.text(project.id, doc))
            assertEquals("Its words.", ReadingList(context).text(page.id))
            assertNotNull(InkStore(context).load(drawing.id))
            assertEquals(200, StoryPictures(pictures).load("p~1.jpg", 200)!!.width)
            assertEquals(studied, StudyBook(context).backupText())
            assertEquals(listOf("Hello there"), RecordingStore(context).pieces(meta.id).map { it.text })
        }
        allThere()
        // Android's own decoder can't read the sealed picture, so nothing outside the app can either.
        assertEquals(null, BitmapFactory.decodeFile(File(pictures, "p~1.jpg").path))

        // The key doesn't open: every store starts empty, and tries to save.
        reopen(keyOpens = false)
        val before = files().filterNot { "unreadable" in it.name }.associate { it.path to it.readBytes().contentHashCode() }
        val empty = NotesStore(context)
        assertEquals(0, empty.notes.value.size)
        empty.add("Written without the key")
        assertTrue("it says so", runCatching { empty.ensureSaved() }.isFailure)
        runCatching { ReadingList(context).keepText("x", "https://example.com/b", "y") }
        runCatching { StudyBook(context).countNew("2027-01-01") }
        runCatching { WritingStore(context).apply { load() }.create("z", Shape.entries.first()) }
        InkStore(context).save(drawing.copy(updatedAt = 1))
        MistakeLog(context).clear()
        Thread.sleep(300)
        val after = files().filterNot { "unreadable" in it.name }.associate { it.path to it.readBytes().contentHashCode() }
        assertEquals(before, after)

        reopen()
        allThere()
        Sealed.turnOff()
        assertEquals(emptyList<String>(), FileSealer.goThrough(folders) { _, _ -> })
        files().forEach { assertTrue("${it.path} is still sealed", !SealedBox.isSealed(it.readBytes())) }
        allThere()
    }

    @Test
    fun `a backup made of sealed files is read back, restores whole, and is refused when it doesn't read back`() = runBlocking {
        reopen()
        val auto = ApplicationProvider.getApplicationContext<LocalMindApp>().autoBackup
        val backups = auto.javaClass.getDeclaredField("backups").apply { isAccessible = true }.get(auto) as app.localmind.assistant.data.backup.BackupManager
        val notes = backups.javaClass.getDeclaredField("notes").apply { isAccessible = true }.get(backups) as NotesStore
        val songs = backups.javaClass.getDeclaredField("songs").apply { isAccessible = true }.get(backups) as app.localmind.assistant.data.music.SongBook
        Sealed.turnOn()
        val note = notes.add("In the backup 🦥")
        later("the note's file") { runCatching { notes.ensureSaved() }.isSuccess }
        songs.save(Song(id = "s1", title = "Slow blues", text = "[Am]La", createdAt = 1))
        val file = File(context.cacheDir, "b.slothllama")
        val uri = android.net.Uri.fromFile(file)
        val made = backups.export(uri, "a long password", whole = true)
        assertEquals(emptyList<String>(), made.leftOut)
        assertTrue("a password opens it", file.length() > 100 && !file.readText(Charsets.ISO_8859_1).contains("blues"))
        assertTrue(backups.isEncrypted(uri))
        assertTrue(runCatching { backups.restore(uri, "another password") }.isFailure)

        // Both gone, then brought back.
        notes.remove(note.id)
        songs.delete("s1")
        backups.restore(uri, "a long password")
        assertEquals("In the backup 🦥", notes.get(note.id)!!.text)
        assertEquals("Slow blues", songs.songs.value.single().title)

        // A drive that loses the end of what's written to it.
        val worn = android.net.Uri.parse("content://worn.drive/b.slothllama")
        val kept = ByteArrayOutputStream()
        val shadow = org.robolectric.Shadows.shadowOf(context.contentResolver)
        shadow.registerOutputStreamSupplier(worn) { kept }
        shadow.registerInputStreamSupplier(worn) { kept.toByteArray().let { it.copyOf(it.size - 40) }.inputStream() }
        val problem = runCatching { backups.export(worn, "a long password") }.exceptionOrNull()
        assertTrue("$problem", problem?.message.orEmpty().contains("didn't read back"))
    }

    @Test
    fun `with the key lost, every way into the app leads to the page about it`() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        SealLostActivity.guard(app)
        for (way in listOf(MainActivity::class.java, ShareActivity::class.java, NoteActivity::class.java, BubbleActivity::class.java)) {
            org.robolectric.Robolectric.buildActivity(way).use { c ->
                runCatching { c.create() }
                assertTrue(way.simpleName, c.get().isFinishing)
            }
            var went: String? = null
            while (true) went = org.robolectric.Shadows.shadowOf(app).nextStartedActivity?.component?.className ?: break
            assertEquals(way.simpleName, SealLostActivity::class.java.name, went)
        }
    }
}
