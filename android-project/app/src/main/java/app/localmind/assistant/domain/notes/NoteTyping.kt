package app.localmind.assistant.domain.notes

/** (3.0.5) What's being typed at the cursor: the start of a [[link]] or of a #tag, to offer what's there already. */
object NoteTyping {
    /** [start] until the cursor is what a pick replaces; [query] is what's typed of it so far. */
    data class Typing(val start: Int, val query: String, val isTag: Boolean)

    private const val OFFERS = 8

    fun at(text: String, cursor: Int): Typing? {
        if (cursor !in 0..text.length) return null
        val line = text.lastIndexOf('\n', cursor - 1) + 1
        val typed = text.substring(line, cursor)
        val open = typed.lastIndexOf("[[")
        if (open >= 0 && "]]" !in typed.substring(open)) {
            val q = typed.substring(open + 2)
            return if (q.length <= NoteLinks.MAX_LINK && '|' !in q && '[' !in q) Typing(line + open, q, false) else null
        }
        val hash = typed.lastIndexOf('#')
        if (hash < 0 || (hash > 0 && !typed[hash - 1].isWhitespace() && typed[hash - 1] != '(')) return null
        val q = typed.substring(hash + 1)
        // "# " is a heading, and a tag ends at the first thing that can't be in one.
        return if (q.length <= NoteLinks.MAX_TAG && q.all { it == '/' || NoteLinks.isTagChar(it) }) Typing(line + hash, q, true) else null
    }

    /** Titles for what's typed of a link: those starting with it, then those with it in them; the newest first. */
    fun titles(notes: List<Note>, query: String, except: String): List<String> {
        val k = NoteLinks.key(query)
        val all = notes.asSequence().filter { it.id != except }.sortedByDescending { it.updatedAt }
            .map(NoteLinks::title).filter { it.isNotEmpty() && "]]" !in it && '|' !in it }.distinctBy(NoteLinks::key).toList()
        val (starts, rest) = all.filter { k in NoteLinks.key(it) }.partition { NoteLinks.key(it).startsWith(k) }
        return (starts + rest).take(OFFERS)
    }

    /** Tags you use that start with what's typed, the most used first; not the one already there in full. */
    fun tags(notes: List<Note>, query: String): List<String> {
        val q = query.lowercase()
        return notes.flatMap(NoteLinks::tags).groupingBy { it }.eachCount().entries
            .filter { it.key.startsWith(q) && it.key != q }.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(OFFERS).map { it.key }
    }

    /** What a pick puts in place of what was typed. A space follows a tag, so the next word isn't part of it. */
    fun picked(t: Typing, pick: String): String = if (t.isTag) "#$pick " else "[[$pick]]"
}
