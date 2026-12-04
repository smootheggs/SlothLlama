package app.localmind.assistant.data.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import app.localmind.assistant.domain.ocr.Box
import app.localmind.assistant.domain.ocr.OcrLine
import app.localmind.assistant.domain.ocr.OcrPage
import app.localmind.assistant.domain.ocr.OcrScript
import app.localmind.assistant.domain.ocr.OcrSymbol
import app.localmind.assistant.domain.ocr.OcrText
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Reads text in photos and scanned pages on the device (1.64), with ML Kit's bundled recognizers:
 * the models are inside the APK, so nothing is downloaded and nothing leaves the tablet (the app
 * has no network permission at all). Photos come from the Photo Picker, which needs no permission,
 * or (1.87) the camera inside the app, whose picture stays in memory and is never saved.
 */
@Singleton
class TextReader @Inject constructor(@ApplicationContext private val context: Context) {

    /**
     * Deletes any picture the camera app left in the cache before 1.87, when photos were taken with
     * it. Nothing is written there now.
     */
    fun clearCamera() {
        File(context.cacheDir, "camera").deleteRecursively()
    }

    /**
     * (1.87) A picture from the camera inside the app, turned the right way up by [rotation]
     * degrees and brought down to at most [MAX_SIDE] on its long side.
     */
    fun upright(bitmap: Bitmap, rotation: Int): Bitmap {
        val (w, h) = bitmap.width to bitmap.height
        require(w > 0 && h > 0) { "That photo is empty." }
        val scale = (MAX_SIDE.toFloat() / maxOf(w, h)).coerceAtMost(1f)
        if (rotation % 360 == 0 && scale == 1f) return bitmap
        val m = Matrix().apply {
            postScale(scale, scale)
            postRotate(rotation.toFloat())
        }
        val out = Bitmap.createBitmap(bitmap, 0, 0, w, h, m, true)
        if (out !== bitmap) bitmap.recycle()
        return out
    }

    /**
     * A picked or taken photo as pixels: upright, at most [MAX_SIDE] on its long side, refused if
     * it isn't an image. Read once; nothing is kept.
     */
    suspend fun decode(uri: Uri): Bitmap = withContext(Dispatchers.IO) {
        val type = context.contentResolver.getType(uri).orEmpty()
        require(type.isEmpty() || type.startsWith("image/")) { "That isn't a photo." }
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val (w, h) = info.size.width to info.size.height
            require(w > 0 && h > 0) { "That photo is empty." }
            val scale = MAX_SIDE.toFloat() / maxOf(w, h)
            if (scale < 1f) decoder.setTargetSize((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
        }
    }

    /** The text in [bitmap], read with [script]'s recognizer. */
    suspend fun read(bitmap: Bitmap, script: OcrScript): OcrPage = withContext(Dispatchers.Default) {
        recognizer(script).use { r -> toPage(r.process(InputImage.fromBitmap(bitmap, 0)).await(), bitmap.width, bitmap.height) }
    }

    /**
     * The text of a scanned PDF's first [maxPages] pages (a PDF that has no text layer), page by
     * page with a blank line between. The script is guessed from the first page. [onPage] is told
     * each page as it's read. Empty when nothing could be read.
     */
    suspend fun readScannedPdf(uri: Uri, maxPages: Int, onPage: (Int, Int) -> Unit = { _, _ -> }): String = withContext(Dispatchers.IO) {
        val fd = context.contentResolver.openFileDescriptor(uri, "r") ?: return@withContext ""
        fd.use { pfd -> readPdf(pfd, maxPages, onPage) }
    }

    private suspend fun readPdf(pfd: ParcelFileDescriptor, maxPages: Int, onPage: (Int, Int) -> Unit): String {
        val renderer = runCatching { PdfRenderer(pfd) }.getOrNull() ?: return ""
        return renderer.use { r ->
            val n = minOf(r.pageCount, maxPages)
            var script: OcrScript? = null
            val out = StringBuilder()
            for (i in 0 until n) {
                onPage(i + 1, n)
                val bitmap = r.openPage(i).use { page ->
                    val scale = PDF_SIDE.toFloat() / maxOf(page.width, page.height).coerceAtLeast(1)
                    Bitmap.createBitmap((page.width * scale).toInt().coerceAtLeast(1), (page.height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888).also {
                        it.eraseColor(Color.WHITE)
                        page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    }
                }
                try {
                    // The Chinese recognizer reads Latin letters too, so it decides the script.
                    val chosen = script ?: OcrScript.guess(read(bitmap, OcrScript.CHINESE).text).also { script = it }
                    val text = read(bitmap, chosen).text
                    if (text.isNotBlank()) out.append(text).append("\n\n")
                } finally {
                    bitmap.recycle()
                }
                if (out.length >= OcrText.MAX_CHARS * 10) break
            }
            out.toString().trim()
        }
    }

    private fun recognizer(script: OcrScript): TextRecognizer = when (script) {
        OcrScript.LATIN -> TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        OcrScript.CHINESE -> TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
        OcrScript.JAPANESE -> TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
    }

    private fun toPage(text: Text, width: Int, height: Int): OcrPage {
        val lines = ArrayList<OcrLine>()
        for (block in text.textBlocks) for (line in block.lines) {
            val lineText = OcrText.clean(line.text)
            val box = line.boundingBox ?: continue
            if (lineText.isEmpty()) continue
            val symbols = line.elements.flatMap { it.symbols }
            val ranges = OcrText.offsets(lineText, symbols.map { it.text })
            val found = symbols.zip(ranges).mapNotNull { (s, r) ->
                val b = s.boundingBox ?: return@mapNotNull null
                r?.let { OcrSymbol(it.first, it.last + 1, Box(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat())) }
            }
            lines += OcrLine(lineText, Box(box.left.toFloat(), box.top.toFloat(), box.right.toFloat(), box.bottom.toFloat()), found)
        }
        return OcrPage(width, height, OcrText.readingOrder(lines))
    }

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { cont.resume(it) }
        addOnFailureListener { cont.resumeWithException(it) }
        addOnCanceledListener { cont.cancel() }
    }

    companion object {
        /** A photo's long side when read (recognizers gain little above this). */
        const val MAX_SIDE = 2400
        /** A scanned page's long side when rendered: about 170 dpi for A4. */
        const val PDF_SIDE = 2000
        /** The most scanned pages read from one PDF (about a second each). */
        const val MAX_SCANNED_PAGES = 60
    }
}
