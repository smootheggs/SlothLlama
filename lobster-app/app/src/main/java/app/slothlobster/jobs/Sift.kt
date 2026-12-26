package app.slothlobster.jobs

import app.slothlobster.web.FeedItem
import java.text.Normalizer

/*
 * Sifting a section (1.17): which stories belong in it, and why. SlothLlama turns what a section is
 * about (a place, a region, words, a story) into lists of words; the Lobster searches with a few of
 * them and then judges every story it found against all of them, on its own headline (and summary,
 * when the section asks). A search is only a net; this is the judge. Everything here is plain
 * matching of words: nothing in a plan or a feed is ever run.
 */

/** A story that didn't make its section, and why: shown under the section, titles only. */
@kotlinx.serialization.Serializable
data class EdLeft(val title: String, val outlet: String = "", val url: String = "", val why: String = "")

/** What a section's rules are, ready to judge with. Words are matched whole, accents and case ignored. */
class Rules(
    match: List<String> = emptyList(),
    /** How many different [match] words a headline needs (a followed story needs two). */
    val atLeast: Int = 1,
    narrow: List<String> = emptyList(),
    never: List<String> = emptyList(),
    lift: List<String> = emptyList(),
    /** Look for the words in the summary too, not only the headline. */
    val inSummary: Boolean = false,
    neverFrom: List<String> = emptyList()
) {
    val match = match.map(Sift::word)
    val narrow = narrow.map(Sift::word)
    val never = never.map(Sift::word)
    val lift = lift.map(Sift::word)
    val neverFrom = neverFrom.map { Sift.fold(it).trim() }.filter { it.isNotEmpty() }.toSet()
    val gated: Boolean get() = match.isNotEmpty()
}

/** A story's verdict: kept (with what matched) or left out (with why). */
data class Verdict(val kept: Boolean, val why: String)

object Sift {

    /** Lower case, accents off, curly quotes straight: how words are compared. */
    fun fold(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").replace('’', '\'')

    private fun isCjk(c: Char) = c in '぀'..'ヿ' || c in '㐀'..'䶿' || c in '一'..'鿿' || c in '豈'..'﫿' || c in '가'..'힯'

    /**
     * A word to look for: its label as written, and a test. "venezolan*" is a stem (venezolano,
     * venezolana, venezolanos…); a stem needs four letters before the star. Chinese, Japanese and
     * Korean words are found inside the text, as those languages don't put spaces between words.
     */
    class Word(val label: String, private val test: (String) -> Boolean) {
        fun inText(folded: String) = test(folded)
    }

    fun word(raw: String): Word {
        val label = raw.trim()
        val f = fold(label)
        if (f.any(::isCjk)) return Word(label) { it.contains(f.trimEnd('*')) }
        val stem = f.endsWith('*')
        val core = f.trimEnd('*').trim()
        val body = core.split(Regex("\\s+")).joinToString("\\s+") { Regex.escape(it) }
        val tail = if (stem) "[\\p{L}\\p{N}]*" else ""
        val re = Regex("(^|[^\\p{L}\\p{N}])$body$tail($|[^\\p{L}\\p{N}])")
        return Word(label) { re.containsMatchIn(it) }
    }

    private fun found(words: List<Word>, text: String): List<Word> = words.filter { it.inText(text) }

    /**
     * (1.28) Whether a headline is a round-up of several stories ("The week in review: …", "Five
     * things to know today", "Revue de presse", "新闻速览"), and by what: one of SlothLlama's round-up
     * words in the headline, or two semicolons or more (several stories in one line). A round-up
     * can carry a section's word for one of its stories while the rest are about other things, so
     * it's never judged as a story. Null when it isn't one, or when the plan sends no words (round-ups
     * kept).
     */
    fun roundup(title: String, words: List<Word>): String? {
        if (words.isEmpty()) return null
        val t = fold(title)
        found(words, t).firstOrNull()?.let { return it.label }
        if (title.count { it == ';' || it == '；' } >= 2) return "several stories in one headline"
        return null
    }

    /**
     * Judges one story for a section. In order, and the first that applies decides: an outlet left
     * out (everywhere or here), a muted word, a round-up (1.28), a section's never word (headline or summary: never beats
     * everything), the section's words in the headline (or summary, if it asks) with enough of them,
     * then one of the narrowing words. A section without words of its own keeps what's left.
     */
    fun judge(
        item: FeedItem, outlet: String, rules: Rules, mute: List<Word> = emptyList(), muteOutlets: Set<String> = emptySet(),
        roundups: List<Word> = emptyList()
    ): Verdict {
        val o = fold(outlet).trim()
        if (o.isNotEmpty() && (o in muteOutlets || o in rules.neverFrom)) return Verdict(false, "you left out ${outlet.take(40)}")
        val title = fold(item.title)
        val both = title + "\n" + fold(item.summary)
        found(mute, both).firstOrNull()?.let { return Verdict(false, "muted: ${it.label}") }
        // (1.28) A round-up of several stories isn't one story, whichever of its words matched.
        roundup(item.title, roundups)?.let { return Verdict(false, "a round-up: ${it.take(40)}") }
        found(rules.never, both).firstOrNull()?.let { return Verdict(false, "never: ${it.label}") }
        val where = if (rules.inSummary) both else title
        val hits = if (rules.gated) found(rules.match, where) else emptyList()
        if (rules.gated) {
            if (hits.isEmpty()) return Verdict(false, if (rules.inSummary) "no section word" else "no section word in the headline")
            if (hits.size < rules.atLeast) return Verdict(false, "only ${hits.first().label}: it needs ${rules.atLeast} of the words")
        }
        if (rules.narrow.isNotEmpty() && found(rules.narrow, where).isEmpty()) {
            return Verdict(false, "none of the narrowing words")
        }
        val place = if (!rules.gated) "" else if (hits.any { it.inText(title) }) "headline" else "summary"
        val why = if (hits.isEmpty()) "" else "$place: " + hits.take(2).joinToString(", ") { it.label }
        return Verdict(true, why)
    }

    /** Which lift words a story has (section's first, then the paper's). */
    fun lifted(item: FeedItem, lift: List<Word>): Word? {
        if (lift.isEmpty()) return null
        return lift.firstOrNull { it.inText(fold(item.title + "\n" + item.summary)) }
    }

    // --- searching headlines ---

    /** Words a headline search can take at once, to keep each question to Google short. */
    const val TERMS_PER_SEARCH = 8

    /**
     * Headline searches for [terms]: "intitle:Caracas OR intitle:"América Latina"", at most
     * [TERMS_PER_SEARCH] words each. Stems and odd characters are left out (a search wants plain
     * words); the section's own check judges what comes back.
     */
    fun headlineSearches(terms: List<String>, max: Int = 2): List<String> {
        // (1.38) Letters, digits, spaces, apostrophes and inner hyphens only: no operators, no exclusions.
        val clean = terms.map { t ->
            t.trim().trimEnd('*').replace(Regex("[^\\p{L}\\p{N}\\p{M}'’ -]"), " ").replace(Regex("\\s+"), " ").trim().trim('-', ' ')
        }
            .filter { it.length in 2..60 }
            .distinctBy(::fold)
        return clean.chunked(TERMS_PER_SEARCH).take(max).map { chunk ->
            chunk.joinToString(" OR ") { if (' ' in it) "intitle:\"$it\"" else "intitle:$it" }
        }
    }

    /**
     * A Google News edition as SlothLlama names it, "hl|gl|ceid-language" ("es-419|VE|es-419"),
     * as the query part of a link; null unless every part is a plain language or country code.
     */
    fun edition(spec: String): String? {
        val parts = spec.split('|')
        if (parts.size != 3) return null
        val (hl, gl, lang) = parts.map { it.trim() }
        val code = Regex("^[a-z]{2,3}(-[A-Za-z0-9]{2,4})?$")
        if (!code.matches(hl) || !code.matches(lang) || !Regex("^[A-Z]{2}$").matches(gl)) return null
        return "hl=$hl&gl=$gl&ceid=$gl:$lang"
    }

    // --- one story, told once ---

    /**
     * Words common to this pool of headlines ("Trump", "China", "says" on a busy day): over 15% of
     * them and at least three. Two headlines that share only such words aren't the same story.
     */
    fun common(titles: List<Set<String>>): Set<String> {
        if (titles.size < 8) return emptySet()
        val limit = maxOf(3, (titles.size * 0.15).toInt())
        return titles.flatten().groupingBy { it }.eachCount().filterValues { it > limit }.keys
    }

    /** Two headlines tell the same story when most of the shorter's telling words are in the other. */
    fun same(a: Set<String>, b: Set<String>, common: Set<String> = emptySet()): Boolean {
        val x = a - common
        val y = b - common
        val small = minOf(x.size, y.size)
        if (small < 3) return false
        return x.intersect(y).size.toDouble() / small >= 0.6
    }
}
