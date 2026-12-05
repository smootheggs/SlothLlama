package app.localmind.assistant.domain.books

import java.text.Normalizer
import java.util.Locale

/**
 * (2.2) Papers orders for the SlothLobster, and the cards of the papers it brings. The order is
 * plain words the Lobster reads (SlothLobster 1.20, jobs/Papers.kt): "monetary policy · 10 papers ·
 * since 2021 · OpenAlex and arXiv", or one paper's DOI or arXiv link. Keep [compose] in step
 * with the Lobster's.
 */
object PaperOrders {

    /** Where the Lobster looks: OpenAlex ranks every field by citations (needs a key in the Lobster); arXiv has preprints (no key). */
    enum class From(val label: String, val chip: String) {
        OPENALEX("OpenAlex", "OpenAlex"),
        ARXIV("arXiv", "arXiv"),
        BOTH("OpenAlex and arXiv", "Both")
    }

    const val MAX_COUNT = 20
    val COUNTS = listOf(1, 5, 10, 20)
    /** Years back; 0 = any year. */
    val SINCE = listOf(0 to "Any year", 5 to "5 years", 10 to "10 years", 20 to "20 years")

    private val DOI = Regex("""\b10\.\d{4,9}/[^\s"<>]+""", RegexOption.IGNORE_CASE)
    private val ARXIV_DOI = Regex("""\b10\.48550/arxiv\.""", RegexOption.IGNORE_CASE)
    private val ARXIV_LINK = Regex("""arxiv\.org/(?:abs|pdf)/""", RegexOption.IGNORE_CASE)
    private val ARXIV_TAG = Regex("""\barxiv:\s*\d{4}\.\d{4,5}""", RegexOption.IGNORE_CASE)
    private val ARXIV_BARE = Regex("""(?<![^\s(])\d{4}\.\d{4,5}(?:v\d+)?(?=$|[\s),;·]|\.(?:\s|$))""")

    /** The text names one paper (a DOI, or an arXiv link or number), so How many and Since don't apply. */
    fun single(text: String): Boolean =
        DOI.containsMatchIn(text) || ARXIV_LINK.containsMatchIn(text) || ARXIV_TAG.containsMatchIn(text) || ARXIV_BARE.containsMatchIn(text)

    /** The one paper is on arXiv: no OpenAlex key needed. */
    fun onArxiv(text: String): Boolean =
        ARXIV_LINK.containsMatchIn(text) || ARXIV_TAG.containsMatchIn(text) || ARXIV_DOI.containsMatchIn(text) ||
            (!DOI.containsMatchIn(text) && ARXIV_BARE.containsMatchIn(text))

    /** The order's words, as the Lobster reads them. */
    fun compose(topic: String, from: From, count: Int, sinceYears: Int, thisYear: Int): String {
        val t = topic.trim().replace(Regex("""\s+"""), " ")
        val parts = mutableListOf(t)
        if (!single(t)) {
            parts += if (count == 1) "1 paper" else "${count.coerceIn(1, MAX_COUNT)} papers"
            if (sinceYears > 0) parts += "since ${thisYear - sinceYears}"
        }
        parts += from.label
        return parts.joinToString(" · ")
    }

    /** What the order will bring, in plain words, before it's sent. */
    fun describe(topic: String, from: From, count: Int, sinceYears: Int, thisYear: Int): String {
        val t = topic.trim()
        if (t.isEmpty()) return "A topic, a paper's title, a DOI or an arXiv link."
        if (single(t)) return if (onArxiv(t)) "An arXiv paper: the Lobster brings this one paper's PDF from arXiv."
        else "A DOI: the Lobster looks up this one paper on OpenAlex and brings its free PDF."
        val what = if (count == 1) "the one free paper that best matches these words" else "$count free papers with these words in the title or abstract"
        val years = if (sinceYears > 0) ", since ${thisYear - sinceYears}" else ""
        val rank = when {
            count == 1 -> "looked up on " + if (from == From.BOTH) "OpenAlex, then arXiv" else from.label
            from == From.OPENALEX -> "the most cited from OpenAlex"
            from == From.ARXIV -> "the most relevant from arXiv"
            else -> "the most cited from OpenAlex, then the most relevant from arXiv"
        }
        return "The Lobster brings $what$years: $rank."
    }

    // --- the card of a paper that came ---

    /** "Kaplan, Moll and Violante", or "Coibion et al." for more than three. */
    fun author(authors: List<String>): String {
        val a = authors.map { it.trim() }.filter { it.isNotEmpty() }
        return when {
            a.isEmpty() -> ""
            a.size == 1 -> a[0]
            a.size <= 3 -> a.dropLast(1).joinToString(", ") + " and " + a.last()
            else -> a[0] + " et al."
        }
    }

    /** The card's About line: the abstract, cut at a word near [ABOUT_CHARS]. */
    fun about(abstract: String): String {
        val a = abstract.replace(Regex("""\s+"""), " ").trim()
        if (a.length <= ABOUT_CHARS) return a
        return a.take(ABOUT_CHARS).substringBeforeLast(' ').trimEnd(',', ';', ':') + "…"
    }

    private const val ABOUT_CHARS = 600

    /** The card's Notes line: "Cited 2,310 times · American Economic Review · doi:10.1257/…". */
    fun notes(cites: Int?, venue: String, doi: String, arxiv: String, category: String): String = listOfNotNull(
        cites?.let { if (it == 1) "Cited once" else String.format(Locale.US, "Cited %,d times", it) },
        venue.trim().ifBlank { null },
        if (arxiv.isNotBlank() && venue.isBlank()) "arXiv ${category.ifBlank { "preprint" }}" else null,
        doi.trim().ifBlank { null }?.let { "doi:$it" } ?: arxiv.trim().ifBlank { null }?.let { "arXiv:$it" }
    ).joinToString(" · ").take(400)

    /** Two titles name the same paper: the same letters and digits, accents and case aside. */
    fun sameTitle(a: String, b: String): Boolean {
        val x = key(a)
        return x.length >= 12 && x == key(b)
    }

    private fun key(t: String) = Normalizer.normalize(t, Normalizer.Form.NFKD).lowercase().filter { it.isLetterOrDigit() }.take(80)
}
