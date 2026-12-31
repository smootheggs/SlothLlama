package app.localmind.assistant.domain.books

import java.io.Closeable
import java.io.OutputStream
import java.util.Locale

/**
 * (2.95) A PDF of pictures, written as it goes: each page is one JPEG filling the page, at the
 * page's size in points. It's how a paper's copy with your notes is made: every page drawn with
 * your writing on it, then written out and let go, so a long paper never sits in memory at once
 * (Android's own PdfDocument keeps every page until the end).
 *
 * Only what's needed is written: a catalogue, the pages, each page's picture and the one line
 * that draws it, the title (in UTF-16, so any title is safe), and the cross-reference table.
 * Nothing in it runs or links anywhere.
 */
class ImagePdf(private val out: OutputStream) : Closeable {
    private var pos = 0L
    /** Where each object starts, by its number (1 is the catalogue, 2 the pages). */
    private val offsets = HashMap<Int, Long>()
    private val pages = ArrayList<Int>()
    private var next = FIRST_FREE
    private var finished = false

    init {
        // A binary comment on the second line, so tools treat the file as binary.
        write("%PDF-1.4\n".toByteArray(Charsets.US_ASCII))
        write(byteArrayOf('%'.code.toByte(), 0xE2.toByte(), 0xE3.toByte(), 0xCF.toByte(), 0xD3.toByte(), '\n'.code.toByte()))
    }

    val pageCount: Int get() = pages.size

    /**
     * A page [widthPt] by [heightPt] points (1/72 inch), showing [jpeg] ([pxW] by [pxH], three
     * colour channels) over all of it.
     */
    fun page(widthPt: Float, heightPt: Float, jpeg: ByteArray, pxW: Int, pxH: Int) {
        check(!finished) { "The PDF is finished." }
        require(widthPt.isFinite() && heightPt.isFinite() && widthPt in MIN_PT..MAX_PT && heightPt in MIN_PT..MAX_PT) { "A page's size is out of range." }
        require(pxW in 1..MAX_PX && pxH in 1..MAX_PX) { "A page's picture is out of range." }
        require(jpeg.size >= 4 && jpeg[0] == 0xFF.toByte() && jpeg[1] == 0xD8.toByte()) { "A page's picture isn't a JPEG." }
        require(pages.size < MAX_PAGES) { "Too many pages." }
        val image = next++
        val content = next++
        val page = next++
        obj(image) {
            ascii("<< /Type /XObject /Subtype /Image /Width $pxW /Height $pxH /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length ${jpeg.size} >>\nstream\n")
            write(jpeg)
            ascii("\nendstream")
        }
        val draw = "q\n${num(widthPt)} 0 0 ${num(heightPt)} 0 0 cm\n/Im0 Do\nQ\n".toByteArray(Charsets.US_ASCII)
        obj(content) {
            ascii("<< /Length ${draw.size} >>\nstream\n")
            write(draw)
            ascii("endstream")
        }
        obj(page) {
            ascii(
                "<< /Type /Page /Parent $PAGES 0 R /MediaBox [0 0 ${num(widthPt)} ${num(heightPt)}] " +
                    "/Resources << /XObject << /Im0 $image 0 R >> >> /Contents $content 0 R >>"
            )
        }
        pages += page
    }

    /** The pages, the catalogue, [title], and the table that finds them. Needs a page at least. */
    fun finish(title: String) {
        check(!finished) { "The PDF is finished." }
        check(pages.isNotEmpty()) { "A PDF needs a page." }
        finished = true
        obj(PAGES) { ascii("<< /Type /Pages /Kids [${pages.joinToString(" ") { "$it 0 R" }}] /Count ${pages.size} >>") }
        obj(CATALOG) { ascii("<< /Type /Catalog /Pages $PAGES 0 R >>") }
        val info = next++
        obj(info) { ascii("<< /Title ${text(title.take(MAX_TITLE))} /Producer ${text("SlothLlama")} >>") }
        val size = next
        val table = pos
        val sb = StringBuilder("xref\n0 $size\n0000000000 65535 f \n")
        for (n in 1 until size) {
            val at = offsets[n] ?: error("Object $n wasn't written.")
            sb.append(String.format(Locale.ROOT, "%010d 00000 n \n", at))
        }
        sb.append("trailer\n<< /Size $size /Root $CATALOG 0 R /Info $info 0 R >>\nstartxref\n$table\n%%EOF\n")
        ascii(sb.toString())
        out.flush()
    }

    override fun close() = out.close()

    private inline fun obj(n: Int, body: () -> Unit) {
        offsets[n] = pos
        ascii("$n 0 obj\n")
        body()
        ascii("\nendobj\n")
    }

    private fun ascii(s: String) = write(s.toByteArray(Charsets.US_ASCII))

    private fun write(b: ByteArray) {
        out.write(b)
        pos += b.size
    }

    companion object {
        private const val CATALOG = 1
        private const val PAGES = 2
        private const val FIRST_FREE = 3
        /** PDF's own limits for a page: 1 to 14,400 points (200 inches). */
        const val MIN_PT = 1f
        const val MAX_PT = 14_400f
        const val MAX_PX = 10_000
        const val MAX_PAGES = 5_000
        const val MAX_TITLE = 300

        /** A number as PDF writes it: plain digits, at most two decimals, never an exponent. */
        internal fun num(v: Float): String {
            val s = String.format(Locale.ROOT, "%.2f", v).trimEnd('0').trimEnd('.')
            return if (s == "-0") "0" else s
        }

        /** Any text as a PDF string: UTF-16 with its byte-order mark, in hex, so nothing in it needs escaping. */
        internal fun text(s: String): String {
            val bytes = s.toByteArray(Charsets.UTF_16BE)
            val sb = StringBuilder(6 + bytes.size * 2).append("<FEFF")
            for (b in bytes) sb.append(String.format(Locale.ROOT, "%02X", b.toInt() and 0xFF))
            return sb.append('>').toString()
        }
    }
}
