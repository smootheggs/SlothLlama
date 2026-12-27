package app.localmind.assistant.domain.write

/**
 * (2.75) Export: the Draft (in the binder's order) or one document, as Markdown or plain text.
 * [headings]: folder and document titles become headings (by depth, "#" for the Draft's own
 * items). [separator]: a blank line and ✻ between documents. [stripMarks], plain text only: the
 * marks left out (# and > and the * around emphasis), lists kept with a bullet.
 */
object Compile {
    data class Options(
        val plain: Boolean = false,
        val headings: Boolean = true,
        val separator: Boolean = true,
        val stripMarks: Boolean = false
    )

    const val SEPARATOR = "✻"

    /** The Draft as one text; [text] gives each document's Markdown. */
    fun draft(p: Project, o: Options, text: (String) -> String): String {
        val parts = ArrayList<String>()
        // A separator goes in after a document, before whatever comes next (a folder or another document).
        var afterDocument = false
        fun walk(n: BinderNode, depth: Int) {
            if (o.separator && afterDocument) { parts += SEPARATOR; afterDocument = false }
            if (o.headings) heading(n.title, depth, o)?.let { parts += it }
            if (n.isDocument) {
                body(text(n.id), o).takeIf { it.isNotBlank() }?.let { parts += it }
                afterDocument = true
            }
            n.children.forEach { walk(it, depth + 1) }
        }
        p.draft.children.forEach { walk(it, 1) }
        return parts.joinToString("\n\n").trimEnd() + "\n"
    }

    /** One document, its title on top when [Options.headings]. */
    fun document(title: String, markdown: String, o: Options): String {
        val parts = listOfNotNull(if (o.headings) heading(title, 1, o) else null, body(markdown, o).takeIf { it.isNotBlank() })
        return parts.joinToString("\n\n").trimEnd() + "\n"
    }

    private fun heading(title: String, depth: Int, o: Options): String? {
        val t = title.trim().takeIf { it.isNotEmpty() } ?: return null
        return if (o.plain) t else "#".repeat(depth.coerceIn(1, 6)) + " " + t
    }

    private fun body(markdown: String, o: Options): String {
        val t = markdown.replace("\r\n", "\n").trim('\n')
        return if (o.plain && o.stripMarks) strip(t) else t
    }

    /** [markdown] without its marks: what's left reads as plain prose. */
    fun strip(markdown: String): String {
        val spans = Markup.spans(markdown)
        val drop = BooleanArray(markdown.length)
        val bullets = HashSet<Int>()
        for (s in spans) {
            when (s.kind) {
                Markup.Kind.MARK -> for (i in s.start until s.end) drop[i] = true
                Markup.Kind.LIST -> {
                    val c = markdown[s.start]
                    if (c == '-' || c == '*' || c == '+') bullets += s.start
                }
                else -> {}
            }
        }
        val b = StringBuilder(markdown.length)
        for (i in markdown.indices) {
            when {
                i in bullets -> b.append('•')
                !drop[i] -> b.append(markdown[i])
            }
        }
        return b.toString()
    }

    /** A file name from [title]: letters, digits, spaces and a few marks; never empty or a path. */
    fun fileName(title: String, plain: Boolean): String {
        val base = title.map { c -> if (c.isLetterOrDigit() || c in " -_.,()'") c else ' ' }.joinToString("")
            .replace("..", ".").trim(' ', '.').replace(Regex(" {2,}"), " ").take(80).ifEmpty { "Writing" }
        return base + if (plain) ".txt" else ".md"
    }
}
