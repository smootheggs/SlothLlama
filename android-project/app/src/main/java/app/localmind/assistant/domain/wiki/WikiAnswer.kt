package app.localmind.assistant.domain.wiki

import java.text.Normalizer

/**
 * (2.0) Wikipedia for the chat: which articles a question is about, and what in them answers it.
 *
 * The way it works follows the projects that do this well. Like ReAct's Search[entity] and
 * openZIM's "direct path first, search second", the names in the question are tried as exact
 * article titles before anything is searched ([spans]). Like WikiChat and SPAGHETTI, an article's
 * infobox is read as facts ("Government: Federal presidential republic") next to its text, and
 * like ReAct's Lookup[keyword], the rest of the question ("government") picks the facts and
 * paragraphs to keep ([passage]). Candidates are ranked by how much of the question their
 * infobox labels, headings and opening cover ([score]), so "Venezuela" beats "Government".
 *
 * Plain text in, plain text out; nothing on the page runs.
 */
object WikiAnswer {

    /** A stretch of the question that may be an article's title: its [words] (as typed), from word [from] to [to]. */
    data class Span(val words: List<String>, val from: Int, val to: Int, val named: Boolean, val cjk: Boolean) {
        val size: Int get() = to - from + 1
        /** Ways Wikipedia may write it: as typed, capitalised first, each word capitalised, (CJK) as is. */
        val titles: List<String> get() = if (cjk) listOf(words.joinToString("")) else variants(words)
    }

    /** A quick look at a candidate article: enough to rank it. */
    class Glance(val facts: List<WikiFact>, val lead: String, val headings: List<String>, val disambiguation: Boolean)

    /** The longest stretch tried as a title, in words. */
    const val MAX_SPAN = 4
    /** Glances read the page's start (the infobox and opening are there); headings come from all of it. */
    private const val GLANCE_CHARS = 250_000
    private const val HEADINGS_CHARS = 3_000_000

    // --- 1. Search[entity]: the question's names, tried as titles ---

    /**
     * Stretches of [question] to try as titles, best first: names (capitalised past the start,
     * or in capitals) before other words, longer before shorter, earlier before later. Stretches
     * that start or end with a small word ("the kind", "Venezuela has") or are only question
     * words aren't tried. CJK runs give their pieces of 2–6 characters, longest first.
     */
    fun spans(question: String, max: Int = 40): List<Span> {
        val words = words(question)
        val out = ArrayList<Span>()
        for (n in MAX_SPAN downTo 1) {
            for (i in 0..words.size - n) {
                val ws = words.subList(i, i + n)
                if (ws.any { it.cjk } && n > 1) continue
                if (ws.any { it.text.all(Char::isDigit) } && n == 1) continue
                val first = fold(ws.first().text)
                val last = fold(ws.last().text)
                if (first in STOP || last in STOP || first in ASK || last in ASK) continue
                if (n == 1 && !ws[0].cjk && ws[0].text.length < 3 && !ws[0].text.all(Char::isUpperCase)) continue
                if (ws[0].cjk) continue
                out += Span(ws.map { it.text }, i, i + n - 1, ws.any { it.named }, cjk = false)
            }
        }
        // CJK: pieces of each run, longest first.
        words.forEachIndexed { i, w ->
            if (!w.cjk) return@forEachIndexed
            val s = w.text
            for (len in minOf(6, s.length) downTo 2) for (k in 0..s.length - len) {
                val piece = s.substring(k, k + len)
                if (CJK_PARTICLES.any { piece.startsWith(it) || piece.endsWith(it) }) continue
                out += Span(listOf(piece), i, i, named = false, cjk = true)
            }
        }
        return out.sortedWith(
            compareByDescending<Span> { it.named }.thenByDescending { if (it.cjk) it.words[0].length else it.size }.thenBy { it.from }
        ).distinctBy { it.titles.first().lowercase() }.take(max)
    }

    /** Ways Wikipedia may write the title [text] (a name the model or you gave whole). */
    fun titlesFor(text: String): List<String> {
        val t = text.trim()
        if (t.any(::isCjk)) return listOf(t)
        val ws = words(t).map { it.text }
        return (listOf(t) + if (ws.isEmpty()) emptyList() else variants(ws)).distinct()
    }

    /**
     * The question's words that say what is wanted, not which article: "government" in "the
     * government of Venezuela" once Venezuela is the article ([title]). Question and small words
     * are left out.
     */
    fun aspects(question: String, title: String = ""): List<String> {
        val own = words(title).flatMap { if (it.cjk) listOf(it.text) else listOf(stem(fold(it.text))) }.toSet()
        val out = ArrayList<String>()
        for (w in words(question)) {
            if (w.cjk) {
                var rest = w.text
                own.filter { o -> o.any(::isCjk) }.forEach { rest = rest.replace(it, " ") }
                CJK_PARTICLES.forEach { rest = rest.replace(it, " ") }
                rest.split(' ').filter { it.length >= 2 }.forEach { out += it }
                continue
            }
            val f = fold(w.text)
            if (f.length < 3 || f in STOP || f in ASK || f.all(Char::isDigit) && f.length != 4) continue
            if (stem(f) in own) continue
            out += f
        }
        return out.distinct().take(8)
    }

    // --- 2. Ranking: how much of the question an article covers ---

    /** The infobox, opening and headings of an article's [html], and whether it's a list of meanings. */
    fun glance(html: String): Glance {
        val doc = WikiHtml.cleaned(html.take(GLANCE_CHARS))
        val box = doc.selectFirst(WikiHtml.INFOBOX)
        val facts = box?.let { WikiHtml.facts(it, 80) }.orEmpty()
        box?.remove()
        val lead = doc.select("p").asSequence().map { it.text().trim() }.firstOrNull { it.length >= 40 }.orEmpty().take(1_000)
        val headings = HEADING.findAll(html.take(HEADINGS_CHARS)).map { TAG.replace(it.groupValues[2], "").trim() }
            .filter { it.isNotEmpty() && it.length < 120 }.take(120).toList()
        val dis = DISAMBIGUATION.containsMatchIn(lead.take(300)) || html.contains("id=\"disambigbox\"") || html.contains("class=\"dmbox")
        return Glance(facts, lead, headings, dis)
    }

    /**
     * How well an article covers [aspects]: 3 for each found in an infobox label or a heading
     * (it has a place for it), 1 for each only in the facts' values or the opening.
     */
    fun coverage(g: Glance, aspects: List<String>): Int = aspects.sumOf { a: String ->
        val n: Int = when {
            g.facts.any { has(it.label, a) } || g.headings.any { has(it, a) } -> 3
            g.facts.any { has(it.value, a) } || has(g.lead, a) -> 1
            else -> 0
        }
        n
    }

    /**
     * A candidate's score: its [coverage] of the question, plus 4 when it's a name the question
     * gave, 3 when its title is in the question at all, 1 a word for longer titles, and 2 or 1
     * when Kiwix's full-text search put it first or second ([textRank], -1 when it didn't find it).
     */
    fun score(g: Glance, aspects: List<String>, named: Boolean, exact: Boolean, spanWords: Int, textRank: Int): Int =
        coverage(g, aspects) + (if (named) 4 else 0) + (if (exact) 3 + (spanWords - 1).coerceAtLeast(0) else 0) +
            when (textRank) { 0 -> 2; 1 -> 1; else -> 0 }

    // --- 3. Lookup[keyword]: the facts and paragraphs that answer ---

    /**
     * What the model reads from [article], in about [budget] tokens: the infobox facts that
     * match [aspects] (then the article's first facts), its opening, and the paragraphs that
     * mention the aspects most, each with its section, in page order. Links and bold are gone.
     */
    fun passage(article: WikiArticle, aspects: List<String>, budget: Int): String {
        val blocks = blocks(article.markdown)
        val lead = blocks.firstOrNull { it.heading.isEmpty() && it.text.length >= 40 } ?: blocks.firstOrNull()
        val out = StringBuilder()
        var used = 0

        // Facts: those that match first (by label, then by value), then the first few.
        val facts = article.facts
        val byLabel = facts.filter { f -> aspects.any { has(f.label, it) } }
        val byValue = facts.filter { f -> f !in byLabel && aspects.any { has(f.value, it) } }
        val rest = facts.filter { it !in byLabel && it !in byValue }.take(if (byLabel.isEmpty()) 6 else 3)
        val factBudget = budget * 2 / 5
        val chosen = ArrayList<String>()
        for (f in byLabel + byValue + rest) {
            val line = "${f.label}: ${f.value}."
            val n = tokens(line)
            if (used + n > factBudget && chosen.isNotEmpty()) break
            chosen += line
            used += n
        }
        if (chosen.isNotEmpty()) out.append("Facts: ").append(chosen.joinToString(" ")).append("\n\n")

        // The opening, cut at a sentence if it's long.
        if (lead != null) {
            val room = maxOf(60, (budget - used) * 3 / 5)
            val text = cut(lead.text, room)
            out.append(text).append("\n\n")
            used += tokens(text)
        }

        // The paragraphs about the aspects, best first, then shown in page order.
        if (aspects.isNotEmpty()) {
            val scored = blocks.mapIndexedNotNull { i, b ->
                if (b === lead) return@mapIndexedNotNull null
                val hits = aspects.count { has(b.text, it) } + 2 * aspects.count { has(b.heading, it) }
                if (hits > 0) Triple(i, b, hits) else null
            }.sortedWith(compareByDescending<Triple<Int, Block, Int>> { it.third }.thenBy { it.first })
            val keep = sortedMapOf<Int, String>()
            for ((i, b, _) in scored) {
                val room = budget - used
                if (room < 40) break
                val text = cut(b.text, room)
                keep[i] = if (b.heading.isNotEmpty()) "(${b.heading}) $text" else text
                used += tokens(keep[i]!!)
            }
            keep.values.forEach { out.append(it).append("\n\n") }
        }
        return out.toString().trim()
    }

    /** A paragraph or list of the article with the section it's under. */
    class Block(val heading: String, val text: String)

    /** The article's Markdown as plain blocks (the "At a glance" facts are left out: [passage] has them). */
    fun blocks(markdown: String): List<Block> {
        val out = ArrayList<Block>()
        var heading = ""
        var skip = false
        for (raw in markdown.split(Regex("\\n\\s*\\n"))) {
            val b = raw.trim()
            if (b.isEmpty()) continue
            if (b.startsWith("#")) {
                val h = plain(b.trimStart('#').trim())
                skip = h == "At a glance"
                if (!skip) heading = h
                continue
            }
            // The facts' list is all of "At a glance"; the opening follows it.
            if (skip && b.startsWith("- ")) continue
            skip = false
            val text = plain(b.lines().joinToString(" ") { it.trim().removePrefix("- ").removePrefix("> ") })
            if (text.isNotEmpty() && !text.startsWith("*The rest of this")) out += Block(heading, text)
        }
        return out
    }

    // --- words ---

    /** Whether [text] has [term]: a word starting with its stem ("governments" has "government"), or for CJK the characters. */
    fun has(text: String, term: String): Boolean {
        if (term.isEmpty() || text.isEmpty()) return false
        if (term.any(::isCjk)) return text.contains(term)
        val s = stem(fold(term))
        return words(text).any { !it.cjk && fold(it.text).startsWith(s) }
    }

    /** A word cut to its stem: whole up to six letters, else all but its last two (at least six). */
    fun stem(word: String): String = if (word.length <= 6) word else word.take(maxOf(6, word.length - 2))

    /** Lower case without accents ("Bolívar" → "bolivar"). */
    fun fold(word: String): String =
        Normalizer.normalize(word.lowercase().removeSuffix("'s").removeSuffix("’s"), Normalizer.Form.NFD).replace(MARKS, "")

    /** Markdown to plain text: links to their words, no bold. */
    fun plain(md: String): String = md.replace(LINK, "$1").replace("**", "").replace(Regex("\\s+"), " ").trim()

    private class Word(val text: String, val named: Boolean, val cjk: Boolean)

    /** The words of [text] in order; a word is [Word.named] when it's capitalised past a sentence's start, or in capitals. */
    private fun words(text: String): List<Word> {
        val out = ArrayList<Word>()
        var i = 0
        var sentenceStart = true
        while (i < text.length) {
            val c = text[i]
            when {
                isCjk(c) -> {
                    val start = i
                    while (i < text.length && isCjk(text[i])) i++
                    out += Word(text.substring(start, i), named = false, cjk = true)
                    sentenceStart = false
                }
                Character.isLetterOrDigit(c) -> {
                    val start = i
                    while (i < text.length && (Character.isLetterOrDigit(text[i]) || text[i] == '\'' || text[i] == '’' || text[i] == '-' ||
                            Character.getType(text[i]) == Character.NON_SPACING_MARK.toInt())) i++
                    val w = text.substring(start, i).trimEnd('\'', '’', '-').removeSuffix("'s").removeSuffix("’s")
                    val caps = w.length >= 2 && w.all { !it.isLetter() || it.isUpperCase() } && w.any(Char::isLetter)
                    val named = caps || (!sentenceStart && w.first().isUpperCase() && fold(w) !in STOP)
                    if (w.isNotEmpty()) out += Word(w, named, cjk = false)
                    sentenceStart = false
                }
                else -> {
                    if (c == '.' || c == '?' || c == '!' || c == ':' || c == '¿' || c == '¡') sentenceStart = true
                    i++
                }
            }
        }
        return out
    }

    /** How Wikipedia may write [ws]: as typed, first letter up, each word up but small ones, all but the first lower. */
    private fun variants(ws: List<String>): List<String> {
        val typed = ws.joinToString(" ")
        val first = typed.replaceFirstChar { it.titlecase() }
        val each = ws.mapIndexed { i, w -> if (i > 0 && fold(w) in SMALL) w.lowercase() else w.replaceFirstChar { it.titlecase() } }.joinToString(" ")
        val lower = ws.joinToString(" ") { if (it.all { c -> !c.isLetter() || c.isUpperCase() } && it.length <= 5) it else it.lowercase() }
            .replaceFirstChar { it.titlecase() }
        return listOf(typed, first, each, lower).distinct()
    }

    /** About four characters a token, one a Chinese character (as the rest of the app counts). */
    fun tokens(text: String): Int {
        var han = 0
        for (c in text) if (c in '㐀'..'鿿' || c in '豈'..'﫿') han++
        return han + (text.length - han) / 4
    }

    /** [text] in about [budget] tokens, cut after a sentence when it can be. */
    private fun cut(text: String, budget: Int): String {
        if (tokens(text) <= budget) return text
        val max = budget * 4
        val head = text.take(max)
        val end = maxOf(head.lastIndexOf(". "), head.lastIndexOf("。"))
        return if (end > max / 3) head.take(end + 1) else head.trimEnd() + "…"
    }

    private fun isCjk(c: Char): Boolean =
        c in '一'..'鿿' || c in '㐀'..'䶿' || c in '豈'..'﫿' || c in '぀'..'ヿ' || c in '가'..'힯'

    private val MARKS = Regex("\\p{Mn}+")
    private val LINK = Regex("\\[([^\\]]*)]\\((?:wiki:|https?:)[^)]*\\)")
    private val HEADING = Regex("<h([2-4])[^>]*>(.*?)</h\\1>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val TAG = Regex("<[^>]+>")

    /** How a list of meanings opens, in the languages the files come in. */
    private val DISAMBIGUATION = Regex(
        "may (?:also )?refer to|can (?:also )?refer to|puede referirse a|puede hacer referencia a|peut (?:faire référence à|désigner)|" +
            "steht für|bezeichnet:|può riferirsi a|può indicare|pode referir-se a|可以指|可能是指|は、以下"
    )

    /** Small words: a title never starts or ends with one, and they stay lower case inside ("Gulf of Mexico"). */
    private val SMALL = setOf("of", "the", "and", "in", "on", "at", "for", "to", "a", "an", "de", "del", "la", "le", "les", "el", "los", "las", "y", "et", "und", "der", "die", "das", "von", "di", "da", "e")

    /** Words that ask rather than name (and words about asking Wikipedia). */
    private val ASK = setOf(
        "what", "whats", "which", "who", "whom", "whose", "when", "where", "why", "how", "kind", "type", "sort", "tell", "explain",
        "describe", "look", "lookup", "find", "search", "show", "give", "please", "according", "wikipedia", "wiki", "article",
        "know", "say", "says", "said", "does", "did", "do", "is", "are", "was", "were", "has", "have", "had", "can", "could",
        "would", "should", "about", "me", "us", "you", "it", "they", "their", "there", "this", "that", "these", "those",
        "que", "qué", "cual", "cuál", "quien", "quién", "cuando", "cuándo", "donde", "dónde", "como", "cómo", "segun", "según",
        "quoi", "quel", "quelle", "qui", "quand", "comment", "selon", "was", "wer", "wann", "wo", "wie", "welche", "laut",
        "cosa", "chi", "quando", "dove", "come", "secondo"
    )

    /** Small words in English, Spanish, French, German and Italian. */
    private val STOP = SMALL + setOf(
        "is", "are", "was", "were", "be", "been", "it", "its", "as", "by", "or", "but", "with", "from", "into", "than", "then",
        "my", "your", "our", "his", "her", "i", "we", "he", "she", "so", "if", "not", "no", "yes", "all", "any", "some", "more",
        "most", "much", "many", "very", "also", "just", "only", "now", "today", "has", "have", "had",
        "un", "una", "unos", "unas", "es", "son", "en", "por", "para", "con", "se", "su", "sus", "lo", "al", "fue",
        "une", "des", "du", "est", "sont", "dans", "pour", "sur", "au", "aux", "ce", "ces", "il", "elle",
        "ein", "eine", "ist", "sind", "im", "den", "dem", "des", "zu", "mit", "auf", "es", "sie",
        "il", "lo", "gli", "i", "uno", "sono", "per", "con", "che", "si", "nel", "della", "dei"
    )

    /** Chinese and Japanese particles and question words that never begin or end a title. */
    private val CJK_PARTICLES = listOf("的", "是", "什么", "什麼", "吗", "嗎", "呢", "了", "在", "有", "哪", "谁", "誰", "怎么", "怎麼", "为什么", "為什麼", "请", "請", "告诉", "告訴", "我", "你", "は", "の", "が", "を", "に", "で", "と", "か")
}
