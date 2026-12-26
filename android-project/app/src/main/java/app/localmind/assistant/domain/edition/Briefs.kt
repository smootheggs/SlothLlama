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
    val none: String = "",
    /** (2.10) Background the sources give: why it matters, what led here. */
    val context: List<BriefLine> = emptyList(),
    /** (2.10) Dated events the sources mention, earliest first, each starting with its date. */
    val timeline: List<BriefLine> = emptyList(),
    /** (2.10) What the sources say it means or affects. */
    val impact: List<BriefLine> = emptyList()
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

/** The model's answer before the check: its lines with the source numbers they cite, by part. */
data class Draft(
    val lines: List<Pair<String, List<Int>>>,
    val differ: List<Pair<String, List<Int>>>,
    val context: List<Pair<String, List<Int>>> = emptyList(),
    val timeline: List<Pair<String, List<Int>>> = emptyList(),
    val impact: List<Pair<String, List<Int>>> = emptyList()
)

object Briefs {
    /** (2.59) Was "Corroborated": it says what the check shows, not more. */
    const val CORROBORATED = "Multi-source"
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
    const val MAX_CONTEXT = 2
    const val MAX_TIMELINE = 5
    const val MAX_IMPACT = 2
    private const val MAX_LINE_CHARS = 280
    /** Sources given to the model, at most, and the text a source may take of the budget. */
    const val MAX_SOURCES = 6
    /** (2.61) The most of one source the summary reads, in tokens (about 400 words). */
    const val SOURCE_TOKENS = 520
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
        // (2.61) One source per independent report first, so pickups of one dispatch don't fill the room.
        val reports = Coverages.reportsOf(all.map { it.second })
        val firstOfReport = all.indices.filter { i -> (0 until i).none { reports[it] == reports[i] } }.map { all[it].first }.toSet()
        val usable = all.filter { Editions.hasClean(it.second) || it.second.summary.isNotBlank() }
        val picked = (usable.filter { it.first in firstOfReport && Editions.hasClean(it.second) } +
            usable.filter { it.first in firstOfReport } +
            usable.filter { Editions.hasClean(it.second) } + usable)
            .distinctBy { it.first }.take(MAX_SOURCES)
        if (picked.isEmpty()) return emptyList()
        // (2.61) And at most about 400 words each: the facts are near the top, and a shorter read is quicker and cooler.
        val each = (budget / picked.size).coerceIn(120, SOURCE_TOKENS)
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

            Write in English, in exactly this form. Every line is one plain sentence of at most 30 words,
            ending with the numbers of the sources that say it. Under any heading the sources say nothing for, write: none
            WHAT WE KNOW
            - up to $MAX_LINES lines: what happened
            ACCOUNTS DIFFER
            - only if the sources clearly disagree on a fact: one line saying who says what, with both sides' numbers
            CONTEXT
            - up to $MAX_CONTEXT lines of background the sources give: what led here, why it matters
            TIMELINE
            - up to $MAX_TIMELINE dated events the sources mention, earliest first, each starting with its date as the sources give it
            IMPACT
            - up to $MAX_IMPACT lines on what the sources say it means or affects
            """.trimIndent()
        )
    }

    private val CITE = Regex("\\[(\\s*\\d{1,2}(?:\\s*[,;]\\s*\\d{1,2})*\\s*)]")

    /** The model's answer read into lines and their source numbers; anything else is left out. */
    fun parse(output: String): Draft {
        val parts = mapOf(
            KNOW to ArrayList<Pair<String, List<Int>>>(), DIFFERS to ArrayList(), CONTEXT to ArrayList(),
            TIMELINE to ArrayList(), IMPACT to ArrayList()
        )
        val caps = mapOf(KNOW to MAX_LINES, DIFFERS to MAX_DIFFER, CONTEXT to MAX_CONTEXT, TIMELINE to MAX_TIMELINE, IMPACT to MAX_IMPACT)
        var part = KNOW
        for (raw in output.lines()) {
            val t = raw.trim().replace("**", "").replace("__", "").removePrefix("#").removePrefix("#").removePrefix("#").trim()
            if (t.isEmpty()) continue
            val head = t.trimEnd(':').uppercase()
            val heading = when {
                head.startsWith("WHAT WE KNOW") -> KNOW
                head.startsWith("ACCOUNTS DIFFER") || head.startsWith("WHERE ACCOUNTS DIFFER") -> DIFFERS
                head == "CONTEXT" || head.startsWith("CONTEXT ") -> CONTEXT
                head == "TIMELINE" || head.startsWith("TIMELINE ") -> TIMELINE
                head == "IMPACT" || head.startsWith("IMPACT ") -> IMPACT
                else -> null
            }
            if (heading != null) { part = heading; continue }
            val body = t.removePrefix("-").removePrefix("•").removePrefix("*").replace(Regex("^\\d{1,2}[.)]\\s+"), "").trim()
            if (body.equals("none", ignoreCase = true) || body.equals("none.", ignoreCase = true)) continue
            val cites = CITE.findAll(body).flatMap { m -> m.groupValues[1].split(',', ';').mapNotNull { it.trim().toIntOrNull() } }.distinct().toList()
            val text = CITE.replace(body, "").replace(Regex("\\s+([.,;:])"), "$1").replace(Regex("\\s{2,}"), " ").trim()
            if (text.length < 12 || cites.isEmpty()) continue
            val list = parts.getValue(part)
            if (list.size < caps.getValue(part)) list += text.take(MAX_LINE_CHARS) to cites
        }
        return Draft(parts.getValue(KNOW), parts.getValue(DIFFERS), parts.getValue(CONTEXT), parts.getValue(TIMELINE), parts.getValue(IMPACT))
    }

    private const val KNOW = "know"
    private const val DIFFERS = "differ"
    private const val CONTEXT = "context"
    private const val TIMELINE = "timeline"
    private const val IMPACT = "impact"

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

    /**
     * The numbers in a text, written alike ("2,000" and "2000", "2.0" and "2"). (2.12) Numbers
     * written as words count too ("third", "dritten", "troisième" are 3), so a line saying "a
     * fourth hold" isn't kept on a source that says the third: found by the golden set.
     */
    fun numbers(s: String): Set<String> = NUMBER.findAll(s).map { m ->
        val n = m.value
        // A comma between groups of three is a thousands mark; otherwise a decimal comma.
        val plain = if (Regex("^\\d{1,3}(,\\d{3})+$").matches(n)) n.replace(",", "") else n.replace(',', '.')
        val whole = plain.substringBefore('.').trimStart('0').ifEmpty { "0" }
        val part = plain.substringAfter('.', "").replace(".", "").trimEnd('0')
        if (part.isEmpty()) whole else "$whole.$part"
    }.toSet() + Packs.fold(s).split(Regex("[^\\p{L}]+")).mapNotNull { NUMBER_WORDS[it] }

    /**
     * Number words in the languages the Express reads, folded (accents off). Left out where a word
     * means something else too ("one", "once", "Sept.", "Otto", "neuf" is new, "sei" is "you are", "secondo" is "according
     * to", "cuarto" a room), so a line isn't dropped over a word that isn't a number.
     */
    private val NUMBER_WORDS: Map<String, String> = buildMap {
        fun put(n: Int, vararg words: String) = words.forEach { put(it, n.toString()) }
        put(2, "second", "zweite", "zweiten", "zweiter", "zweites", "deuxieme", "segundo", "segunda")
        put(3, "three", "third", "drei", "dritte", "dritten", "dritter", "drittes", "trois", "troisieme", "tres", "tercer", "tercero", "tercera", "tre", "terzo", "terza")
        put(4, "four", "fourth", "vier", "vierte", "vierten", "vierter", "quatre", "quatrieme", "cuatro", "quattro", "quarto", "quarta")
        put(5, "five", "fifth", "funf", "funfte", "funften", "cinq", "cinquieme", "cinco", "quinto", "quinta", "cinque")
        put(6, "six", "sixth", "sechs", "sechste", "sechsten", "sixieme", "seis", "sexto", "sexta", "sesto", "sesta")
        put(7, "seven", "seventh", "sieben", "siebte", "siebten", "septieme", "siete", "septimo", "sette", "settimo")
        put(8, "eight", "eighth", "achte", "achten", "huit", "huitieme", "ocho", "octavo", "ottavo")
        put(9, "nine", "ninth", "neun", "neunte", "neunten", "neuvieme", "nueve", "noveno", "nove", "nono")
        put(10, "ten", "tenth", "zehn", "zehnte", "zehnten", "dix", "dixieme", "diez", "decimo", "dieci")
        put(11, "eleven", "elf", "onze", "undici")
        put(12, "twelve", "zwolf", "douze", "doce", "dodici")
    }

    private val CALENDAR = setOf(
        "january", "february", "march", "april", "may", "june", "july", "august", "september", "october", "november", "december",
        "monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday"
    )

    // --- (2.60) held to the sentence ---

    /**
     * (2.60) What a line says must hold where its source says it, not just somewhere in it:
     * - each number sits beside one of the line's names: in a source sentence that names it and
     *   has no other figure, or in the same part of the sentence ("Gold rose 2.1% while silver
     *   fell 3.4%" doesn't hold "Gold fell 3.4%"); a year needn't;
     * - words in quotation marks are in the source word for word;
     * - the source sentence the line most rests on doesn't deny it or hedge it ("ruled out",
     *   "allegedly") while the line states it plainly.
     * Plain matching, in English for the denials and hedges; a line in another language's source
     * is held to the first two.
     */
    fun holdsTogether(line: String, text: String): Boolean {
        val sentences = sentencesOf(text)
        // A line's names that the source has: a capitalised first word it doesn't have ("Once
        // again…") isn't a name to bind to.
        val folded = Packs.fold(text)
        val anchors = names(line).map { it.first }.filter { it in folded }
        if (anchors.isNotEmpty()) {
            for (n in numbers(line)) {
                if (YEAR.matches(n)) continue
                val bound = sentences.withIndex().any { (i, s) ->
                    val f = Packs.fold(s)
                    n in numbers(s) && (
                        (anchors.any { it in f } &&
                            (numbers(s).count { !YEAR.matches(it) } <= 1 || clausesOf(s).any { c -> n in numbers(c) && anchors.any { a -> a in Packs.fold(c) } })) ||
                            followsOn(sentences.getOrNull(i - 1), s, n, anchors)
                        )
                }
                if (!bound) return false
            }
        }
        val plainText = plain(text)
        for (q in QUOTED.findAll(line)) {
            val said = plain(q.groupValues.drop(1).firstOrNull { it.isNotEmpty() }.orEmpty())
            if (said.split(' ').size >= 3 && said !in plainText) return false
        }
        val best = sentences.maxByOrNull { overlap(line, it) } ?: return true
        if (overlap(line, best) < SUPPORT) return true
        val l = " " + plain(line) + " "
        val b = " " + plain(best) + " "
        if (DENIALS.any { it in b } && DENIALS.none { it in l }) return false
        if (HEDGES.any { it in b } && HEDGES.none { it in l }) return false
        return true
    }

    /**
     * (2.64) Financial copy names its subject once, then carries on: "Gold climbed in London
     * trading. It settled at $2,650, up 1.4%." A figure in a sentence that opens with an
     * anaphor (It, The metal, Prices…) and names nothing of its own is bound to the sentence
     * before, if that one names the line's subject and is not itself a contrast of two things
     * ("Gold rose while silver fell. It…" is left unbound: which one?) and isn't one itself.
     */
    private fun followsOn(before: String?, s: String, n: String, anchors: List<String>): Boolean {
        if (before == null) return false
        val f = Packs.fold(s)
        if (ANAPHORS.none { f.startsWith(it) }) return false
        if (names(s).any { !it.second }) return false
        val b = Packs.fold(before)
        if (anchors.none { it in b }) return false
        if (clausesOf(before).size > 1 && CONTRAST.containsMatchIn(b)) return false
        return n in numbers(s) && !CONTRAST.containsMatchIn(f)
    }

    /** (2.64) Openings that carry the last sentence's subject on (folded, so lower case). */
    private val ANAPHORS = listOf(
        "it ", "its ", "they ", "the metal", "bullion", "prices", "the price", "shares", "the stock", "the shares", "yields",
        "the yield", "the index", "the bank", "the currency", "the pair", "the company", "the group", "the firm", "futures",
        "the contract", "the benchmark", "the note", "the bond"
    )
    private val CONTRAST = Regex("\\b(while|whereas|but|although|against)\\b")

    private val YEAR = Regex("^(19|20)\\d{2}$")
    private val QUOTED = Regex("“([^”]{8,300})”|\"([^\"]{8,300})\"|«([^»]{8,300})»")
    private val SENTENCE_END = Regex("(?<=[.!?。！？])\\s+|\\n+")
    // (2.64) A comma ends a clause only before a space: "2,650" stays one figure.
    private val CLAUSE = Regex(";|,(?=\\s)|\\s(?:while|whereas|but|although|and)\\s")

    /** Words that turn a statement round, padded with spaces (the text is [plain]). */
    private val DENIALS = listOf(
        " not ", " never ", "n t ", " denied ", " denies ", " deny ", " ruled out ", " rules out ", " rule out ",
        " rejected ", " rejects ", " refused ", " refuses ", " dismissed ", " no evidence "
    )
    /** Words that say a claim is someone's, not settled. */
    private val HEDGES = listOf(
        " alleged ", " allegedly ", " allege ", " alleges ", " accused ", " accuses ", " claimed ", " claims ",
        " reportedly ", " purportedly ", " unconfirmed ", " unverified ", " rumoured ", " rumored "
    )

    private fun sentencesOf(text: String): List<String> = text.split(SENTENCE_END).map { it.trim() }.filter { it.isNotEmpty() }
    private fun clausesOf(sentence: String): List<String> = sentence.split(CLAUSE).map { it.trim() }.filter { it.isNotEmpty() }
    /** Lower case, letters and digits, single spaces ("didn't" is "didn t"). */
    private fun plain(s: String): String = Packs.fold(s).replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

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
        // (2.60) And held to the sentence it comes from: see [holdsTogether].
        if (!holdsTogether(line, text)) return false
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
        // (2.10) Context, timeline and impact are held to the same check; a timeline line must also start with a date.
        fun checked(list: List<Pair<String, List<Int>>>, dated: Boolean = false) = list.mapNotNull { l ->
            val ok = held(l)
            if (ok.isEmpty() || (dated && !startsWithDate(l.first))) { dropped++; null } else BriefLine(l.first, ok.map { it.key })
        }
        val context = checked(draft.context)
        val timeline = checked(draft.timeline, dated = true)
        val impact = checked(draft.impact)
        return Brief(
            key, lines, differ, by, at, dropped, if (lines.isEmpty()) "Nothing it wrote passed the check against the sources." else "",
            context = context, timeline = timeline, impact = impact
        )
    }

    private val MONTHS = listOf(
        "jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec",
        "monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday", "yesterday", "today", "last", "earlier", "in "
    )

    /** Whether a timeline line starts with a date: a number, a month or a day ("12 Dec:", "March 2025:", "On Monday,"). */
    fun startsWithDate(line: String): Boolean {
        val t = Packs.fold(line).removePrefix("on ").trimStart()
        return t.firstOrNull()?.isDigit() == true || MONTHS.any { t.startsWith(it) }
    }

    /** The sentence in [source] that best says [line], for the citation sheet. */
    fun passage(line: String, source: EdStory): String {
        val text = Editions.cleanText(source, asides = false).ifBlank { source.summary }
        val sentences = text.split(Regex("(?<=[.!?。！？])\\s+|\\n+")).map { it.trim() }.filter { it.length >= 20 }
        return sentences.maxByOrNull { overlap(line, it) + if (numbers(line).isNotEmpty() && numbers(it).containsAll(numbers(line))) 0.5f else 0f }
            ?.take(400).orEmpty().ifBlank { source.title }
    }

    /**
     * (2.10) What the reader looks for to mark a passage when "Read it here" opens the article at
     * it: its first six words, without quotes or the ellipsis, as they stand in its paragraph.
     */
    fun findText(passage: String): String =
        passage.trim().trimStart('…', '"', '“', '«', '\'').trim()
            .split(Regex("\\s+")).filter { it.isNotBlank() }.take(FIND_WORDS).joinToString(" ")
            .trimEnd(',', ';', ':', '.', '…', '"', '”', '»')

    private const val FIND_WORDS = 6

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
        // (2.59) Each line must rest on two independent reports, not two pickups of one dispatch.
        val sources = Coverages.sources(story)
        val reports = Coverages.reportsOf(sources)
        val reportOf = sources.withIndex().associate { (i, s) -> Editions.storyKey(s) to reports[i] }
        val single = brief.lines.any { l -> l.cites.mapNotNull { reportOf[it] }.distinct().size < 2 }
        if (single) return SINGLE
        val newest = sources.maxOfOrNull { it.at } ?: 0L
        val fresh = newest > 0 && made - newest < DEVELOPING_HOURS * 3_600_000L
        if (coverage.independent < corroboratedAt) return if (fresh) DEVELOPING else SINGLE
        return CORROBORATED
    }

    /** (2.59) A mark as shown: "Multi-source · 5 independent". */
    fun label(mark: String, coverage: Coverage): String =
        if (mark == CORROBORATED) "$CORROBORATED · ${coverage.independent} independent" else mark

    /** What each mark means, for the legend. */
    fun meaning(mark: String): String = when (mark) {
        CORROBORATED -> "Every line was found in two independent reports or more, and enough independent outlets carried it. It shows the sources say it, not that it's true."
        DIFFER -> "The sources disagree on a fact: both accounts are given."
        SINGLE -> "At least one line rests on a single outlet."
        DEVELOPING -> "Fresh, and only a few outlets so far."
        else -> ""
    }

    /**
     * (2.64) A brief that came from another device, held to its own story here: a line stays only
     * if every source it cites is one of that story's (so a late or replayed brief can't attach
     * claims to another story or paper); and where this device has a cited source's text, the line
     * must still pass [supports] against it. Null when nothing is left.
     */
    fun boundTo(b: Brief, story: EdStory): Brief? {
        val sources = Coverages.sources(story).associateBy { Editions.storyKey(it) }
        val asSource = { key: String -> sources[key]?.let { s -> BriefSource(0, key, s.outlet, "", "", s.title, if (Editions.hasClean(s)) Editions.cleanText(s, asides = false) else "") } }
        fun keep(lines: List<BriefLine>) = lines.filter { l ->
            l.cites.isNotEmpty() && l.cites.all { it in sources } &&
                l.cites.mapNotNull(asSource).let { cited -> cited.all { it.text.isBlank() } || cited.any { it.text.isNotBlank() && supports(l.text, it) } }
        }
        val out = b.copy(lines = keep(b.lines), differ = keep(b.differ), context = keep(b.context), timeline = keep(b.timeline), impact = keep(b.impact))
        return if (out.lines.isEmpty() && out.none.isBlank()) null else out
    }

    /** (2.64) Plain text with format characters (zero-width, bidirectional overrides) taken out as well. */
    private fun safe(raw: String, max: Int): String = Packs.plain(raw.replace(Regex("\\p{Cf}+"), ""), max)

    /** A brief from outside (a saved paper) within bounds. */
    fun clean(b: Brief): Brief = Brief(
        key = b.key.take(600),
        lines = b.lines.take(MAX_LINES).map { BriefLine(safe(it.text, MAX_LINE_CHARS), it.cites.take(MAX_SOURCES).map { c -> c.take(600) }) },
        differ = b.differ.take(MAX_DIFFER).map { BriefLine(safe(it.text, MAX_LINE_CHARS), it.cites.take(MAX_SOURCES).map { c -> c.take(600) }) },
        by = safe(b.by, 80),
        at = b.at.coerceAtLeast(0),
        dropped = b.dropped.coerceIn(0, 20),
        none = safe(b.none, 160),
        context = b.context.take(MAX_CONTEXT).map { BriefLine(safe(it.text, MAX_LINE_CHARS), it.cites.take(MAX_SOURCES).map { c -> c.take(600) }) },
        timeline = b.timeline.take(MAX_TIMELINE).map { BriefLine(safe(it.text, MAX_LINE_CHARS), it.cites.take(MAX_SOURCES).map { c -> c.take(600) }) },
        impact = b.impact.take(MAX_IMPACT).map { BriefLine(safe(it.text, MAX_LINE_CHARS), it.cites.take(MAX_SOURCES).map { c -> c.take(600) }) }
    )

    /**
     * (2.10) A story with its summary as one text for the Later shelf: the headline and coverage,
     * what we know (each line with its outlets), where accounts differ, context, timeline and
     * impact, the sources with their links, then every source read clean, each under its outlet.
     */
    /**
     * (2.12) The stories that get a summary: the top stories that have other outlets' articles,
     * and with [ALL] the sections' stories several outlets told; never a round-up (by [roundups],
     * the words). The writer goes through them in this order; the masthead counts them.
     */
    fun targets(e: EditionOut, scope: String, roundups: List<String> = emptyList()): List<EdStory> {
        if (scope == OFF) return emptyList()
        fun one(st: EdStory) = Roundups.find(st.title, roundups) == null
        val top = e.top.filter { (it.outlets >= 2 || it.articles.isNotEmpty()) && one(it) }
        if (scope != ALL) return top
        return top + e.sections.flatMap { it.stories }.filter { it.outlets >= 2 && it.articles.isNotEmpty() && one(it) }
    }

    /** (2.10) The whole story's place on Later: its lead article's link, marked as the story. */
    fun storyLink(story: EdStory): String = story.url + STORY_MARK

    const val STORY_MARK = "#story"

    fun storyText(story: EdStory, brief: Brief?, coverage: Coverage): String = buildString {
        val sources = Coverages.sources(story)
        val numberOf = sources.mapIndexed { i, s -> Editions.storyKey(s) to i + 1 }.toMap()
        fun section(title: String, lines: List<BriefLine>) {
            if (lines.isEmpty()) return
            append("## ").append(title).append("\n\n")
            lines.forEach { l ->
                val ns = l.cites.mapNotNull { numberOf[it] }.distinct().sorted()
                append("- ").append(Packs.plain(l.text, MAX_LINE_CHARS))
                if (ns.isNotEmpty()) append(" ").append(ns.joinToString("") { "[$it]" })
                append("\n")
            }
            append("\n")
        }
        if (coverage.line.isNotBlank()) append(coverage.line).append("\n\n")
        if (brief != null) {
            section("What we know", brief.lines)
            section("Where accounts differ", brief.differ)
            section("Context", brief.context)
            section("Timeline", brief.timeline)
            section("Impact", brief.impact)
            if (brief.lines.isNotEmpty()) append("Written on the tablet from the sources and checked against them.\n\n")
        }
        // Feeds' words go in as plain lines (no line breaks to start a heading of their own), and a
        // link only when it's a plain https one.
        fun name(s: EdStory) = Packs.plain(s.outlet, 80).ifBlank { "Unknown outlet" } + ": " + Packs.plain(s.title, 300)
        append("## Sources\n\n")
        sources.forEachIndexed { i, s ->
            append(i + 1).append(". ").append(name(s))
            if (s.url.startsWith("https://") && s.url.none { it.isWhitespace() || it == '(' || it == ')' }) append(" (").append(s.url).append(")")
            append("\n")
        }
        sources.forEachIndexed { i, s ->
            if (!Editions.hasClean(s)) return@forEachIndexed
            append("\n## ").append(i + 1).append(". ").append(name(s)).append("\n\n")
            append(Editions.cleanText(s, asides = false)).append("\n")
        }
    }.trim()
}
