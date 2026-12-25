package app.localmind.assistant

import app.localmind.assistant.domain.notes.CheckItem
import app.localmind.assistant.domain.notes.Note
import app.localmind.assistant.domain.notes.NoteDraft
import app.localmind.assistant.domain.notes.NoteFilter
import app.localmind.assistant.domain.notes.NoteRules
import app.localmind.assistant.domain.notes.NoteSource
import app.localmind.assistant.domain.notes.SourceKind
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** (1.80) Notes with quotes, sources, lists and notebooks. */
class NotesUnitTests {

    private fun note(id: String, text: String = "", at: Long = 1, quote: String = "", source: NoteSource? = null, pinned: Boolean = false, list: List<CheckItem> = emptyList()) =
        Note(id, text, at, at, quote, source, pinned, list)

    private val smith = NoteSource(SourceKind.BOOK, "The Wealth of Nations", "p. 27")

    @Test
    fun notesFromBefore180StillRead() {
        val json = Json { ignoreUnknownKeys = true }
        val old = """[{"id":"a","text":"wifi code is on the fridge","createdAt":5}]"""
        val n = json.decodeFromString(ListSerializer(Note.serializer()), old).single()
        assertEquals("wifi code is on the fridge", n.text)
        assertEquals(5L, n.updatedAt)
        assertNull(n.source)
        assertEquals(n, NoteRules.fromLegacy(n))
    }

    @Test
    fun theReadersOldQuotesBecomeQuotesWithTheirBook() {
        val n = NoteRules.fromLegacy(note("a", "“It is not from the benevolence of the butcher.”\n\n— The Wealth of Nations"))
        assertEquals("It is not from the benevolence of the butcher.", n.quote)
        assertEquals("", n.text)
        assertEquals(NoteSource(SourceKind.BOOK, "The Wealth of Nations"), n.source)
    }

    @Test
    fun oldPhotoNotesBecomeQuotes() {
        val n = NoteRules.fromLegacy(note("a", "From a photo:\n\nOpen 9 to 5"))
        assertEquals("Open 9 to 5", n.quote)
        assertEquals(SourceKind.PHOTO, n.source?.kind)
    }

    @Test
    fun onlyWebLinksAreKept() {
        assertTrue(NoteRules.safeUrl("https://example.org/a?b=1"))
        assertFalse(NoteRules.safeUrl("javascript:alert(1)"))
        assertFalse(NoteRules.safeUrl("file:///data/data/app/x"))
        assertFalse(NoteRules.safeUrl("intent://x#Intent;end"))
        assertFalse(NoteRules.safeUrl("https://a b"))
        assertNull(NoteRules.cleanSource(NoteSource(SourceKind.WEB, "", url = "content://x")))
        assertEquals("", NoteRules.cleanSource(NoteSource(SourceKind.WEB, "Page", url = "content://x"))?.url)
    }

    @Test
    fun cleaningTrimsCapsAndDropsBlankListItems() {
        val n = NoteRules.clean(note("a", "  hi  ", quote = "“quoted”", list = listOf(CheckItem("  "), CheckItem("one\ntwo"))))
        assertEquals("hi", n.text)
        assertEquals("quoted", n.quote)
        assertEquals(listOf(CheckItem("one two")), n.checklist)
        assertEquals(NoteRules.MAX_QUOTE, NoteRules.clean(note("b", quote = "x".repeat(NoteRules.MAX_QUOTE + 5))).quote.length)
    }

    @Test
    fun anEmptyNoteIsEmptyButALinkAloneIsNot() {
        assertTrue(note("a", " ").isEmpty)
        assertTrue(note("a", list = listOf(CheckItem(" "))).isEmpty)
        assertFalse(note("a", source = NoteSource(SourceKind.WEB, "x", url = "https://x.org")).isEmpty)
    }

    @Test
    fun plainTextCarriesQuoteThoughtListAndSource() {
        val n = note("a", "chiefly, not only", quote = "It is not from the benevolence", source = smith, list = listOf(CheckItem("find sympathy", false), CheckItem("ch. 1", true)))
        assertEquals(
            "“It is not from the benevolence”\n\nchiefly, not only\n\n[ ] find sympathy\n[x] ch. 1\n\n— The Wealth of Nations · p. 27",
            n.plain
        )
    }

    @Test
    fun notebooksGroupBooksByTitleThenTheRest() {
        val notes = listOf(
            note("1", "a", at = 1, source = smith),
            note("2", "b", at = 5, source = NoteSource(SourceKind.BOOK, "the wealth of nations ")),
            note("3", "c", at = 3, source = NoteSource(SourceKind.BOOK, "Meditations")),
            note("4", "d", at = 2, source = NoteSource(SourceKind.WEB, "Page", url = "https://x.org")),
            note("5", "e", at = 4)
        )
        val books = NoteRules.notebooks(notes)
        assertEquals(listOf("All", "the wealth of nations ", "Meditations", "Web", "Loose"), books.map { it.label })
        assertEquals(listOf(5, 2, 1, 1, 1), books.map { it.count })
    }

    @Test
    fun theViewFiltersSearchesAndPutsPinsFirst() {
        val notes = listOf(
            note("1", "Self-interest", at = 3, quote = "the butcher, the brewer", source = smith),
            note("2", "Café idea", at = 2, pinned = true),
            note("3", "to buy", at = 1, list = listOf(CheckItem("milk")))
        )
        assertEquals(listOf("2", "1", "3"), NoteRules.view(notes).map { it.id })
        assertEquals(listOf("1"), NoteRules.view(notes, filter = NoteFilter.QUOTES).map { it.id })
        assertEquals(listOf("3"), NoteRules.view(notes, filter = NoteFilter.LISTS).map { it.id })
        assertEquals(listOf("2"), NoteRules.view(notes, query = "cafe").map { it.id })
        assertEquals(listOf("1"), NoteRules.view(notes, query = "brewer wealth").map { it.id })
        assertEquals(listOf("3"), NoteRules.view(notes, query = "MILK").map { it.id })
        assertEquals(listOf("1"), NoteRules.view(notes, notebook = NoteRules.notebookOf(notes[0])).map { it.id })
    }

    @Test
    fun aBackupMergesAndTheLaterEditWins() {
        val mine = listOf(note("a", "mine new").copy(updatedAt = 9), note("b", "only mine", at = 2))
        val theirs = listOf(note("a", "theirs old").copy(updatedAt = 4), note("c", "only theirs", at = 3))
        val merged = NoteRules.merge(mine, theirs)
        assertEquals(listOf("c", "b", "a"), merged.map { it.id })
        assertEquals("mine new", merged.first { it.id == "a" }.text)
        val newer = NoteRules.merge(mine, listOf(note("a", "theirs newer").copy(updatedAt = 12)))
        assertEquals("theirs newer", newer.first { it.id == "a" }.text)
    }

    @Test
    fun theReaderTitlesANoteByItsSource() {
        assertEquals("Morning brief" to "Body", NoteRules.forReader(note("a", "Morning brief\n\nBody")))
        val (title, body) = NoteRules.forReader(note("a", "chiefly", quote = "the butcher", source = smith))
        assertEquals("The Wealth of Nations · p. 27", title)
        assertEquals("“the butcher”\n\nchiefly", body)
    }

    @Test
    fun theBubbleOffersRecentSourcesOncePerBookOrPage() {
        val notes = listOf(
            note("1", "a", at = 5, source = smith),
            note("2", "b", at = 4, source = NoteSource(SourceKind.BOOK, "THE WEALTH OF NATIONS", "p. 3")),
            note("3", "c", at = 3, source = NoteSource(SourceKind.WEB, "Page A", url = "https://a.org")),
            note("4", "d", at = 2, source = NoteSource(SourceKind.WEB, "Page A again", url = "https://a.org")),
            note("5", "e", at = 1, source = NoteSource(SourceKind.CHAT, "Trader"))
        )
        val recent = NoteRules.recentSources(notes)
        assertEquals(listOf("The Wealth of Nations", "Page A"), recent.map { it.title })
        assertEquals("", recent.first().page)
    }

    @Test
    fun theBubbleListsTheNewestNotesFromWhatYoureReading() {
        val notes = listOf(
            note("1", "a", at = 1, source = smith),
            note("2", "b", at = 3, source = smith.copy(page = "p. 40")),
            note("3", "c", at = 2, source = NoteSource(SourceKind.BOOK, "Meditations")),
            note("4", "d", at = 4, source = NoteSource(SourceKind.WEB, "A", url = "https://a.org")),
            note("5", "e", at = 5, source = NoteSource(SourceKind.WEB, "B", url = "https://b.org"))
        )
        assertEquals(listOf("2", "1"), NoteRules.latestFrom(notes, smith).map { it.id })
        assertEquals(listOf("4"), NoteRules.latestFrom(notes, NoteSource(SourceKind.WEB, "A", url = "https://a.org")).map { it.id })
        assertEquals(listOf("5", "4"), NoteRules.latestFrom(notes, null, limit = 2).map { it.id })
    }

    @Test
    fun aDraftIsEmptyUntilItHasWords() {
        assertTrue(NoteDraft().isEmpty)
        assertTrue(NoteDraft(" ", "\n").isEmpty)
        assertFalse(NoteDraft(quote = "q").isEmpty)
    }

    @Test
    fun notesExportAsMarkdownByNotebook() {
        val notes = listOf(
            note("1", "chiefly, not only", at = 3, quote = "line one\nline two", source = smith, pinned = true),
            note("2", "", at = 2, list = listOf(CheckItem("milk"), CheckItem("eggs", true))),
            note("3", "", at = 1, source = NoteSource(SourceKind.WEB, "A page", url = "https://a.org"))
        )
        val md = NoteRules.markdown(notes, "Notes", "today") { "d$it" }
        assertEquals(
            """# Notes

Exported from SlothLlama on today · 3 notes

## The Wealth of Nations

### p. 27 · d3 · pinned

> line one
> line two

chiefly, not only

## Web

### A page · d1

<https://a.org>

## Loose

### d2

- [ ] milk
- [x] eggs
""",
            md
        )
    }

    @Test
    fun aBooksNotebookIsFoundByItsTitle() {
        assertEquals(NoteRules.notebookOf(note("1", "x", source = smith)), NoteRules.notebookForBook("the wealth of nations"))
    }

    // (2.21) Handwritten notes.

    @Test
    fun aHandwrittenNoteIsntEmptyAndReadsAsHandwriting() {
        val n = Note("h1", "", 1, ink = "ink-1")
        assertFalse(n.isEmpty)
        assertTrue(n.handwritten)
        assertEquals(NoteRules.HANDWRITTEN_LINE, n.plain)
        assertEquals(listOf(n), NoteRules.view(listOf(n, Note("t1", "typed", 2)), filter = NoteFilter.HANDWRITTEN))
    }

    @Test
    fun aHandwritingIdThatIsAPathIsDropped() {
        assertEquals("", NoteRules.clean(Note("h1", "words", 1, ink = "../../shared_prefs/x")).ink)
        assertEquals("ink-1", NoteRules.clean(Note("h1", "", 1, ink = "ink-1")).ink)
    }
}
