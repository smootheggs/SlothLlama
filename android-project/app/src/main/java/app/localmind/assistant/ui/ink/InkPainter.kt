package app.localmind.assistant.ui.ink

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import app.localmind.assistant.domain.ink.InkColour
import app.localmind.assistant.domain.ink.InkDoc
import app.localmind.assistant.domain.ink.InkLayer
import app.localmind.assistant.domain.ink.InkPage
import app.localmind.assistant.domain.ink.InkPhoto
import app.localmind.assistant.domain.ink.InkStroke
import app.localmind.assistant.domain.ink.InkRules
import app.localmind.assistant.domain.ink.InkTemplate
import app.localmind.assistant.domain.ink.InkTemplates
import app.localmind.assistant.domain.ink.InkTool
import app.localmind.assistant.domain.ink.MarkWeight
import app.localmind.assistant.domain.ink.TemplateMark
import app.localmind.assistant.domain.ink.TraceCell
import app.localmind.assistant.domain.ink.TraceReadings
import app.localmind.assistant.domain.ink.TraceRules
import app.localmind.assistant.domain.ink.TraceSheet
import kotlin.math.roundToInt

/**
 * (2.21) Drawing a page: the paper and (2.22) its printed lines in page units on a canvas
 * already scaled to the page, and a whole page as a picture (for Save as picture, the notes list
 * and reading your writing).
 */
object InkPainter {
    // Pages are drawn on the screen and, for pictures, on other threads at once: each drawing
    // makes its own paints, and only the laid-out marks are shared.
    private val marks = HashMap<Triple<InkTemplate, Float, Float>, List<TemplateMark>>()

    /**
     * The paper, filling the page, and its printed lines; [canvas] is in page units, and
     * [pxPerUnit] is how many screen pixels a unit is (so a line is never thinner than a pixel).
     */
    fun drawPaper(
        canvas: Canvas, paperArgb: Int, page: InkPage, dark: Boolean, pxPerUnit: Float,
        w: Float = InkRules.width(page), h: Float = InkRules.height(page)
    ) {
        canvas.drawRect(0f, 0f, w, h, Paint().apply { color = paperArgb })
        drawTemplate(canvas, InkTemplate.of(page.template), dark, pxPerUnit, w, h)
        page.trace?.let { drawTrace(canvas, it, dark, pxPerUnit) }
    }

    /** (2.22) [template]'s lines, coloured for light or [dark] paper; (2.76) on a page [w] × [h]. */
    fun drawTemplate(canvas: Canvas, template: InkTemplate, dark: Boolean, pxPerUnit: Float, w: Float = InkRules.PAGE_W, h: Float = InkRules.PAGE_H) {
        if (template == InkTemplate.BLANK) return
        val key = Triple(template, w, h)
        drawMarks(canvas, synchronized(marks) {
            // A long page's height changes as it grows: only the sizes in use are kept.
            if (marks.size > 32) marks.clear()
            marks.getOrPut(key) { InkTemplates.marks(template, w, h) }
        }, dark, pxPerUnit)
    }

    /**
     * (2.76) A photo layer's picture, fitted to the page; drawn inside its layer's opacity. Nothing
     * when it can't be decoded.
     */
    fun drawPhoto(canvas: Canvas, layer: InkLayer, photos: List<InkPhoto>, pageW: Float, pageH: Float) {
        val photo = layer.photo?.let { id -> photos.firstOrNull { it.id == id } } ?: return
        val bitmap = InkPhotos.bitmap(photo) ?: return
        val b = InkRules.photoBox(photo, pageW, pageH)
        canvas.drawBitmap(bitmap, null, RectF(b[0], b[1], b[2], b[3]), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
    }

    /** (2.76) A filled shape's inside, in its colour and see-through (its line is drawn over it as usual). */
    fun drawFill(canvas: Canvas, s: InkStroke, dark: Boolean) {
        if (!s.filled || s.points.size < 3) return
        val path = Path()
        s.points.forEachIndexed { i, p -> if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y) }
        path.close()
        val argb = if (s.argb != 0) s.argb else InkRules.inkArgb(s.colour, dark)
        val alpha = ((argb ushr 24) * s.opacity.coerceIn(0f, 1f)).roundToInt().coerceIn(0, 255)
        canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = (argb and 0xFFFFFF) or (alpha shl 24) })
    }

    /**
     * (2.23) A trace sheet: each row's practice squares, the character solid in the first and grey
     * in the next few, and its readings to the left. Characters come from the device's own fonts.
     */
    fun drawTrace(canvas: Canvas, sheet: TraceSheet, dark: Boolean, pxPerUnit: Float) {
        val square = InkTemplate.of(sheet.square)
        val cells = TraceRules.cells(sheet)
        drawMarks(canvas, cells.flatMap { InkTemplates.square(square, it.left, it.top, it.size) }, dark, pxPerUnit)
        val ink = InkRules.inkArgb(InkColour.INK, dark)
        val solid = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink
            textAlign = Paint.Align.CENTER
            textSize = TraceRules.CELL * 0.74f
            typeface = Typeface.DEFAULT
        }
        val faint = Paint(solid).apply { color = (ink and 0x00FFFFFF) or (0x3A shl 24) }
        val fm = solid.fontMetrics
        val lift = (fm.ascent + fm.descent) / 2
        for (c in cells) {
            val paint = when (c.kind) {
                TraceCell.Kind.SOLID -> solid
                TraceCell.Kind.TRACE -> faint
                TraceCell.Kind.EMPTY -> continue
            }
            canvas.drawText(sheet.rows[c.row].char, c.left + c.size / 2, c.top + c.size / 2 - lift, paint)
        }
        val readings = TraceReadings.of(sheet.readings)
        if (readings == TraceReadings.NONE) return
        val jyut = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = InkRules.inkArgb(InkColour.GREEN, dark); textSize = 24f }
        val pin = Paint(jyut).apply { color = InkRules.inkArgb(InkColour.BLUE, dark) }
        sheet.rows.forEachIndexed { i, row ->
            val (x, mid) = TraceRules.labelAt(i)
            when (readings) {
                TraceReadings.BOTH -> {
                    canvas.drawText(row.jyutping, x, mid - 6f, jyut)
                    canvas.drawText(row.pinyin, x, mid + 24f, pin)
                }
                TraceReadings.JYUTPING -> canvas.drawText(row.jyutping, x, mid + 9f, jyut)
                TraceReadings.PINYIN -> canvas.drawText(row.pinyin, x, mid + 9f, pin)
                TraceReadings.NONE -> Unit
            }
        }
    }

    private fun drawMarks(canvas: Canvas, list: List<TemplateMark>, dark: Boolean, pxPerUnit: Float) {
        val hairline = 1f / pxPerUnit.coerceAtLeast(0.01f)
        val dash = DashPathEffect(floatArrayOf(6f, 5f), 0f)
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) }
        for (m in list) {
            when (m) {
                is TemplateMark.Line -> {
                    style(linePaint, m.weight, dark, hairline)
                    linePaint.pathEffect = if (m.dashed) dash else null
                    canvas.drawLine(m.x0, m.y0, m.x1, m.y1, linePaint)
                }
                is TemplateMark.Rect -> {
                    style(linePaint, m.weight, dark, hairline)
                    linePaint.pathEffect = null
                    canvas.drawRect(m.left, m.top, m.right, m.bottom, linePaint)
                }
                is TemplateMark.Dot -> {
                    dotPaint.color = colour(m.weight, dark)
                    canvas.drawCircle(m.x, m.y, maxOf(m.radius, hairline), dotPaint)
                }
                is TemplateMark.Label -> {
                    textPaint.color = colour(m.weight, dark)
                    textPaint.textSize = m.size
                    canvas.drawText(m.text, m.x, m.y, textPaint)
                }
            }
        }
    }

    private fun style(p: Paint, w: MarkWeight, dark: Boolean, hairline: Float) {
        p.color = colour(w, dark)
        p.strokeWidth = maxOf(
            when (w) {
                MarkWeight.STRONG -> 1.8f
                MarkWeight.ACCENT, MarkWeight.ALT -> 1.6f
                else -> 1.1f
            },
            hairline
        )
    }

    /** The printed lines' colours: soft enough to write over, on light paper and on dark. */
    private fun colour(w: MarkWeight, dark: Boolean): Int = if (dark) {
        when (w) {
            MarkWeight.FAINT -> 0x26FFFFFF
            MarkWeight.LINE -> 0x40FFFFFF
            MarkWeight.STRONG -> 0x66FFFFFF
            MarkWeight.ACCENT -> 0xA6FF8F7A.toInt()
            MarkWeight.ACCENT_FAINT -> 0x66FF8F7A
            MarkWeight.ALT -> 0xA69CC98A.toInt()
            MarkWeight.ALT_FAINT -> 0x669CC98A
        }
    } else {
        when (w) {
            MarkWeight.FAINT -> 0x1F000000
            MarkWeight.LINE -> 0x38000000
            MarkWeight.STRONG -> 0x5C000000
            MarkWeight.ACCENT -> 0xB3C24A3A.toInt()
            MarkWeight.ACCENT_FAINT -> 0x66C24A3A
            MarkWeight.ALT -> 0xB33D7A3A.toInt()
            MarkWeight.ALT_FAINT -> 0x663D7A3A
        }
    }

    /**
     * Page [index] of [doc] as a picture [widthPx] wide. [forReading]: black strokes on white with
     * no paper lines or highlighting, which is what the text reader reads best. (2.94) [height]:
     * the page's height in units when its shape comes from outside (a PDF page's).
     */
    fun picture(doc: InkDoc, index: Int, widthPx: Int, forReading: Boolean = false, clear: Boolean = false, height: Float = Float.NaN): Bitmap? {
        val page = doc.pages.getOrNull(index) ?: return null
        val w = widthPx.coerceIn(64, 4000)
        val pageW = InkRules.width(page)
        val pageH = if (height.isFinite() && height > 0f) height else InkRules.height(page)
        val scale = w / pageW
        val h = (pageH * scale).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val m = Matrix().apply { setScale(scale, scale) }
        canvas.concat(m)
        val paperArgb = if (forReading) WHITE else InkRules.paperArgb(doc)
        val dark = !forReading && InkRules.isDark(paperArgb)
        when {
            forReading -> canvas.drawColor(WHITE)
            // (2.73) See-through: no paper or printed lines, only the writing (inked for this paper).
            clear -> Unit
            else -> drawPaper(canvas, paperArgb, page, dark, scale, pageW, pageH)
        }
        val renderer = CanvasStrokeRenderer.create()
        // (2.72) Layer by layer; for reading, every shown layer in plain black, as one.
        forEachLayer(canvas, page, faded = !forReading, onLayer = { layer ->
            // (2.76) A photo is left out of what's read: only the writing.
            if (!forReading) drawPhoto(canvas, layer, doc.photos, pageW, pageH)
        }) { i ->
            val s = page.strokes[i]
            if (forReading && s.tool == InkTool.HIGHLIGHTER) return@forEachLayer
            val drawn = if (forReading) s.copy(colour = InkColour.INK, argb = 0, opacity = 1f) else s
            if (!forReading) drawFill(canvas, drawn, dark)
            val ink = InkBrushes.toInk(drawn, dark) ?: return@forEachLayer
            runCatching { renderer.draw(canvas, ink, m) }
        }
        return bitmap
    }

    /**
     * (2.72) [page]'s shown layers bottom to top: [draw] gets each stroke's index, inside its
     * layer's opacity when [faded] (drawn as one, so a layer's own strokes don't darken where
     * they cross).
     */
    inline fun forEachLayer(canvas: Canvas, page: InkPage, faded: Boolean = true, onLayer: (InkLayer) -> Unit = {}, draw: (Int) -> Unit) {
        for ((layer, indices) in InkRules.layered(page)) {
            // (2.76) A photo layer is drawn even with no strokes on it.
            if ((indices.isEmpty() && layer.photo == null) || (faded && layer.opacity <= 0f)) continue
            val see = faded && layer.opacity < 1f
            if (see) canvas.saveLayerAlpha(null, (layer.opacity * 255).roundToInt())
            onLayer(layer)
            for (i in indices) draw(i)
            if (see) canvas.restore()
        }
    }

    private const val WHITE = -1
}
