package app.localmind.assistant

import app.localmind.assistant.domain.calc.Checks
import app.localmind.assistant.domain.calc.Checks.Verdict
import app.localmind.assistant.domain.calc.Graph
import app.localmind.assistant.domain.calc.GraphFn
import app.localmind.assistant.domain.calc.GraphSaved
import app.localmind.assistant.domain.math.Calculus
import app.localmind.assistant.domain.math.MathEngine
import app.localmind.assistant.domain.math.MathError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sqrt

/** 1.61: slopes and areas by number, and Check my working reading calculus. */
class CalculusUnitTests {

    private fun v(s: String) = MathEngine.evaluate(s).value
    private fun near(a: Double, b: Double, rel: Double = 1e-9) = abs(a - b) <= rel * maxOf(1.0, abs(b))
    private fun fails(s: String) = runCatching { MathEngine.evaluate(s) }.exceptionOrNull() is MathError

    @Test
    fun `slopes by number`() {
        assertTrue(near(v("deriv(x^3, x, 2)"), 12.0))
        assertTrue(near(v("deriv(sin x, x, 0)"), 1.0))
        assertTrue(near(v("deriv(e^x, x, 20)"), kotlin.math.exp(20.0), 1e-8))
        assertTrue(near(v("deriv(deriv(x^4, x), x, 1)"), 12.0, 1e-7))
        // No single slope at a corner, a jump, or an edge of where it's defined.
        assertTrue(fails("deriv(abs(x), x, 0)"))
        assertTrue(fails("deriv(floor(x), x, 1)"))
        assertTrue(fails("deriv(sqrt(x), x, 0)"))
        val e = Calculus.derivative({ x -> x * x }, 3.0)
        assertTrue(e.ok && e.error < 1e-8)
    }

    @Test
    fun `areas by number, to infinity too`() {
        assertTrue(near(v("integral(x^2, 0, 1)"), 1.0 / 3))
        assertTrue(near(v("integral(t^2, t, 0, 3)"), 9.0))
        assertTrue(near(v("integral(sin x, 0, pi)"), 2.0))
        assertTrue(near(v("integral(e^(-x^2), -inf, inf)"), sqrt(PI)))
        assertTrue(near(v("integral(e^(-x^2), -∞, ∞)"), sqrt(PI)))
        assertTrue(near(v("integral(1/x^2, 1, inf)"), 1.0))
        assertTrue(near(v("integral(1/sqrt(x), 0, 1)"), 2.0, 1e-7))
        // The normal distribution to 1.645: 95%.
        assertTrue(near(v("integral(e^(-x^2/2)/sqrt(2pi), -inf, 1.645)"), 0.950015094460878, 1e-8))
        // Your graph's area between cos and sin: 2√2.
        assertTrue(near(v("integral(cos x - sin x, -3pi/4, pi/4)"), 2 * sqrt(2.0)))
        assertTrue(near(v("integral(x, 1, 0)"), -0.5))
        assertTrue(fails("integral(1/x, 0, 1)"))
        assertTrue(fails("integral(sqrt(x), -1, 1)"))
        assertTrue(fails("2∞"))
    }

    @Test
    fun `f prime for functions`() {
        val saved = GraphSaved(functions = listOf(GraphFn(1, "sin x"), GraphFn(2, "f'(x)"), GraphFn(3, "h(x) = x^3"), GraphFn(4, "h''(x)")))
        val plots = Graph.plots(saved, false)
        assertTrue(plots.all { it.error == null })
        assertTrue(near(plots[1].curve!!(0.5), kotlin.math.cos(0.5), 1e-8))
        assertTrue(near(plots[3].curve!!(2.0), 12.0, 1e-6))
        assertTrue(plots.all { it.letters.isEmpty() })
        // A slope's own letter isn't a slider.
        val area = Graph.plots(GraphSaved(functions = listOf(GraphFn(1, "integral(t^2, t, 0, x)"))), false)
        assertTrue(area[0].letters.isEmpty())
        assertTrue(near(area[0].curve!!(3.0), 9.0))
    }

    private fun verdicts(t: String) = Checks.working("check my working\n$t")!!.map { it.verdict }

    @Test
    fun `working with derivatives`() {
        assertEquals(listOf(Verdict.START, Verdict.FOLLOWS, Verdict.FOLLOWS), verdicts("d/dx (x^3 + x)\n= 3x^2 + 1\n= 1 + 3x^2"))
        assertEquals(Verdict.DOESNT, verdicts("d/dx (x^3 + x)\n= 3x^2")[1])
        assertEquals(Verdict.FOLLOWS, verdicts("d/dx [x^2 sin x]\n= 2x sin x + x^2 cos x")[1])
        assertEquals(listOf(Verdict.START, Verdict.FOLLOWS, Verdict.FOLLOWS), verdicts("f(x) = x^3 + x\nf'(x) = 3x^2 + 1\nf'(2) = 13"))
        val slip = Checks.working("check my working\nf(x) = x^3 + x\nf'(x) = 3x^2\nf''(x) = 6x")!!
        assertEquals(Verdict.DOESNT, slip[1].verdict)
        assertEquals(Verdict.FOLLOWS, slip[2].verdict)
        assertTrue(Checks.describe(slip).first.contains("line 2"))
        // dy/dx when y was given.
        assertEquals(listOf(Verdict.START, Verdict.FOLLOWS, Verdict.FOLLOWS), verdicts("y = sin(x) cos(x)\ndy/dx = cos(x)^2 - sin(x)^2\n= cos(2x)"))
    }

    @Test
    fun `working with integrals`() {
        val ok = Checks.working("check my working\n∫ 2x dx\n= x^2 + C")!!
        assertEquals(Verdict.FOLLOWS, ok[1].verdict)
        val noC = Checks.working("check my working\n∫ 2x dx\n= x^2")!!
        assertEquals(Verdict.FOLLOWS, noC[1].verdict)
        assertTrue(noC[1].note.contains("+ C"))
        assertEquals(Verdict.DOESNT, verdicts("∫ 2x dx\n= 2x^2 + C")[1])
        assertEquals(listOf(Verdict.FOLLOWS, Verdict.FOLLOWS), verdicts("∫ cos(x) dx = sin(x) + C\n∫_0^pi sin(x) dx = 2"))
        assertEquals(listOf(Verdict.START, Verdict.FOLLOWS, Verdict.FOLLOWS), verdicts("∫_0^1 x^2 dx\n= 1/3\n= 0.333"))
        assertEquals(Verdict.DOESNT, verdicts("∫ from 0 to 1 of x^2 dx = 0.34\n= 0.34")[0])
        assertFalse(Checks.working("check my working\nlim x→0 sin(x)/x\n= 1") != null && verdicts("lim x→0 sin(x)/x\n= 1")[1] == Verdict.DOESNT)
    }
}
