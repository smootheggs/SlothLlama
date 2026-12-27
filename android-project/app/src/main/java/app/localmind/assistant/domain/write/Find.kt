package app.localmind.assistant.domain.write

/**
 * (2.75) Find and replace in Writing: the words exactly as typed (no patterns, so nothing typed
 * can make a search slow or strange), with or without [matchCase], and [wholeWords] meaning the
 * match isn't part of a longer word.
 */
object Find {
    data class Options(val matchCase: Boolean = false, val wholeWords: Boolean = false)

    /** Stops a search of a very long document (or a one-letter query) from running away. */
    const val MAX_MATCHES = 5_000
    const val MAX_QUERY = 200

    private fun wordChar(c: Char) = c.isLetterOrDigit() || c == '_'

    /** Where [query] is in [text], start to end (exclusive), in order and not overlapping. */
    fun matches(text: String, query: String, o: Options, limit: Int = MAX_MATCHES): List<IntRange> {
        if (query.isEmpty() || query.length > MAX_QUERY) return emptyList()
        val out = ArrayList<IntRange>()
        var i = 0
        while (i <= text.length - query.length && out.size < limit) {
            val at = text.indexOf(query, i, ignoreCase = !o.matchCase)
            if (at < 0) break
            val end = at + query.length
            val whole = !o.wholeWords ||
                ((at == 0 || !wordChar(text[at - 1]) || !wordChar(query.first())) &&
                    (end == text.length || !wordChar(text[end]) || !wordChar(query.last())))
            if (whole) {
                out += at until end
                i = end
            } else {
                i = at + 1
            }
        }
        return out
    }

    /** [text] with [range] replaced by [with]. */
    fun replaceAt(text: String, range: IntRange, with: String): String =
        if (range.first < 0 || range.last >= text.length || range.isEmpty()) text
        else text.substring(0, range.first) + with + text.substring(range.last + 1)

    /** [text] with every match replaced, and how many there were. */
    fun replaceAll(text: String, query: String, with: String, o: Options): Pair<String, Int> {
        val found = matches(text, query, o, Int.MAX_VALUE)
        if (found.isEmpty()) return text to 0
        val b = StringBuilder(text.length + found.size * (with.length - query.length).coerceAtLeast(0))
        var from = 0
        for (r in found) {
            b.append(text, from, r.first).append(with)
            from = r.last + 1
        }
        b.append(text, from, text.length)
        return b.toString() to found.size
    }
}
