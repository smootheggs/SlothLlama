package app.localmind.assistant.domain.notes

import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeParseException

/**
 * (2.93) A notes search, with search words (Bear's and Apple Notes' idea): plain words must all be
 * in the note; "a phrase" must be there as it's written; -word must not be; and:
 *
 * - `tag:reading` or `#reading`: tagged reading, or anything under it (reading/econ)
 * - `from:"Wealth of Nations"`: its source's title has these words
 * - `has:list` · `has:quote` · `has:link` · `has:tag` · `has:ink`
 * - `is:pinned` · `is:open` (a list item not ticked yet) · `is:done` (a list, all ticked) · `is:outside`
 * - `before:2026-12-01` · `after:2026-11-01`: written before or after that day
 * - `links:"Comparative advantage"`: notes that link to that note
 *
 * Anything that isn't a search word it knows is searched for as a word, so nothing typed is lost.
 * A smart folder is a saved query, kept as its text.
 */
data class NoteQuery(
    val words: List<String> = emptyList(),
    val without: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val from: List<String> = emptyList(),
    val has: Set<String> = emptySet(),
    val flags: Set<String> = emptySet(),
    val before: LocalDate? = null,
    val after: LocalDate? = null,
    val links: List<String> = emptyList()
) {
    val isEmpty: Boolean
        get() = words.isEmpty() && without.isEmpty() && tags.isEmpty() && from.isEmpty() && has.isEmpty() && flags.isEmpty() &&
            before == null && after == null && links.isEmpty()

    /** True when [n] is a match. Dates are days where the tablet is ([zone]). */
    fun matches(n: Note, zone: ZoneId = ZoneId.systemDefault()): Boolean {
        val text by lazy { NoteRules.fold(n.plain) }
        if (words.any { it !in text }) return false
        if (without.any { it in text }) return false
        if (tags.isNotEmpty()) {
            val mine = NoteLinks.tags(n)
            if (tags.any { want -> mine.none { NoteLinks.under(it, want) } }) return false
        }
        if (from.isNotEmpty()) {
            val title = NoteRules.fold(n.source?.title.orEmpty())
            if (from.any { it !in title }) return false
        }
        for (h in has) if (!hasIt(n, h)) return false
        for (f in flags) if (!isIt(n, f)) return false
        val day by lazy { java.time.Instant.ofEpochMilli(n.createdAt).atZone(zone).toLocalDate() }
        if (before != null && !day.isBefore(before)) return false
        if (after != null && !day.isAfter(after)) return false
        if (links.isNotEmpty()) {
            val mine = NoteLinks.links(n).map { NoteLinks.key(it.target) }
            if (links.any { NoteLinks.key(it) !in mine }) return false
        }
        return true
    }

    private fun hasIt(n: Note, what: String): Boolean = when (what) {
        "list" -> n.checklist.isNotEmpty()
        "quote" -> n.quote.isNotBlank()
        "link" -> NoteLinks.links(n).isNotEmpty()
        "tag" -> NoteLinks.tags(n).isNotEmpty()
        "ink" -> n.handwritten
        else -> true
    }

    private fun isIt(n: Note, what: String): Boolean = when (what) {
        "pinned" -> n.pinned
        "open" -> n.checklist.any { !it.done && it.text.isNotBlank() }
        "done" -> n.checklist.isNotEmpty() && n.checklist.all { it.done || it.text.isBlank() }
        "outside" -> n.outside
        else -> true
    }

    companion object {
        const val MAX_QUERY = 200
        val HAS = setOf("list", "quote", "link", "tag", "ink")
        val IS = setOf("pinned", "open", "done", "outside")

        /** Reads what was typed into the search. */
        fun parse(raw: String): NoteQuery {
            val parts = split(raw.take(MAX_QUERY))
            val words = ArrayList<String>(); val without = ArrayList<String>(); val tags = ArrayList<String>()
            val from = ArrayList<String>(); val has = LinkedHashSet<String>(); val flags = LinkedHashSet<String>(); val links = ArrayList<String>()
            var before: LocalDate? = null
            var after: LocalDate? = null
            for ((part, quoted) in parts) {
                if (quoted) { words += NoteRules.fold(part); continue }
                val op = part.substringBefore(':', "").lowercase()
                val arg = part.substringAfter(':', "").trim('"')
                when {
                    part.startsWith("#") && part.length > 1 -> NoteLinks.tagsIn(part).firstOrNull()?.let { tags += it } ?: run { words += NoteRules.fold(part) }
                    part.startsWith("-") && part.length > 1 -> without += NoteRules.fold(part.drop(1).trim('"'))
                    op == "tag" && arg.isNotEmpty() -> tags += arg.removePrefix("#").lowercase().trim('/')
                    op == "from" && arg.isNotEmpty() -> from += NoteRules.fold(arg)
                    op == "has" && arg.lowercase() in HAS -> has += arg.lowercase()
                    op == "is" && arg.lowercase() in IS -> flags += arg.lowercase()
                    op == "before" && day(arg) != null -> before = day(arg)
                    op == "after" && day(arg) != null -> after = day(arg)
                    op == "links" && arg.isNotEmpty() -> links += arg
                    else -> words += NoteRules.fold(part)
                }
            }
            return NoteQuery(words.filter { it.isNotBlank() }, without.filter { it.isNotBlank() }, tags.filter { it.isNotBlank() }, from, has, flags, before, after, links)
        }

        private fun day(s: String): LocalDate? = try {
            LocalDate.parse(s)
        } catch (e: DateTimeParseException) {
            null
        }

        /**
         * Splits on spaces, keeping "quoted words" together, also after a search word
         * (from:"Wealth of Nations"). The flag says the whole part was in quotes.
         */
        internal fun split(s: String): List<Pair<String, Boolean>> {
            val out = ArrayList<Pair<String, Boolean>>()
            val cur = StringBuilder()
            var inQuote = false
            var wholeQuote = false
            fun flush() {
                val t = cur.toString().trim()
                if (t.isNotEmpty()) out += (if (wholeQuote) t.trim('"') else t) to wholeQuote
                cur.clear(); wholeQuote = false
            }
            for (c in s) {
                when {
                    c == '"' -> {
                        if (!inQuote && cur.isEmpty()) wholeQuote = true
                        inQuote = !inQuote
                        cur.append(c)
                        if (!inQuote && wholeQuote) flush()
                    }
                    c.isWhitespace() && !inQuote -> flush()
                    else -> cur.append(c)
                }
            }
            flush()
            return out
        }
    }
}

/** (2.93) A saved search with a name, shown with the notebooks. */
@kotlinx.serialization.Serializable
data class SmartFolder(val name: String, val query: String) {
    companion object {
        const val MAX_NAME = 40
        const val MAX_FOLDERS = 30
    }
}
