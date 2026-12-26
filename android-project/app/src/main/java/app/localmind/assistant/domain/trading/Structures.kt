package app.localmind.assistant.domain.trading

import kotlin.math.abs
import kotlin.math.ln

/**
 * (2.65) Option structures as a metals or FX desk trades them: two to four legs on one
 * underlying (risk reversals, strangles, collars, spreads, calendars), each priced with
 * [OptionsMath] and summed. The stress grid revalues the whole structure across spot and vol
 * moves at a later date, against what it's worth today: what the position does if gold drops 5%
 * and vol jumps 3 points by next week. Plain arithmetic, a few hundred prices for a grid.
 */
object Structures {
    /** One leg: call or put, how many (+ bought, − sold), its strike, days to expiry and vol. */
    data class Leg(val kind: OptionsMath.Kind, val qty: Double, val strike: Double, val days: Double, val vol: Double)

    /** The market the legs sit on: spot, the rate and the second rate (lease, foreign, yield), continuous. */
    data class Market(val spot: Double, val r: Double, val q: Double)

    /** A structure's value and Greeks summed over its legs (vega and rho per point, theta per day). */
    data class Totals(val value: Double, val delta: Double, val gamma: Double, val vega: Double, val theta: Double, val rho: Double)

    /** One cell of the grid: the spot and vol moves, the structure's value there, and its change from today. */
    data class Cell(val spotMove: Double, val volMove: Double, val value: Double, val pnl: Double)

    /**
     * [legs] valued at [m], [daysOn] days from now, with [volMove] added to every leg's vol (in vol
     * points / 100). (2.68) [skew] tilts the smile linearly in log-moneyness: each leg's vol also
     * moves by skew × ln(K / F) / 0.10, F its forward at [m], so a skew of +0.01 lifts a strike 10%
     * above the forward by a vol point and lowers one 10% below by one. Vols never go below 0.1%.
     */
    fun totals(legs: List<Leg>, m: Market, daysOn: Double = 0.0, volMove: Double = 0.0, skew: Double = 0.0): Totals {
        var v = 0.0; var d = 0.0; var g = 0.0; var ve = 0.0; var th = 0.0; var rh = 0.0
        for (l in legs) {
            val left = l.days - daysOn
            if (left <= 0) {
                // Expired: only what it pays.
                v += l.qty * intrinsic(l.kind, m.spot, l.strike)
                d += l.qty * if (l.kind == OptionsMath.Kind.CALL) (if (m.spot > l.strike) 1.0 else 0.0) else (if (m.spot < l.strike) -1.0 else 0.0)
                continue
            }
            val tilt = if (skew == 0.0) 0.0 else skew * ln(l.strike / OptionsMath.forward(m.spot, left / 365.0, m.r, m.q)) / 0.10
            val p = OptionsMath.price(l.kind, m.spot, l.strike, left / 365.0, m.r, m.q, (l.vol + volMove + tilt).coerceAtLeast(MIN_VOL))
            v += l.qty * p.price; d += l.qty * p.delta; g += l.qty * p.gamma; ve += l.qty * p.vega; th += l.qty * p.theta; rh += l.qty * p.rho
        }
        return Totals(v, d, g, ve, th, rh)
    }

    /**
     * The stress grid: each of [spotMoves] (fractions: −0.10 for −10%) against each of
     * [volMoves] (vol points / 100), [daysOn] days from now, with the smile tilted by [skew] (see
     * [totals]); P&L against today's value at today's vols.
     */
    fun grid(legs: List<Leg>, m: Market, spotMoves: List<Double>, volMoves: List<Double>, daysOn: Double, skew: Double = 0.0): List<List<Cell>> {
        val today = totals(legs, m).value
        return volMoves.map { dv ->
            spotMoves.map { ds ->
                val v = totals(legs, m.copy(spot = m.spot * (1 + ds)), daysOn, dv, skew).value
                Cell(ds, dv, v, v - today)
            }
        }
    }

    /** The payoff at the first expiry, across [spots], against today's value: the curve under the grid. */
    fun payoff(legs: List<Leg>, m: Market, spots: List<Double>): List<Pair<Double, Double>> {
        val first = legs.minOfOrNull { it.days } ?: return emptyList()
        val today = totals(legs, m).value
        return spots.map { s -> s to totals(legs, m.copy(spot = s), first).value - today }
    }

    /** Where the payoff at first expiry crosses zero (linear between [spots]). */
    fun breakevens(legs: List<Leg>, m: Market, spots: List<Double>): List<Double> {
        val p = payoff(legs, m, spots)
        return p.zipWithNext().mapNotNull { (a, b) ->
            when {
                a.second == 0.0 -> a.first
                a.second * b.second < 0 -> a.first + (b.first - a.first) * abs(a.second) / (abs(a.second) + abs(b.second))
                else -> null
            }
        }.distinct()
    }

    private fun intrinsic(kind: OptionsMath.Kind, s: Double, k: Double) = if (kind == OptionsMath.Kind.CALL) maxOf(0.0, s - k) else maxOf(0.0, k - s)

    private const val MIN_VOL = 0.001

    // --- The usual structures, as starting points ---

    /** The strike with this call delta (0.25 for a 25-delta call), by bisection; for puts pass a negative delta. */
    fun strikeForDelta(kind: OptionsMath.Kind, delta: Double, m: Market, days: Double, vol: Double): Double {
        var lo = m.spot * 0.2
        var hi = m.spot * 5.0
        repeat(200) {
            val mid = (lo + hi) / 2
            val d = OptionsMath.price(kind, m.spot, mid, days / 365.0, m.r, m.q, vol).delta
            // Call delta falls as the strike rises; so does a put's (it grows more negative).
            if (d > delta) lo = mid else hi = mid
        }
        return (lo + hi) / 2
    }

    enum class Preset(val label: String) {
        RISK_REVERSAL("Risk reversal"), STRANGLE("Strangle"), STRADDLE("Straddle"), COLLAR("Collar"),
        CALL_SPREAD("Call spread"), PUT_SPREAD("Put spread"), CALENDAR("Calendar")
    }

    /**
     * A preset's legs, [qty] each, at [days] and [vol]: 25-delta wings for the risk reversal,
     * strangle and collar, at-the-forward for the straddle and calendar (the far leg [days] × 3),
     * the forward and a 25-delta strike for spreads.
     */
    fun preset(p: Preset, m: Market, days: Double, vol: Double, qty: Double = 1.0): List<Leg> {
        val call = OptionsMath.Kind.CALL
        val put = OptionsMath.Kind.PUT
        val atf = OptionsMath.forward(m.spot, days / 365.0, m.r, m.q)
        val c25 = strikeForDelta(call, 0.25, m, days, vol)
        val p25 = strikeForDelta(put, -0.25, m, days, vol)
        return when (p) {
            Preset.RISK_REVERSAL -> listOf(Leg(call, qty, c25, days, vol), Leg(put, -qty, p25, days, vol))
            Preset.STRANGLE -> listOf(Leg(call, qty, c25, days, vol), Leg(put, qty, p25, days, vol))
            Preset.STRADDLE -> listOf(Leg(call, qty, atf, days, vol), Leg(put, qty, atf, days, vol))
            Preset.COLLAR -> listOf(Leg(put, qty, p25, days, vol), Leg(call, -qty, c25, days, vol))
            Preset.CALL_SPREAD -> listOf(Leg(call, qty, atf, days, vol), Leg(call, -qty, c25, days, vol))
            Preset.PUT_SPREAD -> listOf(Leg(put, qty, atf, days, vol), Leg(put, -qty, p25, days, vol))
            Preset.CALENDAR -> listOf(Leg(call, -qty, atf, days, vol), Leg(call, qty, atf, days * 3, vol))
        }
    }
}
