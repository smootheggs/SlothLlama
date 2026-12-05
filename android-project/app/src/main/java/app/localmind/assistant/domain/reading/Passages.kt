package app.localmind.assistant.domain.reading

import java.text.Normalizer
import kotlin.math.ln

/**
 * (2.1) The part of a long text that goes with a question. A chat attachment keeps about 2,600
 * tokens, so a 40-page paper used to arrive as its first few pages, whatever was asked. Now a
 * text that doesn't fit keeps its opening (where a paper says what it claims) and adds the
 * paragraphs that share the most of the question's rarer words, in the text's own order, each
 * with its section. A question with nothing particular in it ("five points") gets the opening,
 * the ending (where a paper concludes) and the first paragraph of each section.
 *
 * Plain text in, plain text out; on the tablet, no model needed.
 */
object Passages {

    /** [text] cut to about [budget] tokens for [question]; the whole text when it fits. */
    fun pick(text: String, question: String, budget: Int): String {
        val clean = text.trim()
        if (tokens(clean) <= budget || budget <= 0) return clean
        val blocks = blocks(clean)
        if (blocks.isEmpty()) return cut(clean, budget)
        val terms = terms(question)
        val chosen = sortedSetOf<Int>()
        var used = 0
        fun take(i: Int, limit: Int, always: Boolean = false): Boolean {
            if (i in chosen) return true
            // The block, its section's name and the "[…]" around it, as they'll be written.
            val n = tokens(blocks[i].text) + tokens(blocks[i].section) + 6
            if (used + n > limit && !always) return false
            chosen += i
            used += n
            return true
        }

        // The opening: about a quarter of the room (a third when nothing particular is asked).
        val opening = budget * (if (terms.isEmpty()) 34 else 26) / 100
        take(0, budget, always = true)
        var i = 1
        while (i < blocks.size && used < opening && take(i, opening)) i++

        // Rarer words count for more (a term in every paragraph says little about any).
        val matches = if (terms.isEmpty()) emptyList() else {
            val words = blocks.map { b -> terms.filter { t -> has(b.words, t) }.toSet() }
            val weight = terms.associateWith { t -> ln((blocks.size + 1.0) / (1.0 + words.count { t in it })) + 0.1 }
            blocks.indices
                .map { k -> k to words[k].sumOf { weight.getValue(it) } + if (terms.any { has(wordsOf(blocks[k].section), it) }) 0.5 else 0.0 }
                .filter { it.second > 0.0 }
                .sortedWith(compareByDescending<Pair<Int, Double>> { it.second }.thenBy { it.first })
        }
        if (matches.isNotEmpty()) {
            matches.forEach { (k, _) -> take(k, budget) }
        } else {
            // Nothing particular asked (or nothing matched): the ending, then each section's first paragraph.
            val endFrom = blocks.indexOfLast { CONCLUSION.containsMatchIn(it.section) }.let { last ->
                if (last < 0) blocks.lastIndex else blocks.indexOfFirst { it.section == blocks[last].section }
            }
            var j = endFrom
            while (j < blocks.size && take(j, budget * 60 / 100)) j++
            blocks.indices.filter { k -> k == 0 || blocks[k].section != blocks[k - 1].section }.forEach { take(it, budget) }
        }
        return headed(blocks, chosen.toList(), budget)
    }

    /** A paragraph and the section it's under. */
    private class Block(val section: String, val text: String) {
        val words: Set<String> = wordsOf(text)
    }

    /** Paragraphs (split at blank lines), each with the last "## heading" above it. */
    private fun blocks(text: String): List<Block> {
        val out = ArrayList<Block>()
        var section = ""
        for (raw in text.split(Regex("\\n\\s*\\n"))) {
            val b = raw.trim()
            if (b.isEmpty()) continue
            if (b.startsWith("#") && b.lines().size == 1) {
                section = b.trimStart('#').trim()
                continue
            }
            // A long paragraph (text taken from a PDF often runs a page together) goes in pieces.
            if (tokens(b) <= PIECE) out += Block(section, b) else pieces(b).forEach { out += Block(section, it) }
        }
        return out
    }

    /** [text] in pieces of about [PIECE] tokens, broken after a sentence where it can be. */
    private fun pieces(text: String): List<String> {
        val out = ArrayList<String>()
        var rest = text
        while (tokens(rest) > PIECE) {
            val head = rest.take(within(rest, PIECE))
            val end = maxOf(head.lastIndexOf(". "), head.lastIndexOf("。"), head.lastIndexOf("? "), head.lastIndexOf("？"))
            val at = if (end > head.length / 3) end + 1 else head.length
            out += rest.take(at).trim()
            rest = rest.drop(at).trim()
        }
        if (rest.isNotBlank()) out += rest
        return out
    }

    /** How many characters of [text] fit in [budget] tokens (a Chinese character is one; four others are one). */
    private fun within(text: String, budget: Int): Int {
        var han = 0
        var other = 0
        for ((i, c) in text.withIndex()) {
            if (c in '\u3400'..'\u9FFF' || c in '\uF900'..'\uFAFF') han++ else other++
            if (han + other / 4 > budget) return maxOf(1, i)
        }
        return text.length
    }

    /** The longest piece a paragraph is kept in, in tokens. */
    private const val PIECE = 260

    /** The chosen paragraphs in order: a section's name before its first one, "…" where text was left out. */
    private fun headed(blocks: List<Block>, chosen: List<Int>, budget: Int): String {
        val sb = StringBuilder()
        var last = -2
        var section: String? = null
        for (k in chosen.sorted()) {
            val b = blocks[k]
            if (last >= 0 && k != last + 1) sb.append("[…]\n\n")
            if (b.section.isNotEmpty() && b.section != section) sb.append("## ").append(b.section).append("\n\n")
            section = b.section
            sb.append(b.text).append("\n\n")
            last = k
        }
        if (last < blocks.lastIndex) sb.append("[…]")
        return cut(sb.toString().trim(), budget)
    }

    /** The words of a question worth matching: not small ones, folded, stemmed; Chinese as character pairs. */
    fun terms(question: String): List<String> = tokenize(question, skip = STOP).distinct().take(16)

    private fun wordsOf(text: String): Set<String> = tokenize(text).toSet()

    private fun has(words: Set<String>, term: String): Boolean = term in words

    /** Lower case, no accents, cut to a stem ("governments" → "governme"); CJK runs as overlapping pairs. */
    private fun tokenize(text: String, skip: Set<String> = emptySet()): List<String> {
        val out = ArrayList<String>()
        val folded = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(MARKS, "")
        var i = 0
        while (i < folded.length) {
            val c = folded[i]
            when {
                isCjk(c) -> {
                    val start = i
                    while (i < folded.length && isCjk(folded[i])) i++
                    val run = folded.substring(start, i)
                    if (run.length == 1) {
                        out += run
                    } else {
                        for (k in 0 until run.length - 1) out += run.substring(k, k + 2)
                    }
                }
                c.isLetterOrDigit() -> {
                    val start = i
                    while (i < folded.length && folded[i].isLetterOrDigit()) i++
                    val w = folded.substring(start, i)
                    if (w.length >= 3 && w !in skip) out += stem(w)
                }
                else -> i++
            }
        }
        return out
    }

    private fun stem(w: String): String = if (w.length <= 6) w else w.take(maxOf(6, w.length - 2))

    /** About four characters a token, one a Chinese character (as the rest of the app counts). */
    fun tokens(text: String): Int {
        var han = 0
        for (c in text) if (c in '㐀'..'鿿' || c in '豈'..'﫿') han++
        return han + (text.length - han) / 4
    }

    private fun cut(text: String, budget: Int): String {
        if (tokens(text) <= budget) return text
        val max = within(text, budget)
        val head = text.take(max)
        val end = head.lastIndexOf("\n\n")
        return (if (end > max / 2) head.take(end) else head).trimEnd() + "\n\n[…]"
    }

    private fun isCjk(c: Char): Boolean =
        c in '一'..'鿿' || c in '㐀'..'䶿' || c in '豈'..'﫿' || c in '぀'..'ヿ' || c in '가'..'힯'

    private val MARKS = Regex("\\p{Mn}+")

    /** Where a paper concludes. */
    private val CONCLUSION = Regex("(?i)conclu|summary|discussion|final remarks|schluss|fazit|conclusi[oó]n|conclusione|结论|結論")

    /** Question words and small words (stemmed forms included) in English, Spanish, French, German and Italian. */
    private val STOP = setOf(
        "the", "and", "for", "are", "was", "were", "what", "which", "who", "whom", "whose", "when", "where", "why", "how",
        "does", "did", "this", "that", "these", "those", "with", "from", "into", "about", "its", "his", "her", "their",
        "there", "they", "them", "you", "your", "can", "could", "would", "should", "will", "has", "have", "had", "not",
        "but", "any", "all", "some", "more", "most", "than", "then", "also", "just", "only", "please", "tell", "explain",
        "paper", "text", "article", "author", "authors", "say", "says", "said", "mean", "means", "main", "point",
        "points", "five", "ten", "three", "sum", "summary", "summarise", "summarize", "short", "brief", "briefly", "bullet",
        "bullets", "key", "overview", "takeaways", "claim", "claims", "que", "qué", "cual", "como", "para", "por",
        "una", "los", "las", "del", "est", "les", "des", "une", "qui", "quoi", "pour", "dans", "was", "wer", "wie",
        "der", "die", "das", "und", "ist", "che", "cosa", "per", "della", "il"
    )
}
