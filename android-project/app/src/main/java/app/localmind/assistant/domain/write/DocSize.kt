package app.localmind.assistant.domain.write

/**
 * (2.95.1) Whether a document's text fits in [maxBytes] once saved as UTF-8, found without
 * making the bytes: the Writer asks on every key, and copying a long manuscript into a new array
 * each time made garbage by the megabyte on the main thread.
 *
 * Most of the time there's nothing to count: text of [maxBytes] characters or more can't fit (no
 * character is less than a byte), and text of a third of that or less always does (no character
 * is more than three bytes; a pair that makes one emoji is four bytes for two characters).
 * Between the two it counts, and stops as soon as it's over.
 */
object DocSize {
    fun fits(text: CharSequence, maxBytes: Int): Boolean {
        val n = text.length
        if (n > maxBytes) return false
        if (n.toLong() * 3 <= maxBytes) return true
        var bytes = 0L
        var i = 0
        while (i < n) {
            val c = text[i]
            bytes += when {
                c.code < 0x80 -> 1
                c.code < 0x800 -> 2
                Character.isHighSurrogate(c) && i + 1 < n && Character.isLowSurrogate(text[i + 1]) -> { i++; 4 }
                // A lone half of a pair is saved as one byte ("?"); counted as three, which errs safe.
                else -> 3
            }
            if (bytes > maxBytes) return false
            i++
        }
        return true
    }
}
