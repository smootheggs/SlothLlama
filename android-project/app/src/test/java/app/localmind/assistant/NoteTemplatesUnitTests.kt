package app.localmind.assistant

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import app.localmind.assistant.domain.notes.CheckItem
import app.localmind.assistant.domain.notes.DayNotes
import app.localmind.assistant.domain.notes.Note
import app.localmind.assistant.domain.notes.NoteLinks
import app.localmind.assistant.domain.notes.NoteSource
import app.localmind.assistant.domain.notes.NoteTemplates
import app.localmind.assistant.domain.notes.NoteTyping
import app.localmind.assistant.domain.notes.SourceKind
import app.localmind.assistant.domain.write.Markup
import app.localmind.assistant.ui.common.MarkdownState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/** (3.0.5) Templates, what's offered while typing, and the Markdown field Notes and Write share. */
class NoteTemplatesUnitTests {
    private val now = LocalDateTime.of(2027, 1, 1, 9, 5)
    private fun note(id: String, text: String, at: Long = 1, vararg items: CheckItem) = Note(id, text, at, at, checklist = items.toList())
    private val blank = Note("new", "", 5)

    // --- templates ---

    @Test fun `three come with the app`() = assertEquals(listOf("Reading", "Meeting", "Trade"), NoteTemplates.all(emptyList()).map { it.name })

    @Test fun `a note tagged template is one, and its tag stays behind`() {
        val t = NoteTemplates.all(listOf(note("a", "# Weekly review\n\n**Went well:** \n\n#template #work", 1, CheckItem("Inbox to zero", true, "2026-12-01")))).first()
        assertEquals("Weekly review", t.name)
        val n = NoteTemplates.start(t, blank, now)
        assertEquals("# Weekly review\n\n**Went well:** \n\n #work", n.text)
        assertEquals("unticked, and new today", listOf(CheckItem("Inbox to zero")), n.checklist)
        assertEquals("new", n.id)
        assertFalse(NoteTemplates.isTemplate(n))
    }

    @Test fun `the tag alone on its line leaves no gap, and longer tags aren't it`() {
        assertEquals("Plan", NoteTemplates.all(listOf(note("a", "Plan\n\n#template"))).first().text)
        assertFalse(NoteTemplates.isTemplate(note("a", "Plan #templates")))
        assertFalse(NoteTemplates.isTemplate(note("a", "Plan #template/old")))
        assertTrue(NoteTemplates.isTemplate(note("a", "Plan #Template")))
    }

    @Test fun `yours takes the place of ours by the same name, the newest of two`() {
        val all = NoteTemplates.all(listOf(note("a", "trade\nold\n#template", 1), note("b", "Trade\nnew\n#template", 2)))
        assertEquals(listOf("Trade", "Reading", "Meeting"), all.map { it.name })
        assertTrue("new" in all.first().text)
    }

    @Test fun `only the three words in braces are filled in`() {
        assertEquals("1 January 2027 Friday 09:05 {{name}} {date}", NoteTemplates.fill("{{date}} {{day}} {{time}} {{name}} {date}", now))
        val t = NoteTemplates.all(listOf(note("a", "# Call, {{date}} #template"))).first()
        assertEquals("Call", t.name)
        assertEquals("# Call, 1 January 2027", NoteTemplates.start(t, blank, now).text)
    }

    @Test fun `the book it's from stays, and words from outside stay marked`() {
        val reading = NoteTemplates.all(emptyList()).first()
        val book = NoteSource(SourceKind.BOOK, "Gibbs")
        assertEquals(book, NoteTemplates.start(reading, blank.copy(source = book), now).source)
        val t = NoteTemplates.all(listOf(note("a", "X #template").copy(outside = true))).first()
        assertTrue(NoteTemplates.start(t, blank, now).outside)
    }

    @Test fun `Daily starts each day, and isn't offered`() {
        val daily = note("a", "# Daily\n\n## Plan\n\n#template", 1, CheckItem("30 min Mandarin"))
        assertEquals(listOf("Reading", "Meeting", "Trade"), NoteTemplates.all(listOf(daily)).map { it.name })
        val fri = LocalDate.of(2027, 1, 1)
        val start = NoteTemplates.start(NoteTemplates.daily(listOf(daily))!!, DayNotes.blank(fri, 9), now)
        assertEquals("## Plan", start.text)
        // Yesterday's unticked one is today's too: once, not twice.
        val yesterday = Note(DayNotes.id(fri.minusDays(1)), "", 1, 1, checklist = listOf(CheckItem("30 min Mandarin"), CheckItem("Call")))
        val day = DayNotes.carry(listOf(daily, yesterday), fri, 9, start)!!.first { it.id == DayNotes.id(fri) }
        assertEquals(listOf("Call", "30 min Mandarin"), day.checklist.map { it.text })
        assertEquals("## Plan", day.text)
    }

    @Test fun `writing starts at the end of the first line`() = assertEquals(8, NoteTemplates.cursor("# Trade \n\nSetup"))

    // --- typing a link or a tag ---

    private fun typing(text: String) = NoteTyping.at(text, text.length)

    @Test fun `a link being typed`() {
        assertEquals(NoteTyping.Typing(4, "Comp", false), typing("See [[Comp"))
        assertEquals(NoteTyping.Typing(0, "", false), typing("[["))
        assertNull("closed", typing("[[Comp]] and"))
        assertNull("on the line above", typing("[[Comp\nnext"))
        assertNull("its shown words", typing("[[Comp|sh"))
    }

    @Test fun `a tag being typed, and not a heading`() {
        assertEquals(NoteTyping.Typing(3, "rea", true), typing("On #rea"))
        assertEquals(NoteTyping.Typing(0, "reading/e", true), typing("#reading/e"))
        listOf("# ", "## ", "##", "a#b", "#done now").forEach { assertNull(it, typing(it)) }
        assertNull(NoteTyping.at("x", 9))
    }

    @Test fun `titles that start with it come first, and a day by its date`() {
        val all = listOf(note("a", "On comparing", 9), note("b", "Comparative advantage", 2), note("c", "Compost", 5), Note("day-2027-01-01", "x", 1, 1), note("me", "Compass", 7))
        assertEquals(listOf("Compost", "Comparative advantage", "On comparing"), NoteTyping.titles(all, "comp", "me"))
        assertEquals(listOf("Friday 1 January 2027"), NoteTyping.titles(all, "friday", "me"))
    }

    @Test fun `tags by how much they're used`() {
        val all = listOf(note("a", "#reading #red"), note("b", "#reading"), note("c", "#re"))
        assertEquals(listOf("reading", "red"), NoteTyping.tags(all, "re"))
        assertEquals("#red ", NoteTyping.picked(NoteTyping.Typing(0, "re", true), "red"))
        assertEquals("[[Red]]", NoteTyping.picked(NoteTyping.Typing(0, "Re", false), "Red"))
    }

    @Test fun `links and tags are found to be shown`() {
        val t = "A [[Link|shown]] and (#tag/two), not #1 or [[ ]]"
        assertEquals(listOf("[[Link|shown]]", "#tag/two"), NoteLinks.marked(t).map { t.substring(it) })
    }

    // --- previews ---

    @Test fun `a preview has the words and not the marks`() {
        assertEquals("Plan\na bold move, code\n- one\nsaid", Markup.plain("## Plan\na **bold** *move*, `code`\n- one\n> said"))
        assertEquals("2 * 3 * 4 #tag", Markup.plain("2 * 3 * 4 #tag"))
    }

    // --- the field ---

    private fun at(text: String) = TextFieldValue(text, TextRange(text.length))

    @Test fun `typing fast, a late echo isn't put over the next letter`() {
        var kept = ""
        val s = MarkdownState("", { kept }, { kept = it; true })
        s.typed(at("a")); s.typed(at("ab"))
        s.came("a") { _, was -> was }
        assertEquals("ab", s.value.text)
        s.came("ab") { _, was -> was }
        s.came("From the other tablet") { _, was -> was }
        assertEquals("a change from elsewhere is shown", "From the other tablet", s.value.text)
        s.came("a") { _, was -> was }
        assertEquals("even one that was typed once", "a", s.value.text)
    }

    @Test fun `refused, nothing moves`() {
        var kept = "abc"
        val s = MarkdownState("abc", { kept }, { if (it.length > 4) false else { kept = it; true } })
        s.typed(at("abcde")); assertEquals("abc", s.value.text)
        s.wrap("**"); assertEquals("abc", s.value.text)
        s.typed(at("abcd")); s.undo(); assertEquals("abc", s.value.text); assertEquals("abc", kept)
    }

    @Test fun `a pick replaces what was typed, and undo brings it back`() {
        var kept = "See [[Comp"
        val s = MarkdownState(kept, { kept }, { kept = it; true })
        s.put("[[Compost]]", 4, 10)
        assertEquals("See [[Compost]]", kept); assertEquals(15, s.value.selection.start)
        s.undo(); assertEquals("See [[Comp", kept)
    }
}
