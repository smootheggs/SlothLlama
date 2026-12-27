package app.localmind.assistant.domain.edition

import app.localmind.assistant.domain.search.SearchRules

/**
 * (2.86) Whether a story's feed summary says anything its headline doesn't. Many feeds send the
 * headline again as the summary (sometimes with the outlet's name or "…" after it); shown, it's
 * the same words twice in a row.
 */
object Summaries {
    fun worthShowing(title: String, summary: String): Boolean {
        val s = plain(summary)
        if (s.isEmpty()) return false
        val t = plain(title)
        if (t.isEmpty()) return true
        // The same words, or the headline with a few words after it (an outlet, a date).
        if (s == t) return false
        if (s.startsWith(t) && s.length - t.length <= EXTRA) return false
        if (t.startsWith(s) && t.length - s.length <= EXTRA) return false
        return true
    }

    /** Folded (case, accents), only letters, digits and single spaces. */
    private fun plain(x: String): String =
        SearchRules.fold(x).map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("").split(' ').filter { it.isNotEmpty() }.joinToString(" ")

    /** Up to about four words more than the headline still counts as the headline again. */
    private const val EXTRA = 30
}
