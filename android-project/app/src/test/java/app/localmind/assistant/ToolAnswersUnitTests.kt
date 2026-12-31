package app.localmind.assistant

import app.localmind.assistant.domain.calc.ToolAnswers
import app.localmind.assistant.domain.calc.ToolLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.95.12: the calculator's cards, words and numbers together, away from the page that draws them. */
class ToolAnswersUnitTests {

    private fun List<ToolLine>.value(label: String): String =
        filterIsInstance<ToolLine.Answer>().firstOrNull { it.label.startsWith(label) }?.value ?: error("no \"$label\" in $this")

    private fun List<ToolLine>.isProblem(): Boolean = size == 1 && (single() as? ToolLine.Note)?.problem == true

    @Test
    fun `a list and pairs`() {
        val s = ToolAnswers.list("2, 4, 4, 4, 5, 5, 7, 9")
        assertEquals("8", s.value("Count"))
        assertEquals("5", s.value("Mean"))
        assertEquals("2", s.value("Population sd"))
        assertEquals("40", s.value("Sum"))
        assertTrue(ToolAnswers.list("2, four").isProblem())
        val fit = ToolAnswers.pairs("1 3\n2 5\n3 7")
        assertEquals("1", fit.value("y = a"))
        assertEquals("2", fit.value("b (slope)"))
        assertTrue(ToolAnswers.pairs("1 2\n1 3").isProblem())
        assertTrue(ToolAnswers.pairs("1 2 3").isProblem())
    }

    @Test
    fun `the normal curve, and what isn't a number is said, not taken for infinity`() {
        assertEquals("0.95000", ToolAnswers.normal("0", "1", "-1.959963985", "1.959963985").value("P(-1").padEnd(7, '0').take(7))
        assertEquals("0.5", ToolAnswers.normal("10", "2", "", "10").value("P(−∞"))
        assertEquals("1", ToolAnswers.normal("0", "1", "", "").value("P(−∞ ≤ X ≤ ∞)"))
        assertTrue(ToolAnswers.normal("0", "1", "", "1.9x").isProblem())
        assertTrue(ToolAnswers.normal("0", "0", "", "1").isProblem())
        assertTrue(ToolAnswers.normalInverse("0", "1", "0.95").value("x with").startsWith("1.64485"))
        assertTrue(ToolAnswers.normalInverse("0", "1", "1").isProblem())
    }

    @Test
    fun `counts are whole numbers within what the sums can hold`() {
        val ten = ToolAnswers.counts("10", "0.5", "5", "5")
        assertEquals("0.24609375", ten.value("P(X = 5)"))
        assertEquals("0.62304688", ten.value("P(X ≤ 5)").padEnd(10, '0').take(10))
        assertEquals("5 · 1.58114", ten.value("Mean"))
        assertTrue(ToolAnswers.counts(null, "3", "5", "5").value("P(X = 5)").startsWith("0.1008188"))
        assertEquals("1", ToolAnswers.counts(null, "3", "0", "1000").value("P(0"))
        assertEquals("0", ToolAnswers.counts("10", "0.5", "11", "20").value("P(11"))
        // 5.7 used to be read as 5, and a mean past the limit gave a chance of 0.
        assertTrue(ToolAnswers.counts("10", "0.5", "5.7", "6").isProblem())
        assertTrue(ToolAnswers.counts("10.5", "0.5", "5", "6").isProblem())
        assertTrue(ToolAnswers.counts(null, "200000", "0", "300000").isProblem())
        assertTrue(ToolAnswers.counts("200000", "0.5", "0", "5").isProblem())
        assertTrue(ToolAnswers.counts("10", "0.5", "6", "5").isProblem())
    }

    @Test
    fun `cash flows, one IRR, several or none, and never more than it can work out`() {
        val one = ToolAnswers.cashFlows("-1000\n300\n400\n500", "10")
        assertTrue(one.value("NPV at 10%").replace("−", "-").startsWith("-21.03"))
        assertTrue(one.value("IRR").startsWith("8.89"))
        assertEquals("in period 3", one.value("Payback (simple)"))
        assertEquals("Never", one.value("Payback (discounted"))
        val two = ToolAnswers.cashFlows("-1000, 2300, -1320", "12")
        assertEquals("10%, 20%", two.value("IRRs"))
        assertTrue((two.last() as ToolLine.Note).problem)
        assertEquals("No real IRR", ToolAnswers.cashFlows("100; 50", "").value("IRR"))
        assertEquals(emptyList<ToolLine>(), ToolAnswers.cashFlows(" \n, ", "10"))
        assertTrue(ToolAnswers.cashFlows("-1000\nabc", "10").isProblem())
        assertTrue(ToolAnswers.cashFlows(List(3_000) { "1" }.joinToString("\n"), "10").isProblem())
    }
}
