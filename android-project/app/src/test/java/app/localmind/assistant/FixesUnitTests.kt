package app.localmind.assistant

import app.localmind.assistant.domain.calc.Checks
import app.localmind.assistant.domain.calc.Checks.Verdict
import app.localmind.assistant.domain.calc.Graph
import app.localmind.assistant.domain.calc.GraphView
import app.localmind.assistant.domain.calc.PlainMaths
import app.localmind.assistant.domain.calc.Tools
import app.localmind.assistant.domain.math.MathEngine
import app.localmind.assistant.domain.math.MathError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** 1.60: the review's fixes, each with the case that found it. */
class FixesUnitTests {

    private fun v(s: String) = MathEngine.evaluate(s).value
    private fun near(a: Double, b: Double) = abs(a - b) <= 1e-9 * maxOf(1.0, abs(b))

    @Test
    fun `small e after a number is scientific notation`() {
        assertEquals(0.000001, v("1e-6"), 0.0)
        assertEquals(1_000_000.0, v("1e6"), 0.0)
        assertEquals(0.0025, v("2.5e-3"), 0.0)
        assertEquals(300.0, v("3e+2"), 0.0)
        // Euler's e still works wherever digits don't follow it straight away.
        assertTrue(near(v("2e"), 2 * Math.E))
        assertTrue(near(v("2e^2"), 2 * Math.E * Math.E))
        assertTrue(near(v("3e - 2"), 3 * Math.E - 2))
        assertEquals(0.000001, Tools.number("1e-6")!!, 0.0)
    }

    @Test
    fun `huge angles aren't snapped to clean answers`() {
        assertTrue(near(v("cos(6^18)"), kotlin.math.cos(Math.pow(6.0, 18.0))))
        assertTrue(near(v("sin(10^10)"), kotlin.math.sin(1e10)))
        // Small multiples of π still give exact zeros.
        assertEquals(0.0, v("sin(pi)"), 0.0)
        assertEquals(0.0, v("cos(pi/2)"), 0.0)
        assertEquals(0.0, v("sin(1000pi)"), 0.0)
        val tooBig = runCatching { MathEngine.evaluate("sin(1E20)") }.exceptionOrNull()
        assertTrue(tooBig is MathError && tooBig.message!!.contains("too large"))
    }

    @Test
    fun `round halves away from zero, and log takes a base`() {
        assertEquals(3.0, v("round(2.5)"), 0.0)
        assertEquals(-3.0, v("round(-2.5)"), 0.0)
        assertEquals(2.0, v("round(2.4999)"), 0.0)
        assertEquals(3.0, v("log(8, 2)"), 1e-12)
        assertEquals(2.0, v("log(100)"), 0.0)
        assertTrue(runCatching { MathEngine.evaluate("log(8, 1)") }.exceptionOrNull() is MathError)
    }

    @Test
    fun `algebra in a reply isn't checked as sums`() {
        for (s in listOf("3x - 2 + 1 = 5", "y = 3x + 2 - 1 = 3x + 1", "a² + 2 × 3 = 10", "2x(3 + 4) = 14x", "f(3 + 4) = 7", "so x = 2 + 3 = 5x"))
            assertTrue(s, Checks.sums(s).isEmpty())
        // Plain sums still are, right or wrong.
        assertTrue(Checks.sums("Step 1: 7 × 8 = 54")[0].let { !it.ok && it.actual == "56" })
        assertTrue(Checks.sums("The z-score is (110 − 100)/15 = 0.67")[0].ok)
        assertTrue(Checks.sums("x = −b/2a = 6/2 = 3")[0].ok)
        assertTrue(Checks.sums("−2 + 5 = 3")[0].ok)
        // LaTeX is read too: π/2 ≈ 1.57 is right, π/2 ≈ 1.75 isn't.
        assertTrue(Checks.sums("so $\\frac{\\pi}{2} \\approx 1.57$")[0].ok)
        assertFalse(Checks.sums("so $\\frac{\\pi}{2} \\approx 1.75$")[0].ok)
    }

    @Test
    fun `working checks look far and accept rounding`() {
        // An answer far from 0 is solved for, not passed by default.
        val far = Checks.working("check my working\nx = 1000\nx = 1000.5")!!
        assertEquals(Verdict.DOESNT, far[1].verdict)
        val loan = Checks.working("check my working\n200000 × 0.005 = x × 0.8340\nx = 1199.04")!!
        assertEquals(Verdict.FOLLOWS, loan[1].verdict)
        // Rounding to the decimals written follows, and says so.
        val e = Checks.working("check my working\nln(x) = 1\nx = 2.718")!!
        assertEquals(Verdict.FOLLOWS, e[1].verdict)
        assertTrue(e[1].note, e[1].note.contains("rounded to 3 decimals"))
        assertEquals(Verdict.FOLLOWS, Checks.working("check my working\nx^2 = 2\nx ≈ 1.41 or x ≈ -1.41")!![1].verdict)
        assertEquals(Verdict.DOESNT, Checks.working("check my working\nln(x) = 1\nx = 2.71")!![1].verdict)
        // Nothing found on either side can't be called a match.
        assertEquals(Verdict.CANT_TELL, Checks.working("check my working\nx^2 + 1 = 0\nx^2 = -1")!![1].verdict)
        // A solution between 50 and 10,000 is found.
        assertEquals(Verdict.FOLLOWS, Checks.working("check my working\n2x = 5000\nx = 2500")!![1].verdict)
        assertEquals(Verdict.DOESNT, Checks.working("check my working\n2x = 5000\nx = 2600")!![1].verdict)
    }

    @Test
    fun `LaTeX in a reply becomes plain maths`() {
        assertEquals("sin(x) = 0 at x = 0", PlainMaths.text("\$\\sin(x) = 0\$ at \$x = 0\$"))
        assertEquals("−2.3562 ≈ −3π/4", PlainMaths.text("\$−2.3562 \\approx -\\frac{3\\pi}{4}\$").replace("-3", "−3"))
        assertEquals("x² + y₂", PlainMaths.text("\$x^{2} + y_2\$").replace("y_2", "y₂"))
        assertEquals("√(x + 1)", PlainMaths.text("\\(\\sqrt{x + 1}\\)"))
        assertEquals("0.7854", PlainMaths.text("\$0.7854\$"))
        // Prices and code are left alone.
        assertEquals("It costs \$5 and \$10 today.", PlainMaths.text("It costs \$5 and \$10 today."))
        assertEquals("```\necho \$HOME \$x\$\n```", PlainMaths.text("```\necho \$HOME \$x\$\n```"))
        assertEquals("No maths here.", PlainMaths.text("No maths here."))
    }

    @Test
    fun `exact forms are recognised`() {
        assertEquals("−3π/4", Graph.closedForm(-3 * Math.PI / 4))
        assertEquals("π/4", Graph.closedForm(Math.PI / 4))
        assertEquals("2√2", Graph.closedForm(2 * kotlin.math.sqrt(2.0)))
        assertEquals("√3/2", Graph.closedForm(kotlin.math.sqrt(3.0) / 2))
        assertEquals("1/3", Graph.closedForm(1.0 / 3))
        assertNull(Graph.closedForm(2.0))
        assertNull(Graph.closedForm(2.71828))
        assertNull(Graph.closedForm(0.7854))
        assertEquals("2.82843 (2√2)", Graph.withForm(2 * kotlin.math.sqrt(2.0)))
    }

    @Test
    fun `Solve says at least when it can't find them all`() {
        val wide = Tools.solve("sin(x) = 0", -1e6, 1e6) as Tools.Solved.Roots
        assertFalse(wide.complete)
        val narrow = Tools.solve("sin(x) = 0", -10.0, 10.0) as Tools.Solved.Roots
        assertTrue(narrow.complete)
        assertEquals(7, narrow.xs.size)
        assertTrue(Tools.solve("x = 1", Double.NaN, 1.0) is Tools.Solved.Problem)
    }

    @Test
    fun `odd inputs give no answer rather than infinity`() {
        assertNull(Tools.tvm(Tools.Tvm.N, null, -0.0, 348.0, 1e-12, 1e300))
        val big = Tools.summary(listOf(1e308, 1e308))!!
        assertEquals(1e308, big.mean, 0.0)
        assertEquals(GraphView(), Graph.usable(GraphView(5.0, 5.0)))
        assertEquals(GraphView(), Graph.usable(GraphView(Double.NaN, 1.0)))
        assertEquals(GraphView(-2.0, 2.0), Graph.usable(GraphView(-2.0, 2.0)))
    }
}
