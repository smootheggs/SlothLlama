package app.localmind.assistant

import app.localmind.assistant.domain.econ.EconData
import app.localmind.assistant.domain.econ.SeriesViews
import app.localmind.assistant.domain.econ.TimeSeries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** (1.68) The Series tab's numbers and words, on the two samples it's built around. */
class SeriesViewsUnitTests {

    private val lh = TimeSeries.series(EconData.csv(EconData.Samples.LH), "lh", TimeSeries.Transform.LEVEL)

    @Test
    fun `the first look at lh`() {
        assertEquals(48, lh.values.size)
        val look = SeriesViews.look(lh)
        assertEquals(16, look.acf.size)
        assertEquals(1.96 / Math.sqrt(48.0), look.band, 1e-12)
        assertTrue(look.verdict!!.startsWith("Both point the same way: stationary"))
        assertEquals(TimeSeries.ljungBox(lh.values).statistic, look.box.statistic, 0.0)
        assertTrue(look.reading, "Only lag 1 is outside the band in both" in look.reading)
        assertTrue(look.reading, "at 9 lags: Q = 23.9" in look.reading && "something to model" in look.reading)
    }

    @Test
    fun `ARIMA(0,0,2) on lh and its forecast in words`() {
        val v = SeriesViews.arima(lh, 0, 0, 2, constant = true)
        assertEquals(SeriesViews.ARIMA_STEPS, v.forecast.mean.size)
        assertEquals(listOf("mean", "ma1", "ma2"), v.fit.estimates.map { it.name })
        assertTrue(v.reading, v.reading.startsWith("An MA(2) remembers two steps: 2.43 and 2.45, then the mean"))
        assertTrue(v.errors, v.errors.startsWith("Errors: Ljung–Box p"))
        val report = SeriesViews.arimaReport(SeriesViews.look(lh), v, "lh (R)")
        assertTrue("ARIMA(0, 0, 2) with a mean" in report)
        assertEquals(SeriesViews.ARIMA_STEPS + 1, SeriesViews.forecastCsv(v).trim().lines().size)
        val d1 = SeriesViews.arima(lh, 1, 1, 0, constant = false)
        assertTrue(d1.reading, "keeps widening" in d1.reading)
    }

    @Test
    fun `volatility on the simulated returns`() {
        val data = EconData.csv(EconData.Samples.RETURNS)
        assertEquals(1500, data.rows)
        // The same series on every device: java.util.Random's sequence for a seed is fixed by its spec.
        assertEquals(listOf("day,ret", "1,0.1642", "2,-0.8367"), EconData.Samples.RETURNS.lines().take(3))
        val r = TimeSeries.series(data, "ret", TimeSeries.Transform.LEVEL)
        val v = SeriesViews.vol(r, TimeSeries.Transform.LEVEL)
        assertTrue("clusters", v.arch.p < 0.001)
        val g = v.garch!!
        assertTrue("α ${g.alpha}", g.alpha in 0.05..0.16)
        assertTrue("β ${g.beta}", g.beta in 0.78..0.92)
        assertEquals(SeriesViews.VOL_STEPS, v.ahead!!.size)
        assertEquals(2.3263 * Math.sqrt(g.next), v.var99!!, 1e-12)
        assertTrue(v.reading, "halves in about" in v.reading)
        // Too few for GARCH: the reason is given, the rest still shows.
        val short = SeriesViews.vol(lh, TimeSeries.Transform.LEVEL)
        assertNull(short.garch)
        assertNotNull(short.garchProblem)
    }

    @Test
    fun `log returns are scaled to percent`() {
        val prices = "day,p\n" + (1..300).joinToString("\n") { "$it,${100 * Math.exp(0.01 * Math.sin(it * 1.7) + 0.0002 * it)}" }
        val s = TimeSeries.series(EconData.csv(prices), "p", TimeSeries.Transform.LOG_RETURN)
        val v = SeriesViews.vol(s, TimeSeries.Transform.LOG_RETURN)
        assertTrue(v.scaled)
        assertEquals(s.values[5] * 100, v.returns[5], 1e-12)
    }
}
