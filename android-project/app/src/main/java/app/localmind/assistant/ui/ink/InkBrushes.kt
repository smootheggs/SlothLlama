package app.localmind.assistant.ui.ink

import androidx.ink.brush.Brush
import androidx.ink.brush.BrushBehavior
import androidx.ink.brush.BrushFamily
import androidx.ink.brush.BrushPaint
import androidx.ink.brush.BrushTip
import androidx.ink.brush.InputToolType
import androidx.ink.brush.SelfOverlap
import androidx.ink.brush.StockBrushes
import androidx.ink.brush.behavior.DampingNode
import androidx.ink.brush.behavior.EasingFunction
import androidx.ink.brush.behavior.NoiseNode
import androidx.ink.brush.behavior.ProgressDomain
import androidx.ink.brush.behavior.ResponseNode
import androidx.ink.brush.behavior.SourceNode
import androidx.ink.brush.behavior.TargetNode
import androidx.ink.brush.behavior.ValueNode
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
 *
 * (2.91) Pen, Pencil and Brush are the notepad's own brushes (Ink 1.1's custom brushes), after
 * Procreate's and Concepts' inking pen, 6B pencil and ink brush:
 * - Pen: a fine nib that swells a little with pressure and tapers in and out, like a fountain pen.
 * - Pencil: graphite. Darker as you press, broader and softer as the pen leans (to shade), with a
 *   faint grain along the line; its overlaps build up, as graphite does.
 * - Brush: an ink brush. Fine at the touch, full under pressure, thinner when quick, with a long
 *   tapered tail.
 * A finger has none of a pen's pressure or tilt: its Pen and Brush only taper (no speed, which
 * spiked fingers' lines in 2.77.1), and its Pencil keeps the grain. If a brush ever can't be made,
 * the stock one is used, as before; strokes are saved as they always were, so no note depends on
 * these.
 */
object InkBrushes {
    /** How closely a stroke's outline follows the points, in page units. */
    private const val EPSILON = 0.08f

    private val pressurePen: BrushFamily by lazy { StockBrushes.pressurePen() }
    private val marker: BrushFamily by lazy { StockBrushes.marker() }
    private val highlighter: BrushFamily by lazy { StockBrushes.highlighter(selfOverlap = SelfOverlap.DISCARD) }

    // (2.91) The notepad's own brushes; each falls back to the stock brush it replaced.
    private val fountain: BrushFamily by lazy { made({ fountainPen(stylus = true) }, pressurePen) }
    private val fountainTouch: BrushFamily by lazy { made({ fountainPen(stylus = false) }, marker) }
    private val graphite: BrushFamily by lazy { made({ pencil() }, marker) }
    private val sumi: BrushFamily by lazy { made({ inkBrush(stylus = true) }, pressurePen) }
    private val sumiTouch: BrushFamily by lazy { made({ inkBrush(stylus = false) }, marker) }

    private fun made(build: () -> BrushFamily, fallback: BrushFamily): BrushFamily =
        runCatching(build).getOrElse { e ->
            android.util.Log.w("InkBrushes", "A brush couldn't be made; using the stock one", e)
            fallback
        }

    private fun pressure(): ValueNode = SourceNode(SourceNode.Source.NORMALIZED_PRESSURE, 0f, 1f)

    /** Narrow at the start, full after [over] brush widths (a pen set down lightly). */
    private fun taperIn(from: Float, over: Float) = BrushBehavior(
        TargetNode(TargetNode.Target.SIZE_MULTIPLIER, from, 1f, SourceNode(SourceNode.Source.DISTANCE_TRAVELED_IN_MULTIPLES_OF_BRUSH_SIZE, 0f, over))
    )

    /** Narrowing over the last [over] brush widths to [to] (a pen lifted as it moves). */
    private fun taperOut(to: Float, over: Float) = BrushBehavior(
        TargetNode(
            TargetNode.Target.SIZE_MULTIPLIER, to, 1f,
            ResponseNode(EasingFunction.Predefined.EASE_OUT, SourceNode(SourceNode.Source.DISTANCE_REMAINING_IN_MULTIPLES_OF_BRUSH_SIZE, 0f, over))
        )
    )

    private fun fountainPen(stylus: Boolean): BrushFamily {
        val behaviors = buildList {
            if (stylus) add(
                BrushBehavior(
                    TargetNode(
                        TargetNode.Target.SIZE_MULTIPLIER, 0.6f, 1.25f,
                        // Pressure eased and lightly damped, so the line swells smoothly.
                        DampingNode(ProgressDomain.DISTANCE_IN_MULTIPLES_OF_BRUSH_SIZE, 0.3f, ResponseNode(EasingFunction.Predefined.EASE_OUT, pressure()))
                    )
                )
            )
            add(taperIn(0.4f, 2f))
            add(taperOut(0.35f, 2.5f))
        }
        return BrushFamily(tip = BrushTip(cornerRounding = 1f, behaviors = behaviors), paint = BrushPaint(), developerComment = "SlothLlama pen")
    }

    private fun pencil(): BrushFamily {
        val behaviors = listOf(
            // Graphite: a light hand, a light line.
            BrushBehavior(TargetNode(TargetNode.Target.OPACITY_MULTIPLIER, 0.35f, 1f, ResponseNode(EasingFunction.Predefined.EASE_IN_OUT, pressure()))),
            // Leaning the pen (about 20 to 65 degrees from upright) shades: broader and softer.
            BrushBehavior(TargetNode(TargetNode.Target.WIDTH_MULTIPLIER, 1f, 2.6f, SourceNode(SourceNode.Source.TILT_IN_RADIANS, 0.35f, 1.15f))),
            BrushBehavior(TargetNode(TargetNode.Target.OPACITY_MULTIPLIER, 1f, 0.6f, SourceNode(SourceNode.Source.TILT_IN_RADIANS, 0.35f, 1.15f))),
            // The grain: the line's darkness and width wander a little along it.
            BrushBehavior(TargetNode(TargetNode.Target.OPACITY_MULTIPLIER, 0.7f, 1f, NoiseNode(41, ProgressDomain.DISTANCE_IN_MULTIPLES_OF_BRUSH_SIZE, 0.7f))),
            BrushBehavior(TargetNode(TargetNode.Target.SIZE_MULTIPLIER, 0.88f, 1.04f, NoiseNode(73, ProgressDomain.DISTANCE_IN_MULTIPLES_OF_BRUSH_SIZE, 1.6f))),
            taperIn(0.6f, 1.5f),
            taperOut(0.6f, 1.5f)
        )
        return BrushFamily(
            tip = BrushTip(cornerRounding = 1f, behaviors = behaviors),
            paint = BrushPaint(selfOverlap = SelfOverlap.ACCUMULATE),
            developerComment = "SlothLlama pencil"
        )
    }

    private fun inkBrush(stylus: Boolean): BrushFamily {
        val behaviors = buildList {
            if (stylus) {
                add(
                    BrushBehavior(
                        TargetNode(
                            TargetNode.Target.SIZE_MULTIPLIER, 0.2f, 1.35f,
                            DampingNode(ProgressDomain.DISTANCE_IN_MULTIPLES_OF_BRUSH_SIZE, 0.5f, ResponseNode(EasingFunction.Predefined.EASE_IN, pressure()))
                        )
                    )
                )
                // Quick strokes thin a little, as a brush does; damped, so it never flickers.
                add(
                    BrushBehavior(
                        TargetNode(
                            TargetNode.Target.SIZE_MULTIPLIER, 1f, 0.72f,
                            DampingNode(
                                ProgressDomain.DISTANCE_IN_MULTIPLES_OF_BRUSH_SIZE, 1f,
                                SourceNode(SourceNode.Source.SPEED_IN_MULTIPLES_OF_BRUSH_SIZE_PER_SECOND, 6f, 40f)
                            )
                        )
                    )
                )
            }
            add(taperIn(0.25f, 1.2f))
            add(taperOut(0.05f, 4f))
        }
        return BrushFamily(tip = BrushTip(cornerRounding = 1f, behaviors = behaviors), paint = BrushPaint(), developerComment = "SlothLlama brush")
    }

    /**
     * The brush for [tool] in [argb] at [size]. (2.72) The tool's own see-through (pencil,
     * highlighter), the colour's alpha and the stroke's [opacity] multiply.
     */
    fun brush(tool: InkTool, argb: Int, size: Float, opacity: Float = 1f, stylus: Boolean = true): Brush {
        val family = when (tool) {
            InkTool.PEN -> if (stylus) fountain else fountainTouch
            InkTool.BRUSH -> if (stylus) sumi else sumiTouch
            InkTool.PENCIL -> graphite
            InkTool.HIGHLIGHTER -> highlighter
            else -> marker
        }
        val toolAlpha = when (tool) {
            // (2.91) The pencil's own pressure and grain set how dark it is, from nearly full.
            InkTool.PENCIL -> 0xE8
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
