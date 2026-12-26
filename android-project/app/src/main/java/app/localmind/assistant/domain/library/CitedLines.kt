package app.localmind.assistant.domain.library

import app.localmind.assistant.domain.edition.Briefs

/**
 * (2.62) A reply that cites the library ([1], [2]…) held to its passages line by line, by the same
 * code the Express's summaries pass ([Briefs]): enough of the line's words in a passage it cites,
 * every number in it there, each figure beside the same name, quotes word for word, and no
 * denial or hedge dropped. A line that cites nothing isn't judged; a line whose citations don't
 * hold is marked, never rewritten. Plain matching: it shows the passage contains what the line
 * says, not that the line reads it right.
 */
object CitedLines {
    /** A reply's line, the passages it cites (1-based), and whether they hold it (null: it cites none). */
    data class Checked(val text: String, val cites: List<Int>, val holds: Boolean?)

    /**
     * A line's content words (stopwords out, lightly stemmed: [Briefs.words]) must be this much in
     * a passage it cites. (2.64) 0.30, well below a summary's: a reply paraphrases a textbook or a
     * rulebook, and a mark that fires on honest paraphrase teaches you to ignore it. Figures,
     * quotes, and denials or hedges stay strict.
     */
    const val SUPPORT = 0.30f

    /** (2.64) A cited line with fewer content words than this, and no figure, is a lead-in: not judged. */
    const val MIN_WORDS = 3

    private val CITE = Regex("\\[(\\d{1,2})]")
    private val SPLIT = Regex("(?<=[.!?。！？])\\s+(?=\\S)|\\n+")

    fun check(reply: String, passages: List<String>): List<Checked> =
        reply.split(SPLIT).map { it.trim() }.filter { it.isNotEmpty() }.map { line ->
            val cites = CITE.findAll(line).mapNotNull { it.groupValues[1].toIntOrNull() }.distinct().toList()
            if (cites.isEmpty()) return@map Checked(line, cites, null)
            val said = CITE.replace(line, "").replace(Regex("\\s+"), " ").trim().trimStart('-', '•', '*', ' ')
            if (Briefs.words(said).size < MIN_WORDS && Briefs.numbers(said).isEmpty()) return@map Checked(line, cites, null)
            val holds = cites.all { it in 1..passages.size } && cites.any { n -> holds(said, passages[n - 1]) }
            Checked(line, cites, holds)
        }

    /** Whether [passage] says [line]. */
    fun holds(line: String, passage: String): Boolean {
        if (line.isBlank()) return true
        if (!Briefs.numbers(passage).containsAll(Briefs.numbers(line))) return false
        if (Briefs.overlap(line, passage) < SUPPORT) return false
        return Briefs.holdsTogether(line, passage)
    }

    /** How many of a reply's cited lines don't hold. */
    fun unsupported(checked: List<Checked>): Int = checked.count { it.holds == false }

    /** (2.62) The sentence of [passage] nearest [line], to show beside a marked line. */
    fun nearest(line: String, passage: String): String {
        val said = CITE.replace(line, "")
        return passage.split(Regex("(?<=[.!?。！？])\\s+")).map { it.trim() }.filter { it.isNotEmpty() }
            .maxByOrNull { Briefs.overlap(said, it) }?.take(MAX_SHOWN).orEmpty()
    }

    /** (2.62) What of [line] isn't in [passage]: its figures first, then up to four of its words. */
    fun missing(line: String, passage: String): List<String> {
        val said = CITE.replace(line, "")
        val figures = Briefs.numbers(said) - Briefs.numbers(passage)
        val have = Briefs.words(passage)
        val words = Briefs.words(said).filter { it !in have }.take(4)
        return figures.toList() + words
    }

    /**
     * (2.62) Where each of [lines] sits in [shown] (the reply as the screen shows it, markdown
     * markers gone): found by the line with its emphasis marks removed, or without its citations.
     */
    fun rangesIn(shown: String, lines: List<String>): List<IntRange> = lines.mapNotNull { line ->
        val plain = line.replace(Regex("[*_`]"), "").trim().trimStart('-', '•', ' ')
        val bare = CITE.replace(plain, "").replace(Regex("\\s+"), " ").trim()
        listOf(plain, bare).filter { it.length >= 8 }.firstNotNullOfOrNull { needle ->
            shown.indexOf(needle).takeIf { it >= 0 }?.let { it until it + needle.length }
        }
    }

    private const val MAX_SHOWN = 280
}
