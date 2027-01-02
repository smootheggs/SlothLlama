package app.localmind.assistant.ui.books

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.FileProvider
import app.localmind.assistant.domain.books.ImagePdf
import app.localmind.assistant.domain.ink.InkDoc
import app.localmind.assistant.domain.ink.PaperInk
import app.localmind.assistant.ui.ink.InkPainter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import kotlin.math.roundToInt

/**
 * (2.95) A copy of a paper with your notes in it, to keep, print or send: every page drawn as a
 * picture at [DPI] with your writing on it, one page at a time, into a new PDF ([ImagePdf]).
 * The paper's own file is only read. Its text can't be selected in the copy: Android can add
 * writing to a PDF as drawings only from Android 16's PDF tools (API 36.1), newer than this app's.
 */
internal object PaperCopy {
    /** Sharp enough to read and print, small enough to send. */
    const val DPI = 150
    const val QUALITY = 88
    /** A page's picture is at most this many pixels on its longer side (a poster-sized page). */
    const val MAX_SIDE_PX = 3000
    /** cache/shared, the one folder other apps can be handed a file from (res/xml/shared_files.xml). */
    private const val SHARED_DIR = "shared"
    const val MIME = "application/pdf"

    /**
     * Writes the copy of the PDF at [pdf], with [ink]'s pages drawn on, to [out] (closed after).
     * [onPage] hears each page as it's done. Cancelling stops between pages.
     */
    suspend fun write(context: Context, pdf: Uri, ink: InkDoc?, marks: List<app.localmind.assistant.domain.books.PaperMark>, title: String, out: OutputStream, onPage: (done: Int, of: Int) -> Unit) =
        withContext(Dispatchers.IO) {
            // [out] is closed whatever happens, even if the paper won't open.
            out.use { raw ->
            val fd = context.contentResolver.openFileDescriptor(pdf, "r") ?: error("couldn't open the paper's file")
            fd.use {
                PdfRenderer(fd).use { renderer ->
                    ImagePdf(raw.buffered()).use { writer ->
                        val count = renderer.pageCount
                        val filter = Paint(Paint.FILTER_BITMAP_FLAG)
                        for (i in 0 until count) {
                            ensureActive()
                            renderer.openPage(i).use { page ->
                                val wPt = page.width.toFloat().coerceIn(ImagePdf.MIN_PT, ImagePdf.MAX_PT)
                                val hPt = page.height.toFloat().coerceIn(ImagePdf.MIN_PT, ImagePdf.MAX_PT)
                                val fit = minOf(DPI / 72f, MAX_SIDE_PX / maxOf(wPt, hPt))
                                val pxW = (wPt * fit).roundToInt().coerceAtLeast(1)
                                val pxH = (hPt * fit).roundToInt().coerceAtLeast(1)
                                val bitmap = Bitmap.createBitmap(pxW, pxH, Bitmap.Config.ARGB_8888)
                                try {
                                    bitmap.eraseColor(AndroidColor.WHITE)
                                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                                    // (3.1) Your highlights under it, the words showing through as they do on the screen.
                                    val marker = Paint().apply { xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.MULTIPLY) }
                                    marks.filter { it.page == i }.forEach { m ->
                                        marker.color = m.colour.argb
                                        m.boxes.forEach { b -> Canvas(bitmap).drawRect(b.l * pxW, b.t * pxH, b.r * pxW, b.b * pxH, marker) }
                                    }
                                    // Your writing, in the shape it was written in, over the whole page.
                                    if (ink != null && ink.pages.getOrNull(i)?.let(PaperInk::hasInk) == true) {
                                        InkPainter.picture(ink, i, pxW, clear = true, height = PaperInk.heightOf(wPt / hPt))?.let { drawn ->
                                            Canvas(bitmap).drawBitmap(drawn, null, Rect(0, 0, pxW, pxH), filter)
                                            drawn.recycle()
                                        }
                                    }
                                    val jpeg = ByteArrayOutputStream(pxW * pxH / 8).also { bitmap.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }.toByteArray()
                                    writer.page(wPt, hPt, jpeg, pxW, pxH)
                                } finally {
                                    bitmap.recycle()
                                }
                            }
                            onPage(i + 1, count)
                        }
                        writer.finish(title)
                    }
                }
            }
            }
        }

    /** The copy to where you picked; a copy left half-made (cancelled, or it failed) is removed. */
    suspend fun saveTo(context: Context, pdf: Uri, ink: InkDoc?, marks: List<app.localmind.assistant.domain.books.PaperMark>, title: String, to: Uri, onPage: (Int, Int) -> Unit) {
        try {
            val out = withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(to, "wt") } ?: error("couldn't write there")
            write(context, pdf, ink, marks, title, out, onPage)
        } catch (e: Throwable) {
            withContext(Dispatchers.IO + kotlinx.coroutines.NonCancellable) { runCatching { DocumentsContract.deleteDocument(context.contentResolver, to) } }
            throw e
        }
    }

    /**
     * The copy as a share sheet (Quick Share, email, a printer app…). It waits in the app's cache
     * only while it's sent: copies an hour old are cleared first.
     */
    suspend fun shareIntent(context: Context, pdf: Uri, ink: InkDoc?, marks: List<app.localmind.assistant.domain.books.PaperMark>, title: String, onPage: (Int, Int) -> Unit): Intent {
        val file = withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, SHARED_DIR).apply { mkdirs() }
            val hourAgo = System.currentTimeMillis() - 60 * 60 * 1000L
            dir.listFiles()?.filter { it.lastModified() < hourAgo }?.forEach { it.delete() }
            File(dir, app.localmind.assistant.domain.books.PaperCopyRules.fileName(title))
        }
        try {
            // A cache file for one send: written plainly, and removed if it isn't finished.
            write(context, pdf, ink, marks, title, withContext(Dispatchers.IO) { file.outputStream() }, onPage)
        } catch (e: Throwable) {
            withContext(Dispatchers.IO + kotlinx.coroutines.NonCancellable) { file.delete() }
            throw e
        }
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType(MIME)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_TITLE, title)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(file.name, uri)
        return Intent.createChooser(send, "Send with my notes")
    }
}
