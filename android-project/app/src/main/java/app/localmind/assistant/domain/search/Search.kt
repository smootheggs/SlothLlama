package app.localmind.assistant.domain.search

import java.text.Normalizer

/** (1.86) The kinds of thing one search finds, in the order their groups are shown. */
enum class SearchKind(val label: String) {
    NOTE("Notes"),
    CHAT("Chats"),
    BOOK("Books"),
    DOCUMENT("Library"),
    WORD("Words"),
    CARD("Flashcards"),
    PLACE("Places")
}

/**
 * One thing found: [id] is what opens it where it lives (a chat's or note's id, a book's id, a
 * Library document's number, the word itself, a country's code).
 */
data class SearchHit(
    val kind: SearchKind,
    val id: String,
    val title: String,
    val snippet: String = "",
    val meta: String = "",
    val score: Int = 0,
    /** When it was written or last changed (0 = no date): the tie-breaker, newest first. */
    val time: Long = 0
)

/** How one search box matches, scores, quotes and orders what it finds. Kept apart for testing. */
object SearchRules {
    /** The longest query looked for; anything past it is cut. */
    const val MAX_QUERY = 120

    /** Lower case, without accents, the same length as [s], so a match's place maps back. */
    fun fold(s: String): String {
        val out = StringBuilder(s.length)
        for (c in s) {
            val lower = c.lowercaseChar()
            val bare = Normalizer.normalize(lower.toString(), Normalizer.Form.NFD).firstOrNull() ?: lower
            out.append(bare)
        }
        return out.toString()
    }

    /** The query's words, folded, each once. Chinese stays as typed (no spaces to split on). */
    fun words(query: String): List<String> =
        fold(query.take(MAX_QUERY)).split(Regex("\\s+")).map { it.trim('"', '\'', ',', '.', '?', '!') }.filter { it.isNotEmpty() }.distinct()

    /** Every word somewhere in the texts together. */
    fun matches(words: List<String>, vararg texts: String): Boolean {
        if (words.isEmpty()) return false
        val all = texts.joinToString("\n") { fold(it) }
        return words.all { it in all }
    }

    /**
     * Higher is better: the whole query as the title first, then a title that starts with it or
     * holds it, then each word in the title, then the phrase and the words in the body.
     */
    fun score(title: String, body: String, query: String): Int {
        val p = fold(query.take(MAX_QUERY)).trim()
        if (p.isEmpty()) return 0
        val ws = words(query)
        val t = fold(title)
        val b = fold(body)
        var s = when {
            t == p -> 100
            t.startsWith(p) -> 60
            p in t -> 40
            else -> 0
        }
        s += ws.count { it in t } * 10
        if (p.length > 1 && p in b) s += 15
        s += ws.count { it in b } * 2
        return s
    }

    /**
     * A line from [text] around the first word found, about [width] characters, with "…" where
     * it was cut, on one line. Starts at a word when it can.
     */
    fun snippet(text: String, words: List<String>, width: Int = 140): String {
        val flat = text.replace(Regex("\\s+"), " ").trim()
        if (flat.length <= width) return flat
        val folded = fold(flat)
        val at = words.mapNotNull { w -> folded.indexOf(w).takeIf { it >= 0 } }.minOrNull() ?: 0
        var start = (at - width / 3).coerceAtLeast(0)
        if (start > 0) {
            val space = flat.indexOf(' ', start)
            if (space in start until at) start = space + 1
        }
        var end = (start + width).coerceAtMost(flat.length)
        if (end < flat.length) {
            val space = flat.lastIndexOf(' ', end)
            if (space > at && space > start) end = space
        }
        return (if (start > 0) "…" else "") + flat.substring(start, end).trim() + (if (end < flat.length) "…" else "")
    }

    /** Best first; at equal scores, newest first. */
    fun rank(hits: List<SearchHit>): List<SearchHit> =
        hits.sortedWith(compareByDescending<SearchHit> { it.score }.thenByDescending { it.time })

    /** The groups in [SearchKind] order, each ranked: what the results page shows. */
    fun grouped(hits: List<SearchHit>): List<Pair<SearchKind, List<SearchHit>>> =
        SearchKind.entries.mapNotNull { k -> hits.filter { it.kind == k }.takeIf { it.isNotEmpty() }?.let { k to rank(it) } }

    /** Recent searches: [query] first, no repeats (ignoring case), at most [max]. */
    fun remember(recent: List<String>, query: String, max: Int = 8): List<String> {
        val q = query.trim().take(MAX_QUERY)
        if (q.isEmpty()) return recent
        return (listOf(q) + recent.filterNot { it.equals(q, ignoreCase = true) }).take(max)
    }
}
