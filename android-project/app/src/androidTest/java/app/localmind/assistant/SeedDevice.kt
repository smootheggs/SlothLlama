package app.localmind.assistant

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.localmind.assistant.data.books.PaperText
import app.localmind.assistant.data.files.AuthKey
import app.localmind.assistant.data.files.Locks
import app.localmind.assistant.data.files.Sealed
import app.localmind.assistant.data.files.SealedDb
import app.localmind.assistant.data.files.SealedPrefs
import app.localmind.assistant.data.home.HomePrefs
import app.localmind.assistant.data.local.ConversationEntity
import app.localmind.assistant.data.local.LocalMindDao
import app.localmind.assistant.data.local.MessageEntity
import app.localmind.assistant.data.tools.NotesStore
import app.localmind.assistant.data.write.WritingStore
import app.localmind.assistant.domain.books.MarkColour
import app.localmind.assistant.domain.books.PaperMark
import app.localmind.assistant.domain.notes.CheckItem
import app.localmind.assistant.data.words.WordBooks
import app.localmind.assistant.domain.recall.RecallPlace
import app.localmind.assistant.domain.words.WordLanguage
import app.localmind.assistant.domain.write.Binder
import app.localmind.assistant.domain.write.Shape
import app.localmind.assistant.ui.books.PaperCopy
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * (3.0.3) Leaves the app as it is on a tablet in use, for `.github/scripts/start_check.py` to start it after: notes, chats,
 * a library document, Write projects, pins, Ask my tablet's index, one locked thing of each kind, and everything sealed by
 * the device's own keystore. It runs inside the release build, on a real Android, and only ever on an emulator: it writes over what's there.
 */
@RunWith(AndroidJUnit4::class)
class SeedDevice {
    /** A finger for the locks: the real key asks for a person. Starting the app never opens one. */
    private class Finger : AuthKey {
        private var key: SecretKey? = null
        override fun possible() = true
        override fun toWrap(): Cipher {
            key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
            return Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key) }
        }
        override fun toUnwrap(iv: ByteArray): Cipher =
            Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key ?: throw AuthKey.Gone(), GCMParameterSpec(128, iv)) }
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> of(o: Any, name: String): T = o.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(o) as T

    @Test
    fun asOnATabletInUse() = runBlocking {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as LocalMindApp
        assertTrue("only on an emulator", android.os.Build.HARDWARE in setOf("ranchu", "goldfish"))
        val recall = app.recall.get()
        val dao = of<LocalMindDao>(recall, "dao"); val notes = of<NotesStore>(recall, "notes"); val writing = of<WritingStore>(recall, "writing")

        Sealed.turnOn(everything = true)
        app.fileSealer.get().start()
        val end = System.currentTimeMillis() + 180_000
        while (!Sealed.status.value.settled && System.currentTimeMillis() < end) Thread.sleep(300)
        assertTrue(Sealed.status.value.toString(), Sealed.status.value.settled)

        val passport = notes.add("Passport zanzibar\n- [ ] renew #travel"); notes.add("Milk and eggs")
        // (3.0.7) Read at every start: a deleted note, and a locked one below.
        notes.remove(notes.add("An old list").id)
        val diary = notes.add("Diary, thrown away")
        notes.changeDay(java.time.LocalDate.now().minusDays(1)) { it.copy(checklist = listOf(CheckItem("Left from yesterday"), CheckItem("Done yesterday", true))) }
        HomePrefs(app).update { it.copy(name = "Sam", pinned = PINS) }
        val now = System.currentTimeMillis()
        repeat(6) { i ->
            val at = now - i * DAY
            dao.upsertConversation(ConversationEntity("c$i", "Chat $i", "general", "m", null, null, false, at, at))
            repeat(8) { j -> dao.insertMessage(MessageEntity("c$i-$j", "c$i", if (j % 2 == 0) "USER" else "ASSISTANT", "Words about gold $i $j", modelIdUsed = "m", personaIdUsed = "general", createdAt = at + j)) }
        }
        app.library.get().addText("Gold notes", "Gold lease rates and swaps in London. ".repeat(400))
        val novel = writing.create("Novel", Shape.entries.first())
        val tins = writing.create("Tins", Shape.entries.first())
        writing.saveText(tins.id, tins.roots.flatMap(Binder::documents).first(), "Napoleon is responsible for the invention of the tin can.")
        writing.update(tins.id) { it.copy(private = false, updatedAt = it.updatedAt + 1) }
        // (3.0.6) The dictionaries are read where they lie in the APK, which only a real Android does as a real Android does.
        // A build without them (they're made by scripts/fetch-words.sh) has none to look in.
        val words = WordBooks(app).finder
        if (app.assets.list("words").orEmpty().contains("de.words")) {
            assertEquals("gehen", words.find(WordLanguage.GERMAN, "ging")?.head)
            WordLanguage.entries.filter { it.own }.forEach { l -> assertTrue("no words in ${l.label}", words.search(l, "house", 5).isNotEmpty()) }
            assertTrue(words.synonyms(WordLanguage.MANDARIN, "高兴").isNotEmpty() && words.synonyms(WordLanguage.JAPANESE, "食べる").isNotEmpty())
        }
        paperWords(app)
        assertEquals(listOf(RecallPlace.WRITE), recall.find("what is napoleon responsible for").map { it.place })

        Locks.install(app.filesDir, File(app.noBackupFilesDir, "locks"), Finger(), android.os.SystemClock::elapsedRealtime)
        Locks.finish(Locks.begin())
        notes.lock(passport.id); app.chatLocks.get().lock("c1"); writing.lock(novel.id)
        notes.lock(diary.id); notes.remove(diary.id)
        Locks.close()
        assertEquals(setOf(Locks.Kind.NOTE, Locks.Kind.CHAT, Locks.Kind.PROJECT), Locks.status.value.items.map { it.kind }.toSet())
        // What's written a moment after is written before the app is stopped.
        Thread.sleep(3_000)
        SealedPrefs.settle()
        assertEquals("nothing went wrong with a database", emptyMap<String, Any>(), SealedDb.kept.value.filterValues { it.problem != null })
    }

    /** (3.1) A PDF made and drawn by Android itself: its words are where they're drawn, and a highlight is in the copy. */
    private suspend fun paperWords(tablet: LocalMindApp) {
        val f = File(tablet.cacheDir, "words.pdf")
        val doc = android.graphics.pdf.PdfDocument()
        val page = doc.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(612, 792, 1).create())
        val pen = android.graphics.Paint().apply { textSize = 16f; color = android.graphics.Color.BLACK }
        page.canvas.drawText("The free energy is the least", 72f, 100f, pen); page.canvas.drawText("it can be at rest", 72f, 124f, pen)
        doc.finishPage(page); f.outputStream().use { doc.writeTo(it) }; doc.close()
        val uri = android.net.Uri.fromFile(f)
        fun drawn(file: File): android.graphics.Bitmap = android.os.ParcelFileDescriptor.open(file, android.os.ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            android.graphics.pdf.PdfRenderer(fd).use { r -> r.openPage(0).use { p ->
                android.graphics.Bitmap.createBitmap(1224, 1584, android.graphics.Bitmap.Config.ARGB_8888).also { b ->
                    b.eraseColor(android.graphics.Color.WHITE); p.render(b, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                }
            } }
        }
        val text = PaperText(tablet, uri) { _, _ -> error("it has words of its own") }
        val words = text.own(0)
        assertEquals("The free energy is the least it can be at rest", words.pick(0, words.words.lastIndex).text)
        val plain = drawn(f)
        var ink = 0; var inside = 0
        for (y in 0 until plain.height step 2) for (x in 0 until plain.width step 2) if ((plain.getPixel(x, y) and 0xff) < 128) {
            ink++
            if (words.words.any { (x + 0.5f) / plain.width in it.box.l - 0.002f..it.box.r + 0.002f && (y + 0.5f) / plain.height in it.box.t..it.box.b }) inside++
        }
        assertTrue("$inside of $ink where the words are", ink > 200 && inside > ink * 0.97)
        text.close()

        val at = words.pick(1, 2)
        val copy = File(tablet.cacheDir, "words-copy.pdf")
        PaperCopy.write(
            tablet, uri, null, listOf(PaperMark("a", 0, MarkColour.YELLOW, at.text, at.boxes)), "Words", copy.outputStream()
        ) { _, _ -> }
        val marked = drawn(copy); val b = at.boxes.single()
        fun blueAt(x: Float, y: Float) = marked.getPixel((x * marked.width).toInt(), (y * marked.height).toInt()) and 0xff
        assertTrue("yellow over the words", blueAt((b.l + b.r) / 2, b.t + 0.001f) < 160)
        assertTrue("and not beside them", blueAt(b.r + 0.05f, 0.5f) > 240)
        f.delete(); copy.delete()
    }

    private companion object {
        const val DAY = 86_400_000L
        val PINS = listOf("ask", "notes", "write", "calculator", "books", "edition", "atlas", "later", "desk", "sports", "pinyin", "practice", "code")
    }
}
