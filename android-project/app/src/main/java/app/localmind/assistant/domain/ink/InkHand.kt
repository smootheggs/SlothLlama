package app.localmind.assistant.domain.ink

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot

/**
 * (2.89) How the hand meets the page: smoothing the pen's line, telling a palm from a finger,
 * and the two- and three-finger taps that undo and redo. Plain rules, so they can be tested.
 */

/**
 * (2.89) How much the line is steadied, as Procreate's StreamLine and Concepts' smoothing do. A
 * One Euro filter (Casiez, Roussel and Vogel, CHI 2012): a slow, shaky hand is smoothed a lot, a
 * quick one barely, so the line stays steady without trailing behind the pen. [minCutoff] (in
 * hertz) is how much a slow line is smoothed (lower, more); [beta] is how fast that eases off
 * with speed (in dp per second).
 */
enum class Smoothing(val label: String, val minCutoff: Double, val beta: Double) {
    OFF("Off", 0.0, 0.0),
    LIGHT("Light", 6.0, 0.02),
    STEADY("Steady", 2.5, 0.008),
    STRONG("Strong", 1.0, 0.003);

    val on: Boolean get() = this != OFF
}

/**
 * (2.89) One pointer's line through a [Smoothing]. Feed it each point in order, with its time in
 * milliseconds; the first point is passed as it is. Positions in dp, so it feels the same on
 * every screen and at every zoom (it smooths what the hand did, not the page).
 */
class StreamLine(private val smoothing: Smoothing) {
    private var started = false
    private var lastT = 0L
    private var x = 0.0
    private var y = 0.0
    private var dx = 0.0
    private var dy = 0.0

    /** The steadied point for (px, py) at [t]: x and y, in [out]. */
    fun next(px: Float, py: Float, t: Long, out: FloatArray) {
        if (!smoothing.on || !started) {
            started = true
            lastT = t
            x = px.toDouble()
            y = py.toDouble()
            dx = 0.0
            dy = 0.0
            out[0] = px
            out[1] = py
            return
        }
        val dtMs = t - lastT
        // Two points at one moment (a batched event): the line holds where it is.
        if (dtMs <= 0L) {
            out[0] = x.toFloat()
            out[1] = y.toFloat()
            return
        }
        val dt = dtMs / 1000.0
        lastT = t
        // The speed, itself smoothed a little, sets how much the position is.
        val aD = alpha(D_CUTOFF, dt)
        dx += aD * ((px - x) / dt - dx)
        dy += aD * ((py - y) / dt - dy)
        val speed = hypot(dx, dy)
        val a = alpha(smoothing.minCutoff + smoothing.beta * speed, dt)
        x += a * (px - x)
        y += a * (py - y)
        out[0] = x.toFloat()
        out[1] = y.toFloat()
    }

    private fun alpha(cutoff: Double, dt: Double): Double {
        val tau = 1.0 / (2 * PI * cutoff)
        return 1.0 / (1.0 + tau / dt)
    }

    private companion object {
        /** The speed's own smoothing, as the filter's authors suggest. */
        const val D_CUTOFF = 1.0
    }
}

/**
 * (2.89) Telling a resting palm from a finger meant to move the page, as Procreate and Concepts
 * do on top of the system's own palm signal (Android's FLAG_CANCELED, handled by the surface).
 */
object PalmRules {
    /** How long after the pen was last near (writing, lifting or hovering) a touch is the palm. */
    const val NEAR_PEN_MS = 500L

    /** A touch this wide is a palm or the side of the hand: a fingertip is 8 to 12 mm. */
    const val PALM_MM = 20f

    /**
     * A new touch is the palm while a pen is down, or hovering over the page, or was within
     * [NEAR_PEN_MS] ago, or when it's as wide as a palm.
     */
    fun isPalm(penDown: Boolean, penHovering: Boolean, sinceNearMs: Long, widthMm: Float): Boolean =
        penDown || penHovering || sinceNearMs in 0 until NEAR_PEN_MS || widthMm >= PALM_MM
}

/** (2.89) What a quick tap with several fingers does. */
enum class FingerTap { UNDO, REDO }

object FingerTaps {
    /** All fingers down and up within this, as Procreate's taps. */
    const val MAX_MS = 350L

    /**
     * Two fingers tapped together undo, three redo: only when they hardly moved ([travel] within
     * [slop]), went down and up quickly, and nothing else (a pen, a palm) was part of it.
     */
    fun of(fingers: Int, durationMs: Long, travel: Float, slop: Float, spoiled: Boolean): FingerTap? = when {
        spoiled || durationMs !in 0..MAX_MS || abs(travel) > slop -> null
        fingers == 2 -> FingerTap.UNDO
        fingers == 3 -> FingerTap.REDO
        else -> null
    }
}
