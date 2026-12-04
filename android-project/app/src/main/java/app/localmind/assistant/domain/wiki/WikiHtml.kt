package app.localmind.assistant.domain.wiki

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode

/** A fact from an article's infobox: "Capital" and "Caracas". */
data class WikiFact(val label: String, val value: String)

/**
 * (1.99) An article made readable: its [title], the reader's text ([markdown]: headings,
 * paragraphs, lists and the infobox's facts first), its opening for a preview ([lead]) and its
 * section [headings] in order. Links inside the file are `wiki:` links, links out are https.
 */
data class WikiArticle(
    val title: String,
    val markdown: String,
    val lead: String,
    val facts: List<WikiFact>,
    val headings: List<String>
)

/**
 * Wikipedia's HTML (as Kiwix keeps it) to the reader's Markdown. Nothing in the page runs: it is
 * parsed as data, and scripts, styles, references, navigation boxes, edit links and pictures are
 * dropped. Sections that are only lists of sources (References, External links…) are left out.
 */
object WikiHtml {

    /** A section whose heading is one of these is only sources and links, in the languages the files come in. */
    private val SOURCE_SECTIONS: Set<String> = """
        references|notes|external links|further reading|bibliography|sources|citations|footnotes|notes and references|works cited|
        referencias|notas|enlaces externos|bibliografía|bibliografia|fuentes|véase también/referencias|
        einzelnachweise|weblinks|literatur|anmerkungen|quellen|
        notes et références|références|liens externes|bibliographie|
        note|collegamenti esterni|bibliografia|riferimenti|
        参考文献|外部链接|外部連結|注释|註釋|脚注|外部リンク|참고 문헌|외부 링크
    """.split('|').map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()

    private val DROP = listOf(
        "script", "style", "noscript", "template", "img", "figure", "audio", "video", "svg", "math", "sup.reference",
        ".mw-editsection", ".navbox", ".vertical-navbox", ".navbox-styles", ".metadata", ".ambox", ".mbox-small",
        ".noprint", ".reflist", ".references", ".mw-references-wrap", ".reference", ".thumb", ".gallery", ".hatnote",
        ".sistersitebox", ".portalbox", ".shortdescription", ".mw-empty-elt", "table.sidebar", ".infobox-image",
        ".mwe-math-fallback-image-inline", ".mwe-math-fallback-image-display", "link", "meta"
    ).joinToString(",")

    /** Characters a heading, paragraph or list item can hold before it is cut. */
    private const val MAX_BLOCK = 4_000
    private const val MAX_FACTS = 14
    private const val MAX_TABLE_ROWS = 30
    /** The reader's text at most: a very long article is cut at a section. */
    const val MAX_MARKDOWN = 400_000

    /** The article at [path] in its file, with links worked out from there. */
    fun article(html: String, path: String, fallbackTitle: String, maxFacts: Int = MAX_FACTS): WikiArticle {
        val doc = Jsoup.parse(html)
        val title = (doc.selectFirst("h1")?.text() ?: doc.title()).trim().ifBlank { fallbackTitle }.take(300)
        doc.select(DROP).remove()
        val box = doc.selectFirst(INFOBOX)
        val facts = box?.let { facts(it, maxFacts) }.orEmpty()
        box?.remove()
        val root = doc.selectFirst("#mw-content-text, main, article, body") ?: doc.body()
        val w = Writer(path)
        w.walk(root)
        val body = w.out.toString().trim()
        val lead = w.lead.ifBlank { root.selectFirst("p")?.text().orEmpty() }.trim().take(600)
        val md = buildString {
            if (facts.isNotEmpty()) {
                append("## At a glance\n\n")
                facts.forEach { f -> append("- **").append(md(f.label)).append("**: ").append(md(f.value)).append('\n') }
                append('\n')
            }
            append(body)
        }.let { if (it.length > MAX_MARKDOWN) it.take(MAX_MARKDOWN).substringBeforeLast("\n#") + "\n\n*The rest of this long article isn't shown.*" else it }
        return WikiArticle(title, md, lead, facts, w.headings)
    }

    /** An article's opening, for a link's preview: its first real paragraph, as plain text. */
    fun lead(html: String): String {
        val doc = Jsoup.parse(html)
        doc.select(DROP).remove()
        doc.select("table").remove()
        return doc.select("p").asSequence().map { it.text().trim() }.firstOrNull { it.length >= 40 }.orEmpty().take(600)
    }

    /** A search result's snippet (Kiwix marks the matched words in bold) as text and the bold stretches. */
    fun snippet(html: String): Pair<String, List<IntRange>> {
        val body = Jsoup.parseBodyFragment(html).body()
        val sb = StringBuilder()
        val bold = ArrayList<IntRange>()
        fun go(n: Node, inBold: Boolean) {
            when (n) {
                is TextNode -> {
                    val start = sb.length
                    sb.append(n.text())
                    if (inBold && sb.length > start) bold += start until sb.length
                }
                is Element -> n.childNodes().forEach { go(it, inBold || n.tagName() == "b" || n.tagName() == "strong") }
            }
        }
        body.childNodes().forEach { go(it, false) }
        // Whitespace becomes plain spaces (same length, so the bold stretches stay put), then the ends go.
        val raw = String(CharArray(sb.length) { i -> if (sb[i].isWhitespace()) ' ' else sb[i] })
        val from = raw.indexOfFirst { it != ' ' }.coerceAtLeast(0)
        val text = raw.trim()
        val shifted = bold.mapNotNull { r ->
            val a = (r.first - from).coerceAtLeast(0)
            val b = (r.last - from).coerceAtMost(text.length - 1)
            if (a <= b) a..b else null
        }
        return text to shifted
    }

    /** (2.0) Where a page keeps its infobox. */
    internal const val INFOBOX = "table.infobox, table.infobox_v2, table.infobox_v3, .infobox"

    /** (2.0) The page with the parts that are never text taken out (for a quick look at it). */
    internal fun cleaned(html: String): org.jsoup.nodes.Document = Jsoup.parse(html).also { it.select(DROP).remove() }

    /** The infobox's rows as facts (a sub-row's "• President" without its bullet), at most [max]. */
    internal fun facts(box: Element, max: Int = MAX_FACTS): List<WikiFact> =
        box.select("tr").mapNotNull { tr ->
            val th = tr.selectFirst("th") ?: return@mapNotNull null
            val td = tr.selectFirst("td") ?: return@mapNotNull null
            val label = th.text().trim().trimStart('•', '·', '-', ' ', '\u00a0').trim().trimEnd(':')
            val value = td.text().replace(Regex("\\s+"), " ").trim()
            if (label.isEmpty() || value.isEmpty() || label.length > 60) null
            else WikiFact(label.take(60), value.take(160))
        }.distinctBy { it.label.lowercase() }.take(max)

    /** Text as it is safe to put in the reader's Markdown: no brackets that would start a link, one line. */
    private fun md(s: String): String = s.replace('[', '(').replace(']', ')').replace(Regex("\\s+"), " ").trim()

    /** Walks the page in order, writing Markdown, and skipping sections of sources. */
    private class Writer(val path: String) {
        val out = StringBuilder()
        val headings = ArrayList<String>()
        var lead = ""
        /** Inside a section of sources down to this heading level (0 when not). */
        private var skipUntil = 0

        fun walk(e: Element) {
            for (child in e.children()) block(child)
        }

        private fun block(e: Element) {
            val tag = e.tagName().lowercase()
            val level = when (tag) { "h2" -> 2; "h3" -> 3; "h4" -> 4; "h5", "h6" -> 5; else -> 0 }
            if (level > 0) {
                val text = e.text().trim()
                // A heading of the same or a higher rank ends a skipped section; a deeper one is part of it.
                if (skipUntil > 0) { if (level <= skipUntil) skipUntil = 0 else return }
                if (text.isEmpty()) return
                if (text.lowercase() in SOURCE_SECTIONS) { skipUntil = level; return }
                headings += text.take(200)
                out.append("#".repeat(level)).append(' ').append(md(text).take(200)).append("\n\n")
                return
            }
            if (skipUntil > 0) {
                // A heading inside this element may end the skipped section.
                if (e.select("h2, h3, h4, h5, h6").isNotEmpty()) walk(e)
                return
            }
            when (tag) {
                "h1" -> Unit
                "p" -> {
                    val t = textOf(e).trim()
                    if (t.isNotEmpty()) {
                        if (lead.isEmpty() && e.text().length >= 40) lead = e.text().trim()
                        out.append(t.take(MAX_BLOCK)).append("\n\n")
                    }
                }
                "ul", "ol" -> list(e, ordered = tag == "ol")
                "dl" -> e.children().forEach { d ->
                    val t = textOf(d).trim()
                    if (t.isNotEmpty()) out.append(if (d.tagName() == "dt") "**${t.take(200)}**" else t.take(MAX_BLOCK)).append("\n\n")
                }
                "blockquote" -> {
                    val t = textOf(e).trim()
                    if (t.isNotEmpty()) out.append("> ").append(t.take(MAX_BLOCK)).append("\n\n")
                }
                "table" -> table(e)
                "pre" -> out.append("```\n").append(e.wholeText().trimEnd().take(MAX_BLOCK)).append("\n```\n\n")
                else -> if (e.children().isNotEmpty()) walk(e) else {
                    // A bare div or span of text (some pages write paragraphs so).
                    val t = textOf(e).trim()
                    if (t.length >= 2 && tag in setOf("div", "section", "span")) out.append(t.take(MAX_BLOCK)).append("\n\n")
                }
            }
        }

        private fun list(e: Element, ordered: Boolean) {
            var n = 0
            for (li in e.children()) {
                if (li.tagName() != "li") continue
                // A nested list joins its item's line.
                val nested = li.select("> ul, > ol")
                val sub = nested.flatMap { it.children() }.map { textOf(it).trim() }.filter { it.isNotEmpty() }
                nested.remove()
                val t = textOf(li).trim()
                if (t.isEmpty() && sub.isEmpty()) continue
                n++
                val line = listOf(t).plus(sub).filter { it.isNotEmpty() }.joinToString(" · ")
                out.append(if (ordered) "$n. " else "- ").append(line.take(MAX_BLOCK)).append('\n')
            }
            if (n > 0) out.append('\n')
        }

        private fun table(e: Element) {
            val rows = e.select("tr")
            if (rows.isEmpty()) return
            var shown = 0
            for (tr in rows) {
                val cells = tr.select("> th, > td").map { textOf(it).trim() }.filter { it.isNotEmpty() }
                if (cells.isEmpty()) continue
                if (shown == MAX_TABLE_ROWS) {
                    out.append("- *${rows.size - shown} more rows aren't shown.*\n")
                    break
                }
                out.append("- ").append(cells.joinToString(" · ").take(MAX_BLOCK)).append('\n')
                shown++
            }
            if (shown > 0) out.append('\n')
        }

        /** An element's text with its links and bold, as one line. */
        fun textOf(e: Element): String {
            val sb = StringBuilder()
            fun go(n: Node) {
                when (n) {
                    is TextNode -> sb.append(n.text())
                    is Element -> when (n.tagName().lowercase()) {
                        "br" -> sb.append(' ')
                        "a" -> {
                            val label = md(n.text())
                            val to = WikiPaths.link(path, n.attr("href"))
                            if (label.isEmpty()) Unit
                            else if (to == null) sb.append(label)
                            else sb.append('[').append(label.take(300)).append("](").append(to).append(')')
                        }
                        "b", "strong" -> {
                            val t = n.text().trim()
                            if (t.isNotEmpty() && !t.contains('*')) sb.append("**").append(md(t)).append("**") else sb.append(n.text())
                        }
                        else -> n.childNodes().forEach(::go)
                    }
                }
            }
            e.childNodes().forEach(::go)
            return sb.toString().replace(Regex("\\s+"), " ")
        }
    }
}
