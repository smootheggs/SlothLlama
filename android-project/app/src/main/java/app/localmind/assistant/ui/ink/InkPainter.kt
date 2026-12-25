package app.localmind.assistant.ui.ink

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import app.localmind.assistant.domain.ink.InkColour
import app.localmind.assistant.domain.ink.InkDoc
import app.localmind.assistant.domain.ink.InkPage
import app.localmind.assistant.domain.ink.InkRules
import app.localmind.assistant.domain.ink.InkTool

/**
 * (2.21) Drawing a page: the paper (and, from 2.22, its printed lines) in page units on a canvas
 * already scaled to the page, and a whole page as a picture (for Save as picture, the notes list
 * and reading your writing).
 */
object InkPainter {
    private val paperPaint = Paint().apply { style = Paint.Style.FILL }

    /** The paper, filling the page; [canvas] is in page units. */
    fun drawPaper(canvas: Canvas, paperArgb: Int, page: InkPage, dark: Boolean) {
        paperPaint.color = paperArgb
        canvas.drawRect(0f, 0f, InkRules.PAGE_W, InkRules.PAGE_H, paperPaint)
        drawTemplate(canvas, page, dark)
    }

    /** The page's printed lines. 2.21 has plain paper only. */
    @Suppress("UNUSED_PARAMETER")
    fun drawTemplate(canvas: Canvas, page: InkPage, dark: Boolean) = Unit

    /**
     * Page [index] of [doc] as a picture [widthPx] wide. [forReading]: black strokes on white with
     * no paper lines or highlighting, which is what the text reader reads best.
     */
    fun picture(doc: InkDoc, index: Int, widthPx: Int, forReading: Boolean = false): Bitmap? {
        val page = doc.pages.getOrNull(index) ?: return null
        val w = widthPx.coerceIn(64, 4000)
        val scale = w / InkRules.PAGE_W
        val h = (InkRules.PAGE_H * scale).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val m = Matrix().apply { setScale(scale, scale) }
        canvas.concat(m)
        val paperArgb = if (forReading) WHITE else InkRules.paperArgb(doc)
        val dark = !forReading && InkRules.isDark(paperArgb)
        if (forReading) {
            paperPaint.color = WHITE
            canvas.drawRect(0f, 0f, InkRules.PAGE_W, InkRules.PAGE_H, paperPaint)
        } else {
            drawPaper(canvas, paperArgb, page, dark)
        }
        val renderer = CanvasStrokeRenderer.create()
        for (s in page.strokes) {
            if (forReading && s.tool == InkTool.HIGHLIGHTER) continue
            val drawn = if (forReading) s.copy(colour = InkColour.INK) else s
            val ink = InkBrushes.toInk(drawn, dark) ?: continue
            runCatching { renderer.draw(canvas, ink, m) }
        }
        return bitmap
    }

    private const val WHITE = -1
}
