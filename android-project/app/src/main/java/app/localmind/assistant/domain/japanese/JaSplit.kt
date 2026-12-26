package app.localmind.assistant.domain.japanese

/**
 * (2.69) Japanese text as dictionary words, for coverage: from each place TinySegmenter says a
 * word may start, the longest dictionary word ([lookup], its endings undone) that also ends where
 * a word may end, at most [MAX_PIECES] of TinySegmenter's pieces and [MAX_CHARS] characters
 * long. So 住んでいる is one word (住む), but はない stays は + ない rather than 花 + い, and
 * nothing is read across a break the segmenter is sure of. Text the dictionary doesn't have
 * (names in katakana, numbers) is passed over.
 */
object JaSplit {
    data class Hit<E>(val at: Int, val length: Int, val entry: E)

    const val MAX_PIECES = 4
    const val MAX_CHARS = 16

    fun <E : Any> words(text: String, lookup: (String) -> E?): List<Hit<E>> {
        if (text.isEmpty()) return emptyList()
        val cuts = sortedSetOf(0, text.length)
        cuts += TinySegmenter.breaks(text)
        // A run of Japanese starts and ends a word, whatever the model says.
        for (i in 1 until text.length) if (Deinflect.isJapanese(text[i]) != Deinflect.isJapanese(text[i - 1])) cuts += i
        val at = cuts.toList()
        val seen = HashMap<String, Any?>()
        val out = ArrayList<Hit<E>>()
        var covered = 0
        for ((n, start) in at.withIndex()) {
            if (start < covered || start >= text.length || !Deinflect.isJapanese(text[start])) continue
            val ends = (n + 1..minOf(n + MAX_PIECES, at.size - 1)).map { at[it] }
                .takeWhile { end -> end - start <= MAX_CHARS && (start until end).all { Deinflect.isJapanese(text[it]) } }
            for (end in ends.asReversed()) {
                val piece = text.substring(start, end)
                @Suppress("UNCHECKED_CAST")
                val e = (if (piece in seen) seen[piece] else lookup(piece).also { seen[piece] = it }) as E?
                if (e != null) {
                    out += Hit(start, end - start, e)
                    covered = end
                    break
                }
            }
        }
        return out
    }
}
