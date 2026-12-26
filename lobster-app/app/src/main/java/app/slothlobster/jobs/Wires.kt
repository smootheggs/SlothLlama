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
 * word for word, the same opening, or (2.64 / 1.42) mostly the same text: a pickup that rewrites
 * its first paragraph and headline but keeps the rest shares most of its five-word runs
 * ([sameText]). A generic byline ("Staff", "News Desk") joins nothing. Plain matching of words:
 * nothing is run.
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
    /** (2.64 / 1.42) How much text is compared run by run, the run's length in words, and the share of runs in common that makes one report. */
    const val TEXT_CHARS = 1_500
    private const val RUN_WORDS = 5
    private const val SAME_RUNS = 0.40
    /** Fewer runs than this (a short summary) and texts aren't compared this way. */
    private const val MIN_RUNS = 20

    /** (2.64 / 1.42) The five-word runs of [text]'s first [TEXT_CHARS] characters. */
    fun runsOf(text: String): Set<String> {
        val w = plain(text.take(TEXT_CHARS)).split(' ').filter { it.isNotEmpty() }
        return if (w.size < RUN_WORDS) emptySet() else (0..w.size - RUN_WORDS).map { w.subList(it, it + RUN_WORDS).joinToString(" ") }.toSet()
    }

    /** (2.64 / 1.42) Whether two texts are mostly the same: Jaccard of their five-word runs at least [SAME_RUNS]. */
    fun sameText(a: Set<String>, b: Set<String>): Boolean {
        if (a.size < MIN_RUNS || b.size < MIN_RUNS) return false
        val common = a.count { it in b }
        return common.toDouble() / (a.size + b.size - common) >= SAME_RUNS
    }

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
        // (2.64 / 1.42) Rewritten top, same body: compared pair by pair (a story has a few dozen articles at most).
        val runs = pieces.map { runsOf(it.lead) }
        for (i in pieces.indices) for (j in i + 1 until pieces.size) {
            if (find(i) != find(j) && sameText(runs[i], runs[j])) join(i, j)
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
