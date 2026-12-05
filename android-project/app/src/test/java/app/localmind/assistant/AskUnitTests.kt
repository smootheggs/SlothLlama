package app.localmind.assistant

import app.localmind.assistant.domain.ask.AskPeople
import app.localmind.assistant.domain.reading.Passages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.1: who the one Ask offers, and what part of a long text goes with a question. */
class AskUnitTests {

    private val known = setOf("trader", "librarian", "general", "maths", "mine")

    @Test
    fun `the row keeps the screen's suggestion first and adds last picks and SlothLlama`() {
        assertEquals(listOf("trader", "librarian", "maths", "general"), AskPeople.row("trader", "librarian", listOf("maths", "trader"), "general", known))
        // A persona deleted since is left out; each face once; at most four.
        assertEquals(listOf("trader", "general"), AskPeople.row("trader", "gone", listOf("gone", "trader"), "general", known))
        assertEquals(4, AskPeople.row("trader", "librarian", listOf("maths", "mine", "general"), "general", known).size)
    }

    @Test
    fun `the last pick on a screen is selected, else its suggestion, else SlothLlama`() {
        assertEquals("librarian", AskPeople.selected("trader", "librarian", "general", known))
        assertEquals("trader", AskPeople.selected("trader", null, "general", known))
        assertEquals("trader", AskPeople.selected("trader", "gone", "general", known))
        assertEquals("general", AskPeople.selected(null, null, "general", known))
    }

    @Test
    fun `a pick moves to the front of the recent list`() {
        assertEquals(listOf("maths", "trader", "librarian"), AskPeople.picked(listOf("trader", "maths", "librarian"), "maths"))
        assertEquals(AskPeople.RECENT, AskPeople.picked((1..10).map { "p$it" }, "x").size)
    }

    /** A paper of 40 paragraphs: an abstract, sections, the method deep inside, a conclusion. */
    private val paper = buildString {
        append("## Abstract\n\nWe show that credit growth predicts financial crises across fourteen countries since 1870.\n\n")
        for (i in 1..14) append("## Section $i\n\n" + "Filler about history and institutions in part $i. ".repeat(30) + "\n\n" +
            "More background on banking in part $i. ".repeat(30) + "\n\n")
        append("## Data and method\n\nWe estimate a logit model of crisis probability on lagged loan growth and money growth, with country fixed effects.\n\n")
        for (i in 15..18) append("## Section $i\n\n" + "Further filler in part $i. ".repeat(40) + "\n\n")
        append("## Conclusion\n\nCredit booms, not money, are the warning sign policy makers should watch.\n\n")
    }

    @Test
    fun `a short text goes whole`() {
        assertEquals("Just a note.", Passages.pick("Just a note.", "anything", 2_400))
    }

    @Test
    fun `a long text keeps its opening and the passage the question names`() {
        assertTrue(Passages.tokens(paper) > 2_400)
        val got = Passages.pick(paper, "Which logit model and fixed effects do they estimate?", 900)
        assertTrue(got.contains("credit growth predicts financial crises"))
        assertTrue(got, got.contains("logit model of crisis probability"))
        assertTrue(got.contains("## Data and method"))
        assertTrue(got.contains("[…]"))
        assertTrue(Passages.tokens(got) <= 960)
    }

    @Test
    fun `a question with nothing particular gets the opening, the conclusion and the sections' starts`() {
        val got = Passages.pick(paper, "Sum up this paper in five short points.", 1_200)
        assertTrue(got.contains("credit growth predicts financial crises"))
        assertTrue(got, got.contains("Credit booms, not money, are the warning sign"))
        assertFalse(got.contains("Further filler in part 17. Further filler in part 17. Further filler in part 17. Further filler in part 17. Further filler in part 17. Further filler in part 17. Further filler in part 17. Further filler in part 17. Further filler in part 17. Further filler in part 17. Further filler in part 17. Further filler in part 17. Further filler in part 17. Further filler in part 17. Further filler in part 17. Further filler in part 17. Further filler in part 17. Further filler in part 17. Further filler in part 17. Further filler in part 17. Further filler in part 17. Further filler in part 17. Further filler in part 17. Further filler in part 17. Further filler in part 17. Further filler in part 17. Further filler in part 17. Further filler in part 17. Further filler in part 17. Further filler in part 17. Further filler in part 17. Further filler in part 17. Further filler in part 17. Further filler in part 17. Further filler in part 17. Further filler in part 17. Further filler in part 17."))
        assertTrue(Passages.tokens(got) <= 1_260)
    }

    @Test
    fun `a page-long paragraph from a PDF is cut in pieces, so the right piece can go`() {
        val blob = "Opening words of the paper. " + "Plain filler sentence here. ".repeat(400) + "The decisive estimate is a seven percent rise. " + "Plain filler sentence here. ".repeat(400)
        val got = Passages.pick(blob, "What is the decisive estimate?", 600)
        assertTrue(got.contains("Opening words"))
        assertTrue(got, got.contains("decisive estimate is a seven percent rise"))
    }

    @Test
    fun `Chinese questions match by character pairs`() {
        val text = "## 引言\n\n" + "这是背景介绍。".repeat(300) + "\n\n## 方法\n\n我们用面板回归估计信贷增长对危机的影响。\n\n" + "## 其他\n\n" + "更多内容。".repeat(400)
        val got = Passages.pick(text, "他们用什么回归方法？", 700)
        assertTrue(got, got.contains("面板回归"))
    }
}
