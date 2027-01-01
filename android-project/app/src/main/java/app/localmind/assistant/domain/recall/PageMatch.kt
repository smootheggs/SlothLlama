package app.localmind.assistant.domain.recall

/** (3.0) Finds the page (or paragraph) a passage starts on, whatever happened to its line breaks and hyphens on the way. */
object PageMatch {
    /** Letters and digits alone, lower case: all that a PDF's text and the library's copy of it surely share. */
    fun bare(text: String): String = buildString(text.length) { for (c in text) if (c.isLetterOrDigit()) append(c.lowercaseChar()) }

    /** Pieces of the passage to look for, its start first: a page may hold only some of it. */
    fun probes(passage: String): List<String> {
        val b = bare(passage)
        if (b.length <= PROBE) return listOf(b).filter { it.length >= SHORTEST }
        return listOf(b.take(PROBE), b.drop(b.length / 2).take(PROBE), b.takeLast(PROBE)).filter { it.length >= SHORTEST }.distinct()
    }

    /** The places from 0 until [count], the likeliest first: around [guess], outward. */
    fun outward(guess: Int, count: Int): Sequence<Int> = sequence {
        if (count <= 0) return@sequence
        val g = guess.coerceIn(0, count - 1)
        yield(g)
        for (d in 1 until count) {
            if (g - d >= 0) yield(g - d)
            if (g + d < count) yield(g + d)
        }
    }

    /**
     * The place whose text holds the start of [passage]; failing that its first few words (it may run on
     * over the page), or some other part of it; null when none does.
     * [textOf] is asked for each once.
     */
    fun find(passage: String, guess: Int, count: Int, textOf: (Int) -> String): Int? {
        val probes = probes(passage)
        if (probes.isEmpty()) return null
        val opening = bare(passage).take(OPENING).takeIf { it.length == OPENING }
        var begins: Int? = null
        var some: Int? = null
        for (i in outward(guess, count)) {
            val t = bare(textOf(i))
            if (probes.first() in t) return i
            if (begins == null && opening != null && opening in t) begins = i
            if (some == null && probes.drop(1).any { it in t }) some = i
        }
        return begins ?: some
    }

    private const val PROBE = 48
    private const val OPENING = 20
    private const val SHORTEST = 8
}
