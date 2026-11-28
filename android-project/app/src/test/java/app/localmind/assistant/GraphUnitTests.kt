package app.localmind.assistant

import app.localmind.assistant.domain.calc.Graph
import app.localmind.assistant.domain.calc.GraphFn
import app.localmind.assistant.domain.calc.GraphSaved
import app.localmind.assistant.domain.calc.GraphSlider
import app.localmind.assistant.domain.calc.GraphView
import app.localmind.assistant.domain.calc.Poi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs

/** 1.57: graphs draw what's there, break where it isn't, and find the right points. */
class GraphUnitTests {

    private val w = Graph.window(GraphView(), 0.75)

    private fun plots(vararg lines: String, sliders: List<GraphSlider> = emptyList()) =
        Graph.plots(GraphSaved(lines.mapIndexed { i, t -> GraphFn(i + 1, t) }, sliders), degrees = false)

    @Test
    fun `the window keeps the screen's shape until it's fitted`() {
        assertEquals(-4.5, w.yMin, 1e-12)
        assertEquals(4.5, w.yMax, 1e-12)
        val fitted = Graph.window(GraphView(-1.0, 1.0, 0.0, 10.0), 0.75)
        assertEquals(10.0, fitted.yMax, 0.0)
    }

    @Test
    fun `roots, highs and lows of sin x`() {
        val f = plots("sin x")[0].curve!!
        val roots = Graph.roots(f::invoke, w, 400)
        assertEquals(listOf(-PI, 0.0, PI).size, roots.size)
        roots.zip(listOf(-PI, 0.0, PI)).forEach { (a, b) -> assertEquals(b, a, 1e-9) }
        val ex = Graph.extremes(f::invoke, w, 400)
        assertTrue(ex.any { it.second && abs(it.first - PI / 2) < 1e-6 })
        assertTrue(ex.any { !it.second && abs(it.first + PI / 2) < 1e-6 })
    }

    @Test
    fun `a curve that only touches zero still has its root`() {
        val f = plots("(x-1)^2")[0].curve!!
        val roots = Graph.roots(f::invoke, w, 400)
        assertEquals(1, roots.size)
        assertEquals(1.0, roots[0], 1e-4)
    }

    @Test
    fun `asymptotes break the line and aren't roots`() {
        val f = plots("1/(x-1)")[0].curve!!
        assertTrue(Graph.sample(f::invoke, w, 300).size >= 2)
        assertTrue(Graph.roots(f::invoke, w, 400).isEmpty())
        val t = plots("tan x")[0].curve!!
        // tan x jumps at ±π/2 and ±3π/2 in view: at least four breaks.
        assertTrue(Graph.sample(t::invoke, w, 300).size >= 5)
        assertTrue(Graph.roots(t::invoke, w, 400).size == 3)
    }

    @Test
    fun `gaps where there's no value`() {
        val f = plots("sqrt x")[0].curve!!
        val pieces = Graph.sample(f::invoke, w, 300)
        assertEquals(1, pieces.size)
        assertTrue(pieces[0][0] >= -1e-9)
    }

    @Test
    fun `the two curves meet where they should`() {
        val ps = plots("sin x", "x^2/4 - a", sliders = listOf(GraphSlider("a", 1.0)))
        val meets = Graph.points(ps, w).filter { it.kind == Poi.Kind.CROSSING }.map { it.x }
        assertEquals(2, meets.size)
        assertEquals(-0.9132494, meets[0], 1e-6)
        assertEquals(2.5174564, meets[1], 1e-6)
        val area = Graph.areaAround(ps[0].curve!!::invoke, ps[1].curve!!::invoke, 1.0, w)
        assertNotNull(area)
        assertEquals(3.4603289, area!!.third, 1e-6)
    }

    @Test
    fun `slope, and none at a corner`() {
        val sq = plots("x^2")[0].curve!!
        assertEquals(6.0, Graph.slope(sq::invoke, 3.0), 1e-6)
        val corner = plots("|x|")[0].curve!!
        assertTrue(Graph.slope(corner::invoke, 0.0).isNaN())
        assertEquals(2.0, Graph.integral(plots("sin x")[0].curve!!::invoke, 0.0, PI), 1e-9)
        assertTrue(Graph.integral(plots("1/x")[0].curve!!::invoke, -1.0, 1.0).isNaN())
    }

    @Test
    fun `curves use each other, and other letters become sliders`() {
        val ps = plots("f(x) = sin x", "g(x) = f(x) + 1", "x^2/4 - a")
        assertEquals(listOf("f", "g", "h"), ps.map { it.name })
        assertEquals(1.0, ps[1].curve!!(0.0), 1e-12)
        assertEquals(setOf("a"), ps[2].letters)
        val saved = GraphSaved(listOf(GraphFn(1, "x^2/4 - a")))
        assertEquals(listOf(GraphSlider("a")), Graph.sliders(saved, Graph.plots(saved, false)))
    }

    @Test
    fun `lines that aren't curves say why`() {
        val ps = plots("x^2 = 4", "1/(x-1", "a = 2", "y = 2x")
        assertTrue(ps[0].error!!.contains("y ="))
        assertEquals("One bracket isn't closed yet", ps[1].error)
        assertNotNull(ps[2].error)
        assertNull(ps[3].error)
        assertEquals(4.0, ps[3].curve!!(2.0), 0.0)
    }

    @Test
    fun `steps and ticks are round numbers`() {
        assertEquals(1.0, Graph.niceStep(12.0, 10), 0.0)
        assertEquals(0.2, Graph.niceStep(2.0, 10), 1e-12)
        assertEquals(50.0, Graph.niceStep(400.0, 10), 0.0)
        assertEquals(listOf(-2.0, -1.0, 0.0, 1.0, 2.0), Graph.ticks(-2.5, 2.5, 1.0))
    }

    @Test
    fun `zooming and panning keep the point under the fingers`() {
        val v = Graph.zoom(GraphView(), w, 2.0, 1.0, 1.0)
        assertEquals(6.0, v.xMax - v.xMin, 1e-12)
        val w2 = Graph.window(v, 0.75)
        // The point (1, 1) stays where it was on the screen: the same fraction across.
        assertEquals((1.0 - w.xMin) / w.width, (1.0 - w2.xMin) / w2.width, 1e-12)
        val p = Graph.pan(GraphView(), w, 1.0, 0.0)
        assertEquals(-7.0, p.xMin, 0.0)
    }

    @Test
    fun `fitting skips an asymptote's spikes`() {
        val v = Graph.fit(plots("1/(x-1)"), w)
        assertTrue(v.yMax!! < 50)
    }
}
