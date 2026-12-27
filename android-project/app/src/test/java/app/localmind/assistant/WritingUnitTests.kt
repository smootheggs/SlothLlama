package app.localmind.assistant

import app.localmind.assistant.domain.write.Binder
import app.localmind.assistant.domain.write.BinderNode
import app.localmind.assistant.domain.write.Markup
import app.localmind.assistant.domain.write.Markup.Kind
import app.localmind.assistant.domain.write.Shape
import app.localmind.assistant.domain.write.Words
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.74: Writing's binder, its file, the marks the editor styles, and counting words. */
class WritingUnitTests {
    private var next = 0
    private fun ids() = "n${next++}"
    private fun manifesto() = Binder.create("p1", "The Commons Manifesto", Shape.MANIFESTO, 1, ::ids)

    @Test
    fun `a project starts from its shape`() {
        val p = manifesto()
        assertEquals(Binder.ROOTS, p.roots.map { it.id })
        assertEquals(listOf("Preamble", "Principles", "Demands", "Close"), p.draft.children.map { it.title })
        assertTrue(p.private)
        Shape.entries.forEach { assertNotNull(Binder.decode(Binder.encode(Binder.create("x", "", it, 1, ::ids)))) }
    }

    @Test
    fun `items are added beside a document or inside a folder`() {
        val p = manifesto()
        val principles = p.draft.children[1]
        val inFolder = Binder.add(p, principles.id, BinderNode.DOC, "d1", "2. Languages", 5)!!
        assertEquals("d1", Binder.find(inFolder, principles.id)!!.children.last().id)
        val preamble = p.draft.children[0]
        val after = Binder.add(p, preamble.id, BinderNode.DOC, "d2", "", 5)!!
        assertEquals(listOf(preamble.id, "d2"), after.draft.children.take(2).map { it.id })
        assertEquals("Untitled", Binder.find(after, "d2")!!.title)
        assertNull(Binder.add(p, preamble.id, BinderNode.DOC, preamble.id, "dupe", 5))
        assertNull(Binder.add(p, preamble.id, BinderNode.DOC, "../x", "bad", 5))
    }

    @Test
    fun `items move, indent and outdent, and never into themselves`() {
        val p = manifesto()
        val (preamble, principles) = p.draft.children
        val moved = Binder.move(p, preamble.id, 1, 2)
        assertEquals(principles.id, moved.draft.children[0].id)
        val close = p.draft.children[3]
        val demands = p.draft.children[2]
        val indented = Binder.indent(p, close.id, 2)
        assertEquals(close.id, Binder.find(indented, demands.id)!!.children.last().id)
        val back = Binder.outdent(indented, close.id, 3)
        assertEquals(listOf(preamble.id, principles.id, demands.id, close.id), back.draft.children.map { it.id })
        assertNull(Binder.moveInto(p, principles.id, principles.id, 2))
        assertNull(Binder.moveInto(p, Binder.DRAFT, Binder.NOTES, 2))
        assertEquals(p.draft, Binder.outdent(p, preamble.id, 2).draft)
        assertTrue(Binder.foldersFor(p, principles.id).none { it.node.id == principles.id })
    }

    @Test
    fun `the trash keeps things for thirty days`() {
        val p = manifesto()
        val principles = p.draft.children[1]
        val docs = Binder.documents(principles)
        val trashed = Binder.trash(p, principles.id, 1_000)
        assertNull(Binder.find(trashed, principles.id))
        assertEquals(1, trashed.trash.size)
        assertEquals(p.draft.children.map { it.id }.toSet(), (Binder.restore(trashed, principles.id, 2_000).draft.children.map { it.id }).toSet())
        val (kept, _) = Binder.purge(trashed, 1_000 + 29L * 86_400_000)
        assertEquals(1, kept.trash.size)
        val (gone, files) = Binder.purge(trashed, 1_000 + 31L * 86_400_000)
        assertTrue(gone.trash.isEmpty())
        assertEquals(docs, files)
        assertEquals(p, Binder.trash(p, Binder.DRAFT, 5).copy(updatedAt = p.updatedAt))
    }

    @Test
    fun `counts add up, and rows show what's open`() {
        var p = manifesto()
        val preamble = p.draft.children[0]
        p = Binder.saved(p, preamble.id, 640, 9)
        val note = p.roots[1].children.first()
        p = Binder.saved(p, note.id, 100, 9)
        assertEquals(640, Binder.draftWords(p))
        val rows = Binder.rows(p, setOf(Binder.DRAFT))
        assertEquals(listOf(Binder.DRAFT) + p.draft.children.map { it.id } + listOf(Binder.NOTES, Binder.RESEARCH), rows.map { it.node.id })
        assertEquals(1, rows[1].depth)
        assertEquals(listOf("Draft", "Principles", "1. "), Binder.path(p, p.draft.children[1].children.first().id).map { it.title })
    }

    @Test
    fun `a project file is checked before it's used`() {
        val good = Binder.encode(manifesto())
        assertNotNull(Binder.decode(good))
        assertNull(Binder.decode("{}"))
        assertNull(Binder.decode(good.replace("\"id\":\"p1\"", "\"id\":\"../p\"")))
        assertNull(Binder.decode(good.replace("\"id\":\"research\"", "\"id\":\"elsewhere\"")))
        val dupe = good.replace("\"id\":\"n1\"", "\"id\":\"n0\"")
        assertNull(Binder.decode(dupe))
        val controls = Binder.decode(good.replace("\"title\":\"Preamble\"", "\"title\":\"Pre\\u0007amble\""))!!
        assertEquals("Preamble", controls.draft.children[0].title)
    }

    private fun kinds(text: String) = Markup.spans(text).map { text.substring(it.start, it.end) to it.kind }

    @Test
    fun `the marks are found line by line`() {
        val k = kinds("# Title\n> a quote\n- item with *stress* and **weight**\n1. first `code`")
        assertTrue(("# " to Kind.MARK) in k)
        assertTrue(("Title" to Kind.H1) in k)
        assertTrue(("a quote" to Kind.QUOTE) in k)
        assertTrue(("- " to Kind.LIST) in k)
        assertTrue(("stress" to Kind.ITALIC) in k)
        assertTrue(("weight" to Kind.BOLD) in k)
        assertTrue(("1. " to Kind.LIST) in k)
        assertTrue(("code" to Kind.CODE) in k)
        // Not emphasis: a star with spaces round it, snake_case, an unclosed mark, across lines.
        assertTrue(kinds("2 * 3 * 4").none { it.second == Kind.ITALIC })
        assertTrue(kinds("snake_case_name").none { it.second == Kind.ITALIC })
        assertTrue(kinds("*open\nclose*").none { it.second == Kind.ITALIC })
        assertEquals("Sub" to Kind.H3, kinds("### Sub").last())
    }

    @Test
    fun `the format bar wraps, prefixes and continues lists`() {
        val b = Markup.wrap(Markup.Edit("make this bold", 5, 9), "**")
        assertEquals("make **this** bold", b.text)
        assertEquals("make this bold", Markup.wrap(b, "**").text)
        val h = Markup.linePrefix(Markup.Edit("Title\nbody", 2), "# ")
        assertEquals("# Title\nbody", h.text)
        assertEquals("## Title\nbody", Markup.linePrefix(h, "## ").text)
        assertEquals("Title\nbody", Markup.linePrefix(h, "# ").text)
        val two = Markup.linePrefix(Markup.Edit("a\nb", 0, 3), "- ")
        assertEquals("- a\n- b", two.text)
        val nextItem = Markup.newline(Markup.Edit("1. first", 8))!!
        assertEquals("1. first\n2. ", nextItem.text)
        assertEquals("1. first\n", Markup.newline(Markup.Edit("1. first\n2. ", 12))!!.text)
        assertNull(Markup.newline(Markup.Edit("plain", 5)))
    }

    @Test
    fun `words are counted like a writer counts them`() {
        assertEquals(0, Words.count(""))
        assertEquals(4, Words.count("# It's a well-known *fact*."))
        assertEquals(3, Words.count("one\ntwo  three"))
        assertEquals(4, Words.count("你好世界"))
        assertEquals(2, Words.count("안녕하세요 친구"))
        assertFalse(Words.count("— — —") > 0)
    }
}
