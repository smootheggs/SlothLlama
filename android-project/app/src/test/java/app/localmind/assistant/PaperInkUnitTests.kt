package app.localmind.assistant

import app.localmind.assistant.domain.ink.InkColour
import app.localmind.assistant.domain.ink.InkDoc
import app.localmind.assistant.domain.ink.InkPoint
import app.localmind.assistant.domain.ink.InkRules
import app.localmind.assistant.domain.ink.InkStroke
import app.localmind.assistant.domain.ink.InkTool
import app.localmind.assistant.domain.ink.PaperInk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** (2.94) Writing on a PDF: where it's kept and how a paper's pages map to it. */
class PaperInkUnitTests {
    private val stroke = InkStroke(InkTool.PEN, InkColour.INK, 2f, listOf(InkPoint(10f, 10f, 0), InkPoint(20f, 20f, 8)))

    private fun written(vararg pages: Int): InkDoc = InkDoc(
        "paper-x", pages.map { InkRules.newPage(PaperInk.pageId(it)).copy(strokes = listOf(stroke)) }, createdAt = 5, updatedAt = 9
    )

    @Test fun idsArePlainFileNamesWhateverThePaperIdHolds() {
        for (raw in listOf("abc", "../../etc/passwd", "content://x/y?z=1", "", "日本語")) {
            val id = PaperInk.idFor(raw)
            assertEquals(InkRules.validId(id), id)
            assertTrue(PaperInk.isPaperId(id))
            assertEquals(PaperInk.PREFIX.length + 32, id.length)
        }
        assertEquals(PaperInk.idFor("same"), PaperInk.idFor("same"))
        assertFalse(PaperInk.idFor("a") == PaperInk.idFor("b"))
        assertFalse(PaperInk.isPaperId(InkRules.DRAFT_ID))
    }

    @Test fun pageIdsRoundTripAndStrangeOnesAreRefused() {
        for (i in listOf(0, 1, 9, 10, 499, 99999)) assertEquals(i, PaperInk.indexOf(PaperInk.pageId(i)))
        for (bad in listOf("", "p", "x1", "p01", "p-1", "p1a", "p1234567", "page")) assertNull(bad, PaperInk.indexOf(bad))
    }

    @Test fun shapesAreKeptWithinWhatTheFileHolds() {
        assertEquals(1000f / 0.75f, PaperInk.heightOf(0.75f), 0.01f)
        assertTrue(PaperInk.heightOf(0.1f) <= 3000f)
        assertEquals(PaperInk.PAGE_W / PaperInk.MAX_RATIO, PaperInk.heightOf(10f), 0.01f)
        assertEquals(PaperInk.heightOf(0.75f), PaperInk.heightOf(Float.NaN), 0.01f)
        assertEquals(PaperInk.heightOf(0.75f), PaperInk.heightOf(0f), 0.01f)
    }

    @Test fun openingLaysOutEveryPageWithTheWrittenOnesInPlace() {
        val opened = PaperInk.open("paper-x", written(3, 0), pageCount = 5, now = 100)
        assertEquals(5, opened.doc.pages.size)
        assertEquals((0 until 5).map(PaperInk::pageId), opened.doc.pages.map { it.id })
        assertEquals(listOf(0, 3), PaperInk.written(opened.doc))
        assertTrue(opened.beyond.isEmpty())
        assertEquals(5L, opened.doc.createdAt)
        val fresh = PaperInk.open("paper-x", null, pageCount = 2, now = 100)
        assertEquals(100L, fresh.doc.createdAt)
        assertTrue(PaperInk.written(fresh.doc).isEmpty())
    }

    @Test fun pagesPastAShorterFileAreSetAsideAndKept() {
        val opened = PaperInk.open("paper-x", written(1, 7, 9), pageCount = 4, now = 0)
        assertEquals(listOf(1), PaperInk.written(opened.doc))
        assertEquals(listOf("p7", "p9"), opened.beyond.map { it.id })
        val saved = PaperInk.forSaving(opened.doc, opened.beyond)!!
        assertEquals(listOf("p1", "p7", "p9"), saved.pages.map { it.id })
    }

    @Test fun onlyWrittenPagesAreSavedAndNothingWrittenMeansNoFile() {
        val opened = PaperInk.open("paper-x", written(2), pageCount = 6, now = 0)
        assertEquals(listOf("p2"), PaperInk.forSaving(opened.doc, opened.beyond)!!.pages.map { it.id })
        val cleared = opened.doc.copy(pages = opened.doc.pages.map { it.copy(strokes = emptyList()) })
        assertNull(PaperInk.forSaving(cleared, emptyList()))
    }

    @Test fun whatsSavedReadsBackFromTheFileWithItsPagesAndPlaces() {
        val tall = InkStroke(InkTool.PEN, InkColour.INK, 2f, listOf(InkPoint(990f, 2900f, 0), InkPoint(5f, 1500f, 8)))
        val opened = PaperInk.open("paper-x", null, pageCount = 12, now = 1)
        val doc = opened.doc.copy(pages = opened.doc.pages.mapIndexed { i, p -> if (i == 11) p.copy(strokes = listOf(tall)) else p })
        val bytes = app.localmind.assistant.domain.ink.InkCodec.encode(PaperInk.forSaving(doc, opened.beyond)!!)
        val back = app.localmind.assistant.domain.ink.InkCodec.decode(bytes)!!
        assertEquals("paper-x", back.id)
        assertEquals(listOf("p11"), back.pages.map { it.id })
        val pt = back.pages[0].strokes[0].points[0]
        assertEquals(990f, pt.x, 0.11f)
        assertEquals(2900f, pt.y, 0.11f)
        assertEquals(listOf(11), PaperInk.written(PaperInk.open("paper-x", back, 12, 2).doc))
    }

    @Test fun aPaperKeepsAtMostAsManyPagesAsANote() {
        val many = PaperInk.open("paper-x", written(*(0 until PaperInk.MAX_WRITTEN).toList().toIntArray()), pageCount = 150, now = 0)
        assertTrue(PaperInk.full(many.doc, many.beyond, 120))
        assertFalse(PaperInk.full(many.doc, many.beyond, 5))
        val few = PaperInk.open("paper-x", written(0), pageCount = 150, now = 0)
        assertFalse(PaperInk.full(few.doc, few.beyond, 120))
        assertTrue(PaperInk.full(few.doc, few.beyond, 999))
    }
}
