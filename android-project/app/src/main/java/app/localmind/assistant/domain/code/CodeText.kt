package app.localmind.assistant.domain.code

/**
 * (2.70) The code editor's plain parts, kept apart from Compose so they can be tested: the spans
 * that colour Python, the edits the symbol row and the Enter key make, and the undo history.
 */
object CodeText {
    enum class Kind { KEYWORD, BUILTIN, STRING, COMMENT, NUMBER, DECORATOR, NAME }

    /** [start] until [end] (exclusive) is a [kind]. */
    data class Span(val start: Int, val end: Int, val kind: Kind)

    private val KEYWORDS = setOf(
        "False", "None", "True", "and", "as", "assert", "async", "await", "break", "class", "continue", "def", "del",
        "elif", "else", "except", "finally", "for", "from", "global", "if", "import", "in", "is", "lambda", "nonlocal",
        "not", "or", "pass", "raise", "return", "try", "while", "with", "yield", "match", "case"
    )
    private val BUILTINS = setOf(
        "abs", "all", "any", "bool", "dict", "enumerate", "filter", "float", "int", "isinstance", "len", "list", "map",
        "max", "min", "print", "range", "repr", "reversed", "round", "set", "sorted", "str", "sum", "tuple", "type", "zip",
        "self", "ValueError", "TypeError", "KeyError", "IndexError", "Exception", "super", "object"
    )

    /**
     * Python's tokens, coloured simply and fast (one pass, no parser): strings (with their
     * prefixes and triple quotes), comments, numbers, keywords, the commonest built-ins,
     * decorators, and the name after def or class. Text it can't place is left plain.
     */
    fun python(text: String): List<Span> {
        val out = ArrayList<Span>()
        var i = 0
        var afterDef = false
        val n = text.length
        while (i < n) {
            val c = text[i]
            when {
                c == '#' -> {
                    val end = text.indexOf('\n', i).let { if (it < 0) n else it }
                    out += Span(i, end, Kind.COMMENT); i = end
                }
                c == '"' || c == '\'' || (c.isLetter() && stringPrefix(text, i) > 0) -> {
                    val start = i
                    i += stringPrefix(text, i)  // a quote follows a prefix: stringPrefix checks
                    val q = text[i]
                    val triple = i + 2 < n && text[i + 1] == q && text[i + 2] == q
                    i += if (triple) 3 else 1
                    while (i < n) {
                        if (text[i] == '\\') { i += 2; continue }
                        if (!triple && text[i] == '\n') break
                        if (text[i] == q && (!triple || (i + 2 < n && text[i + 1] == q && text[i + 2] == q))) { i += if (triple) 3 else 1; break }
                        i++
                    }
                    out += Span(start, minOf(i, n), Kind.STRING)
                }
                c.isDigit() || (c == '.' && i + 1 < n && text[i + 1].isDigit()) -> {
                    val start = i
                    while (i < n && (text[i].isLetterOrDigit() || text[i] == '.' || text[i] == '_')) i++
                    out += Span(start, i, Kind.NUMBER)
                }
                c == '@' && (i == 0 || text[i - 1] == '\n' || text[i - 1] == ' ') -> {
                    val start = i++
                    while (i < n && (text[i].isLetterOrDigit() || text[i] == '_' || text[i] == '.')) i++
                    out += Span(start, i, Kind.DECORATOR)
                }
                c.isLetter() || c == '_' -> { val (next, def) = word(text, i, out, afterDef); i = next; afterDef = def }
                else -> { if (!c.isWhitespace()) afterDef = false; i++ }
            }
        }
        return out
    }

    private fun word(text: String, at: Int, out: MutableList<Span>, afterDef: Boolean): Pair<Int, Boolean> {
        var i = at
        while (i < text.length && (text[i].isLetterOrDigit() || text[i] == '_')) i++
        val w = text.substring(at, i)
        when {
            afterDef -> out += Span(at, i, Kind.NAME)
            w in KEYWORDS -> out += Span(at, i, Kind.KEYWORD)
            w in BUILTINS -> out += Span(at, i, Kind.BUILTIN)
        }
        return i to (w == "def" || w == "class")
    }

    /** How many letters of a string prefix (f, r, b, rb, fr…) start at [i], if a quote follows them; else 0. */
    private fun stringPrefix(text: String, i: Int): Int {
        if (i > 0 && (text[i - 1].isLetterOrDigit() || text[i - 1] == '_')) return 0
        for (len in 2 downTo 1) {
            if (i + len < text.length && text.substring(i, i + len).lowercase() in PREFIXES && (text[i + len] == '"' || text[i + len] == '\'')) return len
        }
        return 0
    }

    private val PREFIXES = setOf("f", "r", "b", "u", "rb", "br", "fr", "rf")

    // --- edits -----------------------------------------------------------------------------------

    /** Text and where the cursor (or selection) is. */
    data class Edit(val text: String, val start: Int, val end: Int = start)

    const val INDENT = "    "

    /** [insert] in place of the selection, the cursor after it. */
    fun insert(e: Edit, insert: String): Edit {
        val s = minOf(e.start, e.end).coerceIn(0, e.text.length)
        val t = maxOf(e.start, e.end).coerceIn(0, e.text.length)
        val text = e.text.substring(0, s) + insert + e.text.substring(t)
        return Edit(text, s + insert.length)
    }

    /** A pair ("()", "[]", "{}", quotes) around the selection, or with the cursor between them. */
    fun pair(e: Edit, open: String, close: String): Edit {
        val s = minOf(e.start, e.end)
        val t = maxOf(e.start, e.end)
        val inner = e.text.substring(s, t)
        val text = e.text.substring(0, s) + open + inner + close + e.text.substring(t)
        return if (inner.isEmpty()) Edit(text, s + open.length) else Edit(text, s + open.length, s + open.length + inner.length)
    }

    /**
     * Enter: a new line indented like this one, one level deeper after a ':' (a block opens),
     * one level shallower after return, pass, break, continue or raise.
     */
    fun newline(e: Edit): Edit {
        val s = minOf(e.start, e.end)
        val lineStart = e.text.lastIndexOf('\n', s - 1) + 1
        val line = e.text.substring(lineStart, s)
        var indent = line.takeWhile { it == ' ' }
        val code = line.substringBefore('#').trimEnd()
        val first = code.trim().substringBefore(' ')
        when {
            code.endsWith(":") -> indent += INDENT
            first in setOf("return", "pass", "break", "continue", "raise") -> indent = indent.dropLast(INDENT.length.coerceAtMost(indent.length))
        }
        return insert(e, "\n" + indent)
    }

    /** Tab: four spaces at the cursor, or each selected line indented. Shift-tab ([out]) takes them back. */
    fun indent(e: Edit, out: Boolean = false): Edit {
        val s = minOf(e.start, e.end)
        val t = maxOf(e.start, e.end)
        if (s == t && !out) return insert(e, INDENT)
        val from = e.text.lastIndexOf('\n', s - 1) + 1
        val lines = e.text.substring(from, t).split('\n')
        val changed = lines.map { l -> if (out) l.removePrefix(l.take(INDENT.length).takeWhile { it == ' ' }) else INDENT + l }
        val block = changed.joinToString("\n")
        val text = e.text.substring(0, from) + block + e.text.substring(t)
        return if (s == t) Edit(text, (s + (block.length - (t - from))).coerceAtLeast(from)) else Edit(text, from, from + block.length)
    }

    // --- undo --------------------------------------------------------------------------------------

    /**
     * Undo and redo for the editor: each change keeps the text before it; typing within a moment
     * of the last change joins it (a word is one step, not a letter). At most [MAX] steps.
     */
    class History(private val now: () -> Long = System::currentTimeMillis) {
        private val undos = ArrayDeque<Edit>()
        private val redos = ArrayDeque<Edit>()
        private var lastAt = 0L
        private var lastWasTyping = false

        val canUndo: Boolean get() = undos.isNotEmpty()
        val canRedo: Boolean get() = redos.isNotEmpty()

        /** [before] is about to become something else; [typing] when it's a letter or two typed. */
        fun record(before: Edit, typing: Boolean) {
            val t = now()
            val join = typing && lastWasTyping && t - lastAt < JOIN_MS && undos.isNotEmpty()
            if (!join) {
                undos.addLast(before)
                if (undos.size > MAX) undos.removeFirst()
            }
            redos.clear()
            lastAt = t
            lastWasTyping = typing
        }

        fun undo(current: Edit): Edit? {
            val e = undos.removeLastOrNull() ?: return null
            redos.addLast(current)
            lastWasTyping = false
            return e
        }

        fun redo(current: Edit): Edit? {
            val e = redos.removeLastOrNull() ?: return null
            undos.addLast(current)
            lastWasTyping = false
            return e
        }

        companion object {
            const val MAX = 200
            const val JOIN_MS = 1200L
        }
    }
}
