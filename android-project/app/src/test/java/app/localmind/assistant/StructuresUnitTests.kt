package app.localmind.assistant

import app.localmind.assistant.domain.trading.OptionsMath
import app.localmind.assistant.domain.trading.Structures
import app.localmind.assistant.domain.trading.Structures.Leg
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.exp

/** 2.65: option structures and their stress grid. */
class StructuresUnitTests {
    private val m = Structures.Market(2650.0, 0.043, 0.004)
    private val call = OptionsMath.Kind.CALL
    private val put = OptionsMath.Kind.PUT

    @Test
    fun `a long call and a short put at one strike are a forward`() {
        val k = 2700.0
        val t = 90 / 365.0
        val tot = Structures.totals(listOf(Leg(call, 1.0, k, 90.0, 0.16), Leg(put, -1.0, k, 90.0, 0.16)), m)
        assertEquals(m.spot * exp(-m.q * t) - k * exp(-m.r * t), tot.value, 1e-9)
        assertEquals(exp(-m.q * t), tot.delta, 1e-9)
        assertEquals(0.0, tot.gamma, 1e-12)
        assertEquals(0.0, tot.vega, 1e-9)
    }

    @Test
    fun `the grid is zero at its centre, and a straddle gains on big moves either way`() {
        val legs = Structures.preset(Structures.Preset.STRADDLE, m, 30.0, 0.16)
        val grid = Structures.grid(legs, m, listOf(-0.10, 0.0, 0.10), listOf(-0.05, 0.0, 0.05), 0.0)
        assertEquals(0.0, grid[1][1].pnl, 1e-9)
        assertTrue(grid[1][0].pnl > 0 && grid[1][2].pnl > 0)
        // More vol, more value, at any spot.
        assertTrue(grid[2][1].pnl > 0 && grid[0][1].pnl < 0)
        // A week on, at the same spot and vol, it has lost time value.
        assertTrue(Structures.grid(legs, m, listOf(0.0), listOf(0.0), 7.0)[0][0].pnl < 0)
    }

    @Test
    fun `presets have the wings they say, and breakevens sit where the payoff crosses`() {
        val rr = Structures.preset(Structures.Preset.RISK_REVERSAL, m, 30.0, 0.16)
        val c = OptionsMath.price(call, m.spot, rr[0].strike, 30 / 365.0, m.r, m.q, 0.16).delta
        val p = OptionsMath.price(put, m.spot, rr[1].strike, 30 / 365.0, m.r, m.q, 0.16).delta
        assertEquals(0.25, c, 1e-6)
        assertEquals(-0.25, p, 1e-6)
        assertTrue(rr[0].strike > m.spot && rr[1].strike < m.spot)
        val straddle = Structures.preset(Structures.Preset.STRADDLE, m, 30.0, 0.16)
        val be = Structures.breakevens(straddle, m, (2000..3300 step 5).map { it.toDouble() })
        assertEquals(2, be.size)
        val cost = Structures.totals(straddle, m).value
        val k = straddle[0].strike
        // At expiry a straddle breaks even its cost either side of the strike.
        assertTrue(abs(be[0] - (k - cost)) < 1.0 && abs(be[1] - (k + cost)) < 1.0)
        // An expired leg pays only its intrinsic value.
        assertEquals(50.0, Structures.totals(listOf(Leg(call, 1.0, 2600.0, 10.0, 0.2)), m, daysOn = 10.0).value, 1e-12)
    }

    @Test
    fun `a skew tilt moves the wings, not the forward`() {
        val rr = Structures.preset(Structures.Preset.RISK_REVERSAL, m, 30.0, 0.16)
        val flat = Structures.grid(rr, m, listOf(0.0), listOf(0.0), 0.0)[0][0].pnl
        val up = Structures.grid(rr, m, listOf(0.0), listOf(0.0), 0.0, skew = 0.02)[0][0].pnl
        val down = Structures.grid(rr, m, listOf(0.0), listOf(0.0), 0.0, skew = -0.02)[0][0].pnl
        assertEquals(0.0, flat, 1e-9)
        // Long the call above the forward, short the put below: a call-side tilt pays, a put-side one costs.
        assertTrue(up > 0 && down < 0)
        // A straddle at the forward barely notices.
        val straddle = Structures.preset(Structures.Preset.STRADDLE, m, 30.0, 0.16)
        assertEquals(0.0, Structures.grid(straddle, m, listOf(0.0), listOf(0.0), 0.0, skew = 0.02)[0][0].pnl, 1e-6)
        // Vols never go below the floor, however steep the tilt.
        assertTrue(Structures.totals(rr, m, skew = -5.0).value.isFinite())
    }
}
