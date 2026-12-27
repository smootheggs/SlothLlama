package app.localmind.assistant.domain.write

import kotlinx.serialization.Serializable

/**
 * (2.78) Compile: how a project becomes a Word file, an EPUB or a PDF. Kept with the project
 * (its file), so a book compiles the same way next time.
 */
@Serializable
data class CompileSettings(
    val titlePage: Boolean = true,
    /** The title on the title page and in the file's details; blank for the project's own. */
    val title: String = "",
    val author: String = "",
    /** "serif" or "sans", or (2.80) one of Write's fonts by name ([WriteFont]). */
    val font: String = SERIF,
    /** "A5", "A4" or "LETTER", for the PDF and the Word file's page. */
    val page: String = "A5",
    /** Each folder at the top of the Draft starts a new page (a new chapter in an EPUB). */
    val newPagePerFolder: Boolean = true,
    val headings: Boolean = true,
    val separator: Boolean = true
) {
    companion object {
        const val SERIF = "serif"
        const val SANS = "sans"
        const val MAX_NAME = 200
    }
}

/** A run of text with its emphasis. */
data class Run(val text: String, val bold: Boolean = false, val italic: Boolean = false, val code: Boolean = false)

/** A block of a book: what every format knows how to write. */
sealed interface Block {
    data class Heading(val level: Int, val runs: List<Run>) : Block
    data class Para(val runs: List<Run>) : Block
    data class Quote(val runs: List<Run>) : Block
    /** A list item: [mark] is its bullet ("•") or its own number ("3."), [depth] its indent (0 at the left). */
    data class Item(val mark: String, val depth: Int, val runs: List<Run>) : Block
    data object Separator : Block
    data object PageBreak : Block
}

data class Book(
    val title: String,
    val author: String,
    val titlePage: Boolean,
    val blocks: List<Block>,
    val serif: Boolean = true,
    val page: String = "A5",
    /** (2.80) One of Write's fonts, or null for the plain serif or sans. */
    val face: WriteFont? = null
) {
    val words: Int get() = blocks.sumOf { b -> runsOf(b).sumOf { Words.count(it.text) } }

    companion object {
        fun runsOf(b: Block): List<Run> = when (b) {
            is Block.Heading -> b.runs
            is Block.Para -> b.runs
            is Block.Quote -> b.runs
            is Block.Item -> b.runs
            Block.Separator, Block.PageBreak -> emptyList()
        }
    }
}

object Books {
    const val MAX_HEADING = 6

    fun clean(s: CompileSettings): CompileSettings = s.copy(
        title = Binder.cleanTitle(s.title),
        author = s.author.filter { !it.isISOControl() }.trim().take(CompileSettings.MAX_NAME),
        font = when {
            s.font == CompileSettings.SANS -> CompileSettings.SANS
            WriteFont.entries.any { it.name == s.font } -> s.font
            else -> CompileSettings.SERIF
        },
        page = s.page.takeIf { it in PAGES } ?: "A5"
    )

    val PAGES = listOf("A5", "A4", "LETTER")

    /** The Draft as a book: in the binder's order, [text] giving each document's Markdown. */
    fun fromDraft(p: Project, s: CompileSettings, text: (String) -> String): Book {
        val c = clean(s)
        val blocks = ArrayList<Block>()
        var afterDocument = false
        fun walk(n: BinderNode, depth: Int, top: Boolean) {
            if (top && n.isFolder && c.newPagePerFolder && blocks.isNotEmpty()) {
                if (blocks.lastOrNull() != Block.PageBreak) blocks += Block.PageBreak
                afterDocument = false
            } else if (c.separator && afterDocument) {
                blocks += Block.Separator
                afterDocument = false
            }
            if (c.headings && n.title.isNotBlank()) blocks += Block.Heading(depth.coerceIn(1, MAX_HEADING), listOf(Run(n.title.trim())))
            if (n.isDocument) {
                blocks += blocksOf(text(n.id), if (c.headings) depth else 0)
                afterDocument = true
            }
            n.children.forEach { walk(it, depth + 1, false) }
        }
        p.draft.children.forEach { walk(it, 1, true) }
        return Book(c.title.ifEmpty { p.title }, c.author, c.titlePage, trim(blocks), serifOf(c), c.page, faceOf(c))
    }

    /** One document as a book. */
    fun fromDocument(title: String, markdown: String, s: CompileSettings): Book {
        val c = clean(s)
        val blocks = ArrayList<Block>()
        if (c.headings && title.isNotBlank()) blocks += Block.Heading(1, listOf(Run(title.trim())))
        blocks += blocksOf(markdown, if (c.headings) 1 else 0)
        return Book(c.title.ifEmpty { title }, c.author, c.titlePage, trim(blocks), serifOf(c), c.page, faceOf(c))
    }

    private fun faceOf(c: CompileSettings): WriteFont? = WriteFont.entries.firstOrNull { it.name == c.font }

    private fun serifOf(c: CompileSettings): Boolean = faceOf(c)?.serif ?: (c.font != CompileSettings.SANS)

    /** No page break or separator at the very start or end, and never two together. */
    private fun trim(blocks: List<Block>): List<Block> {
        val out = ArrayList<Block>()
        for (b in blocks) {
            val spacer = b == Block.PageBreak || b == Block.Separator
            if (spacer && (out.isEmpty() || out.last() == Block.PageBreak || out.last() == Block.Separator)) continue
            out += b
        }
        while (out.lastOrNull() == Block.PageBreak || out.lastOrNull() == Block.Separator) out.removeAt(out.lastIndex)
        return out
    }

    private val ORDERED = Regex("^\\d{1,3}[.)]$")

    /**
     * A document's Markdown as blocks, a line each (as the editor shows it): its headings sit
     * [shift] levels below the binder's titles.
     */
    fun blocksOf(markdown: String, shift: Int): List<Block> {
        val text = markdown.replace("\r\n", "\n")
        val spans = Markup.spans(text)
        val out = ArrayList<Block>()
        var start = 0
        while (start <= text.length) {
            val end = text.indexOf('\n', start).let { if (it < 0) text.length else it }
            if (end > start) lineBlock(text, start, end, spans)?.let { b ->
                out += if (b is Block.Heading) b.copy(level = (b.level + shift).coerceIn(1, MAX_HEADING)) else b
            }
            start = end + 1
        }
        return out
    }

    private fun lineBlock(text: String, from: Int, to: Int, all: List<Markup.Span>): Block? {
        val line = text.substring(from, to)
        if (line.isBlank()) return null
        val spans = all.filter { it.start >= from && it.end <= to && it.end > it.start }
        val heading = spans.firstOrNull { it.kind == Markup.Kind.H1 || it.kind == Markup.Kind.H2 || it.kind == Markup.Kind.H3 }
        val quote = spans.any { it.kind == Markup.Kind.QUOTE }
        val list = spans.firstOrNull { it.kind == Markup.Kind.LIST }
        val runs = runs(text, from, to, spans)
        if (runs.isEmpty() || runs.all { it.text.isBlank() }) return null
        return when {
            heading != null -> Block.Heading(
                when (heading.kind) { Markup.Kind.H1 -> 1; Markup.Kind.H2 -> 2; else -> 3 },
                runs
            )
            quote -> Block.Quote(runs)
            list != null -> {
                val raw = text.substring(list.start, list.end).trim()
                val indent = list.start - from
                Block.Item(if (ORDERED.matches(raw)) raw else "•", (indent / 2).coerceIn(0, 6), runs)
            }
            else -> Block.Para(runs)
        }
    }

    /** The line's text without its marks, in runs of the same emphasis. */
    private fun runs(text: String, from: Int, to: Int, spans: List<Markup.Span>): List<Run> {
        val n = to - from
        val drop = BooleanArray(n)
        val bold = BooleanArray(n)
        val italic = BooleanArray(n)
        val code = BooleanArray(n)
        for (s in spans) {
            val a = s.start - from
            val b = s.end - from
            for (i in a until b) when (s.kind) {
                Markup.Kind.MARK, Markup.Kind.LIST -> drop[i] = true
                Markup.Kind.BOLD -> bold[i] = true
                Markup.Kind.ITALIC -> italic[i] = true
                Markup.Kind.CODE -> code[i] = true
                else -> Unit
            }
        }
        val out = ArrayList<Run>()
        val sb = StringBuilder()
        var cur: Run? = null
        fun flush() {
            val c = cur ?: return
            if (sb.isNotEmpty()) out += c.copy(text = sb.toString())
            sb.setLength(0)
        }
        for (i in 0 until n) {
            if (drop[i]) continue
            val style = Run("", bold[i], italic[i], code[i])
            if (cur == null || cur.bold != style.bold || cur.italic != style.italic || cur.code != style.code) {
                flush()
                cur = style
            }
            sb.append(text[from + i])
        }
        flush()
        // Leading spaces left by a dropped mark go.
        if (out.isNotEmpty()) out[0] = out[0].copy(text = out[0].text.trimStart())
        return out.filter { it.text.isNotEmpty() }
    }
}

/** (2.78) Text made safe for XML 1.0: only characters it allows (lone surrogates gone), and & < > " ' escaped. */
object Xml {
    fun text(s: String): String {
        val b = StringBuilder(s.length + 16)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                Character.isHighSurrogate(c) && i + 1 < s.length && Character.isLowSurrogate(s[i + 1]) -> { b.append(c).append(s[i + 1]); i++ }
                Character.isSurrogate(c) -> Unit
                c == '&' -> b.append("&amp;")
                c == '<' -> b.append("&lt;")
                c == '>' -> b.append("&gt;")
                c == '"' -> b.append("&quot;")
                c == '\'' -> b.append("&apos;")
                c == '\t' || c == '\n' || c == '\r' -> b.append(c)
                c < ' ' || c == '\uFFFE' || c == '\uFFFF' -> Unit
                else -> b.append(c)
            }
            i++
        }
        return b.toString()
    }
}
