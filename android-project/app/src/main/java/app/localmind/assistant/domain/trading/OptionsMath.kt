package app.localmind.assistant.domain.trading

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * (2.62) European options and their Greeks: worked out here so a chat never has to. Prices use Garman–Kohlhagen (Black–Scholes with a second, "foreign" rate):
 * for a metal that rate is its lease rate, for FX the foreign currency's rate, for a stock its
 * dividend yield (0 for none).
 *
 * Rates and volatility are decimals (0.045 = 4.5%, 0.18 = 18%); time is in years (days / 365).
 * Rates are continuously compounded.
 */
object OptionsMath {

    enum class Kind { CALL, PUT }

    /** An option's price and Greeks. Vega and rho are per 1 point (0.01), theta per calendar day. */
    data class Priced(
        val price: Double,
        val delta: Double,
        val gamma: Double,
        val vega: Double,
        val theta: Double,
        val rho: Double,
        /** Rho to the second (foreign / lease) rate, per 1 point. */
        val rhoForeign: Double
    )

    /** Spot [s], strike [k], years [t], domestic rate [r], foreign or lease rate [q], volatility [vol]. */
    fun price(kind: Kind, s: Double, k: Double, t: Double, r: Double, q: Double, vol: Double): Priced {
        require(s > 0 && k > 0 && t > 0 && vol > 0) { "Spot, strike, time and volatility must be above zero." }
        val sq = sqrt(t)
        val d1 = (ln(s / k) + (r - q + vol * vol / 2) * t) / (vol * sq)
        val d2 = d1 - vol * sq
        val dfR = exp(-r * t)
        val dfQ = exp(-q * t)
        val pdf = npdf(d1)
        val gamma = dfQ * pdf / (s * vol * sq)
        val vega = s * dfQ * pdf * sq / 100
        return when (kind) {
            Kind.CALL -> Priced(
                price = s * dfQ * ncdf(d1) - k * dfR * ncdf(d2),
                delta = dfQ * ncdf(d1),
                gamma = gamma,
                vega = vega,
                theta = (-s * dfQ * pdf * vol / (2 * sq) - r * k * dfR * ncdf(d2) + q * s * dfQ * ncdf(d1)) / 365,
                rho = k * t * dfR * ncdf(d2) / 100,
                rhoForeign = -s * t * dfQ * ncdf(d1) / 100
            )
            Kind.PUT -> Priced(
                price = k * dfR * ncdf(-d2) - s * dfQ * ncdf(-d1),
                delta = -dfQ * ncdf(-d1),
                gamma = gamma,
                vega = vega,
                theta = (-s * dfQ * pdf * vol / (2 * sq) + r * k * dfR * ncdf(-d2) - q * s * dfQ * ncdf(-d1)) / 365,
                rho = -k * t * dfR * ncdf(-d2) / 100,
                rhoForeign = s * t * dfQ * ncdf(-d1) / 100
            )
        }
    }

    /**
     * The volatility at which the option is worth [premium], by bisection (it always converges,
     * where Newton's method can run off); null when no volatility between 0.1% and 500% gives it.
     */
    /** (2.64) What a price says about volatility, or why it can't say. */
    sealed class Implied {
        data class Found(val vol: Double) : Implied()
        /** At or below what the option is worth with no volatility at all ([floor], its discounted intrinsic value). */
        data class BelowIntrinsic(val floor: Double) : Implied()
        /** At or above what any volatility could make it ([cap]: the discounted spot for a call, strike for a put). */
        data class AboveCap(val cap: Double) : Implied()
        /** Within those bounds, but only for a volatility under 0.1% or over 500%. */
        data class OutOfRange(val atLow: Double, val atHigh: Double) : Implied()
    }

    /** (2.64) The no-arbitrage bounds of a European option's price: (discounted intrinsic, discounted spot or strike). */
    fun bounds(kind: Kind, s: Double, k: Double, t: Double, r: Double, q: Double): Pair<Double, Double> {
        val sd = s * exp(-q * t)
        val kd = k * exp(-r * t)
        return if (kind == Kind.CALL) max(0.0, sd - kd) to sd else max(0.0, kd - sd) to kd
    }

    /** (2.64) Implied volatility, checked against the price's bounds first, so nothing is clamped silently. */
    fun implied(kind: Kind, premium: Double, s: Double, k: Double, t: Double, r: Double, q: Double): Implied {
        val (floor, cap) = bounds(kind, s, k, t, r, q)
        if (premium <= floor + 1e-12) return Implied.BelowIntrinsic(floor)
        if (premium >= cap - 1e-12) return Implied.AboveCap(cap)
        val v = impliedVol(kind, premium, s, k, t, r, q)
        return if (v != null) Implied.Found(v) else Implied.OutOfRange(price(kind, s, k, t, r, q, 0.001).price, price(kind, s, k, t, r, q, 5.0).price)
    }

    /**
     * (2.64) The second rate a forward implies, as a metals desk quotes it: q = r − ln(F / S) / t.
     * For gold, the lease rate; for FX, the foreign rate.
     */
    fun secondRateFromForward(s: Double, f: Double, t: Double, r: Double): Double = r - ln(f / s) / t

    /** (2.64) A simple ACT/360 money-market rate (USD deposits, metal leases) as the continuous rate over [days]. */
    fun continuousFromSimple360(simple: Double, days: Double): Double = ln(1 + simple * days / 360.0) / (days / 365.0)

    fun impliedVol(kind: Kind, premium: Double, s: Double, k: Double, t: Double, r: Double, q: Double): Double? {
        if (premium <= 0) return null
        var lo = 0.001
        var hi = 5.0
        val atLo = price(kind, s, k, t, r, q, lo).price
        val atHi = price(kind, s, k, t, r, q, hi).price
        if (premium < atLo - 1e-12 || premium > atHi + 1e-12) return null
        repeat(200) {
            val mid = (lo + hi) / 2
            if (price(kind, s, k, t, r, q, mid).price < premium) lo = mid else hi = mid
            if (hi - lo < 1e-10) return (lo + hi) / 2
        }
        return (lo + hi) / 2
    }

    /** The forward the option is priced off: spot × e^((r − q) t). */
    fun forward(s: Double, t: Double, r: Double, q: Double): Double = s * exp((r - q) * t)

    /** Standard normal cumulative distribution (Abramowitz–Stegun 26.2.17 via erf, error < 1.5e-7). */
    fun ncdf(x: Double): Double = 0.5 * (1 + erf(x / sqrt(2.0)))

    private fun npdf(x: Double): Double = exp(-x * x / 2) / sqrt(2 * Math.PI)

    private fun erf(x: Double): Double {
        // Abramowitz and Stegun 7.1.26.
        val sign = if (x < 0) -1.0 else 1.0
        val a = abs(x)
        val t = 1 / (1 + 0.3275911 * a)
        val y = 1 - (((((1.061405429 * t - 1.453152027) * t) + 1.421413741) * t - 0.284496736) * t + 0.254829592) * t * exp(-a * a)
        return sign * y
    }
}
