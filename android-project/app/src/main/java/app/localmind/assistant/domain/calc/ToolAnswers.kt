package app.localmind.assistant.domain.calc

import app.localmind.assistant.domain.math.MathEngine
import kotlin.math.sqrt

/** A line of a tool's card: an [Answer] with its label, or a [Note] ([problem]: something to put right). */
sealed interface ToolLine {
    data class Answer(val label: String, val value: String) : ToolLine
    data class Note(val text: String, val problem: Boolean = false) : ToolLine
}

/**
 * (2.95.12) The calculator's cards worked out from what's typed, labels and all, so the page can do
 * it off the main thread and never shows a new label beside an old number. They used to be worked
 * out while the page was drawn: a long list of cash flows took a second or more, at every key.
 */
object ToolAnswers {
    /** Past this mean the counts' own limit (100,000) would cut the Poisson short. */
    const val MAX_MEAN = 50_000.0
    const val MAX_FLOWS = 2_000

    private fun f(v: Double, digits: Int = 10) = MathEngine.format(v, digits)
    private fun problem(text: String) = listOf(ToolLine.Note(text, problem = true))
    private fun whole(text: String): Int? =
        Tools.number(text)?.takeIf { it == kotlin.math.floor(it) && it in -1e9..1e9 }?.toInt()

    fun list(text: String): List<ToolLine> {
        val s = Tools.numbers(text)?.let(Tools::summary)
            ?: return problem("Couldn't read every number. Separate them with commas, spaces or new lines.")
        return listOf(
            ToolLine.Answer("Count", "${s.n}"),
            ToolLine.Answer("Mean", f(s.mean)),
            ToolLine.Answer("Median", f(s.median)),
            ToolLine.Answer("Sample sd (n − 1)", s.sampleSd?.let { f(it) } ?: "—"),
            ToolLine.Answer("Population sd (n)", f(s.populationSd)),
            ToolLine.Answer("Lowest · highest", "${f(s.min)} · ${f(s.max)}"),
            ToolLine.Answer("Quartiles Q1 · Q3", "${f(s.q1)} · ${f(s.q3)}"),
            ToolLine.Answer("Sum", f(s.sum)),
            ToolLine.Note("Quartiles interpolate between values, as most spreadsheets do.")
        )
    }

    fun pairs(text: String): List<ToolLine> {
        val pts = Tools.pairs(text) ?: return problem("Each line needs two numbers: x then y.")
        val fit = Tools.linear(pts) ?: return problem("A fit needs at least two points with different x.")
        return listOf(
            ToolLine.Answer("Points", "${fit.n}"),
            ToolLine.Answer("y = a + b·x: a", f(fit.intercept)),
            ToolLine.Answer("b (slope)", f(fit.slope)),
            ToolLine.Answer("r", f(fit.r, 6)),
            ToolLine.Answer("r²", f(fit.r2, 6))
        )
    }

    fun normal(mu: String, sigma: String, from: String, to: String): List<ToolLine> {
        val m = Tools.number(mu)
        val s = Tools.number(sigma)
        if (m == null || s == null || s <= 0) return problem("μ needs a number and σ a number above 0.")
        val lo = if (from.isBlank()) 0.0 else Tools.number(from)?.let { Tools.normalCdf(it, m, s) }
        val hi = if (to.isBlank()) 1.0 else Tools.number(to)?.let { Tools.normalCdf(it, m, s) }
        if (lo == null || hi == null) return problem("From and To need a number, or nothing for ∞.")
        return listOf(
            ToolLine.Answer("P(${from.ifBlank { "−∞" }} ≤ X ≤ ${to.ifBlank { "∞" }})", f(hi - lo, 8)),
            ToolLine.Answer("P(X above ${to.ifBlank { "∞" }})", f(1 - hi, 8))
        )
    }

    fun normalInverse(mu: String, sigma: String, p: String): List<ToolLine> {
        val m = Tools.number(mu)
        val s = Tools.number(sigma)
        val q = Tools.number(p)
        val x = if (m != null && s != null && s > 0 && q != null) Tools.normalInverse(q, m, s) else null
        if (x == null || q == null) return problem("p needs to be between 0 and 1, not 0 or 1.")
        return listOfNotNull(
            ToolLine.Answer("x with P(X ≤ x) = ${f(q, 6)}", f(x, 8)),
            if (m == 0.0 && s == 1.0) ToolLine.Note("A z-score: 1.645 for 95% one-sided, 1.960 for 95% two-sided, 2.326 for 99% one-sided.") else null
        )
    }

    /** Binomial with [n] trials of chance [p]; Poisson with mean [p] when [n] is null. */
    fun counts(n: String?, p: String, from: String, to: String): List<ToolLine> {
        val binomial = n != null
        val chance = Tools.number(p)
        val lo = whole(from)
        val hi = whole(to)
        val trials = n?.let(::whole)
        if (!binomial && chance != null && chance > MAX_MEAN) return problem("λ goes up to ${f(MAX_MEAN)} here.")
        if (trials != null && trials > 100_000) return problem("n goes up to 100,000 here.")
        val pmf = when {
            chance == null || lo == null || hi == null || hi < lo -> null
            binomial -> trials?.let { Tools.binomial(it, chance) }
            else -> Tools.poisson(chance, hi.coerceIn(0, 100_000))
        }
        if (pmf == null || chance == null || lo == null || hi == null) return problem(
            if (binomial) "n, From and To need whole numbers, p a chance from 0 to 1, and From no more than To."
            else "λ needs a number above 0, From and To whole numbers, and From no more than To."
        )
        val sum = (maxOf(lo, 0)..minOf(hi, pmf.lastIndex)).sumOf { pmf[it] }
        val sd = if (binomial) sqrt((trials ?: 0) * chance * (1 - chance)) else sqrt(chance)
        val mean = if (binomial) (trials ?: 0) * chance else chance
        return listOfNotNull(
            ToolLine.Answer(if (lo == hi) "P(X = $lo)" else "P($lo ≤ X ≤ $hi)", f(sum, 8)),
            if (lo == hi && lo in pmf.indices) ToolLine.Answer("P(X ≤ $lo)", f((0..lo).sumOf { pmf[it] }, 8)) else null,
            ToolLine.Answer("Mean · sd", "${f(mean, 6)} · ${f(sd, 6)}")
        )
    }

    /** NPV at [rate] percent, every IRR and the paybacks of the flows in [text]; empty when there are none yet. */
    fun cashFlows(text: String, rate: String): List<ToolLine> {
        val parts = text.split('\n', ',', ';').map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) return emptyList()
        if (parts.size > MAX_FLOWS) return problem("Up to ${MathEngine.format(MAX_FLOWS.toDouble(), 6)} flows at a time.")
        val cf = parts.map { Tools.number(it) ?: return problem("Each flow must be a number (a sum like 300*4 is fine).") }
        if (cf.size < 2) return problem("Give at least two flows: what it costs now and what comes back.")
        val r = Tools.number(rate)
        // (2.64) Every IRR, not only the lowest: with several, none of them is the answer.
        val irrs = CashFlows.irrs(cf)
        return listOfNotNull(
            r?.let { ToolLine.Answer("NPV at ${f(it, 6)}%", f(CashFlows.npv(it / 100, cf), 10)) },
            when (irrs.size) {
                0 -> ToolLine.Answer("IRR", "No real IRR")
                1 -> ToolLine.Answer("IRR", f(irrs[0] * 100, 6) + "%")
                else -> ToolLine.Answer("IRRs", irrs.joinToString(", ") { f(it * 100, 6) + "%" })
            },
            ToolLine.Answer("Payback (simple)", CashFlows.payback(cf)?.let { "in period $it" } ?: "Never"),
            r?.let { ToolLine.Answer("Payback (discounted at ${f(it, 6)}%)", CashFlows.discountedPayback(it / 100, cf)?.let { p -> "in period $p" } ?: "Never") },
            when {
                irrs.size > 1 -> ToolLine.Note("These flows change sign more than once, so the IRR isn't unique: judge them by the NPV at your own rate.", problem = true)
                irrs.isEmpty() -> ToolLine.Note("No IRR: the flows need both money paid and money back, and a rate between −99% and 1,000% that makes them net to nothing.")
                else -> null
            }
        )
    }
}
