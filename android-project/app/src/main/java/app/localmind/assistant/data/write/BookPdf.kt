package app.localmind.assistant.data.write

import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import app.localmind.assistant.domain.write.Block
import app.localmind.assistant.domain.write.Book
import app.localmind.assistant.domain.write.Run
import java.io.OutputStream

/**
 * (2.78) A book as a PDF, laid out on the tablet with Android's own text layout and PDF writer:
 * real text (it can be searched and copied), in a serif or sans face, on A5, A4 or Letter, with
 * page numbers. A paragraph too long for what's left of a page carries on onto the next, line
 * by line.
 */
object BookPdf {
    const val MIME = "application/pdf"

    /** (2.80) The four typefaces of a font of Write's, for a book compiled in it. */
    class Faces(val regular: Typeface, val bold: Typeface, val italic: Typeface, val boldItalic: Typeface) {
        fun pick(bold: Boolean, italic: Boolean): Typeface = when {
            bold && italic -> boldItalic
            bold -> this.bold
            italic -> this.italic
            else -> regular
        }
    }

    /** Width, height and margin in points. */
    private fun page(p: String): Triple<Int, Int, Float> = when (p) {
        "A4" -> Triple(595, 842, 64f)
        "LETTER" -> Triple(612, 792, 64f)
        else -> Triple(420, 595, 46f)
    }

    private const val BODY = 10.5f
    private const val INK = -0x1000000
    private const val GREY = -0x777778

    fun write(book: Book, out: OutputStream, faces: Faces? = null) {
        val (w, h, margin) = page(book.page)
        val face = if (book.serif) Typeface.SERIF else Typeface.SANS_SERIF
        val width = (w - 2 * margin).toInt()
        val bottom = h - margin
        val pdf = PdfDocument()
        try {
            var number = 0
            var page: PdfDocument.Page? = null
            var y = margin

            fun finish() {
                val p = page ?: return
                val folio = TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { textSize = 8.5f; color = GREY; typeface = faces?.regular ?: face; textAlign = android.graphics.Paint.Align.CENTER }
                p.canvas.drawText("$number", w / 2f, h - margin / 2, folio)
                pdf.finishPage(p)
                page = null
            }

            fun newPage() {
                finish()
                number++
                page = pdf.startPage(PdfDocument.PageInfo.Builder(w, h, number).create())
                y = margin
            }

            /** [layout] at the left margin plus [indent], split across pages by line when it must be. */
            fun place(layout: StaticLayout, indent: Float, before: Float, after: Float) {
                if (page == null) newPage()
                if (y > margin) y += before
                var line = 0
                while (line < layout.lineCount) {
                    if (y + (layout.getLineBottom(line) - layout.getLineTop(line)) > bottom) newPage()
                    // As many lines as fit from [line].
                    var last = line
                    while (last + 1 < layout.lineCount && y + (layout.getLineBottom(last + 1) - layout.getLineTop(line)) <= bottom) last++
                    val top = layout.getLineTop(line).toFloat()
                    val end = layout.getLineBottom(last).toFloat()
                    val c = page!!.canvas
                    c.save()
                    c.translate(margin + indent, y - top)
                    c.clipRect(0f, top, layout.width.toFloat(), end)
                    layout.draw(c)
                    c.restore()
                    y += end - top
                    line = last + 1
                }
                y += after
            }

            fun paint(size: Float, bold: Boolean = false, italic: Boolean = false) = TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                textSize = size
                color = INK
                typeface = faces?.pick(bold, italic) ?: Typeface.create(face, when {
                    bold && italic -> Typeface.BOLD_ITALIC
                    bold -> Typeface.BOLD
                    italic -> Typeface.ITALIC
                    else -> Typeface.NORMAL
                })
            }

            fun layout(text: CharSequence, p: TextPaint, wide: Int, align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL): StaticLayout =
                StaticLayout.Builder.obtain(text, 0, text.length, p, wide.coerceAtLeast(40))
                    .setAlignment(align).setLineSpacing(0f, 1.3f).setIncludePad(false).build()

            if (book.titlePage) {
                newPage()
                y = h * 0.32f
                place(layout(book.title, paint(22f, bold = true), width, Layout.Alignment.ALIGN_CENTER), 0f, 0f, 14f)
                if (book.author.isNotBlank()) place(layout(book.author, paint(12f, italic = true), width, Layout.Alignment.ALIGN_CENTER), 0f, 0f, 0f)
                if (book.blocks.isNotEmpty()) newPage()
            }

            for (b in book.blocks) when (b) {
                is Block.Heading -> {
                    val size = when (b.level) { 1 -> 18f; 2 -> 15f; 3 -> 13f; else -> 11.5f }
                    // A heading never sits alone at the foot of a page.
                    if (page != null && y + size * 4 > bottom) newPage()
                    place(layout(spans(b.runs, faces), paint(size, bold = true), width), 0f, size * 0.9f, size * 0.4f)
                }
                is Block.Para -> place(layout(spans(b.runs, faces), paint(BODY), width), 0f, 0f, BODY * 0.6f)
                is Block.Quote -> place(layout(spans(b.runs, faces), paint(BODY, italic = true), width - 48), 24f, BODY * 0.3f, BODY * 0.8f)
                is Block.Item -> {
                    val indent = 14f + b.depth * 14f
                    val text = SpannableStringBuilder(b.mark).append("  ").append(spans(b.runs, faces))
                    place(layout(text, paint(BODY), (width - indent).toInt()), indent, 0f, BODY * 0.3f)
                }
                Block.Separator -> place(layout("✻", paint(BODY), width, Layout.Alignment.ALIGN_CENTER), 0f, BODY, BODY)
                Block.PageBreak -> if (page != null && y > margin) newPage()
            }
            if (page == null) newPage()
            finish()
            pdf.writeTo(out)
        } finally {
            pdf.close()
        }
    }

    /** [runs] with their bold, italic and code as spans. */
    private fun spans(runs: List<Run>, faces: Faces?): CharSequence {
        val sb = SpannableStringBuilder()
        for (r in runs) {
            val start = sb.length
            sb.append(r.text)
            val end = sb.length
            if (end == start) continue
            val style = when {
                r.bold && r.italic -> Typeface.BOLD_ITALIC
                r.bold -> Typeface.BOLD
                r.italic -> Typeface.ITALIC
                else -> Typeface.NORMAL
            }
            if (faces != null && (r.bold || r.italic) && !r.code) {
                // The font's own bold and italic, not ones drawn from its regular.
                sb.setSpan(TypefaceSpan(faces.pick(r.bold, r.italic)), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            } else if (style != Typeface.NORMAL) sb.setSpan(StyleSpan(style), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (r.code) sb.setSpan(TypefaceSpan("monospace"), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return sb
    }
}
