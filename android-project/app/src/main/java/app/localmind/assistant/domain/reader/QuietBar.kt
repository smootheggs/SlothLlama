package app.localmind.assistant.domain.reader

/**
 * (2.87) When a reading page's top bar steps aside: once you've read on past [slop] in one go, and
 * back once you've turned that far the other way. A wobble of the finger does neither. Distances
 * are in pixels, as the list reports them: below zero is reading on, above zero is going back.
 */
class QuietBar(private val slop: Float) {
    var hidden: Boolean = false
        private set
    private var run = 0f

    /** The list moved by [dy]; returns whether the bar is hidden now. */
    fun moved(dy: Float): Boolean {
        if (dy == 0f) return hidden
        // A turn starts the count again.
        run = if ((run < 0f) != (dy < 0f)) dy else run + dy
        if (run <= -slop) hidden = true
        if (run >= slop) hidden = false
        return hidden
    }
}
