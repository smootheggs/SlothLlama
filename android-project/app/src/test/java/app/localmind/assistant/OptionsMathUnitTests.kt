package app.localmind.assistant

import app.localmind.assistant.domain.calc.CashFlows
import app.localmind.assistant.domain.calc.Tools
import app.localmind.assistant.domain.trading.OptionsMath
import app.localmind.assistant.domain.trading.OptionsMath.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.exp

/** 2.62: option prices, Greeks and the time value of money, against textbook values. */
class OptionsMathUnitTests {
    @Test
    fun `Black-Scholes and its Greeks match the textbook case`() {
        val c = OptionsMath.price(Kind.CALL, 100.0, 100.0, 1.0, 0.05, 0.0, 0.2)
        assertEquals(10.4506, c.price, 1e-4)
        assertEquals(0.6368, c.delta, 1e-4)
        assertEquals(0.018762, c.gamma, 1e-5)
        assertEquals(0.37524, c.vega, 1e-4)
        assertEquals(-6.4140 / 365, c.theta, 1e-5)
        assertEquals(0.53232, c.rho, 1e-4)
        val p = OptionsMath.price(Kind.PUT, 100.0, 100.0, 1.0, 0.05, 0.0, 0.2)
        assertEquals(5.5735, p.price, 1e-4)
        assertEquals(-0.3632, p.delta, 1e-4)
    }

    @Test
    fun `put-call parity holds with a lease rate`() {
        val s = 2650.0; val k = 2700.0; val t = 0.25; val r = 0.043; val q = 0.012; val vol = 0.16
        val c = OptionsMath.price(Kind.CALL, s, k, t, r, q, vol).price
        val p = OptionsMath.price(Kind.PUT, s, k, t, r, q, vol).price
        assertEquals(s * exp(-q * t) - k * exp(-r * t), c - p, 1e-8)
    }

    @Test
    fun `implied volatility finds the volatility back`() {
        val premium = OptionsMath.price(Kind.PUT, 31.2, 30.0, 0.5, 0.04, 0.01, 0.27).price
        assertEquals(0.27, OptionsMath.impliedVol(Kind.PUT, premium, 31.2, 30.0, 0.5, 0.04, 0.01)!!, 1e-6)
        // Below what the option is worth even at almost no volatility: none.
        assertNull(OptionsMath.impliedVol(Kind.CALL, 0.0001, 150.0, 100.0, 1.0, 0.05, 0.0))
    }

    @Test
    fun `the time value of money and cash flows match a spreadsheet`() {
        // The calculator's existing BA II Plus solver (rate in percent per period) agrees with the textbook.
        assertEquals(-1073.64, Tools.tvm(Tools.Tvm.PMT, 360.0, 5.0 / 12, 200_000.0, null, 0.0)!!, 0.01)
        assertEquals(16_387.93, Tools.tvm(Tools.Tvm.FV, 120.0, 0.5, 0.0, -100.0, null)!!, 0.01)
        assertEquals(10.5886, Tools.tvm(Tools.Tvm.N, null, 1.0, 1000.0, -100.0, 0.0)!!, 1e-3)
        assertEquals(4.277, Tools.tvm(Tools.Tvm.RATE, 10.0, null, 800.0, -100.0, 0.0)!!, 1e-2)
        // The new cash-flow worksheet beside it.
        assertEquals(0.2809, CashFlows.irr(listOf(-100.0, 39.0, 59.0, 55.0, 20.0))!!, 1e-4)
        assertEquals(-21.04, CashFlows.npv(0.10, listOf(-1000.0, 300.0, 400.0, 500.0)), 0.01)
        assertNull(CashFlows.irr(listOf(100.0, 50.0)))
        assertEquals(0.0617, CashFlows.effective(0.06, 12), 1e-4)
        assertEquals(3, CashFlows.payback(listOf(-1000.0, 300.0, 400.0, 500.0)))
        assertNull(CashFlows.payback(listOf(-1000.0, 300.0)))
        assertEquals(1, CashFlows.signChanges(listOf(-1000.0, 300.0, 0.0, 500.0)))
        assertEquals(2, CashFlows.signChanges(listOf(-100.0, 230.0, -132.0)))
    }

    @Test
    fun `every IRR root, bounds, forwards and ACT-360 (2_64)`() {
        // Outlay, inflow, closing cost: two roots (10% and 20%).
        val two = CashFlows.irrs(listOf(-100.0, 230.0, -132.0))
        assertEquals(2, two.size)
        assertEquals(0.10, two[0], 1e-6)
        assertEquals(0.20, two[1], 1e-6)
        assertEquals(listOf(0.2809), CashFlows.irrs(listOf(-100.0, 39.0, 59.0, 55.0, 20.0)).map { Math.round(it * 1e4) / 1e4 })
        assertTrue(CashFlows.irrs(listOf(100.0, 50.0)).isEmpty())
        assertEquals(3, CashFlows.discountedPayback(0.10, listOf(-1000.0, 300.0, 400.0, 600.0)))
        assertNull(CashFlows.discountedPayback(0.10, listOf(-1000.0, 300.0, 400.0, 500.0)))
        // Implied vol says why it can't answer.
        val k = OptionsMath.Kind.CALL
        assertTrue(OptionsMath.implied(k, 0.5, 100.0, 50.0, 1.0, 0.05, 0.0) is OptionsMath.Implied.BelowIntrinsic)
        assertTrue(OptionsMath.implied(k, 120.0, 100.0, 100.0, 1.0, 0.05, 0.0) is OptionsMath.Implied.AboveCap)
        val found = OptionsMath.implied(k, 10.4506, 100.0, 100.0, 1.0, 0.05, 0.0) as OptionsMath.Implied.Found
        assertEquals(0.20, found.vol, 1e-4)
        // A forward gives back the second rate it was priced with.
        val f = OptionsMath.forward(2650.0, 0.5, 0.043, 0.004)
        assertEquals(0.004, OptionsMath.secondRateFromForward(2650.0, f, 0.5, 0.043), 1e-12)
        // 4.30% ACT/360 for 182 days, as a continuous ACT/365 rate.
        assertEquals(Math.log(1 + 0.043 * 182 / 360.0) / (182 / 365.0), OptionsMath.continuousFromSimple360(0.043, 182.0), 1e-15)
        assertEquals(0.04315, OptionsMath.continuousFromSimple360(0.043, 182.0), 1e-4)
    }
}
