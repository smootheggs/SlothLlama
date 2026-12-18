package app.localmind.assistant.domain.edition

import kotlinx.serialization.Serializable

/*
 * (2.9) Summaries you can check. For a story several outlets told, the chat model on this tablet
 * writes "What we know": a few short lines, each ending with the numbers of the sources that say
 * it, and, if the sources disagree on a fact, how they differ. Nothing it writes is shown as is:
 * every line goes through [check] first. A line stays only if a source it cites says it (its words,
 * or for a source in another language its names and numbers) and every number in it appears in a
 * cited source; citations that don't hold are taken off, and lines with none left are dropped (the
 * page says how many). The marks come from the checked lines and the story's coverage, never from
 * the model.
 *
 * Summaries are kept beside the paper (SavedEdition.briefs), citing sources by their key, so a
 * paper joined again by meaning (Grouping) still points each number at the right source.
 */

/** A checked line and the keys of the sources it rests on. */
@Serializable
data class BriefLine(val text: String, val cites: List<String> = emptyList())

/**
 * A story's summary: its key, the checked lines, how accounts differ (if they do), which model
 * wrote it and when, how many lines the check dropped, or why there's none ([none]).
 */
@Serializable
data class Brief(
    val key: String,
    val lines: List<BriefLine> = emptyList(),
    val differ: List<BriefLine> = emptyList(),
    val by: String = "",
    val at: Long = 0,
    val dropped: Int = 0,
    val none: String = ""
)

/** A source as given to the model: its number on the story's page, its key, and its text. */
data class BriefSource(
    val n: Int,
    val key: String,
    val outlet: String,
    val country: String,
    val lang: String,
    val title: String,
    val text: String
)

/** The model's answer before the check: its lines with the source numbers they cite. */
data class Draft(val lines: List<Pair<String, List<Int>>>, val differ: List<Pair<String, List<Int>>>)

object Briefs {
    const val CORROBORATED = "Corroborated"
    const val DIFFER = "Accounts differ"
    const val SINGLE = "Partly single-source"
    const val DEVELOPING = "Developing"

    /** What gets a summary: none, the top stories, or the top stories and sections' stories told by several outlets. */
    const val OFF = "off"
    const val TOP = "top"
    const val ALL = "all"
    val SCOPES = listOf(OFF, TOP, ALL)

    const val MAX_LINES = 5
    const val MAX_DIFFER = 2
    private const val MAX_LINE_CHARS = 280
    /** Sources given to the model, at most, and the text a source may take of the budget. */
    const val MAX_SOURCES = 6
    /** Hours: a story whose newest source is this fresh, and not yet widely carried, is developing. */
    const val DEVELOPING_HOURS = 6

    /** Roughly how many tokens a text is: a character each in Chinese, Japanese or Korean, else four to a token. */
    fun tokens(s: String): Int {
        var cjk = 0
        var other = 0
        for (c in s) if (isCjk(c)) cjk++ else other++
        return cjk + other / 4
    }

    private fun isCjk(c: Char): Boolean {
        val b = Character.UnicodeBlock.of(c)
        return b == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS || b == Character.UnicodeBlock.HIRAGANA ||
            b == Character.UnicodeBlock.KATAKANA || b == Character.UnicodeBlock.HANGUL_SYLLABLES ||
            b == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_A
    }

    /** A text cut to about [budget] tokens, at a sentence or word where it can be. */
    fun cut(s: String, budget: Int): String {
        if (tokens(s) <= budget) return s
        var used = 0
        var end = 0
        while (end < s.length) {
            used += if (isCjk(s[end])) 4 else 1
            if (used > budget * 4) break
            end++
        }
        val head = s.take(end)
        val stop = maxOf(head.lastIndexOf(". "), head.lastIndexOf("。"), head.lastIndexOf("\n"))
        return (if (stop > end / 2) head.take(stop + 1) else head.substringBeforeLast(' ', head)).trim() + " …"
    }

    /**
     * The sources the model reads for [story], numbered as on its page: those read clean first (the
     * story's own, then others), then headlines with a summary, up to [MAX_SOURCES], within
     * [budget] tokens in all.
     */
    fun sourcesFor(story: EdStory, setup: EditionSetup, budget: Int): List<BriefSource> {
        val all = Coverages.sources(story).mapIndexed { i, s -> i + 1 to s }
        val picked = (all.filter { Editions.hasClean(it.second) } + all.filter { !Editions.hasClean(it.second) && it.second.summary.isNotBlank() })
            .distinctBy { it.first }.take(MAX_SOURCES)
        if (picked.isEmpty()) return emptyList()
        val each = (budget / picked.size).coerceAtLeast(120)
        return picked.sortedBy { it.first }.map { (n, s) ->
            val note = Outlets.of(setup, s.outlet)
            val body = Editions.cleanText(s, asides = false).ifBlank { s.summary }
            BriefSource(n, Editions.storyKey(s), s.outlet, note?.country.orEmpty(), note?.lang.orEmpty(), s.title, cut(body.trim(), each))
        }
    }

    /** Whether there's enough to write from: two sources, or one read clean in full. */
    fun enough(sources: List<BriefSource>): Boolean =
        sources.size >= 2 || sources.any { tokens(it.text) >= 150 }

    val SYSTEM = """
        You write short, factual summaries of news stories for a personal newspaper.
        Use only the numbered sources you are given: never add facts, names, numbers or dates they don't contain.
        End every line with the numbers of the sources that say it, like [2] or [1][4].
        No opinions, no predictions, no headings other than the two asked for.
    """.trimIndent()

    /** The request for [title]'s summary from [sources]. */
    fun prompt(title: String, sources: List<BriefSource>): String = buildString {
        append("Story: ").append(title.trim()).append("\n\nSources:\n")
        for (s in sources) {
            append("\n[").append(s.n).append("] ").append(s.outlet.ifBlank { "Unknown outlet" })
            val where = listOf(s.country, s.lang).filter { it.isNotBlank() }
            if (where.isNotEmpty()) append(" (").append(where.joinToString(", ")).append(")")
            append("\nHeadline: ").append(s.title.trim())
            append("\nText: ").append(s.text.trim()).append("\n")
        }
        append(
            """

            Write in English, in exactly this form:
            WHAT WE KNOW
            - up to $MAX_LINES lines, each one plain sentence of at most 30 words, each ending with its sources' numbers
            ACCOUNTS DIFFER
            - only if the sources clearly disagree on a fact: one line saying who says what, with both sides' numbers; otherwise write: none
            """.trimIndent()
        )
    }

    private val CITE = Regex("\\[(\\s*\\d{1,2}(?:\\s*[,;]\\s*\\d{1,2})*\\s*)]")

    /** The model's answer read into lines and their source numbers; anything else is left out. */
    fun parse(output: String): Draft {
        val lines = ArrayList<Pair<String, List<Int>>>()
        val differ = ArrayList<Pair<String, List<Int>>>()
        var inDiffer = false
        for (raw in output.lines()) {
            val t = raw.trim().replace("**", "").replace("__", "")
            if (t.isEmpty()) continue
            val head = t.trimEnd(':').uppercase()
            if (head.startsWith("WHAT WE KNOW")) { inDiffer = false; continue }
            if (head.startsWith("ACCOUNTS DIFFER") || head.startsWith("WHERE ACCOUNTS DIFFER")) { inDiffer = true; continue }
            val body = t.removePrefix("-").removePrefix("•").removePrefix("*").replace(Regex("^\\d{1,2}[.)]\\s+"), "").trim()
            if (body.equals("none", ignoreCase = true) || body.equals("none.", ignoreCase = true)) continue
            val cites = CITE.findAll(body).flatMap { m -> m.groupValues[1].split(',', ';').mapNotNull { it.trim().toIntOrNull() } }.distinct().toList()
            val text = CITE.replace(body, "").replace(Regex("\\s+([.,;:])"), "$1").replace(Regex("\\s{2,}"), " ").trim()
            if (text.length < 12 || cites.isEmpty()) continue
            val line = text.take(MAX_LINE_CHARS) to cites
            if (inDiffer) { if (differ.size < MAX_DIFFER) differ += line } else if (lines.size < MAX_LINES) lines += line
        }
        return Draft(lines, differ)
    }

    // --- the check ---

    private val STOP = setOf(
        "the", "and", "for", "that", "with", "from", "this", "have", "has", "had", "was", "were", "are", "but", "not", "its",
        "his", "her", "their", "they", "them", "will", "would", "could", "should", "been", "being", "into", "over", "after",
        "before", "about", "than", "then", "also", "said", "says", "say", "which", "while", "who", "whom", "what", "when",
        "where", "there", "here", "more", "most", "some", "such", "only", "other", "can", "may", "one", "two", "new", "all",
        "out", "our", "you", "your", "she", "him", "per", "via", "did", "does", "any", "each", "both", "according", "reported",
        "report", "reports", "told", "added"
    )

    /** A text's content words, folded and lightly stemmed. */
    fun words(s: String): Set<String> =
        Packs.fold(s).split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length >= 3 && it !in STOP && it.none(Char::isDigit) }
            .map { stem(it) }
            .toSet()

    private fun stem(w: String): String = when {
        w.length > 5 && w.endsWith("ing") -> w.dropLast(3)
        w.length > 4 && w.endsWith("ed") -> w.dropLast(2)
        w.length > 4 && w.endsWith("es") -> w.dropLast(2)
        w.length > 3 && w.endsWith("s") -> w.dropLast(1)
        else -> w
    }

    private val NUMBER = Regex("\\d+(?:[.,]\\d+)*")

    /** The numbers in a text, written alike ("2,000" and "2000", "2.0" and "2"). */
    fun numbers(s: String): Set<String> = NUMBER.findAll(s).map { m ->
        val n = m.value
        // A comma between groups of three is a thousands mark; otherwise a decimal comma.
        val plain = if (Regex("^\\d{1,3}(,\\d{3})+$").matches(n)) n.replace(",", "") else n.replace(',', '.')
        val whole = plain.substringBefore('.').trimStart('0').ifEmpty { "0" }
        val part = plain.substringAfter('.', "").replace(".", "").trimEnd('0')
        if (part.isEmpty()) whole else "$whole.$part"
    }.toSet()

    private val CALENDAR = setOf(
        "january", "february", "march", "april", "may", "june", "july", "august", "september", "october", "november", "december",
        "monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday"
    )

    /** A line's names, folded, each with whether it's the line's first word (capitalised anyway). */
    private fun names(line: String): List<Pair<String, Boolean>> =
        line.split(Regex("[^\\p{L}\\p{N}'’.-]+"))
            .map { it.trim('\'', '’', '.', '-').removeSuffix("'s").removeSuffix("’s") }
            .filter { it.isNotEmpty() }
            .withIndex()
            .filter { (_, t) -> t.length >= 3 && t.first().isUpperCase() && t.lowercase() !in STOP && t.lowercase() !in CALENDAR }
            .map { (i, t) -> Packs.fold(t) to (i == 0) }
            .distinctBy { it.first }

    /** How much of [line]'s content is in [source] (0 to 1). */
    fun overlap(line: String, source: String): Float {
        val w = words(line)
        if (w.isEmpty()) return 0f
        val s = words(source)
        return w.count { it in s }.toFloat() / w.size
    }

    /** At least this share of a line's words must be in a source it cites. */
    const val SUPPORT = 0.5f

    /**
     * Whether [source] says [line]: every number in the line is in it, and either half the line's
     * words are, or (a source in another language) the line names something and every name is in it.
     */
    fun supports(line: String, source: BriefSource): Boolean {
        val text = source.title + "\n" + source.text
        val nums = numbers(line)
        if (!numbers(text).containsAll(nums)) return false
        if (overlap(line, text) >= SUPPORT) return true
        // Another language: its names must all be there. A line's first word is capitalised
        // anyway, so it's needed only when it's the line's one name.
        val names = names(line)
        val later = names.filter { !it.second }.map { it.first }
        val needed = later.ifEmpty { names.map { it.first } }
        if (needed.isEmpty()) return false
        val folded = Packs.fold(text)
        return needed.all { it in folded }
    }

    /**
     * The draft checked against the sources: each line keeps the citations that hold (by key),
     * and is dropped without one; an "accounts differ" line needs two that hold, from different outlets.
     */
    fun check(draft: Draft, sources: List<BriefSource>, key: String, by: String, at: Long): Brief {
        val byN = sources.associateBy { it.n }
        var dropped = 0
        fun held(line: Pair<String, List<Int>>): List<BriefSource> =
            line.second.mapNotNull { byN[it] }.filter { supports(line.first, it) }
        val lines = draft.lines.mapNotNull { l ->
            val ok = held(l)
            if (ok.isEmpty()) { dropped++; null } else BriefLine(l.first, ok.map { it.key })
        }
        val differ = draft.differ.mapNotNull { l ->
            val ok = held(l)
            if (ok.map { it.outlet.lowercase() }.distinct().size < 2) { dropped++; null } else BriefLine(l.first, ok.map { it.key })
        }
        return Brief(key, lines, differ, by, at, dropped, if (lines.isEmpty()) "Nothing it wrote passed the check against the sources." else "")
    }

    /** The sentence in [source] that best says [line], for the citation sheet. */
    fun passage(line: String, source: EdStory): String {
        val text = Editions.cleanText(source, asides = false).ifBlank { source.summary }
        val sentences = text.split(Regex("(?<=[.!?。！？])\\s+|\\n+")).map { it.trim() }.filter { it.length >= 20 }
        return sentences.maxByOrNull { overlap(line, it) + if (numbers(line).isNotEmpty() && numbers(it).containsAll(numbers(line))) 0.5f else 0f }
            ?.take(400).orEmpty().ifBlank { source.title }
    }

    // --- the mark ---

    /**
     * The story's mark, from its checked summary and coverage: accounts differ; partly single-source
     * (a line rests on one outlet); developing (fresh, and fewer than [corroboratedAt] outlets so
     * far); corroborated (every line on two outlets or more, and [corroboratedAt] carried it). Null
     * without a summary.
     */
    fun mark(brief: Brief?, story: EdStory, coverage: Coverage, corroboratedAt: Int, made: Long): String? {
        if (brief == null || brief.lines.isEmpty()) return null
        if (brief.differ.isNotEmpty()) return DIFFER
        val outletOf = Coverages.sources(story).associate { Editions.storyKey(it) to it.outlet.lowercase() }
        val single = brief.lines.any { l -> l.cites.mapNotNull { outletOf[it] }.distinct().size < 2 }
        if (single) return SINGLE
        val newest = Coverages.sources(story).maxOfOrNull { it.at } ?: 0L
        val fresh = newest > 0 && made - newest < DEVELOPING_HOURS * 3_600_000L
        if (coverage.outlets < corroboratedAt) return if (fresh) DEVELOPING else SINGLE
        return CORROBORATED
    }

    /** What each mark means, for the legend. */
    fun meaning(mark: String): String = when (mark) {
        CORROBORATED -> "Every line rests on two outlets or more, and the story was widely carried."
        DIFFER -> "The sources disagree on a fact: both accounts are given."
        SINGLE -> "At least one line rests on a single outlet."
        DEVELOPING -> "Fresh, and only a few outlets so far."
        else -> ""
    }

    /** A brief from outside (a saved paper) within bounds. */
    fun clean(b: Brief): Brief = Brief(
        key = b.key.take(600),
        lines = b.lines.take(MAX_LINES).map { BriefLine(Packs.plain(it.text, MAX_LINE_CHARS), it.cites.take(MAX_SOURCES).map { c -> c.take(600) }) },
        differ = b.differ.take(MAX_DIFFER).map { BriefLine(Packs.plain(it.text, MAX_LINE_CHARS), it.cites.take(MAX_SOURCES).map { c -> c.take(600) }) },
        by = Packs.plain(b.by, 80),
        at = b.at.coerceAtLeast(0),
        dropped = b.dropped.coerceIn(0, 20),
        none = Packs.plain(b.none, 160)
    )
}
