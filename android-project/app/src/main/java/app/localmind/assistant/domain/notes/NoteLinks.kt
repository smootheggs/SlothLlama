package app.localmind.assistant.domain.notes

/**
 * (2.93) #tags and [[links]] in notes. Both live in the note's own words, so they survive export,
 * sync and backups as they are, and any Markdown app reads them. They're found by a scan of the
 * text, not a pattern, so a long or odd note costs one pass and nothing more.
 *
 * - A tag is `#` and a name at the start of the text or after a space or `(`: letters, digits,
 *   `_` and `-`, with `/` for nested tags (`#reading/econ` is under `#reading`). A heading (`# `),
 *   `##`, `#42` and `a#b` are not tags. Tags are kept in lower case.
 * - A link is `[[Title]]`, or `[[Title|what it shows]]`, on one line. It goes to the note whose
 *   title (its first line, without a heading's `#`) is the same, ignoring case and accents.
 */
object NoteLinks {
    const val MAX_TAG = 60
    const val MAX_LINK = 200
    const val MAX_TITLE = 120
    /** Mentions are only looked for titles at least this long, so "To do" doesn't match everywhere. */
    const val MIN_MENTION = 4
    private const val CONTEXT = 70

    /** A note's title: its first line with words, without a heading's #s. "" for none. (3.0.4) A day's note is called by its date. */
    fun title(n: Note): String = DayNotes.dayOf(n.id)?.let(DayNotes::title) ?: titleOf(n.text)

    fun titleOf(text: String): String {
        val line = text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: return ""
        return line.trimStart('#').trim().take(MAX_TITLE)
    }

    /** The key two titles match by. */
    fun key(title: String): String = NoteRules.fold(title).trim().replace(SPACES, " ")

    private val SPACES = Regex("\\s+")

    /** The note's tags (your words and the list's items; never the quote, which isn't yours), each once. */
    fun tags(n: Note): List<String> = (tagsIn(n.text) + n.checklist.flatMap { tagsIn(it.text) }).distinct()

    fun tagsIn(text: String): List<String> {
        val out = LinkedHashSet<String>()
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c == '#' && (i == 0 || text[i - 1].isWhitespace() || text[i - 1] == '(')) {
                var j = i + 1
                while (j < text.length && (isTagChar(text[j]) || text[j] == '/') && j - i <= MAX_TAG + 1) j++
                val name = text.substring(i + 1, j).trim('/').lowercase()
                if (name.isNotEmpty() && name.any { it.isLetter() } && !name.contains("//") && name.length <= MAX_TAG) out += name
                i = j
            } else i++
        }
        return out.toList()
    }

    internal fun isTagChar(c: Char) = c.isLetterOrDigit() || c == '_' || c == '-'

    /** True when [tag] is [wanted] or nested under it ("reading/econ" is under "reading"). */
    fun under(tag: String, wanted: String): Boolean {
        val w = wanted.trim('/').lowercase()
        return tag == w || tag.startsWith("$w/")
    }

    /** Every tag with how many notes carry it, nested ones also counted for their parents. Most used first. */
    fun tagCounts(notes: List<Note>): List<Pair<String, Int>> {
        val counts = HashMap<String, Int>()
        for (n in notes) {
            val all = HashSet<String>()
            for (t in tags(n)) {
                val parts = t.split('/')
                for (k in 1..parts.size) all += parts.take(k).joinToString("/")
            }
            all.forEach { counts[it] = (counts[it] ?: 0) + 1 }
        }
        return counts.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).map { it.key to it.value }
    }

    /** One [[link]] in a note: where it points, and the words it shows. */
    data class Link(val target: String, val shown: String)

    /** The note's links, in order, each target once. */
    fun links(n: Note): List<Link> = (linksIn(n.text) + n.checklist.flatMap { linksIn(it.text) }).distinctBy { key(it.target) }

    fun linksIn(text: String): List<Link> {
        val out = ArrayList<Link>()
        var i = text.indexOf("[[")
        while (i >= 0) {
            val end = text.indexOf("]]", i + 2)
            if (end < 0) break
            val inner = text.substring(i + 2, end)
            if ('\n' !in inner && "[[" !in inner && inner.length <= MAX_LINK) {
                val target = inner.substringBefore('|').trim()
                val shown = inner.substringAfter('|', target).trim().ifEmpty { target }
                if (target.isNotEmpty()) out += Link(target, shown)
                i = text.indexOf("[[", end + 2)
            } else i = text.indexOf("[[", i + 2)
        }
        return out
    }

    /** (3.0.5) Where the #tags and [[links]] are in [text], to show them in the editor. */
    fun marked(text: String): List<IntRange> {
        val out = ArrayList<IntRange>()
        var i = 0
        while (i < text.length) {
            if (text.startsWith("[[", i)) {
                val end = text.indexOf("]]", i + 2)
                val inner = if (end < 0) "" else text.substring(i + 2, end)
                if (end > 0 && inner.isNotBlank() && '\n' !in inner && "[[" !in inner && inner.length <= MAX_LINK) {
                    out += i..end + 1
                    i = end + 2
                    continue
                }
            } else if (text[i] == '#' && (i == 0 || text[i - 1].isWhitespace() || text[i - 1] == '(')) {
                var j = i + 1
                while (j < text.length && (isTagChar(text[j]) || text[j] == '/')) j++
                if (tagsIn(text.substring(i, j)).isNotEmpty()) out += i until j
                i = j
                continue
            }
            i++
        }
        return out
    }

    /** A note that links to another, with the words around the link. */
    data class Backlink(val from: Note, val context: String)

    /**
     * What's known about how notes link, worked out once for a list of notes: titles, where each
     * link goes, and what links to each note.
     */
    class Index(notes: List<Note>) {
        private val byKey: Map<String, Note> = notes
            .filter { title(it).isNotEmpty() }
            .groupBy { key(title(it)) }
            .mapValues { (_, same) -> same.maxBy { it.updatedAt } }
        private val outgoing: Map<String, List<Link>> = notes.associate { it.id to links(it) }
        private val all = notes

        /** The note a link goes to, or null when there's none with that title yet. */
        fun resolve(target: String): Note? = byKey[key(target)]

        /** The notes that link to [n], most recently changed first. */
        fun backlinks(n: Note): List<Backlink> {
            val k = key(title(n)).ifEmpty { return emptyList() }
            return all.asSequence()
                .filter { it.id != n.id }
                .filter { other -> outgoing[other.id].orEmpty().any { key(it.target) == k } }
                .sortedByDescending { it.updatedAt }
                .map { Backlink(it, contextOf(it.text, "[[", k)) }
                .toList()
        }

        /** How many notes link to a title (for "update the links?" after a rename). */
        fun linkCount(title: String, except: String? = null): Int {
            val k = key(title).ifEmpty { return 0 }
            return all.count { it.id != except && outgoing[it.id].orEmpty().any { l -> key(l.target) == k } }
        }

        /**
         * Notes that name [n]'s title in their words without linking to it: whole words, ignoring
         * case and accents. Only for titles of [MIN_MENTION] letters or more.
         */
        fun mentions(n: Note): List<Backlink> {
            val t = title(n)
            val k = key(t)
            if (k.length < MIN_MENTION) return emptyList()
            return all.asSequence()
                .filter { it.id != n.id }
                .filter { other -> outgoing[other.id].orEmpty().none { key(it.target) == k } }
                .mapNotNull { other -> wordAt(NoteRules.fold(other.text), k)?.let { Backlink(other, snippet(other.text, it, k.length)) } }
                .sortedByDescending { it.from.updatedAt }
                .toList()
        }
    }

    /** Where [k] (folded) sits in [folded] as whole words, or null. */
    private fun wordAt(folded: String, k: String): Int? {
        var i = folded.indexOf(k)
        while (i >= 0) {
            val before = i == 0 || !folded[i - 1].isLetterOrDigit()
            val after = i + k.length >= folded.length || !folded[i + k.length].isLetterOrDigit()
            val inLink = i >= 2 && folded.substring(0, i).let { s -> s.lastIndexOf("[[") > s.lastIndexOf("]]") }
            if (before && after && !inLink) return i
            i = folded.indexOf(k, i + 1)
        }
        return null
    }

    private fun contextOf(text: String, open: String, k: String): String {
        val folded = NoteRules.fold(text)
        var i = folded.indexOf(open)
        while (i >= 0) {
            val end = folded.indexOf("]]", i)
            if (end < 0) break
            if (key(folded.substring(i + 2, end).substringBefore('|')) == k) return snippet(text, i, end + 2 - i)
            i = folded.indexOf(open, end)
        }
        return snippet(text, 0, 0)
    }

    /** About a line of [text] around [at], on one line. Folding keeps lengths for Latin text; it's clamped anyway. */
    private fun snippet(text: String, at: Int, length: Int): String {
        val from = (at - CONTEXT / 2).coerceIn(0, text.length)
        val to = (at + length + CONTEXT / 2).coerceIn(from, text.length)
        val core = text.substring(from, to).replace('\n', ' ').trim()
        return (if (from > 0) "…" else "") + core + (if (to < text.length) "…" else "")
    }

    /**
     * [text] with every link to [old] pointed at [new] instead ([[old]] and [[old|shown]]), for
     * when a note's title changes. Other links and words are left as they are.
     */
    fun retarget(text: String, old: String, new: String): String {
        val k = key(old)
        if (k.isEmpty() || new.isBlank()) return text
        val sb = StringBuilder()
        var last = 0
        var i = text.indexOf("[[")
        while (i >= 0) {
            val end = text.indexOf("]]", i + 2)
            if (end < 0) break
            val inner = text.substring(i + 2, end)
            if ('\n' !in inner && key(inner.substringBefore('|')) == k) {
                sb.append(text, last, i).append("[[").append(new.trim())
                if ('|' in inner) sb.append('|').append(inner.substringAfter('|'))
                sb.append("]]")
                last = end + 2
            }
            i = text.indexOf("[[", end + 2)
        }
        return if (last == 0) text else sb.append(text, last, text.length).toString()
    }

    /** [text] with its first plain mention of [title] made into a link (what "Link" on a mention does). */
    fun linkMention(text: String, title: String): String {
        val k = key(title)
        if (k.length < MIN_MENTION) return text
        val at = wordAt(NoteRules.fold(text), k) ?: return text
        // Folding can change lengths for some letters; only link when the words line up exactly.
        val found = text.substring(at, (at + k.length).coerceAtMost(text.length))
        if (key(found) != k) return text
        return text.substring(0, at) + "[[" + title.trim() + (if (found != title.trim()) "|$found" else "") + "]]" + text.substring(at + found.length)
    }
}
