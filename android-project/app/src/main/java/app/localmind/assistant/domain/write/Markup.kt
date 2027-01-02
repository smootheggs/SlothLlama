package app.localmind.assistant.domain.write

/**
 * (2.74) The few marks Writing's documents use, all plain Markdown: "# " to "### " for headings,
 * "> " for a quote, "- " or "* " (or "1. ") for a list, *italics*, **bold** and `code`. The editor
 * styles them as you type and greys the marks, so the text stays plain and portable.
 */
object Markup {
    enum class Kind { H1, H2, H3, QUOTE, LIST, BOLD, ITALIC, CODE, MARK }

    data class Span(val start: Int, val end: Int, val kind: Kind)

    private val LIST = Regex("^(\\s*)([-*+]|\\d{1,3}[.)])\\s")
    private val HEADING = Regex("^(#{1,3})\\s")

    /** Spans for [text], line by line (styles never run across a line break). */
    fun spans(text: String): List<Span> {
        val out = ArrayList<Span>()
        var lineStart = 0
        while (lineStart <= text.length) {
            val nl = text.indexOf('\n', lineStart).let { if (it < 0) text.length else it }
            line(text, lineStart, nl, out)
            lineStart = nl + 1
        }
        return out
    }

    private fun line(text: String, from: Int, to: Int, out: MutableList<Span>) {
        if (from >= to) return
        val line = text.substring(from, to)
        var body = from
        HEADING.find(line)?.let { m ->
            val level = m.groupValues[1].length
            out += Span(from, from + m.value.length, Kind.MARK)
            out += Span(from + m.value.length, to, if (level == 1) Kind.H1 else if (level == 2) Kind.H2 else Kind.H3)
            body = from + m.value.length
        }
        if (body == from && line.startsWith("> ")) {
            out += Span(from, from + 2, Kind.MARK)
            out += Span(from + 2, to, Kind.QUOTE)
            body = from + 2
        }
        if (body == from) LIST.find(line)?.let { m ->
            val markStart = from + m.groupValues[1].length
            out += Span(markStart, from + m.value.length, Kind.LIST)
            body = from + m.value.length
        }
        inlineSpans(text, body, to, out)
    }

    /** `code`, **bold** and *italic* (or _italic_), in that order of strength, within one line. */
    private fun inlineSpans(text: String, from: Int, to: Int, out: MutableList<Span>) {
        var i = from
        while (i < to) {
            val c = text[i]
            when {
                c == '`' -> {
                    val close = text.indexOf('`', i + 1).takeIf { it in (i + 2) until to }
                    if (close != null) {
                        out += Span(i, i + 1, Kind.MARK); out += Span(i + 1, close, Kind.CODE); out += Span(close, close + 1, Kind.MARK)
                        i = close + 1; continue
                    }
                }
                c == '*' && i + 1 < to && text[i + 1] == '*' -> {
                    val close = text.indexOf("**", i + 2).takeIf { it in (i + 3) until to - 1 }
                    if (close != null && !text[i + 2].isWhitespace() && !text[close - 1].isWhitespace()) {
                        out += Span(i, i + 2, Kind.MARK); out += Span(i + 2, close, Kind.BOLD); out += Span(close, close + 2, Kind.MARK)
                        inlineSpans(text, i + 2, close, out)
                        i = close + 2; continue
                    }
                }
                (c == '*' || c == '_') && opensEmphasis(text, i, from) -> {
                    val close = closeOf(text, c, i + 1, to)
                    if (close != null) {
                        out += Span(i, i + 1, Kind.MARK); out += Span(i + 1, close, Kind.ITALIC); out += Span(close, close + 1, Kind.MARK)
                        i = close + 1; continue
                    }
                }
            }
            i++
        }
    }

    /** An emphasis mark opens when the next character isn't a space and (for _) it starts a word. */
    private fun opensEmphasis(text: String, i: Int, from: Int): Boolean {
        val next = text.getOrNull(i + 1) ?: return false
        if (next.isWhitespace() || next == text[i]) return false
        if (text[i] == '_' && i > from && text[i - 1].isLetterOrDigit()) return false
        return true
    }

    private fun closeOf(text: String, mark: Char, from: Int, to: Int): Int? {
        var k = from + 1
        while (k < to) {
            if (text[k] == mark && !text[k - 1].isWhitespace() && (k + 1 >= to || text[k + 1] != mark)) {
                if (mark == '_' && k + 1 < to && text[k + 1].isLetterOrDigit()) { k++; continue }
                return k
            }
            k++
        }
        return null
    }

    /** (3.0.5) [text] without the marks that style it, for a preview: "## Plan" is "Plan". Lists keep their dashes. */
    fun plain(text: String): String {
        val marks = spans(text).filter { it.kind == Kind.MARK }.sortedBy { it.start }
        if (marks.isEmpty()) return text
        val out = StringBuilder(text.length)
        var at = 0
        for (m in marks) {
            if (m.start > at) out.append(text, at, m.start)
            at = maxOf(at, m.end)
        }
        return out.append(text, at, text.length).toString()
    }

    // --- edits the format bar makes ---------------------------------------------------------------

    /** Text and the selection (start until end). */
    data class Edit(val text: String, val start: Int, val end: Int = start)

    /** [mark] around the selection (or at the cursor, the cursor between); again, it comes off. */
    fun wrap(e: Edit, mark: String): Edit {
        val s = minOf(e.start, e.end).coerceIn(0, e.text.length)
        val t = maxOf(e.start, e.end).coerceIn(0, e.text.length)
        val before = e.text.substring(0, s)
        val after = e.text.substring(t)
        if (before.endsWith(mark) && after.startsWith(mark)) {
            return Edit(before.dropLast(mark.length) + e.text.substring(s, t) + after.drop(mark.length), s - mark.length, t - mark.length)
        }
        return Edit(before + mark + e.text.substring(s, t) + mark + after, s + mark.length, t + mark.length)
    }

    /**
     * The selected lines start with [prefix] ("# ", "> ", "- "): added, or taken off when every one
     * has it already. A heading replaces another heading's level.
     */
    fun linePrefix(e: Edit, prefix: String): Edit {
        val s = minOf(e.start, e.end).coerceIn(0, e.text.length)
        val t = maxOf(e.start, e.end).coerceIn(0, e.text.length)
        val from = e.text.lastIndexOf('\n', s - 1) + 1
        val to = e.text.indexOf('\n', t).let { if (it < 0) e.text.length else it }
        val lines = e.text.substring(from, to).split('\n')
        val heading = prefix.startsWith("#")
        val all = lines.all { it.startsWith(prefix) }
        val changed = lines.map { l ->
            val bare = if (heading) l.replace(HEADING, "") else l
            when {
                all -> l.removePrefix(prefix)
                heading -> prefix + bare
                else -> prefix + l
            }
        }
        val block = changed.joinToString("\n")
        val text = e.text.substring(0, from) + block + e.text.substring(to)
        val shift = block.length - (to - from)
        return if (s == t) Edit(text, (s + (changed.first().length - lines.first().length)).coerceIn(from, from + block.length))
        else Edit(text, from, (t + shift).coerceIn(from, text.length))
    }

    /**
     * Enter in a list: the next line starts with the same mark ("2." after "1."); Enter on an empty
     * list line ends the list. Null when it's an ordinary Enter.
     */
    fun newline(e: Edit): Edit? {
        val s = minOf(e.start, e.end)
        if (s != maxOf(e.start, e.end)) return null
        val from = e.text.lastIndexOf('\n', s - 1) + 1
        val line = e.text.substring(from, s)
        val m = LIST.find(line) ?: (if (line.startsWith("> ")) Regex("^> ").find(line) else null) ?: return null
        if (line.length == m.value.length) {
            // An empty item: the mark goes, and the list ends.
            return Edit(e.text.substring(0, from) + e.text.substring(s), from)
        }
        val mark = m.value.trimStart()
        val number = mark.takeWhile { it.isDigit() }.toIntOrNull()
        val next = if (number != null) m.value.replace("$number", "${number + 1}") else m.value
        val text = e.text.substring(0, s) + "\n" + next + e.text.substring(s)
        return Edit(text, s + 1 + next.length)
    }
}

/** (2.74) Counting words: runs of letters or digits (with ' and - inside a word); each Chinese or Japanese character counts as one (Korean, written with spaces, counts by word). */
object Words {
    fun count(text: String): Int {
        var n = 0
        var inWord = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                isCjk(c) -> { n++; inWord = false }
                c.isLetterOrDigit() -> { if (!inWord) n++; inWord = true }
                (c == '\'' || c == '’' || c == '-') && inWord && text.getOrNull(i + 1)?.isLetterOrDigit() == true -> Unit
                else -> inWord = false
            }
            i++
        }
        return n
    }

    private fun isCjk(c: Char): Boolean {
        val b = Character.UnicodeBlock.of(c)
        return b == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS || b == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_A ||
            b == Character.UnicodeBlock.HIRAGANA || b == Character.UnicodeBlock.KATAKANA
    }
}
