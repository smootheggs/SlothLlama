package app.localmind.assistant

import app.localmind.assistant.domain.calc.Tools
import app.localmind.assistant.domain.tools.Units
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.58: the calculator's tools, checked against answers worked out elsewhere. */
class ToolsUnitTests {

    @Test
    fun `solve one equation in a range`() {
        val r = Tools.solve("x^2/4 - 1 = sin x") as Tools.Solved.Roots
        assertEquals(2, r.xs.size)
        assertEquals(-0.9132494, r.xs[0], 1e-6)
        assertEquals(2.5174564, r.xs[1], 1e-6)
        val sq = Tools.solve("x^2 - 2") as Tools.Solved.Roots
        assertEquals(listOf(-1.4142135623730951, 1.4142135623730951).size, sq.xs.size)
        assertEquals(1.4142135623730951, sq.xs[1], 1e-10)
        assertTrue(Tools.solve("x + y = 2") is Tools.Solved.Problem)
    }

    @Test
    fun `solve a system of linear equations`() {
        val s = Tools.solve("2x + 3y = 7\nx - y = 1") as Tools.Solved.System
        assertEquals(2.0, s.values.getValue("x"), 1e-12)
        assertEquals(1.0, s.values.getValue("y"), 1e-12)
        val three = Tools.solve("x + y + z = 6\n2x - y + z = 3\nx + 2y - z = 2") as Tools.Solved.System
        assertEquals(1.0, three.values.getValue("x"), 1e-12)
        assertEquals(2.0, three.values.getValue("y"), 1e-12)
        assertEquals(3.0, three.values.getValue("z"), 1e-12)
        assertTrue(Tools.solve("x + y = 1\n2x + 2y = 2") is Tools.Solved.Problem)
        assertTrue(Tools.solve("x*y = 1\nx - y = 0") is Tools.Solved.Problem)
    }

    @Test
    fun `statistics of a list`() {
        val s = Tools.summary(Tools.numbers("2, 4, 4, 4, 5, 5, 7, 9")!!)!!
        assertEquals(8, s.n)
        assertEquals(5.0, s.mean, 0.0)
        assertEquals(4.5, s.median, 0.0)
        assertEquals(2.0, s.populationSd, 1e-12)
        assertEquals(2.138089935299395, s.sampleSd!!, 1e-12)
        assertEquals(4.0, s.q1, 0.0)
        assertEquals(5.5, s.q3, 0.0)
        assertNull(Tools.numbers("1, two, 3"))
    }

    @Test
    fun `a straight-line fit`() {
        val f = Tools.linear(Tools.pairs("1 2\n2 4.1\n3 5.9\n4 8.2")!!)!!
        assertEquals(2.04, f.slope, 1e-9)
        assertEquals(-0.05, f.intercept, 1e-9)
        assertTrue(f.r > 0.998)
        assertNull(Tools.linear(listOf(1.0 to 1.0, 1.0 to 2.0)))
    }

    @Test
    fun `the normal distribution, to the digits of a table`() {
        assertEquals(0.5, Tools.phi(0.0), 1e-15)
        assertEquals(0.9750021048517795, Tools.phi(1.96), 1e-13)
        assertEquals(0.8413447460685429, Tools.phi(1.0), 1e-13)
        assertEquals(0.0013498980316301, Tools.phi(-3.0), 1e-14)
        assertEquals(1.6448536269514722, Tools.normalInverse(0.95)!!, 1e-10)
        assertEquals(-2.3263478740408408, Tools.normalInverse(0.01)!!, 1e-10)
        assertEquals(115.0, Tools.normalInverse(0.5, 115.0, 15.0)!!, 1e-9)
        assertNull(Tools.normalInverse(1.0))
    }

    @Test
    fun `binomial and Poisson`() {
        val b = Tools.binomial(10, 0.5)!!
        assertEquals(0.24609375, b[5], 1e-15)
        assertEquals(1.0, b.sum(), 1e-12)
        val big = Tools.binomial(10_000, 0.3)!!
        assertEquals(1.0, big.sum(), 1e-9)
        val p = Tools.poisson(3.0, 50)!!
        assertEquals(0.22404180765538775, p[3], 1e-14)
    }

    @Test
    fun `time value of money as on a BA II Plus`() {
        // A 30-year $200,000 mortgage at 6% a year, paid monthly.
        val pmt = Tools.tvm(Tools.Tvm.PMT, 360.0, 0.5, 200_000.0, null, 0.0)!!
        assertEquals(-1199.1010503, pmt, 1e-6)
        assertEquals(360.0, Tools.tvm(Tools.Tvm.N, null, 0.5, 200_000.0, pmt, 0.0)!!, 1e-6)
        assertEquals(0.5, Tools.tvm(Tools.Tvm.RATE, 360.0, null, 200_000.0, pmt, 0.0)!!, 1e-8)
        assertEquals(200_000.0, Tools.tvm(Tools.Tvm.PV, 360.0, 0.5, null, pmt, 0.0)!!, 1e-4)
        // $1,000 for 10 years at 5%: worth 1,628.89.
        assertEquals(-1628.894626777442, Tools.tvm(Tools.Tvm.FV, 10.0, 5.0, 1000.0, 0.0, null)!!, 1e-9)
        // Payments at the start of each period are worth more.
        val begin = Tools.tvm(Tools.Tvm.FV, 10.0, 5.0, 0.0, -100.0, null, begin = true)!!
        assertEquals(1320.6787162, begin, 1e-6)
        assertNull(Tools.tvm(Tools.Tvm.PMT, null, 0.5, 1.0, null, 0.0))
    }

    @Test
    fun `form boxes take sums, and troy ounces convert`() {
        assertEquals(0.5, Tools.number("6/12")!!, 0.0)
        assertNull(Tools.number(""))
        val oz = Units.find("1 troy ounce in g")
        assertNotNull(oz)
        assertEquals(31.1034768, oz!!.value, 1e-9)
        assertEquals(28.349523125, Units.find("1 oz to g")!!.value, 1e-9)
    }
}
