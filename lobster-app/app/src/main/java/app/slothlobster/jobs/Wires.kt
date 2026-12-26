package app.slothlobster.jobs

/**
 * (Lobster 1.39, SlothLlama 2.59) Which of a story's articles are really one report. A news agency's
 * dispatch picked up by nine sites is one report, not ten outlets: the front page and the
 * "Multi-source" mark count reports ([independent]), and the coverage line says how many are
 * pickups. The same rules run in SlothLlama (domain/edition/Wires.kt) for the coverage line
 * and the mark; keep the two alike.
 *
 * Articles are one report when they share an agency (by the outlet's own name, or a dateline or
 * byline near the start: "(Reuters)", "AFP —", "By Associated Press"), the same long headline
 * word for word, or the same opening. Plain matching of words: nothing is run.
 */
object Wires {
    /** One article: who published it, its headline, and the start of its text (or summary). */
    data class Piece(val outlet: String, val title: String, val lead: String)

    /** An agency: its name as shown, the names it publishes under, and how its datelines read. */
    private class Agency(val name: String, val outlets: List<String>, val marks: List<String>)

    private val AGENCIES = listOf(
        Agency("Reuters", listOf("reuters"), listOf("Reuters")),
        Agency("AP", listOf("associated press", "ap news", "the associated press"), listOf("AP", "Associated Press")),
        Agency("AFP", listOf("afp", "agence france-presse", "agence france presse"), listOf("AFP", "Agence France-Presse")),
        Agency("Bloomberg", listOf("bloomberg", "bloomberg news"), listOf("Bloomberg", "Bloomberg News")),
        Agency("EFE", listOf("efe", "agencia efe"), listOf("EFE")),
        Agency("Kyodo", listOf("kyodo", "kyodo news"), listOf("Kyodo", "Kyodo News")),
        Agency("Jiji", listOf("jiji", "jiji press"), listOf("Jiji", "Jiji Press")),
        Agency("dpa", listOf("dpa", "deutsche presse-agentur"), listOf("dpa", "DPA")),
        Agency("ANSA", listOf("ansa"), listOf("ANSA")),
        Agency("Xinhua", listOf("xinhua", "xinhua news agency", "新华社"), listOf("Xinhua", "新华社")),
        Agency("Yonhap", listOf("yonhap", "yonhap news agency"), listOf("Yonhap")),
        Agency("PA Media", listOf("pa media", "press association"), listOf("PA Media")),
        Agency("Europa Press", listOf("europa press"), listOf("Europa Press")),
        Agency("Central News Agency", listOf("central news agency", "中央社"), listOf("中央社"))
    )

    /** How far into an article a dateline or byline is looked for. */
    private const val LEAD_CHARS = 300
    /** A headline this long (in words), word for word the same, is one report. */
    private const val SAME_TITLE_WORDS = 6
    /** Openings this long (in characters), the same, are one report. */
    private const val SAME_LEAD_CHARS = 160

    /** The agency [p] came from, by its outlet's name or a dateline or byline near its start; null if none. */
    fun agencyOf(p: Piece): String? {
        val outlet = p.outlet.trim().lowercase()
        AGENCIES.firstOrNull { a -> a.outlets.any { it == outlet } }?.let { return it.name }
        val head = p.lead.take(LEAD_CHARS)
        return AGENCIES.firstOrNull { a -> a.marks.any { m -> marked(head, m) } }?.name
    }

    private fun marked(head: String, mark: String): Boolean {
        val m = Regex.escape(mark)
        return Regex("\\($m\\)").containsMatchIn(head) ||
            Regex("(?:^|[\\s,.])$m\\s*[-–—:]\\s").containsMatchIn(head) ||
            Regex("(?i)\\bby\\s+(?:the\\s+)?$m\\b").containsMatchIn(head) ||
            head.trimStart().startsWith("$mark ")
    }

    /** For each piece, which report it belongs to (pieces with the same number are one report). */
    fun reports(pieces: List<Piece>): IntArray {
        val parent = IntArray(pieces.size) { it }
        fun find(i: Int): Int { var x = i; while (parent[x] != x) { parent[x] = parent[parent[x]]; x = parent[x] }; return x }
        fun join(a: Int, b: Int) { val ra = find(a); val rb = find(b); if (ra != rb) parent[maxOf(ra, rb)] = minOf(ra, rb) }
        val byKey = HashMap<String, Int>()
        pieces.forEachIndexed { i, p ->
            val keys = buildList {
                agencyOf(p)?.let { add("agency:$it") }
                val t = plain(p.title)
                if (t.split(' ').size >= SAME_TITLE_WORDS) add("title:$t")
                val l = plain(p.lead).take(SAME_LEAD_CHARS)
                if (l.length >= SAME_LEAD_CHARS / 2 && !l.startsWith(plain(p.title).take(SAME_LEAD_CHARS))) add("lead:$l")
                add("outlet:" + p.outlet.trim().lowercase())
            }
            for (k in keys) byKey[k]?.let { join(it, i) } ?: run { byKey[k] = i }
        }
        return IntArray(pieces.size) { find(it) }
    }

    /** How many independent reports [pieces] are. */
    fun independent(pieces: List<Piece>): Int = if (pieces.isEmpty()) 0 else reports(pieces).distinct().size

    /** The agencies among [pieces], most pieces first. */
    fun agencies(pieces: List<Piece>): List<String> =
        pieces.mapNotNull(::agencyOf).groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }

    /** Lower case, letters and digits, single spaces. */
    private fun plain(s: String): String =
        s.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
}
