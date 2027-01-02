package app.localmind.assistant

import app.localmind.assistant.domain.books.Glyph
import app.localmind.assistant.domain.books.GlyphRun
import app.localmind.assistant.domain.books.MarkColour
import app.localmind.assistant.domain.books.PageBox
import app.localmind.assistant.domain.books.PageWords
import app.localmind.assistant.domain.books.PaperMark
import app.localmind.assistant.domain.books.PaperMarks
import app.localmind.assistant.domain.notes.NoteRules
import app.localmind.assistant.domain.notes.NoteSource
import app.localmind.assistant.domain.notes.SourceKind
import app.localmind.assistant.domain.ocr.Box
import app.localmind.assistant.domain.ocr.OcrLine
import app.localmind.assistant.domain.ocr.OcrPage
import app.localmind.assistant.domain.ocr.OcrSymbol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** (3.1) Picking words on a page, and what's kept of a highlight. */
class PaperWordsUnitTests {
    /** A line of letters 0.01 wide from the left margin, [y] down the page. */
    private fun line(text: String, n: Int, y: Float, x: Float = 0.1f) =
        GlyphRun(text.mapIndexed { i, c -> Glyph(c.toString(), PageBox(x + i * 0.01f, y, x + (i + 1) * 0.01f, y + 0.02f)) }, n, false)

    private fun page(vararg lines: String, ys: List<Float> = lines.indices.map { 0.1f + it * 0.025f }) =
        PageWords.of(lines.mapIndexed { i, t -> line(t, i, ys[i]) }, 0.75f)

    private fun PageWords.all() = pick(0, words.lastIndex).text

    @Test fun `a press picks the word under it, and nothing on a margin`() {
        val p = page("the least energy", "is at rest")
        assertEquals("least", p.words[p.at(0.16f, 0.11f)!!].text)
        assertEquals("rest", p.words[p.at(0.18f, 0.135f)!!].text)
        assertNull(p.at(0.6f, 0.6f))
        assertNull(PageWords(emptyList()).at(0.5f, 0.5f))
    }

    @Test fun `a drag reaches the line it is level with, past the end of that line`() {
        val p = page("the least energy of them all", "is at rest", "and stays")
        assertEquals("rest", p.words[p.nearest(0.5f, 0.135f)!!].text)
    }

    @Test fun `a drag between paragraphs stays in its column`() {
        val p = PageWords.of(listOf(line("left one", 0, 0.1f), line("left two", 1, 0.16f), line("right one", 2, 0.1f, 0.5f), line("right two", 3, 0.13f, 0.5f)), 0.75f)
        assertTrue(p.words[p.nearest(0.17f, 0.14f)!!].line in 0..1)
        assertEquals("right", p.words[p.nearest(0.48f, 0.14f)!!].text)
    }

    @Test fun `picked backwards is the same`() {
        val p = page("one two three")
        assertEquals("one two three", p.pick(2, 0).text)
        assertEquals(p.pick(0, 2), p.pick(2, 0))
    }

    @Test fun `each line has one box`() {
        val p = page("one two", "three four")
        val boxes = p.pick(1, 2).boxes
        assertEquals(2, boxes.size)
        assertEquals(0.14f, boxes[0].l, 0.001f); assertEquals(0.17f, boxes[0].r, 0.001f)
        assertEquals(1, p.pick(0, 1).boxes.size)
    }

    @Test fun `a word broken over two lines is one again`() {
        assertEquals("the equilibrium", page("the equi-", "librium").all())
        assertEquals("soft hyphen too", page("soft hy\u00AD", "phen too").all().replace("\u00AD", "?"))
        assertEquals("a real one before a name: Anglo- Saxon", page("a real one before a name: Anglo-", "Saxon").all())
    }

    @Test fun `a gap between lines is a paragraph`() {
        assertEquals("one\ntwo three", page("one", "two", "three", ys = listOf(0.1f, 0.2f, 0.225f)).all())
    }

    @Test fun `Chinese is picked a character at a time, without spaces`() {
        val p = page("自由能最小", "的平衡态")
        assertEquals(9, p.words.size)
        assertEquals("小的平", p.pick(4, 6).text)
        assertEquals("用 Gibbs 说", page("用 Gibbs 说").all())
    }

    @Test fun `nothing unseen is picked`() {
        assertEquals("pay me", page("pa\u202Ey\u200B m\u0007e").all())
    }

    @Test fun `words read from a picture have their places too`() {
        fun l(t: String, top: Float) = OcrLine(t, Box(100f, top, 100f + t.length * 10, top + 20), t.indices.filter { t[it] != ' ' }.map { OcrSymbol(it, it + 1, Box(100f + it * 10, top + 2, 110f + it * 10, top + 18)) })
        val p = PageWords.of(OcrPage(1000, 2000, listOf(l("least energy", 200f), l("at rest", 230f))))
        assertEquals("least energy at rest", p.all())
        assertEquals(PageBox(0.16f, 0.1f, 0.22f, 0.11f).r, p.words[1].box.r, 0.0001f)
        assertEquals("energy", p.words[p.at(0.18f, 0.105f)!!].text)
    }

    private fun mark(id: String = "a", page: Int = 0, at: Long = 0, vararg boxes: PageBox = arrayOf(PageBox(0.1f, 0.1f, 0.5f, 0.12f))) = PaperMark(id, page, MarkColour.GREEN, "words", boxes.toList(), at)

    @Test fun `a page label is read back as its page`() {
        for (p in listOf(0, 11, 480)) assertEquals(p, PaperMarks.pageOf(PaperMarks.pageLabel(p)))
        assertEquals(11, PaperMarks.pageOf("pp. 12–14")); assertEquals(11, PaperMarks.pageOf("P.12"))
        for (no in listOf("", "chapter 3", "p. 0", "xii")) assertNull(no, PaperMarks.pageOf(no))
    }

    @Test fun `a highlight from a file is kept within the page, or not at all`() {
        assertEquals(listOf(PageBox(0f, 0.1f, 1f, 0.2f)), PaperMarks.clean(mark(boxes = arrayOf(PageBox(-4f, 0.1f, 9f, 0.2f), PageBox(Float.NaN, 0f, 1f, 1f), PageBox(0.5f, 0.5f, 0.2f, 0.6f))))!!.boxes)
        assertNull(PaperMarks.clean(mark(id = "../x"))); assertNull(PaperMarks.clean(mark(page = -1))); assertNull(PaperMarks.clean(mark(boxes = emptyArray())))
        assertEquals(PaperMarks.MAX_TEXT, PaperMarks.clean(mark().copy(text = "x".repeat(50_000)))!!.text.length)
    }

    @Test fun `a tap finds the highlight made last`() {
        val both = listOf(mark("old", at = 1), mark("new", at = 2), mark("elsewhere", page = 1, at = 3))
        assertEquals("new", PaperMarks.at(both, 0, 0.2f, 0.11f)?.id)
        assertNull(PaperMarks.at(both, 0, 0.2f, 0.3f))
    }

    @Test fun `highlights go page by page, and a backup's join without doubling`() {
        val low = mark("low", 0, 0, PageBox(0.1f, 0.8f, 0.2f, 0.9f))
        assertEquals(listOf("a", "low", "z"), PaperMarks.inOrder(listOf(mark("z", 3), low, mark("a"))).map { it.id })
        assertEquals(listOf("a", "low"), PaperMarks.merge(listOf(mark("a")), listOf(mark("a", 9), low)).map { it.id })
    }

    @Test fun `a note keeps which paper it quotes, and only for a book`() {
        val id = "0f8b1c2e-1111-4222-8333-444455556666"
        assertEquals(id, NoteRules.cleanSource(NoteSource(SourceKind.BOOK, "Gibbs", "p. 2", book = id))?.book)
        assertEquals("", NoteRules.cleanSource(NoteSource(SourceKind.BOOK, "Gibbs", "p. 2", book = "../../etc"))?.book)
        assertEquals("", NoteRules.cleanSource(NoteSource(SourceKind.WEB, "Gibbs", url = "https://example.com", book = id))?.book)
        assertNotNull(MarkColour.entries.map { it.argb }.toSet().takeIf { it.size == MarkColour.entries.size })
        assertTrue(MarkColour.entries.all { it.label.isNotBlank() })
    }
}
