package app.localmind.assistant

import app.localmind.assistant.domain.write.Binder
import app.localmind.assistant.domain.write.BinderNode
import app.localmind.assistant.domain.write.Compile
import app.localmind.assistant.domain.write.Find
import app.localmind.assistant.domain.write.Pace
import app.localmind.assistant.domain.write.Shape
import app.localmind.assistant.domain.write.Snap
import app.localmind.assistant.domain.write.Snapshots
import app.localmind.assistant.domain.write.Targets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** 2.75: Writing's targets and sessions, find and replace, export and snapshots. */
class WritingToolsUnitTests {
    private var next = 0
    private fun ids() = "n${next++}"
    private fun day(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).toEpochDay()
    private val monday = day(2027, 1, 4)

    @Test
    fun `the pace counts only the days you write, today included`() {
        assertEquals(5, Pace.writingDays(monday, monday + 6, Pace.WEEKDAYS))
        assertEquals(7, Pace.writingDays(monday, monday + 6, Pace.EVERY_DAY))
        assertEquals(0, Pace.writingDays(monday + 1, monday, Pace.WEEKDAYS))
        val t = Targets(words = 10_000, by = monday + 13, days = Pace.WEEKDAYS)
        // Ten writing days in two weeks: 9,000 left is 900 a day.
        assertEquals(900, Pace.daily(t, 1_000, monday))
        assertEquals(901, Pace.daily(t, 991, monday))
        assertEquals(0, Pace.daily(t, 12_000, monday))
        assertNull(Pace.daily(t.copy(by = 0), 0, monday))
        // Past the date: all that's left, today.
        assertEquals(9_000, Pace.daily(t, 1_000, monday + 30))
        // No goal on a day you don't write; your own number when you don't use the pace.
        assertEquals(0, Pace.goal(t, 1_000, monday + 5))
        assertEquals(300, Pace.goal(t.copy(usePace = false, session = 300), 1_000, monday + 5))
        val said = Pace.describe(t, 1_000, monday) { "18 January" }!!
        assertTrue(said, said.startsWith("900 words a day to reach 10,000 by 18 January: 9,000 to go over 10 writing days, 5 a week"))
        assertEquals(Pace.EVERY_DAY, Pace.clean(Targets(days = 0)).days)
        assertEquals(0, Pace.clean(Targets(words = -4)).words)
    }

    @Test
    fun `a session counts the change in what's counted, cuts too, and starts each day`() {
        var p = Binder.create("p", "T", Shape.BLANK, 1, ::ids)
        p = Binder.setTargets(p, Targets(session = 100, usePace = false), 2)
        val doc = p.draft.children.first().id
        p = Binder.saved(p, doc, 60, 3, monday)
        assertEquals(Binder.Today(60, 100), Binder.today(p, monday))
        assertFalse(p.session!!.reached)
        p = Binder.saved(p, doc, 120, 4, monday)
        assertEquals(120, Binder.today(p, monday).written)
        assertTrue(p.session!!.reached)
        p = Binder.saved(p, doc, 90, 5, monday)
        assertEquals(90, Binder.today(p, monday).written)
        assertTrue("reached stays reached", p.session!!.reached)
        // A new goal for today counts what's been written already.
        assertEquals(Binder.Today(90, 80), Binder.today(Binder.setTargets(p, p.targets.copy(session = 80), 5), monday))
        assertTrue(Binder.setTargets(p, p.targets.copy(session = 80), 5).session!!.reached)
        // The next day starts again at nothing.
        assertEquals(Binder.Today(0, 100), Binder.today(p, monday + 1))
        p = Binder.saved(p, doc, 100, 6, monday + 1)
        assertEquals(10, Binder.today(p, monday + 1).written)
        // Notes don't count unless you ask.
        val note = Binder.add(p, Binder.NOTES, BinderNode.DOC, "nn", "A note", 7)!!
        assertEquals(10, Binder.today(Binder.saved(note, "nn", 500, 8, monday + 1), monday + 1).written)
        val all = Binder.setTargets(note, note.targets.copy(draftOnly = false), 8)
        assertEquals(510, Binder.today(Binder.saved(all, "nn", 500, 9, monday + 1), monday + 1).written)
        // A document's own target, and the file keeps it all.
        p = Binder.setTarget(p, doc, 2_000, 10)
        val back = Binder.decode(Binder.encode(p))!!
        assertEquals(2_000, Binder.find(back, doc)!!.target)
        assertEquals(p.session, back.session)
        assertEquals(p.targets, back.targets)
    }

    @Test
    fun `a project file from 2_74 still reads, with no targets`() {
        val old = """{"format":"slothwrite-project","v":1,"id":"p","title":"Old","roots":[
            {"id":"draft","kind":"folder","title":"Draft","children":[{"id":"a","kind":"doc","title":"A","words":3}]},
            {"id":"notes","kind":"folder","title":"Notes"},{"id":"research","kind":"folder","title":"Research"}]}"""
        val p = Binder.decode(old)!!
        assertEquals(Targets(), p.targets)
        assertNull(p.session)
        assertEquals(0, Binder.find(p, "a")!!.target)
        // Silly values from a file are made sensible.
        val silly = old.replace("\"words\":3", "\"words\":3,\"target\":-5").replace("\"title\":\"Old\"", "\"title\":\"Old\",\"targets\":{\"days\":0,\"words\":-1}")
        val q = Binder.decode(silly)!!
        assertEquals(0, Binder.find(q, "a")!!.target)
        assertEquals(Pace.EVERY_DAY, q.targets.days)
        assertEquals(0, q.targets.words)
    }

    @Test
    fun `find takes the words as typed, with case and whole words as asked`() {
        val text = "The citizen, citizens and CITIZEN: a citizen's vote."
        assertEquals(4, Find.matches(text, "citizen", Find.Options()).size)
        assertEquals(3, Find.matches(text, "citizen", Find.Options(matchCase = true)).size)
        assertEquals(3, Find.matches(text, "citizen", Find.Options(wholeWords = true)).size)
        assertEquals(listOf(4 until 11), Find.matches(text, "citizen", Find.Options(matchCase = true, wholeWords = true)).take(1))
        // Patterns mean nothing: a dot is a dot.
        assertEquals(1, Find.matches("a.b axb", "a.b", Find.Options()).size)
        assertTrue(Find.matches(text, "", Find.Options()).isEmpty())
        assertEquals(2, Find.matches("aaaa", "aa", Find.Options()).size)
        val (out, n) = Find.replaceAll(text, "citizen", "resident", Find.Options(wholeWords = true))
        assertEquals(3, n)
        assertEquals("The resident, citizens and resident: a resident's vote.", out)
        assertEquals("The person, citizens and CITIZEN: a citizen's vote.", Find.replaceAt(text, 4 until 11, "person"))
        assertEquals(text, Find.replaceAt(text, 100 until 105, "x"))
        assertEquals(Find.MAX_MATCHES, Find.matches("a".repeat(Find.MAX_MATCHES + 10), "a", Find.Options()).size)
    }

    @Test
    fun `export walks the Draft in order, titles as headings, documents apart`() {
        var p = Binder.create("p", "M", Shape.MANIFESTO, 1, ::ids)
        val texts = HashMap<String, String>()
        Binder.documents(p.draft).forEachIndexed { i, id -> texts[id] = "Text **$i**." }
        val md = Compile.draft(p, Compile.Options()) { texts[it].orEmpty() }
        assertTrue(md, md.startsWith("# Preamble\n\nText **0**.\n\n✻\n\n# Principles\n\n## 1.\n\nText **1**."))
        assertTrue(md.endsWith("# Close\n\nText **3**.\n"))
        val plain = Compile.draft(p, Compile.Options(plain = true, separator = false, stripMarks = true)) { texts[it].orEmpty() }
        assertTrue(plain, plain.startsWith("Preamble\n\nText 0.\n\nPrinciples\n\n1.\n\nText 1."))
        assertFalse(plain.contains("✻") || plain.contains("**"))
        // Notes and Research stay out.
        p = Binder.add(p, Binder.NOTES, BinderNode.DOC, "nn", "Secret note", 2)!!
        assertFalse(Compile.draft(p, Compile.Options()) { texts[it].orEmpty() }.contains("Secret"))
        assertEquals("Heading\n• one\nquote and bold", Compile.strip("# Heading\n- one\n> quote and **bold**"))
        assertEquals("One\n\nBody.\n", Compile.document("One", "Body.", Compile.Options()).replace("# ", ""))
        assertEquals("The Commons a draft.md", Compile.fileName("The Commons/ a draft", plain = false))
        assertEquals("Writing.txt", Compile.fileName("../..", plain = true))
    }

    @Test
    fun `snapshots keep the newest, letting the automatic ones go first`() {
        var list = emptyList<Snap>()
        for (i in 0 until Snapshots.MAX) list = Snapshots.add(list, Snap("s$i", i.toLong(), "", 0, auto = i % 2 == 0)).first
        assertEquals(Snapshots.MAX, list.size)
        val (kept, dropped) = Snapshots.add(list, Snap("new", 1_000, "mine"))
        assertEquals(Snapshots.MAX, kept.size)
        assertEquals("new", kept.first().id)
        assertEquals(listOf("s0"), dropped.map { it.id })
        val back = Snapshots.decode(Snapshots.encode(kept + Snap("../evil", 5)))
        assertEquals(Snapshots.MAX, back.size)
        assertTrue(back.none { it.id.contains("/") })
        assertTrue(Snapshots.decode("not json").isEmpty())
        assertNotNull(back.firstOrNull { it.name == "mine" })
    }
}
