package app.localmind.assistant.data.books

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import android.util.LruCache
import app.localmind.assistant.data.ocr.TextReader
import app.localmind.assistant.domain.books.Glyph
import app.localmind.assistant.domain.books.GlyphRun
import app.localmind.assistant.domain.books.PageBox
import app.localmind.assistant.domain.books.PageWords
import app.localmind.assistant.domain.ocr.OcrPage
import app.localmind.assistant.domain.ocr.OcrScript
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.StringWriter

/**
 * (3.1) Where the words are on each page of the PDF at [uri]: from its own text, and for a page that's only a picture, by
 * reading it ([read], on the tablet). Android has its own way from version 15, but not before, and not for a scan; this is
 * the same on every device. A page is gone through once, the first time its words are wanted.
 */
class PaperText(private val context: Context, private val uri: Uri, private val read: suspend (Bitmap, OcrScript) -> OcrPage) {
    constructor(context: Context, uri: Uri, reader: TextReader) : this(context, uri, reader::read)

    private val lock = Mutex()
    private val own = LruCache<Int, PageWords>(PAGES)
    private val scanned = LruCache<Int, PageWords>(PAGES)
    private var doc: PDDocument? = null
    private var failed = false
    private var closed = false
    private var script: OcrScript? = null

    /** The page's own words; empty for a scan, or a file that can't be gone through. */
    suspend fun own(page: Int): PageWords = lock.withLock {
        own.get(page) ?: withContext(Dispatchers.IO) {
            try {
                open()?.takeIf { page in 0 until it.numberOfPages }?.let { wordsOf(it, page) }
            } catch (e: Exception) {
                Log.w(TAG, "A page's text couldn't be gone through", e); null
            } catch (e: OutOfMemoryError) {
                Log.w(TAG, "A page's text was too big to go through"); null
            } ?: NONE
        }.also { if (!closed) own.put(page, it) }
    }

    /** The same, and with none of its own, what's read from [picture], the page drawn. */
    suspend fun words(page: Int, picture: suspend () -> Bitmap?): PageWords {
        val its = own(page)
        if (its.words.sumOf { w -> w.text.count(Char::isLetterOrDigit) } >= A_FEW) return its
        return lock.withLock {
            scanned.get(page) ?: run {
                val bitmap = picture() ?: return@withLock its
                // The Chinese reader reads Latin letters too, so it settles which one this paper needs.
                val s = script ?: OcrScript.guess(read(bitmap, OcrScript.CHINESE).text).also { script = it }
                PageWords.of(read(bitmap, s)).also { scanned.put(page, it) }
            }
        }.takeIf { !it.isEmpty } ?: its
    }

    private fun open(): PDDocument? {
        doc?.let { return it }
        if (failed || closed) return null
        PDFBoxResourceLoader.init(context)
        return runCatching {
            (context.contentResolver.openInputStream(uri) ?: error("can't be opened")).use { PDDocument.load(it, MemoryUsageSetting.setupMixed(IN_MEMORY).setTempDir(context.cacheDir)) }
        }.onFailure {
            Log.w(TAG, "The paper's text can't be gone through", it)
            failed = true
        }.getOrNull().also { doc = it }
    }

    private fun wordsOf(doc: PDDocument, page: Int): PageWords {
        val p = doc.getPage(page)
        val turned = p.rotation % 180 != 0
        val w = (if (turned) p.cropBox.height else p.cropBox.width).takeIf { it > 0 } ?: return NONE
        val h = (if (turned) p.cropBox.width else p.cropBox.height).takeIf { it > 0 } ?: return NONE
        val runs = ArrayList<GlyphRun>()
        var line = 0
        var space = false
        object : PDFTextStripper() {
            override fun writeString(text: String, positions: List<TextPosition>) {
                runs += GlyphRun(positions.map { Glyph(it.unicode.orEmpty(), boxOf(it, w, h)) }, line, space)
                space = false
            }
            override fun writeWordSeparator() { space = true }
            override fun writeLineSeparator() { line++; space = false }
        }.apply {
            startPage = page + 1; endPage = page + 1
            writeText(doc, StringWriter())
        }
        return PageWords.of(runs, w / h)
    }

    /** From the top left, as shares of the page. Tall enough for the letters with tails and the ones that stand up. */
    private fun boxOf(t: TextPosition, w: Float, h: Float): PageBox {
        val size = t.fontSizeInPt.takeIf { it > 0 } ?: t.height
        return PageBox(t.x / w, (t.y - size * ABOVE) / h, (t.x + t.width) / w, (t.y + size * BELOW) / h)
    }

    fun close() {
        closer.launch { lock.withLock { closed = true; runCatching { doc?.close() }; doc = null; own.evictAll(); scanned.evictAll() } }
    }

    private companion object {
        const val TAG = "PaperText"
        val NONE = PageWords(emptyList())
        val closer = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        const val PAGES = 12
        /** A page with fewer letters than this is a picture with a stray mark or a page number. */
        const val A_FEW = 12
        const val IN_MEMORY = 24L * 1024 * 1024
        const val ABOVE = 0.80f
        const val BELOW = 0.22f
    }
}
