package app.slothlobster.core

/**
 * (1.46) An order in one line, under its kind's [label]: "Research · ECB rate decision". When the
 * order's own first line already starts with the kind ("Sports: nba", "Markets for SlothDesk",
 * as SlothLlama writes them), it stands alone rather than saying the kind twice
 * ("Sports · Sports: nba").
 */
object OrderLine {
    fun of(label: String, text: String, max: Int = 90, joint: String = " · "): String {
        val first = text.lineSequence().firstOrNull().orEmpty().trim().take(max)
        if (first.isEmpty()) return label
        return if (startsWithWord(first, label)) first else label + joint + first
    }

    /** [s] begins with [word] as a whole word (case aside), then a colon, a space or nothing. */
    internal fun startsWithWord(s: String, word: String): Boolean {
        if (word.isBlank() || !s.regionMatches(0, word, 0, word.length, ignoreCase = true)) return false
        val next = s.getOrNull(word.length) ?: return true
        return next == ':' || next.isWhitespace()
    }
}
