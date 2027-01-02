package app.localmind.assistant

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import app.localmind.assistant.data.books.PaperMarkStore
import app.localmind.assistant.data.books.PaperText
import app.localmind.assistant.data.files.KeyWrapper
import app.localmind.assistant.data.files.Sealed
import app.localmind.assistant.domain.books.MarkColour
import app.localmind.assistant.domain.books.PageBox
import app.localmind.assistant.domain.books.PageWords
import app.localmind.assistant.domain.books.PaperMark
import app.localmind.assistant.domain.ocr.Box
import app.localmind.assistant.domain.ocr.OcrLine
import app.localmind.assistant.domain.ocr.OcrPage
import app.localmind.assistant.domain.ocr.OcrSymbol
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** (3.1) Where a real PDF's words are, against the page as it's drawn, and highlights kept on the tablet. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ScreenCheckPaper {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val home = File(context.noBackupFilesDir, "seal")
    private object Plain : KeyWrapper { override fun wrap(key: ByteArray) = key.reversedArray(); override fun unwrap(wrapped: ByteArray) = wrapped.reversedArray(); override fun inHardware() = true }

    @After fun end() { home.deleteRecursively(); Sealed.install(home, Plain) {} }

    private fun pdf(name: String, pages: List<List<String>> = PaperSample.GIBBS, turn: Int = 0, crop: PDRectangle? = null) = PaperSample.make(context, File(context.cacheDir, name), pages, turn, crop)
    private val noReading: suspend (Bitmap, app.localmind.assistant.domain.ocr.OcrScript) -> OcrPage = { _, _ -> error("a page with words of its own isn't read from its picture") }

    /** How much of the ink on the page is inside the words' boxes, and how much of each box has some. */
    private fun check(f: File, words: PageWords, page: Int = 0) = runBlocking {
        val bitmap = PaperSample(context, Uri.fromFile(f)).use { it.page(page, 1200)!! }
        fun dark(x: Int, y: Int) = (bitmap.getPixel(x, y) and 0xff) < 128
        var ink = 0; var inside = 0
        for (y in 0 until bitmap.height step 2) for (x in 0 until bitmap.width step 2) if (dark(x, y)) {
            ink++
            val fx = (x + 0.5f) / bitmap.width; val fy = (y + 0.5f) / bitmap.height
            if (words.words.any { fx in it.box.l - 0.002f..it.box.r + 0.002f && fy in it.box.t..it.box.b }) inside++
        }
        assertTrue("something is drawn", ink > 200)
        assertTrue("$inside of $ink are in a word's box", inside > ink * 0.97)
        for (w in words.words) {
            val b = w.box
            val any = (( b.l * bitmap.width).toInt()..(b.r * bitmap.width).toInt()).any { x -> ((b.t * bitmap.height).toInt()..(b.b * bitmap.height).toInt()).any { y -> x in 0 until bitmap.width && y in 0 until bitmap.height && dark(x, y) } }
            assertTrue("nothing is drawn at ${w.text}", any)
        }
    }

    @Test
    fun `a page's words are where they're drawn`(): Unit = runBlocking {
        val f = pdf("plain.pdf"); val text = PaperText(context, Uri.fromFile(f), noReading)
        val words = text.words(0) { null }!!
        check(f, words)
        val from = words.words.indexOfFirst { it.text == "free" }
        assertEquals("free energy is the least", words.pick(from, from + 4).text)
        assertEquals(2, words.pick(from, from + 4).boxes.size)
        assertEquals("surface", text.own(1).words.first { it.text.startsWith("surface") && it.text.length == 7 }.text)
        assertTrue("past the end there's nothing", text.own(7).isEmpty)
        text.close()
    }

    @Test
    fun `on a page cut down to a part of it`(): Unit = runBlocking {
        val f = pdf("cut.pdf", crop = PDRectangle(50f, 400f, 500f, 350f))
        PaperText(context, Uri.fromFile(f), noReading).let { check(f, it.own(0)); it.close() }
    }

    @Test
    fun `on a page kept on its side`(): Unit = runBlocking {
        val f = pdf("side.pdf", turn = 90)
        PaperText(context, Uri.fromFile(f), noReading).let { t ->
            val w = t.own(0); check(f, w)
            assertEquals("The criterion of equilibrium", w.words.indexOfFirst { it.text == "criterion" }.let { w.pick(it - 1, it + 2).text })
            t.close()
        }
    }

    @Test
    fun `a scan is read from its picture, once`(): Unit = runBlocking {
        val f = pdf("scan.pdf", listOf(listOf("7")))
        var times = 0
        val page = OcrPage(100, 200, listOf(OcrLine("free energy", Box(10f, 10f, 65f, 20f), "free energy".indices.filter { it != 4 }.map { OcrSymbol(it, it + 1, Box(10f + it * 5, 10f, 15f + it * 5, 20f)) })))
        val text = PaperText(context, Uri.fromFile(f)) { _, _ -> times++; page }
        val picture: suspend () -> Bitmap? = { Bitmap.createBitmap(10, 20, Bitmap.Config.ARGB_8888) }
        assertEquals("free energy", text.words(0, picture).run { pick(0, 1).text })
        val first = times
        text.words(0, picture)
        assertEquals(first, times)
        text.close()
    }

    @Test
    fun `a file that isn't a PDF has no words, and nothing breaks`(): Unit = runBlocking {
        val f = File(context.cacheDir, "not.pdf").apply { writeText("%PDF-1.7 and then nothing of the kind") }
        assertTrue(PaperText(context, Uri.fromFile(f), noReading).own(0).isEmpty)
    }

    private fun mark(id: String, page: Int = 0) = PaperMark(id, page, MarkColour.BLUE, "zanzibar words", listOf(PageBox(0.1f, 0.1f, 0.4f, 0.12f)), 5)

    @Test
    fun `highlights are kept, sealed, backed up, and gone with the last`(): Unit = runBlocking {
        Sealed.install(home, Plain) {}; Sealed.turnOn(everything = true)
        val store = PaperMarkStore(context); val book = "0f8b1c2e-1111-4222-8333-444455556666"
        store.change(book) { it + mark("b", 2) + mark("a") }
        assertEquals(listOf("a", "b"), PaperMarkStore(context).of(book).map { it.id })
        val files = File(context.filesDir, "books/marks").listFiles()!!.filter { it.isFile }
        assertEquals(1, files.size)
        assertFalse("sealed", files[0].readBytes().toString(Charsets.ISO_8859_1).contains("zanzibar"))
        val backup = store.backupText()!!
        store.change(book) { emptyList() }
        assertFalse(files[0].exists())
        store.change(book) { listOf(mark("c")) }
        store.mergeBackup(backup)
        assertEquals(setOf("a", "b", "c"), store.of(book).map { it.id }.toSet())
        store.change(book) { emptyList() }
    }
}
