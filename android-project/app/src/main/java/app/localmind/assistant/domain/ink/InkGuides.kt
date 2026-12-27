package app.localmind.assistant.domain.ink

import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * (2.76) Guides: a grid or dots drawn over the paper to line things up, never saved in the
 * drawing (exports and the notes list leave them out). With [snap], a shape's ends (from Shapes,
 * or a stroke held still to straighten) land on the nearest guide point.
 */
enum class GuideKind(val label: String) { NONE("None"), GRID("Grid"), DOTS("Dots") }

/** How far apart the guides are, in page units (a page is 1,000 wide). */
enum class GuideSpacing(val label: String, val units: Float) { S("S", 25f), M("M", 50f), L("L", 100f) }

data class Guides(
    val kind: GuideKind = GuideKind.NONE,
    val spacing: GuideSpacing = GuideSpacing.M,
    val snap: Boolean = true,
    /** (2.79) The ruler lies on the page ([Ruler]). */
    val ruler: Boolean = false
) {
    val snaps: Boolean get() = kind != GuideKind.NONE && snap
}

object InkGuides {
    /** [v] moved to the nearest guide. */
    fun snap(v: Float, spacing: GuideSpacing): Float = (v / spacing.units).roundToInt() * spacing.units

    /** A shape's ends on the guides when [g] snaps (and left alone when it doesn't). */
    fun snapEnds(g: Guides, x0: Float, y0: Float, x1: Float, y1: Float): FloatArray =
        if (!g.snaps) floatArrayOf(x0, y0, x1, y1)
        else floatArrayOf(snap(x0, g.spacing), snap(y0, g.spacing), snap(x1, g.spacing), snap(y1, g.spacing))

    /** The guide positions across [length] (from 0, every [spacing]), past the edge left out. */
    fun lines(length: Float, spacing: GuideSpacing): List<Float> {
        val out = ArrayList<Float>()
        var v = spacing.units
        while (v < length && out.size < MAX_LINES) { out += v; v += spacing.units }
        return out
    }

    private const val MAX_LINES = 400
}

/**
 * (2.76) How the pen's pressure turns into ink: [LIGHT] gives a fuller line for a light hand,
 * [FIRM] needs a firmer press. Applied as you write, so a stroke keeps its look afterwards.
 */
enum class PressureFeel(val label: String, private val power: Float) {
    LIGHT("Light touch", 0.6f),
    NORMAL("Normal", 1f),
    FIRM("Firm", 1.6f);

    /** [p] (0 to 1) as this feel has it; "no pressure" ([InkRules.NONE]) stays as it is. */
    fun apply(p: Float): Float = if (p < 0f || power == 1f) p else p.coerceIn(0f, 1f).pow(power)
}
