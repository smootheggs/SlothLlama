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

    /** A line's words must be this much in a passage it cites (a little below a summary's, as replies paraphrase). */
    const val SUPPORT = 0.45f

    private val CITE = Regex("\\[(\\d{1,2})]")
    private val SPLIT = Regex("(?<=[.!?。！？])\\s+(?=\\S)|\\n+")

    fun check(reply: String, passages: List<String>): List<Checked> =
        reply.split(SPLIT).map { it.trim() }.filter { it.isNotEmpty() }.map { line ->
            val cites = CITE.findAll(line).mapNotNull { it.groupValues[1].toIntOrNull() }.distinct().toList()
            if (cites.isEmpty()) return@map Checked(line, cites, null)
            val said = CITE.replace(line, "").replace(Regex("\\s+"), " ").trim().trimStart('-', '•', '*', ' ')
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
}
