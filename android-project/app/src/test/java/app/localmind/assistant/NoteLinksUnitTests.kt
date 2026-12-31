package app.localmind.assistant

import app.localmind.assistant.domain.notes.CheckItem
import app.localmind.assistant.domain.notes.Note
import app.localmind.assistant.domain.notes.NoteFilter
import app.localmind.assistant.domain.notes.NoteLinks
import app.localmind.assistant.domain.notes.NoteQuery
import app.localmind.assistant.domain.notes.NoteRules
import app.localmind.assistant.domain.notes.NoteSource
import app.localmind.assistant.domain.notes.SourceKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

/** (2.93) #tags, [[links]], backlinks, mentions, and search words. */
class NoteLinksUnitTests {

    private fun note(id: String, text: String, at: Long = 1, list: List<CheckItem> = emptyList(), quote: String = "", source: NoteSource? = null, pinned: Boolean = false, outside: Boolean = false) =
        Note(id, text, at, at, quote, source, pinned, list, outside = outside)

    @Test
    fun tagsAreHashWordsNotHeadingsOrNumbers() {
        assertEquals(listOf("reading", "econ/history"), NoteLinks.tagsIn("Notes #reading and (#Econ/History) here"))
        assertEquals(emptyList<String>(), NoteLinks.tagsIn("# A heading\n## Another\nissue #42, a#b, C# code"))
        assertEquals(listOf("to-review", "x_y"), NoteLinks.tagsIn("#to-review #x_y #to-review"))
        assertEquals(listOf("é-té"), NoteLinks.tagsIn("#É-té"))
        assertEquals(listOf("a/b"), NoteLinks.tagsIn("#a/b/ end"))
        assertEquals(emptyList<String>(), NoteLinks.tagsIn("#" + "a".repeat(80)))
    }

    @Test
    fun tagsComeFromYourWordsAndTheListNotTheQuote() {
        val n = note("a", "Thoughts #mine", list = listOf(CheckItem("buy limes #home")), quote = "#theirs")
        assertEquals(listOf("mine", "home"), NoteLinks.tags(n))
    }

    @Test
    fun nestedTagsCountForTheirParents() {
        val notes = listOf(note("a", "#reading/econ"), note("b", "#reading/history"), note("c", "#reading #trading"))
        val counts = NoteLinks.tagCounts(notes).toMap()
        assertEquals(3, counts["reading"])
        assertEquals(1, counts["reading/econ"])
        assertEquals(1, counts["trading"])
        assertTrue(NoteLinks.under("reading/econ", "reading"))
        assertFalse(NoteLinks.under("readings", "reading"))
    }

    @Test
    fun aTitleIsTheFirstLineWithoutTheHeadingMarks() {
        assertEquals("Division of labour", NoteLinks.titleOf("\n\n## Division of labour  \nThe pin factory"))
        assertEquals("", NoteLinks.titleOf("   \n "))
        assertEquals(NoteLinks.MAX_TITLE, NoteLinks.titleOf("x".repeat(500)).length)
    }

    @Test
    fun linksAreDoubleBracketsOnOneLine() {
        val l = NoteLinks.linksIn("See [[Comparative advantage]] and [[Opportunity cost|the cost]].\n[[broken\nline]] [[]] [[ A ]]")
        assertEquals(listOf("Comparative advantage", "Opportunity cost", "A"), l.map { it.target })
        assertEquals("the cost", l[1].shown)
        assertEquals(emptyList<NoteLinks.Link>(), NoteLinks.linksIn("[[never closed"))
    }

    @Test
    fun linksGoToTheNoteWithThatTitleIgnoringCaseAndAccents() {
        val a = note("a", "# Été en Provence\nnotes", at = 1)
        val b = note("b", "Trip: see [[ete EN provence]]", at = 2)
        val index = NoteLinks.Index(listOf(a, b))
        assertEquals("a", index.resolve("ETE en Provence")?.id)
        assertNull(index.resolve("Nowhere"))
        val back = index.backlinks(a)
        assertEquals(listOf("b"), back.map { it.from.id })
        assertTrue(back.single().context.contains("[[ete EN provence]]"))
        assertEquals(emptyList<NoteLinks.Backlink>(), index.backlinks(b))
    }

    @Test
    fun twoNotesWithTheSameTitleLinkToTheNewerOne() {
        val old = note("old", "Groceries\nmilk", at = 1)
        val new = note("new", "Groceries\nlimes", at = 5)
        assertEquals("new", NoteLinks.Index(listOf(old, new)).resolve("groceries")?.id)
    }

    @Test
    fun mentionsAreWholeWordsNotAlreadyLinked() {
        val target = note("t", "Division of labour\n...")
        val plain = note("p", "Ford took the division of labour further.")
        val linked = note("l", "As in [[Division of labour]], and the division of labour again")
        val partial = note("x", "subdivision of labourers")
        val mentions = NoteLinks.Index(listOf(target, plain, linked, partial)).mentions(target)
        assertEquals(listOf("p"), mentions.map { it.from.id })
        // Short titles are too common to look for.
        assertEquals(emptyList<NoteLinks.Backlink>(), NoteLinks.Index(listOf(note("s", "Tea"), note("o", "green tea"))).mentions(note("s", "Tea")))
    }

    @Test
    fun linkingAMentionKeepsTheWordsAsWritten() {
        assertEquals("Ford took the [[Division of labour|division of labour]] further.", NoteLinks.linkMention("Ford took the division of labour further.", "Division of labour"))
        assertEquals("[[Division of labour]] works", NoteLinks.linkMention("Division of labour works", "Division of labour"))
        assertEquals("nothing here", NoteLinks.linkMention("nothing here", "Division of labour"))
    }

    @Test
    fun aRenameMovesOnlyTheLinksToTheOldTitle() {
        val text = "See [[Old title]], [[old TITLE|this one]] and [[Other]]."
        assertEquals("See [[New title]], [[New title|this one]] and [[Other]].", NoteLinks.retarget(text, "Old title", "New title"))
        assertEquals(text, NoteLinks.retarget(text, "Missing", "X"))
        val index = NoteLinks.Index(listOf(note("a", text), note("b", "[[old title]]"), note("c", "Old title")))
        assertEquals(2, index.linkCount("Old title", except = "c"))
    }

    // --- search words ---------------------------------------------------------------------

    private val utc = ZoneOffset.UTC
    private fun day(s: String) = LocalDate.parse(s).atStartOfDay(utc).toInstant().toEpochMilli() + 3_600_000

    @Test
    fun plainWordsStillWorkAsBefore() {
        val n = note("a", "The wifi code is on the fridge")
        assertTrue(NoteQuery.parse("wifi FRIDGE").matches(n, utc))
        assertFalse(NoteQuery.parse("wifi oven").matches(n, utc))
        assertTrue(NoteQuery.parse("").isEmpty)
    }

    @Test
    fun phrasesExclusionsAndUnknownWords() {
        val n = note("a", "Comparative advantage beats absolute advantage")
        assertTrue(NoteQuery.parse("\"absolute advantage\"").matches(n, utc))
        assertFalse(NoteQuery.parse("\"advantage absolute\"").matches(n, utc))
        assertFalse(NoteQuery.parse("advantage -absolute").matches(n, utc))
        // Not a search word it knows: searched as a word.
        assertFalse(NoteQuery.parse("colour:red").matches(n, utc))
        assertEquals(listOf("colour:red"), NoteQuery.parse("colour:red").words)
        assertEquals(listOf("has:nothing"), NoteQuery.parse("has:nothing").words)
    }

    @Test
    fun tagsSourcesHasAndIs() {
        val n = note("a", "Pins #reading/econ", list = listOf(CheckItem("re-read ch. 2"), CheckItem("summary", done = true)),
            quote = "The greatest improvement…", source = NoteSource(SourceKind.BOOK, "The Wealth of Nations", "p. 3"), pinned = true)
        assertTrue(NoteQuery.parse("tag:reading").matches(n, utc))
        assertTrue(NoteQuery.parse("#reading/econ").matches(n, utc))
        assertFalse(NoteQuery.parse("tag:read").matches(n, utc))
        assertTrue(NoteQuery.parse("from:\"wealth of nations\"").matches(n, utc))
        assertFalse(NoteQuery.parse("from:capital").matches(n, utc))
        assertTrue(NoteQuery.parse("has:list has:quote has:tag is:pinned is:open").matches(n, utc))
        assertFalse(NoteQuery.parse("is:done").matches(n, utc))
        assertFalse(NoteQuery.parse("has:link").matches(n, utc))
        assertFalse(NoteQuery.parse("is:outside").matches(n, utc))
    }

    @Test
    fun beforeAndAfterAreDays() {
        val n = note("a", "x", at = day("2026-11-15"))
        assertTrue(NoteQuery.parse("after:2026-11-01 before:2026-12-01").matches(n, utc))
        assertFalse(NoteQuery.parse("before:2026-11-15").matches(n, utc))
        assertFalse(NoteQuery.parse("after:2026-11-15").matches(n, utc))
        // Not a date: a word.
        assertEquals(listOf("before:soon"), NoteQuery.parse("before:soon").words)
    }

    @Test
    fun linksFindsWhatLinksToANote() {
        val n = note("a", "See [[Comparative advantage]]")
        assertTrue(NoteQuery.parse("links:\"comparative ADVANTAGE\"").matches(n, utc))
        assertFalse(NoteQuery.parse("links:Other").matches(n, utc))
    }

    @Test
    fun theNotesPageUsesTheSearchWords() {
        val notes = listOf(note("a", "#home groceries", at = 2, list = listOf(CheckItem("limes"))), note("b", "#home fixed the tap", at = 1))
        assertEquals(listOf("a"), NoteRules.view(notes, query = "tag:home is:open").map { it.id })
        assertEquals(listOf("a", "b"), NoteRules.view(notes, NoteRules.ALL, NoteFilter.ALL, "#home").map { it.id })
    }

    @Test
    fun longQueriesAreCut() {
        assertTrue(NoteQuery.parse("x".repeat(1000)).words.single().length <= NoteQuery.MAX_QUERY)
    }
}
