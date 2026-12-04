package app.localmind.assistant.domain.wiki

/** (1.98) Paths, worked out as text so a prefix test can't be fooled by "..", "//" or a lookalike name. */
object WikiPaths {

    /** Whether [path] is a file inside [dir] (not the folder itself, not outside it by "..", not a lookalike name). */
    fun inside(dir: String, path: String): Boolean {
        val d = clean(dir).trimEnd('/')
        val p = clean(path)
        return d.length > 1 && p.startsWith("$d/") && p.length > d.length + 1
    }

    /** [path] with "." and ".." worked out and doubled slashes made single. */
    fun clean(path: String): String {
        val parts = ArrayList<String>()
        for (s in path.split('/')) when (s) {
            "", "." -> Unit
            ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex)
            else -> parts += s
        }
        return "/" + parts.joinToString("/")
    }

    private val SCHEME = Regex("^[a-z][a-z0-9+.-]*:")

    /**
     * (1.99) Where a link in the article at [base] goes: `wiki:<path>` for another entry in the same
     * file, the address itself for a web page (https or http), or null for anything else (a place
     * in the same page, mail, scripts, data). Paths are kept with spaces and brackets escaped, so
     * the reader's Markdown can hold them.
     */
    fun link(base: String, href: String): String? {
        val h = href.trim()
        if (h.isEmpty() || h.startsWith("#") || h.length > 2_000) return null
        val lower = h.lowercase()
        if (lower.startsWith("https://") || lower.startsWith("http://")) return escape(h)
        if (lower.startsWith("//")) return escape("https:$h")
        if (SCHEME.containsMatchIn(lower)) return null
        val bare = h.substringBefore('#').substringBefore('?')
        if (bare.isEmpty()) return null
        val dir = base.substringBeforeLast('/', "")
        val joined = clean(if (bare.startsWith("/")) bare else "/$dir/$bare").removePrefix("/")
        val path = decode(joined)
        if (path.isEmpty() || path.any { it.isISOControl() }) return null
        return "wiki:" + escape(path)
    }

    /** The entry's path a `wiki:` link names, or null. */
    fun pathOf(link: String): String? {
        if (!link.startsWith("wiki:")) return null
        val p = decode(link.removePrefix("wiki:"))
        return p.takeIf { it.isNotEmpty() && it.length <= 1_000 && it.none { c -> c.isISOControl() } }
    }

    /** Percent signs, spaces and brackets escaped, so a link fits in Markdown's `(…)`. */
    fun escape(s: String): String = buildString {
        for (c in s) when (c) {
            '%' -> append("%25"); ' ' -> append("%20"); '(' -> append("%28"); ')' -> append("%29")
            else -> if (!c.isISOControl()) append(c)
        }
    }

    /** %XX sequences read as UTF-8; a malformed one is kept as it is. */
    fun decode(s: String): String {
        if ('%' !in s) return s
        val out = java.io.ByteArrayOutputStream()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '%' && i + 2 < s.length) {
                val hex = s.substring(i + 1, i + 3).toIntOrNull(16)
                if (hex != null) { out.write(hex); i += 3; continue }
            }
            // Everything up to the next percent sign at once, so letters beyond one UTF-16 unit stay whole.
            val next = s.indexOf('%', i + 1).let { if (it < 0) s.length else it }
            out.write(s.substring(i, next).toByteArray(Charsets.UTF_8))
            i = next
        }
        return String(out.toByteArray(), Charsets.UTF_8)
    }
}
