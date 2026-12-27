package app.localmind.assistant.ui.ink

import androidx.ink.brush.Brush
import androidx.ink.brush.BrushFamily
import androidx.ink.brush.InputToolType
import androidx.ink.brush.SelfOverlap
import androidx.ink.brush.StockBrushes
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import androidx.ink.strokes.StrokeInput
import app.localmind.assistant.domain.ink.InkPoint
import app.localmind.assistant.domain.ink.InkRules
import app.localmind.assistant.domain.ink.InkStroke
import app.localmind.assistant.domain.ink.InkTool
import kotlin.math.roundToInt

/**
 * (2.21) Between the notepad's own strokes ([InkStroke], what's saved) and Jetpack Ink's
 * ([Stroke], what's drawn). Ink 1.0's stock brushes: the pressure pen (Pen, and Brush at a broad
 * width, which tapers with pressure), the marker (Marker and Shapes, and Pencil, thinner and a
 * little see-through) and the highlighter (see-through, and its own overlaps don't darken).
 *
 * (2.77.1) The pressure pen answers to pressure and to speed. A finger has no pressure, so speed
 * alone set its width: a quick back-and-forth thinned to slivers and bulged at each turn (fins
 * that fade at their ends), worst at Brush's broad width. Pen and Brush now use it only for a
 * stylus (a stroke with pressure); a finger's stroke is the marker's even line, as drawn and as
 * drawn again.
 */
object InkBrushes {
    /** How closely a stroke's outline follows the points, in page units. */
    private const val EPSILON = 0.08f

    private val pen: BrushFamily by lazy { StockBrushes.pressurePen() }
    private val marker: BrushFamily by lazy { StockBrushes.marker() }
    private val highlighter: BrushFamily by lazy { StockBrushes.highlighter(selfOverlap = SelfOverlap.DISCARD) }

    /**
     * The brush for [tool] in [argb] at [size]. (2.72) The tool's own see-through (pencil,
     * highlighter), the colour's alpha and the stroke's [opacity] multiply.
     */
    fun brush(tool: InkTool, argb: Int, size: Float, opacity: Float = 1f, stylus: Boolean = true): Brush {
        val family = when (tool) {
            InkTool.PEN, InkTool.BRUSH -> if (stylus) pen else marker
            InkTool.HIGHLIGHTER -> highlighter
            else -> marker
        }
        val toolAlpha = when (tool) {
            InkTool.PENCIL -> 0xD0
            InkTool.HIGHLIGHTER -> 0x6A
            else -> 0xFF
        }
        val alpha = (toolAlpha * ((argb ushr 24) / 255f) * opacity.coerceIn(0f, 1f)).roundToInt().coerceIn(0, 255)
        return Brush.createWithColorIntArgb(family, withAlpha(argb, alpha), size, EPSILON)
    }

    /**
     * [s]'s brush: its own colour when it has one, else its palette colour for this paper.
     * [stylus]: written with a pen (a finished stroke tells by its pressure; one being started is told).
     */
    fun brushFor(s: InkStroke, darkPaper: Boolean, stylus: Boolean = s.points.isEmpty() || s.points.all { it.pressure >= 0f }): Brush =
        brush(s.tool, if (s.argb != 0) s.argb else InkRules.inkArgb(s.colour, darkPaper), s.size, s.opacity, stylus)

    private fun withAlpha(argb: Int, alpha: Int): Int = (argb and 0x00FFFFFF) or (alpha shl 24)

    /** [s] as an Ink stroke for drawing, or null if Ink won't take its points. */
    fun toInk(s: InkStroke, darkPaper: Boolean): Stroke? = runCatching {
        val hasPressure = s.points.all { it.pressure >= 0f }
        val hasTilt = s.points.all { it.tilt >= 0f }
        val hasOrientation = s.points.all { it.orientation >= 0f }
        val type = if (hasPressure) InputToolType.STYLUS else InputToolType.TOUCH
        val batch = MutableStrokeInputBatch()
        for (p in s.points) {
            batch.add(
                type = type,
                x = p.x,
                y = p.y,
                elapsedTimeMillis = p.t.toLong(),
                pressure = if (hasPressure) p.pressure.coerceIn(0f, 1f) else StrokeInput.NO_PRESSURE,
                tiltRadians = if (hasTilt) p.tilt else StrokeInput.NO_TILT,
                orientationRadians = if (hasOrientation) p.orientation else StrokeInput.NO_ORIENTATION
            )
        }
        Stroke(brushFor(s, darkPaper, stylus = hasPressure), batch)
    }.getOrNull()

    /** A stroke Ink drew, as the notepad keeps it: [meta]'s tool, colour and width with Ink's points. */
    fun fromInk(stroke: Stroke, meta: InkStroke): InkStroke? {
        val inputs = stroke.inputs
        val n = inputs.size
        if (n == 0) return null
        val one = StrokeInput()
        val start = inputs.populate(0, one).elapsedTimeMillis
        val points = ArrayList<InkPoint>(n)
        for (i in 0 until n) {
            inputs.populate(i, one)
            // (2.81.1) Only a pen's pressure, tilt and turn are kept. A finger's "pressure" is
            // its contact size, which jumps about; kept, the stroke was redrawn with the pen
            // brush once finished (a finished stroke tells a pen by its pressure) and spiked.
            // Kept as a finger's, it stays the even line it was drawn as.
            val pen = one.toolType == InputToolType.STYLUS
            points += InkPoint(
                x = one.x,
                y = one.y,
                t = (one.elapsedTimeMillis - start).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(),
                pressure = if (pen && one.hasPressure) one.pressure else InkRules.NONE,
                tilt = if (pen && one.hasTilt) one.tiltRadians else InkRules.NONE,
                orientation = if (pen && one.hasOrientation) one.orientationRadians else InkRules.NONE
            )
        }
        return meta.copy(points = points)
    }
}
