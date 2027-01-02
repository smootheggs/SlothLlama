package app.localmind.assistant.domain.notes

/** (3.0.8) Which notes are near one another in meaning, once each has its likeness (0 to 1) to a note or to what's searched for. */
object NoteNear {
    /** A note close to another, and how close: 1 very, 0 only just. */
    data class Near(val note: Note, val close: Float)

    const val MAX_RELATED = 5
    /** At least this alike, whatever the rest are. */
    private const val LEAST = 0.5f
    /** With too few notes to compare with, this alike. */
    private const val ALONE = 0.62f
    private const val FEW = 8
    /** What stands for "very close" on the gauge. */
    private const val MOST = 0.88f
    private const val SPREADS = 1.5

    /**
     * The ones that stand out from [all], the closest first. Notes by one person are all somewhat alike, so how alike
     * is "related" is measured against the rest: well above what's usual among them, and never less than [LEAST].
     */
    fun standOut(all: List<Pair<String, Float>>, max: Int = MAX_RELATED): List<Pair<String, Float>> {
        if (all.isEmpty()) return emptyList()
        val bar = if (all.size < FEW) ALONE else {
            val mean = all.sumOf { it.second.toDouble() } / all.size
            val spread = kotlin.math.sqrt(all.sumOf { (it.second - mean).let { d -> d * d } } / all.size)
            maxOf(LEAST, (mean + SPREADS * spread).toFloat())
        }
        return all.filter { it.second >= bar }.sortedByDescending { it.second }.take(max)
    }

    fun gauge(likeness: Float): Float = ((likeness - LEAST) / (MOST - LEAST)).coerceIn(0f, 1f)

    /** The gauge in words, for who can't see it. */
    fun said(close: Float): String = when { close >= 0.66f -> "very close"; close >= 0.33f -> "close"; else -> "somewhat close" }

    /** Tags that two or more of the [near] notes have and [mine] doesn't, nor one under it. The most shared first. */
    fun tags(mine: Note, near: List<Note>, max: Int = 2): List<String> {
        val have = NoteLinks.tags(mine)
        return near.flatMap { NoteLinks.tags(it).distinct() }.groupingBy { it }.eachCount().entries
            .filter { (t, n) -> n >= 2 && t != NoteTemplates.TAG && have.none { NoteLinks.under(it, t) } }
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).take(max).map { it.key }
    }

    /** What a search is about, apart from its search words (tag:, has:); "" when it's only those, or too little to have a meaning. */
    fun about(query: String): String = NoteQuery.parse(query).words.joinToString(" ").trim().let { w ->
        val han = w.count { it in '\u3040'..'\u30ff' || it in '\u3400'..'\u9fff' }
        if (w.count(Char::isLetterOrDigit) >= 4 || han >= 2) w else ""
    }

    /** [found] by meaning for [query], as far as the rest of the search and the page's filters let them in, without the ones its [words] found. */
    fun others(query: String, found: List<Near>, notebook: String, filter: NoteFilter, words: Set<String>): List<Near> {
        val rest = NoteQuery.parse(query).copy(words = emptyList())
        val open = NoteRules.view(found.map { it.note }, notebook, filter).mapTo(HashSet()) { it.id }
        return found.filter { it.note.id in open && it.note.id !in words && rest.matches(it.note) }
    }
}
