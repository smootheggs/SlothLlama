package app.slothlobster.jobs

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.net.URLEncoder
import java.text.Normalizer
import java.util.Locale

/** Where a Papers order looks: OpenAlex (every field, ranked by citations; needs a key), arXiv (preprints; no key), or both. */
enum class PaperIndex(val label: String) {
    OPENALEX("OpenAlex"),
    ARXIV("arXiv"),
    BOTH("OpenAlex and arXiv"),
    /** The order didn't say: OpenAlex when there's a key, else arXiv. */
    AUTO("")
}

/** A Papers order, read from its words ([Papers.parse]). */
data class PaperAsk(
    /** The words to search for ("" when the order names one paper). */
    val topic: String,
    val from: PaperIndex = PaperIndex.AUTO,
    /** How many papers to bring, 1 to [Papers.MAX_COUNT]. 1 means "the best match". */
    val count: Int = Papers.DEFAULT_COUNT,
    val sinceYear: Int? = null,
    val untilYear: Int? = null,
    /** Newest first (arXiv by date, OpenAlex by publication date) instead of most cited or most relevant. */
    val newest: Boolean = false,
    /** One paper by its DOI ("10.1257/aer.20131029", lower case). */
    val doi: String? = null,
    /** One paper by its arXiv number ("2310.01234" or "hep-th/9901001", without a version). */
    val arxivId: String? = null
) {
    val single: Boolean get() = doi != null || arxivId != null
}

/** A paper an index found: what it is, and where its free PDF may be. */
data class FoundPaper(
    val title: String,
    val authors: List<String> = emptyList(),
    val year: Int? = null,
    /** The journal or the place it appeared ("" for an arXiv preprint without a journal reference). */
    val venue: String = "",
    /** Times cited, from OpenAlex (arXiv doesn't count them). */
    val cites: Int? = null,
    val doi: String? = null,
    val arxivId: String? = null,
    val openAlexId: String? = null,
    val abstract: String = "",
    /** The paper's own page: doi.org, arXiv's abstract page, or the index's. */
    val landing: String = "",
    /** Its PDF links as the index gave them, the best open copy first. */
    val pdfLinks: List<String> = emptyList(),
    /** "OpenAlex" or "arXiv". */
    val index: String,
    /** arXiv's subject ("econ.GN"). */
    val category: String = ""
)

/** Which indexes a Papers order will use, or why it can't run. */
data class PaperPlan(val use: List<PaperIndex>, val note: String? = null, val problem: String? = null)

/**
 * Papers orders (1.20): read the order, ask OpenAlex and arXiv, and turn what they say into
 * papers. Everything here is plain data; the Engine does the fetching, and only ever downloads
 * the PDF links an index gives, checking each really is a PDF.
 */
object Papers {

    const val DEFAULT_COUNT = 10
    const val MAX_COUNT = 20
    const val OPENALEX_API = "https://api.openalex.org/works"
    const val ARXIV_API = "https://export.arxiv.org/api/query"

    private val json = Json { ignoreUnknownKeys = true }

    // --- reading the order ---

    private val DOI = Regex("""\b(10\.\d{4,9}/[^\s"<>]+)""", RegexOption.IGNORE_CASE)
    private val ARXIV_LINK = Regex("""(?:https?://)?(?:www\.|export\.)?arxiv\.org/(?:abs|pdf)/([a-z\-]+(?:\.[A-Z]{2})?/\d{7}|\d{4}\.\d{4,5})(?:v\d+)?(?:\.pdf)?""", RegexOption.IGNORE_CASE)
    private val ARXIV_TAG = Regex("""\barxiv:\s*(\d{4}\.\d{4,5}|[a-z\-]+(?:\.[A-Z]{2})?/\d{7})(?:v\d+)?\b""", RegexOption.IGNORE_CASE)
    /** A bare arXiv number stands alone ("2310.01234"), never inside a link or another number. */
    private val ARXIV_BARE = Regex("""(?<![^\s(])(\d{4}\.\d{4,5})(?:v\d+)?(?=$|[\s),;·]|\.(?:\s|$))""")
    private val ARXIV_DOI = Regex("""^10\.48550/arxiv\.(.+)$""", RegexOption.IGNORE_CASE)
    private val COUNT = Regex("""\b(\d{1,3})\s+papers?\b|\btop\s+(\d{1,3})\b""", RegexOption.IGNORE_CASE)
    private val ONE = Regex("""\b(?:one|a|this|the)\s+paper\b""", RegexOption.IGNORE_CASE)
    private val RANGE = Regex("""\b(1[89]\d\d|20\d\d)\s*(?:-|–|—|to)\s*(1[89]\d\d|20\d\d)\b""", RegexOption.IGNORE_CASE)
    private val SINCE = Regex("""\b(?:since|from|after)\s+(1[89]\d\d|20\d\d)\b""", RegexOption.IGNORE_CASE)
    private val NEWEST = Regex("""\b(?:newest|latest|most\s+recent)(?:\s+first)?\b""", RegexOption.IGNORE_CASE)
    private val BOTH_WORDS = Regex("""\b(?:openalex\s+(?:and|&|\+)\s+arxiv|arxiv\s+(?:and|&|\+)\s+openalex|both)\b""", RegexOption.IGNORE_CASE)
    private val OPENALEX_WORD = Regex("""\b(?:on|from|in)?\s*openalex\b""", RegexOption.IGNORE_CASE)
    private val ARXIV_WORD = Regex("""\b(?:on|from|in)?\s*arxiv\b""", RegexOption.IGNORE_CASE)
    private val LEAD = Regex("""^\s*(?:find\s+|get\s+|bring\s+)?(?:(?:the\s+)?(?:most[-\s]cited\s+)?papers?\s+(?:on|about|for)\s+)""", RegexOption.IGNORE_CASE)

    /** Reads a Papers order: "monetary policy · 10 papers · since 2021 · OpenAlex and arXiv", a DOI, or an arXiv link. */
    fun parse(text: String): PaperAsk {
        var rest = text.replace('\n', ' ')
        // One paper: an arXiv link or number, or a DOI (an arXiv DOI is the arXiv paper).
        var arxiv: String? = null
        var doi: String? = null
        ARXIV_LINK.find(rest)?.let { m -> arxiv = m.groupValues[1]; rest = rest.removeRange(m.range) }
        if (arxiv == null) ARXIV_TAG.find(rest)?.let { m -> arxiv = m.groupValues[1]; rest = rest.removeRange(m.range) }
        if (arxiv == null) {
            DOI.find(rest)?.let { m ->
                val d = m.groupValues[1].trimEnd('.', ',', ';', ':', ')', ']').lowercase()
                val ax = ARXIV_DOI.find(d)?.groupValues?.get(1)
                if (ax != null) arxiv = ax else doi = d
                rest = rest.removeRange(m.range)
            }
        }
        rest = rest.replace(Regex("""(?:https?://)?(?:dx\.)?doi\.org/?""", RegexOption.IGNORE_CASE), " ")
        if (arxiv == null && doi == null) {
            ARXIV_BARE.find(rest)?.let { m -> arxiv = m.groupValues[1]; rest = rest.removeRange(m.range) }
        }
        // Where to look.
        val from = when {
            BOTH_WORDS.containsMatchIn(rest) -> PaperIndex.BOTH
            OPENALEX_WORD.containsMatchIn(rest) && ARXIV_WORD.containsMatchIn(rest) -> PaperIndex.BOTH
            OPENALEX_WORD.containsMatchIn(rest) -> PaperIndex.OPENALEX
            ARXIV_WORD.containsMatchIn(rest) -> PaperIndex.ARXIV
            else -> PaperIndex.AUTO
        }
        rest = rest.replace(BOTH_WORDS, " ").replace(OPENALEX_WORD, " ").replace(ARXIV_WORD, " ")
        // How many, which years, which order.
        var count = DEFAULT_COUNT
        COUNT.find(rest)?.let { m ->
            count = (m.groupValues[1].ifBlank { m.groupValues[2] }).toIntOrNull() ?: DEFAULT_COUNT
            rest = rest.removeRange(m.range)
        } ?: ONE.find(rest)?.let { m -> count = 1; rest = rest.removeRange(m.range) }
        var since: Int? = null
        var until: Int? = null
        RANGE.find(rest)?.let { m ->
            val a = m.groupValues[1].toInt()
            val b = m.groupValues[2].toInt()
            since = minOf(a, b); until = maxOf(a, b)
            rest = rest.removeRange(m.range)
        }
        // "since 2015" sets the first year, unless a range already did; either way it isn't part of the topic.
        SINCE.find(rest)?.let { m -> if (since == null) since = m.groupValues[1].toInt(); rest = rest.removeRange(m.range) }
        val newest = NEWEST.containsMatchIn(rest)
        rest = rest.replace(NEWEST, " ")
        val topic = tidyTopic(rest.replace(LEAD, ""))
        val single = arxiv != null || doi != null
        return PaperAsk(
            topic = if (single) "" else topic,
            from = from,
            count = if (single) 1 else count.coerceIn(1, MAX_COUNT),
            sinceYear = if (single) null else since,
            untilYear = if (single) null else until,
            newest = newest && !single,
            doi = doi,
            arxivId = arxiv
        )
    }

    /** What's left of an order once the options are taken out: no stray separators or "papers on". */
    private fun tidyTopic(text: String): String =
        text.replace(Regex("""[·|•;,]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trim('-', '–', ':', '.')
            .replace(LEAD, "")
            .replace(Regex("""^(?:papers?|on|about)\s+""", RegexOption.IGNORE_CASE), "")
            .trim()
            .take(MAX_TOPIC)

    private const val MAX_TOPIC = 200

    /**
     * The order's words from the order boxes' options: the topic, then "· 10 papers · since 2021 ·
     * OpenAlex and arXiv". One paper (a DOI or arXiv link) keeps only where to look.
     */
    fun compose(topic: String, from: PaperIndex, count: Int, sinceYears: Int?, thisYear: Int, newest: Boolean = false): String {
        val t = topic.trim().replace(Regex("""\s+"""), " ")
        val one = parse(t).single
        val parts = mutableListOf(t)
        if (!one) {
            parts += if (count == 1) "1 paper" else "${count.coerceIn(1, MAX_COUNT)} papers"
            if (sinceYears != null && sinceYears > 0) parts += "since ${thisYear - sinceYears}"
            if (newest) parts += "newest first"
        }
        if (from != PaperIndex.AUTO) parts += from.label
        return parts.joinToString(" · ")
    }

    /** Which indexes to ask, given whether the Lobster has an OpenAlex key. */
    fun plan(ask: PaperAsk, hasKey: Boolean): PaperPlan {
        val noKey = "OpenAlex needs your free key. Add it in the Lobster: Settings → Papers (arXiv needs none)."
        if (ask.arxivId != null) return PaperPlan(listOf(PaperIndex.ARXIV))
        if (ask.doi != null) {
            return if (hasKey) PaperPlan(listOf(PaperIndex.OPENALEX))
            else PaperPlan(emptyList(), problem = "Looking up a DOI needs OpenAlex. $noKey")
        }
        if (ask.topic.isBlank()) return PaperPlan(emptyList(), problem = "The order doesn't say which papers to find")
        return when (ask.from) {
            PaperIndex.OPENALEX -> if (hasKey) PaperPlan(listOf(PaperIndex.OPENALEX)) else PaperPlan(emptyList(), problem = noKey)
            PaperIndex.ARXIV -> PaperPlan(listOf(PaperIndex.ARXIV))
            PaperIndex.BOTH -> if (hasKey) PaperPlan(listOf(PaperIndex.OPENALEX, PaperIndex.ARXIV))
            else PaperPlan(listOf(PaperIndex.ARXIV), note = "OpenAlex was skipped: the Lobster has no OpenAlex key yet (Settings → Papers).")
            PaperIndex.AUTO -> if (hasKey) PaperPlan(listOf(PaperIndex.OPENALEX)) else PaperPlan(listOf(PaperIndex.ARXIV))
        }
    }

    /** What the order will do, in plain words, for the order boxes ([hasKey] null: not known here). */
    fun describe(ask: PaperAsk, hasKey: Boolean?): String {
        if (ask.arxivId != null) return "An arXiv paper: will bring this one paper's PDF from arXiv."
        if (ask.doi != null) return "A DOI: will look up this one paper on OpenAlex and bring its free PDF."
        if (ask.topic.isBlank()) return "A topic, a paper's title, a DOI or an arXiv link."
        val use = if (hasKey == null) when (ask.from) {
            PaperIndex.AUTO -> listOf(PaperIndex.OPENALEX)
            PaperIndex.BOTH -> listOf(PaperIndex.OPENALEX, PaperIndex.ARXIV)
            else -> listOf(ask.from)
        } else plan(ask, hasKey).use.ifEmpty { listOf(ask.from) }
        val what = if (ask.count == 1) "the one free paper that best matches these words" else "${ask.count} free papers with these words in the title or abstract"
        val years = when {
            ask.sinceYear != null && ask.untilYear != null -> ", ${ask.sinceYear} to ${ask.untilYear}"
            ask.sinceYear != null -> ", since ${ask.sinceYear}"
            else -> ""
        }
        val rank = if (ask.count == 1 && !ask.newest) "looked up on " + use.joinToString(", then ") { it.label } else use.joinToString(", then ") {
            when (it) {
                PaperIndex.OPENALEX -> if (ask.newest) "the newest from OpenAlex" else "the most cited from OpenAlex"
                else -> if (ask.newest) "the newest from arXiv" else "the most relevant from arXiv"
            }
        }
        return "Will bring $what$years: $rank."
    }

    /** Why an OpenAlex call failed, in words that say what to do. */
    fun openAlexTrouble(message: String?): String {
        val m = message.orEmpty()
        return when {
            Regex("""\b(401|403)\b""").containsMatchIn(m) -> "OpenAlex didn't accept the key. Check it in the Lobster: Settings → Papers."
            Regex("""\b429\b""").containsMatchIn(m) -> "OpenAlex's free allowance for today is used up. Try tomorrow, or ask arXiv."
            else -> "OpenAlex didn't answer: ${m.take(120)}"
        }
    }

    // --- OpenAlex ---

    private const val OA_SELECT =
        "id,doi,display_name,publication_year,cited_by_count,authorships,best_oa_location,locations,primary_location,abstract_inverted_index"

    /** The search for [ask]: free copies only, most cited first (best match for one paper, newest when asked). */
    fun openAlexUrl(ask: PaperAsk, perPage: Int): String {
        val params = mutableListOf<Pair<String, String>>()
        if (ask.doi != null) {
            params += "filter" to "doi:${ask.doi}"
        } else {
            params += "search.title_and_abstract" to ask.topic
            val filters = mutableListOf("is_oa:true")
            ask.sinceYear?.let { filters += "from_publication_date:$it-01-01" }
            ask.untilYear?.let { filters += "to_publication_date:$it-12-31" }
            params += "filter" to filters.joinToString(",")
            // With a search and no sort, OpenAlex puts the best match first: right for one paper.
            when {
                ask.newest -> params += "sort" to "publication_date:desc"
                ask.count > 1 -> params += "sort" to "cited_by_count:desc"
            }
        }
        params += "per_page" to perPage.coerceIn(1, 50).toString()
        params += "select" to OA_SELECT
        return OPENALEX_API + "?" + params.joinToString("&") { (k, v) -> "$k=${enc(v)}" }
    }

    /** OpenAlex's answer as papers. */
    fun parseOpenAlex(body: String): List<FoundPaper> {
        val root = json.parseToJsonElement(body) as? JsonObject ?: return emptyList()
        val results = root["results"] as? JsonArray ?: return emptyList()
        return results.mapNotNull { (it as? JsonObject)?.let(::openAlexWork) }
    }

    private fun openAlexWork(w: JsonObject): FoundPaper? {
        val title = plainTitle(w.str("display_name")).ifBlank { return null }
        val doiUrl = w.str("doi")
        val doi = doiUrl.substringAfter("doi.org/", "").lowercase().ifBlank { null }
        val authors = (w["authorships"] as? JsonArray).orEmpty().mapNotNull { a ->
            ((a as? JsonObject)?.get("author") as? JsonObject)?.str("display_name")?.ifBlank { null }
        }
        val best = w["best_oa_location"] as? JsonObject
        val locations = (w["locations"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        val links = buildList {
            best?.str("pdf_url")?.ifBlank { null }?.let { add(it) }
            locations.filter { it.bool("is_oa") }.forEach { l -> l.str("pdf_url").ifBlank { null }?.let { add(it) } }
        }.filter { it.startsWith("https://", true) || it.startsWith("http://", true) }.distinct().take(4)
        val pages = listOfNotNull(best?.str("landing_page_url")) + locations.map { it.str("landing_page_url") } + links
        val arxiv = pages.firstNotNullOfOrNull { ARXIV_LINK.find(it)?.groupValues?.get(1) }
        val venue = ((w["primary_location"] as? JsonObject)?.get("source") as? JsonObject)?.str("display_name").orEmpty()
        val id = w.str("id").substringAfterLast('/').ifBlank { null }
        return FoundPaper(
            title = title,
            authors = authors,
            year = (w["publication_year"] as? JsonPrimitive)?.intOrNull,
            venue = venue,
            cites = (w["cited_by_count"] as? JsonPrimitive)?.intOrNull,
            doi = doi,
            arxivId = arxiv,
            openAlexId = id,
            abstract = abstractFrom(w["abstract_inverted_index"]),
            landing = doiUrl.ifBlank { best?.str("landing_page_url").orEmpty() }.ifBlank { w.str("id") },
            pdfLinks = links,
            index = "OpenAlex"
        )
    }

    /** OpenAlex keeps abstracts as word → places; this puts the words back in order. */
    fun abstractFrom(index: JsonElement?): String {
        val map = index as? JsonObject ?: return ""
        val words = HashMap<Int, String>()
        for ((word, places) in map) {
            (places as? JsonArray)?.forEach { p -> (p as? JsonPrimitive)?.intOrNull?.let { if (it in 0 until MAX_WORDS) words[it] = word } }
        }
        if (words.isEmpty()) return ""
        val max = words.keys.max()
        return (0..max).mapNotNull { words[it] }.joinToString(" ").replace(Regex("""\s+"""), " ").trim().take(MAX_ABSTRACT)
    }

    private const val MAX_WORDS = 1_500
    private const val MAX_ABSTRACT = 3_000

    // --- arXiv ---

    private val STOP = setOf(
        "a", "an", "the", "of", "on", "in", "and", "or", "for", "to", "with", "by", "at", "from", "about",
        "is", "are", "how", "what", "why", "its", "their", "into", "vs", "via"
    )

    /** arXiv's query for [ask]: every word (quoted phrases kept whole) anywhere in a paper's record. */
    fun arxivUrl(ask: PaperAsk, max: Int): String {
        if (ask.arxivId != null) return "$ARXIV_API?id_list=${enc(ask.arxivId)}&max_results=1"
        val terms = arxivTerms(ask.topic)
        require(terms.isNotEmpty()) { "The order has no words arXiv can search for" }
        var q = terms.joinToString(" AND ")
        if (ask.sinceYear != null || ask.untilYear != null) {
            val from = ask.sinceYear ?: 1991
            val to = ask.untilYear ?: 2999
            q += " AND submittedDate:[${from}01010000 TO ${to}12312359]"
        }
        val sort = if (ask.newest) "submittedDate" else "relevance"
        return "$ARXIV_API?search_query=${enc(q)}&start=0&max_results=${max.coerceIn(1, 50)}&sortBy=$sort&sortOrder=descending"
    }

    /** "rough volatility" models → all:"rough volatility" and all:models; at most eight. */
    fun arxivTerms(topic: String): List<String> {
        val terms = mutableListOf<String>()
        var rest = topic
        Regex("\"([^\"]{2,80})\"").findAll(topic).forEach { m ->
            val phrase = m.groupValues[1].replace(Regex("""[^\p{L}\p{N}\s\-]"""), " ").replace(Regex("""\s+"""), " ").trim()
            if (phrase.isNotEmpty()) terms += "all:\"$phrase\""
            rest = rest.replace(m.value, " ")
        }
        rest.split(Regex("""[^\p{L}\p{N}\-]+""")).map { it.trim('-') }
            .filter { it.length >= 2 && it.lowercase() !in STOP && it.uppercase() !in setOf("AND", "OR", "ANDNOT") }
            .distinctBy { it.lowercase() }
            .forEach { terms += "all:$it" }
        return terms.take(8)
    }

    /** arXiv's Atom answer as papers. An error from arXiv comes back as one entry, and is thrown. */
    fun parseArxiv(xml: String): List<FoundPaper> {
        val doc = Jsoup.parse(xml, "", Parser.xmlParser())
        return doc.select("entry").mapNotNull { e ->
            val idUrl = e.selectFirst("id")?.text()?.trim().orEmpty()
            if ("/api/errors" in idUrl) throw IllegalArgumentException("arXiv said: " + e.selectFirst("summary")?.text().orEmpty().take(160))
            val id = Regex("""arxiv\.org/abs/(.+?)(?:v\d+)?$""").find(idUrl)?.groupValues?.get(1) ?: return@mapNotNull null
            val title = plainTitle(e.selectFirst("title")?.text())
            if (title.isBlank()) return@mapNotNull null
            val pdf = e.select("link").firstOrNull { it.attr("title") == "pdf" }?.attr("href")?.trim()
                ?.replace(Regex("^http://", RegexOption.IGNORE_CASE), "https://")
                ?: "https://arxiv.org/pdf/$id"
            val journal = e.selectFirst("arxiv|journal_ref")?.text()?.trim().orEmpty()
            FoundPaper(
                title = title,
                authors = e.select("author > name").map { it.text().trim() }.filter { it.isNotEmpty() },
                year = e.selectFirst("published")?.text()?.take(4)?.toIntOrNull(),
                venue = journal,
                doi = e.selectFirst("arxiv|doi")?.text()?.trim()?.lowercase()?.ifBlank { null },
                arxivId = id,
                abstract = e.selectFirst("summary")?.text()?.replace(Regex("""\s+"""), " ")?.trim().orEmpty().take(MAX_ABSTRACT),
                landing = "https://arxiv.org/abs/$id",
                pdfLinks = listOf(pdf),
                index = "arXiv",
                category = e.selectFirst("arxiv|primary_category")?.attr("term").orEmpty()
            )
        }
    }

    // --- putting them together ---

    /** What says two papers are the same: DOI, arXiv number, OpenAlex id, and the title's letters. */
    fun keys(p: FoundPaper): List<String> = listOfNotNull(
        p.doi?.let { "doi:$it" },
        p.arxivId?.let { "arxiv:${it.lowercase()}" },
        p.openAlexId?.let { "oa:${it.lowercase()}" },
        titleKey(p.title).takeIf { it.length >= 12 }?.let { "title:$it" }
    )

    fun titleKey(title: String): String =
        Normalizer.normalize(title, Normalizer.Form.NFKD).lowercase().filter { it.isLetterOrDigit() }.take(80)

    /** Each index's list in turn (one from each, then the next), without a paper twice. */
    fun merge(lists: List<List<FoundPaper>>): List<FoundPaper> {
        val seen = HashSet<String>()
        val out = mutableListOf<FoundPaper>()
        val longest = lists.maxOfOrNull { it.size } ?: 0
        for (i in 0 until longest) {
            for (list in lists) {
                val p = list.getOrNull(i) ?: continue
                val k = keys(p)
                if (k.any { it in seen }) continue
                seen += k
                out += p
            }
        }
        return out
    }

    /** True when [bytes] start like a PDF (after any blank space). */
    fun isPdf(bytes: ByteArray): Boolean {
        var i = 0
        while (i < bytes.size && i < 1024 && (bytes[i].toInt() and 0xFF).let { it == 0x20 || it == 0x09 || it == 0x0A || it == 0x0D || it == 0xEF || it == 0xBB || it == 0xBF }) i++
        val magic = "%PDF-".toByteArray()
        if (bytes.size < i + magic.size) return false
        return magic.indices.all { bytes[i + it] == magic[it] }
    }

    /** "2018 - Kaplan et al - Monetary Policy According to HANK.pdf": plain letters, safe anywhere. */
    fun fileName(p: FoundPaper): String {
        val surname = p.authors.firstOrNull()?.trim()?.split(Regex("""\s+"""))?.lastOrNull().orEmpty()
        val who = when {
            surname.isBlank() -> ""
            p.authors.size > 1 -> "${slug(surname, 30)} et al"
            else -> slug(surname, 30)
        }
        val parts = listOf(p.year?.toString() ?: "n.d.") + listOfNotNull(who.ifBlank { null }) + slug(p.title, 90)
        return parts.joinToString(" - ") + ".pdf"
    }

    private fun slug(text: String, limit: Int): String {
        val ascii = Normalizer.normalize(text, Normalizer.Form.NFKD).replace(Regex("""\p{M}+"""), "")
        return ascii.replace(Regex("""[^A-Za-z0-9 \-]+"""), " ").replace(Regex("""\s+"""), " ").trim()
            .take(limit).trimEnd(' ', '-').ifBlank { "untitled" }
    }

    /** "Kaplan, Moll and Violante", or "Coibion et al." for more than three. */
    fun authorLine(authors: List<String>): String = when {
        authors.isEmpty() -> ""
        authors.size == 1 -> authors[0]
        authors.size <= 3 -> authors.dropLast(1).joinToString(", ") + " and " + authors.last()
        else -> authors[0] + " et al."
    }

    /** One line under a paper's title: where it's from and how often it's cited. */
    fun line(p: FoundPaper): String = listOfNotNull(
        p.index,
        p.year?.toString(),
        p.cites?.let { String.format(Locale.US, "cited %,d", it) },
        p.category.ifBlank { null }?.takeIf { p.index == "arXiv" }
    ).joinToString(" · ")

    /** A paper's card as Markdown: who, when, where, how cited, and its abstract. */
    fun card(p: FoundPaper, pdfUrl: String?): String = buildString {
        append("# ").append(p.title).append("\n\n")
        val by = listOfNotNull(authorLine(p.authors).ifBlank { null }, p.year?.toString(), p.venue.ifBlank { null }).joinToString(" · ")
        if (by.isNotBlank()) append(by).append("\n\n")
        val facts = listOfNotNull(
            p.cites?.let { String.format(Locale.US, "Cited %,d times (OpenAlex)", it) },
            p.category.ifBlank { null }?.let { "arXiv $it" },
            p.doi?.let { "DOI: https://doi.org/$it" },
            p.arxivId?.let { "arXiv: https://arxiv.org/abs/$it" }
        )
        if (facts.isNotEmpty()) append(facts.joinToString("\n")).append("\n\n")
        if (p.abstract.isNotBlank()) append("**Abstract.** ").append(p.abstract).append("\n\n")
        if (pdfUrl != null) append("PDF from ").append(pdfUrl).append('\n')
    }.trim()

    /** The order's last catch: what came, what had no free copy, what it skipped. */
    fun summary(
        ask: PaperAsk,
        brought: List<FoundPaper>,
        missing: List<Pair<FoundPaper, String>>,
        skipped: Int,
        note: String?
    ): String = buildString {
        val sent = when (brought.size) {
            0 -> "No papers came this time."
            1 -> "1 paper went to Papers in SlothBooks."
            else -> "${brought.size} papers went to Papers in SlothBooks."
        }
        append(sent)
        if (missing.isNotEmpty()) append(if (missing.size == 1) " 1 had no free copy." else " ${missing.size} had no free copy.")
        if (skipped > 0) append(if (skipped == 1) " 1 you already had was skipped." else " $skipped you already had were skipped.")
        append("\n\n")
        note?.let { append(it).append("\n\n") }
        if (brought.isNotEmpty()) {
            append("## Brought\n\n")
            brought.forEach { p -> append("- **").append(p.title).append("** (").append(line(p)).append(")\n") }
            append('\n')
        }
        if (missing.isNotEmpty()) {
            append("## No free copy\n\n")
            missing.forEach { (p, why) ->
                append("- **").append(p.title).append("** (").append(line(p)).append("): ").append(why).append(". ")
                append(p.landing).append('\n')
                if (p.abstract.isNotBlank()) append("  ").append(p.abstract.take(500).let { if (p.abstract.length > 500) it.substringBeforeLast(' ') + "…" else it }).append('\n')
            }
        }
        if (brought.isEmpty() && missing.isEmpty() && skipped == 0) append("Nothing matched \"${ask.topic}\". Fewer or broader words may find more.")
    }.trim()

    // --- small helpers ---

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    /** A title without markup (OpenAlex keeps some <i> and <sub>) or doubled spaces. */
    fun plainTitle(text: String?): String {
        val t = text.orEmpty()
        val plain = if ('<' in t || '&' in t) Jsoup.parse(t).text() else t
        return plain.replace(Regex("""\s+"""), " ").trim().take(300)
    }

    private fun JsonObject.str(key: String): String =
        (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull && it.isString }?.content.orEmpty()

    private fun JsonObject.bool(key: String): Boolean =
        (this[key] as? JsonPrimitive)?.content == "true"
}
