package app.localmind.assistant

import app.localmind.assistant.domain.ink.InkRules
import app.localmind.assistant.domain.ink.InkTemplate
import app.localmind.assistant.domain.ink.InkTemplates
import app.localmind.assistant.domain.ink.MarkWeight
import app.localmind.assistant.domain.ink.TemplateGroup
import app.localmind.assistant.domain.ink.TemplateMark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** (2.22) The lines printed on a notepad page. */
class InkTemplateUnitTests {

    private fun xs(m: TemplateMark): List<Float> = when (m) {
        is TemplateMark.Line -> listOf(m.x0, m.x1)
        is TemplateMark.Rect -> listOf(m.left, m.right)
        is TemplateMark.Dot -> listOf(m.x)
        is TemplateMark.Label -> listOf(m.x)
    }

    private fun ys(m: TemplateMark): List<Float> = when (m) {
        is TemplateMark.Line -> listOf(m.y0, m.y1)
        is TemplateMark.Rect -> listOf(m.top, m.bottom)
        is TemplateMark.Dot -> listOf(m.y)
        is TemplateMark.Label -> listOf(m.y)
    }

    @Test
    fun everyTemplateStaysOnThePage() {
        for (t in InkTemplate.entries) {
            for (m in InkTemplates.marks(t)) {
                assertTrue("$t x", xs(m).all { it in 0f..InkRules.PAGE_W })
                assertTrue("$t y", ys(m).all { it in 0f..InkRules.PAGE_H })
            }
        }
    }

    @Test
    fun onlyBlankIsBlank() {
        for (t in InkTemplate.entries) {
            assertEquals("$t", t == InkTemplate.BLANK, InkTemplates.marks(t).isEmpty())
        }
    }

    @Test
    fun idsReadBackAndUnknownOnesAreBlank() {
        for (t in InkTemplate.entries) assertEquals(t, InkTemplate.of(t.id))
        assertEquals(InkTemplate.BLANK, InkTemplate.of("hexagons"))
        assertEquals(InkTemplate.BLANK, InkTemplate.of(null))
        assertEquals(InkTemplate.entries.size, InkTemplate.entries.map { it.id }.toSet().size)
        assertEquals(InkRules.BLANK, InkTemplate.BLANK.id)
    }

    @Test
    fun practiceSquaresAreEightToARowAndSquare() {
        val boxes = InkTemplates.marks(InkTemplate.TIAN).filterIsInstance<TemplateMark.Rect>()
        val firstRow = boxes.filter { it.top == boxes.first().top }
        assertEquals(8, firstRow.size)
        assertTrue(boxes.all { it.right - it.left == it.bottom - it.top })
    }

    @Test
    fun eachSquareCarriesItsOwnGuides() {
        fun guides(t: InkTemplate) = InkTemplates.square(t, 0f, 0f, 100f).size - 1
        assertEquals(2, guides(InkTemplate.TIAN))
        assertEquals(4, guides(InkTemplate.MI))
        assertEquals(3, guides(InkTemplate.HUI))
        assertEquals(4, guides(InkTemplate.JIU))
    }

    @Test
    fun tabHasSixLinesAndStaffFive() {
        fun linesInFirstGroup(t: InkTemplate): Int {
            val horizontal = InkTemplates.marks(t).filterIsInstance<TemplateMark.Line>().filter { it.y0 == it.y1 }
            val top = horizontal.first().y0
            return horizontal.count { it.y0 - top < 90f }
        }
        assertEquals(6, linesInFirstGroup(InkTemplate.TAB))
        assertEquals(5, linesInFirstGroup(InkTemplate.STAFF))
    }

    @Test
    fun chordBoxesHaveSixStrings() {
        val vertical = InkTemplates.marks(InkTemplate.CHORDS).filterIsInstance<TemplateMark.Line>().filter { it.x0 == it.x1 && it.weight == MarkWeight.STRONG }
        val firstBoxTop = vertical.minOf { it.y0 }
        val firstBox = vertical.filter { it.y0 == firstBoxTop }.sortedBy { it.x0 }.take(6)
        assertEquals(6, firstBox.size)
    }

    @Test
    fun theCjkGroupHoldsTheSquaresAndManuscriptPaper() {
        val cjk = InkTemplate.entries.filter { it.group == TemplateGroup.CJK }
        assertTrue(InkTemplate.TIAN in cjk && InkTemplate.GENKO in cjk && InkTemplate.PINYIN in cjk)
        assertTrue(InkTemplate.MI.spoken.isNotBlank())
    }
}
