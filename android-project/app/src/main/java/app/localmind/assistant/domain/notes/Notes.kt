package app.localmind.assistant.domain.notes

import app.localmind.assistant.domain.ink.InkRules
import kotlinx.serialization.Serializable
import java.text.Normalizer

/** Where a note's words came from. */
@Serializable
enum class SourceKind {
    /** A book, paper or document you're reading: its notes are kept together by title. */
    BOOK,
    /** A web page. */
    WEB,
    /** A reply in a chat. */
    CHAT,
    /** Text read from a photo. */
    PHOTO,
    /** Anything else with a name (shared from another app): kept together by title. */
    OTHER
}

@Serializable
data class NoteSource(
    val kind: SourceKind = SourceKind.BOOK,
    val title: String = "",
    /** As you wrote it: "p. 27", "ch. 3", "12:40". */
    val page: String = "",
    /** A web page's address (https only). */
    val url: String = "",
    /** (3.1) The paper's id on the shelf, when it was quoted from there: it opens at [page]. */
    val book: String = ""
) {
    /** "The Wealth of Nations · p. 27". */
    val label: String get() = listOf(title, page).filter { it.isNotBlank() }.joinToString(" · ")
}

@Serializable
data class CheckItem(
    val text: String,
    val done: Boolean = false,
    /** (3.0.4) The day it was first written ("2026-12-31"), once it has moved to a later day's note; "" until then. */
    val from: String = ""
)

/**
 * A note: your words ([text]), and optionally words from somewhere else ([quote]) with where they
 * came from ([source]), a checklist and a pin. Older notes had text only; they read the same.
 * (2.21) Or your handwriting: [ink] names its file (files/ink/<id>.ink), kept beside the notes.
 */
@Serializable
data class Note(
    val id: String,
    val text: String,
    val createdAt: Long,
    val updatedAt: Long = createdAt,
    val quote: String = "",
    val source: NoteSource? = null,
    val pinned: Boolean = false,
    val checklist: List<CheckItem> = emptyList(),
    /** (2.21) The handwritten pages' id, or "" for a typed note. */
    val ink: String = "",
    /**
     * (2.58) Some of its words came from outside (a page, a photo, a recording of others, a reply
     * written beside outside text). Asking about it, or a lookup that reads it, then counts as
     * outside text. Once set it stays, through edits and syncs ([NoteRules.sticky]).
     */
    val outside: Boolean = false
) {
    /** Nothing written: no words, no quote, no list, no link, no handwriting. */
    val isEmpty: Boolean
        get() = text.isBlank() && quote.isBlank() && checklist.none { it.text.isNotBlank() } && source?.url.isNullOrBlank() && ink.isBlank()

    /** (2.21) A note written by hand. */
    val handwritten: Boolean get() = ink.isNotBlank()

    /** The whole note as plain text: for search, chats, sharing and the reader. */
    val plain: String get() = NoteRules.plain(this)
}

/** (1.82) What you were writing in the bubble's Note tab, kept until you save it. */
@Serializable
data class NoteDraft(
    val text: String = "",
    val quote: String = "",
    /** (2.95.10) Some of [text] came from outside (words read from a photo). It stays until the words are gone. */
    val outside: Boolean = false
) {
    val isEmpty: Boolean get() = text.isBlank() && quote.isBlank()
}

/** A group of notes on the Notes page: one per book (by title), then the web, chats, photos and the rest. */
data class Notebook(val key: String, val label: String, val count: Int)

enum class NoteFilter(val label: String) { ALL("All"), PINNED("Pinned"), QUOTES("Quotes"), LISTS("Lists"), HANDWRITTEN("By hand") }

/** The rules for notes, kept apart from storage so they can be tested. */
object NoteRules {
    const val MAX_TEXT = 100_000
    const val MAX_QUOTE = 10_000
    const val MAX_ITEMS = 100
    const val MAX_ITEM = 300
    const val MAX_TITLE = 200
    const val MAX_PAGE = 40
    const val MAX_URL = 2_000
    /** (2.21) What a handwritten note with no typed words reads as, in search, chats and exports. */
    const val HANDWRITTEN_LINE = "(Handwritten note)"

    private val BOOK_ID = Regex("[A-Za-z0-9_.:-]{1,80}")
    const val ALL = "all"
    private const val WEB = "web"
    private const val CHATS = "chat"
    private const val PHOTOS = "photo"
    private const val LOOSE = "loose"

    /** (2.58) A quote, a web page or a photo is always text from outside. (2.95.10) One rule for notes and jots. */
    fun isOutside(quote: String, source: NoteSource?, marked: Boolean): Boolean =
        marked || quote.isNotBlank() || source?.kind == SourceKind.WEB || source?.kind == SourceKind.PHOTO

    /** Trims and caps every field; a link that isn't http(s) is dropped. */
    fun clean(n: Note): Note = n.copy(
        outside = isOutside(n.quote, n.source, n.outside),
        text = n.text.trim().take(MAX_TEXT),
        quote = n.quote.trim().removeSurrounding("“", "”").removeSurrounding("\"").trim().take(MAX_QUOTE),
        source = n.source?.let(::cleanSource),
        checklist = n.checklist.map { it.copy(text = it.text.replace('\n', ' ').trim().take(MAX_ITEM), from = DayNotes.day(it.from)?.toString().orEmpty()) }
            .filter { it.text.isNotEmpty() }.take(MAX_ITEMS),
        // (2.21) The id names a file, so anything that isn't a plain id (a path, from a backup or
        // another device) is dropped rather than followed.
        ink = InkRules.validId(n.ink).orEmpty()
    )

    fun cleanSource(s: NoteSource): NoteSource? {
        val url = s.url.trim().takeIf { safeUrl(it) }?.take(MAX_URL).orEmpty()
        val c = s.copy(title = s.title.replace('\n', ' ').trim().take(MAX_TITLE), page = s.page.replace('\n', ' ').trim().take(MAX_PAGE), url = url, book = s.book.takeIf { s.kind == SourceKind.BOOK && BOOK_ID.matches(it) }.orEmpty())
        return c.takeIf { it.title.isNotEmpty() || it.url.isNotEmpty() }
    }

    /** Only web addresses are kept as links: no file:, content:, intent: or javascript:. */
    fun safeUrl(url: String): Boolean =
        Regex("""^https?://[^\s<>"]+$""", RegexOption.IGNORE_CASE).matches(url) && url.length <= MAX_URL

    /**
     * Notes from before 1.80 were plain text. The two shapes the app itself wrote become a quote
     * with its source; everything else stays as it was.
     */
    fun fromLegacy(n: Note): Note {
        if (n.quote.isNotEmpty() || n.source != null) return n
        val t = n.text.trim()
        READER_QUOTE.matchEntire(t)?.let { m ->
            val title = m.groupValues[2].trim()
            return n.copy(text = "", quote = m.groupValues[1].trim(), source = if (title == "Reader") null else NoteSource(SourceKind.BOOK, title))
        }
        if (t.startsWith(PHOTO_PREFIX)) {
            return n.copy(text = "", quote = t.removePrefix(PHOTO_PREFIX).trim(), source = NoteSource(SourceKind.PHOTO, "A photo"))
        }
        return n
    }

    private val READER_QUOTE = Regex("""^“(.+)”\n\n— (.+)$""", RegexOption.DOT_MATCHES_ALL)
    private const val PHOTO_PREFIX = "From a photo:"

    fun plain(n: Note, withSource: Boolean = true): String = buildList {
        if (n.handwritten && n.text.isBlank() && n.quote.isBlank()) add(HANDWRITTEN_LINE)
        if (n.quote.isNotBlank()) add("“${n.quote.trim()}”")
        if (n.text.isNotBlank()) add(n.text.trim())
        if (n.checklist.isNotEmpty()) add(n.checklist.joinToString("\n") { (if (it.done) "[x] " else "[ ] ") + it.text })
        if (withSource) n.source?.let { s ->
            val line = listOf(s.label, s.url).filter { it.isNotBlank() }.joinToString(" · ")
            if (line.isNotEmpty()) add("— $line")
        }
    }.joinToString("\n\n")

    /** Which notebook a note belongs in. */
    fun notebookOf(n: Note): String {
        val s = n.source ?: return LOOSE
        return when (s.kind) {
            SourceKind.WEB -> WEB
            SourceKind.CHAT -> CHATS
            SourceKind.PHOTO -> PHOTOS
            SourceKind.BOOK, SourceKind.OTHER -> if (s.title.isBlank()) LOOSE else "book:" + fold(s.title).trim()
        }
    }

    /**
     * The notebooks that have notes: All first, then books (the one written in most recently
     * first), then Web, Chats, Photos and Loose.
     */
    fun notebooks(notes: List<Note>): List<Notebook> {
        val groups = notes.groupBy(::notebookOf)
        val books = groups.filterKeys { it.startsWith("book:") }.entries
            .sortedByDescending { (_, ns) -> ns.maxOf { it.updatedAt } }
            .map { (key, ns) -> Notebook(key, ns.maxBy { it.updatedAt }.source!!.title, ns.size) }
        val fixed = listOf(WEB to "Web", CHATS to "Chats", PHOTOS to "Photos", LOOSE to "Loose")
            .mapNotNull { (key, label) -> groups[key]?.let { Notebook(key, label, it.size) } }
        return listOf(Notebook(ALL, "All", notes.size)) + books + fixed
    }

    /**
     * What the Notes page shows: the notebook, the filter and the search, pinned first, newest
     * first. (2.93) The search takes search words too ([NoteQuery]: tag:, has:, before: …).
     */
    fun view(notes: List<Note>, notebook: String = ALL, filter: NoteFilter = NoteFilter.ALL, query: String = ""): List<Note> {
        val q = NoteQuery.parse(query)
        return notes.asSequence()
            .filter { notebook == ALL || notebookOf(it) == notebook }
            .filter {
                when (filter) {
                    NoteFilter.ALL -> true
                    NoteFilter.PINNED -> it.pinned
                    NoteFilter.QUOTES -> it.quote.isNotBlank()
                    NoteFilter.LISTS -> it.checklist.isNotEmpty()
                    NoteFilter.HANDWRITTEN -> it.handwritten
                }
            }
            .filter { n -> q.isEmpty || q.matches(n) }
            .sortedWith(compareByDescending<Note> { it.pinned }.thenByDescending { it.createdAt })
            .toList()
    }

    /**
     * A backup's notes merged into these: the same note keeps whichever copy was changed last;
     * nothing is deleted. Newest first.
     */
    /** (2.58) [new] in place of [old]: a note once marked as holding outside text stays so. */
    fun sticky(new: Note, old: Note?): Note = if (old?.outside == true && !new.outside) new.copy(outside = true) else new

    fun merge(mine: List<Note>, theirs: List<Note>): List<Note> {
        val byId = LinkedHashMap<String, Note>()
        mine.forEach { byId[it.id] = it }
        theirs.forEach { t -> val m = byId[t.id]; if (m == null || t.updatedAt > m.updatedAt) byId[t.id] = sticky(t, m) else if (t.outside) byId[t.id] = sticky(m, t) }
        return byId.values.sortedByDescending { it.createdAt }
    }

    /**
     * (1.82) The sources you've written notes from lately, newest first, one per book or page:
     * what the bubble offers when you change what you're reading. Chats and photos aren't offered.
     */
    fun recentSources(notes: List<Note>, limit: Int = 8): List<NoteSource> {
        val seen = HashSet<String>()
        return notes.asSequence()
            .mapNotNull { n -> n.source?.takeIf { it.kind != SourceKind.CHAT && it.kind != SourceKind.PHOTO }?.let { it to n.updatedAt } }
            .sortedByDescending { it.second }
            .map { it.first }
            .filter { s -> seen.add(if (s.kind == SourceKind.WEB && s.url.isNotBlank()) s.url else fold(s.title).trim()) }
            .map { it.copy(page = "") }
            .take(limit)
            .toList()
    }

    /** The newest notes from the same book or page as [source] (all notes when there's none). */
    fun latestFrom(notes: List<Note>, source: NoteSource?, limit: Int = 5): List<Note> {
        val key = source?.let { notebookOf(Note("", "", 0, source = it)) }
        val page = source?.url?.takeIf { source.kind == SourceKind.WEB && it.isNotBlank() }
        return notes.asSequence()
            .filter { key == null || (notebookOf(it) == key && (page == null || it.source?.url == page)) }
            .sortedByDescending { it.createdAt }
            .take(limit)
            .toList()
    }

    /**
     * (1.85) Notes as a Markdown file: a heading per notebook (in the Notes page's order), then
     * each note newest first, with its page and [date], the quote as a block quote, your words,
     * the list as tasks and the link. Read back in any notes app, or by a person.
     */
    fun markdown(notes: List<Note>, title: String, exportedOn: String, date: (Long) -> String): String {
        // Paragraphs, joined by one blank line.
        val out = mutableListOf("# $title", "Exported from SlothLlama on $exportedOn · ${notes.size} ${if (notes.size == 1) "note" else "notes"}")
        val groups = notes.groupBy(::notebookOf)
        notebooks(notes).drop(1).forEach { book ->
            val inBook = groups[book.key].orEmpty().sortedByDescending { it.createdAt }
            if (inBook.isEmpty()) return@forEach
            out += "## ${book.label.trim()}"
            val named = !book.key.startsWith("book:")
            inBook.forEach { n ->
                out += "### " + listOfNotNull(
                    n.source?.page?.takeIf { it.isNotBlank() },
                    n.source?.title?.takeIf { named && it.isNotBlank() },
                    date(n.createdAt),
                    if (n.pinned) "pinned" else null
                ).joinToString(" · ")
                if (n.handwritten) out += "_${HANDWRITTEN_LINE.trim('(', ')')}: save its pages as pictures from the note._"
                if (n.quote.isNotBlank()) out += n.quote.trim().lines().joinToString("\n") { "> $it".trimEnd() }
                if (n.text.isNotBlank()) out += n.text.trim()
                if (n.checklist.isNotEmpty()) out += n.checklist.joinToString("\n") { (if (it.done) "- [x] " else "- [ ] ") + it.text }
                n.source?.url?.takeIf { it.isNotBlank() }?.let { out += "<$it>" }
            }
        }
        return out.joinToString("\n\n") + "\n"
    }

    /** (1.85) The notebook a book's notes are kept in, by its title. */
    fun notebookForBook(title: String): String = notebookOf(Note("", "", 0, source = NoteSource(SourceKind.BOOK, title)))

    /** The title and text the reader shows for a note. */
    fun forReader(n: Note): Pair<String, String> {
        DayNotes.dayOf(n.id)?.let { return DayNotes.title(it) to plain(n) }
        if (n.quote.isBlank() && n.source == null && n.checklist.isEmpty()) {
            val t = n.text.trim()
            val first = t.substringBefore('\n').trim()
            val rest = t.substringAfter('\n', "").trim()
            return if (first.length in 1..120 && rest.isNotEmpty()) first.removePrefix("#").trim() to rest else "Note" to t
        }
        val title = n.source?.label?.takeIf { it.isNotBlank() } ?: "Note"
        return title to plain(n, withSource = n.source?.url?.isNotBlank() == true)
    }

    /** Lower case, without accents: "Été" and "ete" match; Chinese is untouched. */
    fun fold(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
}
