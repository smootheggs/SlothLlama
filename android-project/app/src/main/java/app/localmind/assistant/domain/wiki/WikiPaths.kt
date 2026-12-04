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
}
