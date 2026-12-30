package app.localmind.assistant.domain.books

import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * (2.90) How far a PDF's pages zoom, and how sharply they're drawn for it. Pages are drawn again
 * at a larger size as you zoom in, in steps of a half, so a pinch doesn't redraw every frame and
 * the text stays sharp once it settles; never wider than [MAX_RENDER_PX], to keep memory in hand.
 */
object PdfZoom {
    const val MIN = 1f
    const val MAX = 4f
    /** A double tap zooms to this, or back to 1. */
    const val TAP = 2f
    const val MAX_RENDER_PX = 2400
    private const val STEP = 0.5f

    /** [zoom] after a pinch that grew by [factor], kept within [MIN] to [MAX]. */
    fun pinched(zoom: Float, factor: Float): Float =
        if (factor.isNaN() || factor <= 0f) zoom.coerceIn(MIN, MAX) else (zoom * factor).coerceIn(MIN, MAX)

    /** A double tap: in to [TAP] from the fitted page, else back to it. */
    fun tapped(zoom: Float): Float = if (zoom > MIN + 0.01f) MIN else TAP

    /** The width a page is drawn at for [zoom], from its fitted width [basePx]. */
    fun renderPx(basePx: Int, zoom: Float): Int {
        val step = ceil(zoom.coerceIn(MIN, MAX) / STEP) * STEP
        return (basePx * step).roundToInt().coerceIn(1, MAX_RENDER_PX)
    }
}
