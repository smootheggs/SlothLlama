package app.localmind.assistant.domain.math

import java.math.BigDecimal
import java.math.MathContext as BigMath
import java.math.RoundingMode
import kotlin.math.abs

/**
 * (1.55) SlothLlama's number engine: one place where every sum in the app is worked out, for the
 * calculator, the graphs, the tutors and the sums asked in a chat.
 *
 * Pure Kotlin with no outside library, nothing run as code, and every formula capped in length,
 * nesting and steps ([MathSyntax], [Evaluator]). Sums of written numbers come out exact (0.1 + 0.2
 * is 0.3, ¾ + ⅙ is 11⁄12); anything with π, roots or trigonometry to 10 significant digits.
 */
object MathEngine {

    /** An answer, ready to show. */
    data class Answer(
        val value: Double,
        /** What to show first: "0.3", "11⁄12", "1.234568 × 10¹⁵". */
        val text: String,
        /** The decimal, also when [text] is a fraction. */
        val decimal: String,
        /** Worked out exactly, not to a number of digits. */
        val exact: Boolean,
        /** How the formula was read, with every bracket and multiplication shown. */
        val reading: String,
        /** Gentle notes: radians where degrees were likely meant, how 1/2x was read. */
        val hints: List<String> = emptyList()
    )

    /** A formula read once, to be worked out for many x: a graph's curve. NaN where it has no value. */
    class Curve internal constructor(private val node: Node, private val ctx: MathContext, private val variable: String) {
        // A fresh evaluator each time: a curve is drawn on one thread while its points are found on another.
        operator fun invoke(x: Double): Double = try {
            Evaluator(ctx, strict = false).eval(node, mapOf(variable to x))
        } catch (e: MathError) {
            Double.NaN
        }
    }

    /** A curve from a formula already read (graphs read their lines together). */
    fun curveOf(node: Node, ctx: MathContext, variable: String = "x"): Curve = Curve(node, ctx, variable)

    fun read(input: String, ctx: MathContext = MathContext()): Statement =
        MathSyntax.read(input, ctx.functions.keys + ctx.values.keys)

    /** Works out a sum or a value ("a = 2 + 3" gives 5). Throws [MathError] with words to show. */
    fun evaluate(input: String, ctx: MathContext = MathContext()): Answer {
        val node = when (val s = read(input, ctx)) {
            is Statement.Expression -> s.node
            is Statement.Assign -> s.node
            is Statement.Define -> throw MathError(MathError.Kind.SYNTAX, "That defines ${s.name}: graph it, or use ${s.name}(…) in a sum")
            is Statement.Equation -> throw MathError(MathError.Kind.SYNTAX, "That's an equation: Solve, in Tools, finds its answers")
        }
        return answer(node, ctx)
    }

    fun answer(node: Node, ctx: MathContext): Answer {
        val value = Evaluator(ctx, strict = true).eval(node)
        val reading = MathSyntax.reading(node)
        val hints = hints(node, ctx)
        val exact = Exact.of(node)
        if (exact != null) {
            // (1.59) Exact only when it can be shown: 1.05^30 is a 40-digit fraction, so it's given
            // to 10 digits and said to be, rather than as a wall of digits.
            exactDecimal(exact)?.let { return Answer(value, it, it, exact = true, reading = reading, hints = hints) }
            if (!exact.isWhole && exact.n.bitLength() + exact.d.bitLength() <= MAX_FRACTION_BITS) {
                return Answer(value, fraction(exact), format(value), exact = true, reading = reading, hints = hints)
            }
        }
        val shown = format(value)
        return Answer(value, shown, shown, exact = false, reading = reading, hints = hints)
    }

    /** y = f(x) for a graph, from "x² ⁄ 4 − a", "y = sin x" or "f(x) = …". */
    fun curve(input: String, ctx: MathContext = MathContext(), variable: String = "x"): Curve {
        val node = when (val s = read(input, ctx.copy(values = ctx.values + (variable to 0.0)))) {
            is Statement.Expression -> s.node
            is Statement.Assign -> s.node
            is Statement.Define -> s.body.also {
                if (s.params != listOf(variable)) throw MathError(MathError.Kind.ARGUMENTS, "A curve is drawn against $variable: write ${s.name}($variable) = …")
            }
            is Statement.Equation -> throw MathError(MathError.Kind.SYNTAX, "Curves like x² + y² = 4 come later: for now write y = …")
        }
        return Curve(node, ctx, variable)
    }

    // --- showing numbers ---

    private const val DIGITS = 10

    /** About 20 digits between the two halves: 355⁄113 and 1⁄65,536 show, 21³⁰⁄20³⁰ doesn't. */
    private const val MAX_FRACTION_BITS = 66

    /** A number to 10 significant digits, without float noise (0.1 × 3 → 0.3), grouped in thousands. */
    fun format(value: Double, digits: Int = DIGITS): String {
        if (value.isNaN()) return "no value"
        if (value == 0.0) return "0"
        val a = abs(value)
        val sign = if (value < 0) "−" else ""
        if (a >= 1e15 || a < 1e-6) {
            val bd = BigDecimal(a).round(BigMath(7, RoundingMode.HALF_EVEN))
            val exp = bd.precision() - bd.scale() - 1
            val mantissa = bd.movePointLeft(exp).stripTrailingZeros().toPlainString()
            return "$sign$mantissa × 10${superscript(exp)}"
        }
        val bd = BigDecimal(a).round(BigMath(digits, RoundingMode.HALF_EVEN)).stripTrailingZeros()
        return sign + group(bd.toPlainString())
    }

    private fun exactDecimal(f: Fraction): String? {
        val sign = if (f.n.signum() < 0) "−" else ""
        if (f.isWhole) {
            val s = f.n.abs().toString()
            return if (s.length <= 30) sign + group(s) else null
        }
        if (!f.terminates) return null
        val bd = BigDecimal(f.n.abs()).divide(BigDecimal(f.d)).stripTrailingZeros()
        val plain = bd.toPlainString()
        return if (plain.length <= 24) sign + group(plain) else null
    }

    private fun fraction(f: Fraction): String {
        val sign = if (f.n.signum() < 0) "−" else ""
        return "$sign${f.n.abs()}⁄${f.d}"
    }

    private fun group(plain: String): String {
        val dot = plain.indexOf('.')
        val whole = if (dot < 0) plain else plain.substring(0, dot)
        val rest = if (dot < 0) "" else plain.substring(dot)
        val grouped = whole.reversed().chunked(3).joinToString(",").reversed()
        return grouped + rest
    }

    private fun superscript(n: Int): String = n.toString().map {
        when (it) { '-' -> '⁻'; '0' -> '⁰'; '1' -> '¹'; '2' -> '²'; '3' -> '³'; '4' -> '⁴'; '5' -> '⁵'; '6' -> '⁶'; '7' -> '⁷'; '8' -> '⁸'; else -> '⁹' }
    }.joinToString("")

    // --- hints ---

    private val DEGREE_LIKE = setOf(15.0, 30.0, 45.0, 60.0, 75.0, 90.0, 120.0, 135.0, 150.0, 180.0, 270.0, 360.0)
    private val TRIG = setOf("sin", "cos", "tan", "sec", "csc", "cot")

    private fun hints(node: Node, ctx: MathContext): List<String> {
        val out = mutableListOf<String>()
        fun walk(n: Node) {
            when (n) {
                is Node.Call -> {
                    val arg = n.args.firstOrNull()
                    if (ctx.angle == AngleUnit.RADIANS && n.name in TRIG && arg is Node.Num && arg.value in DEGREE_LIKE) {
                        out += "Angles are in radians, so ${n.name} ${arg.text} means ${arg.text} radians. For degrees write ${n.name} ${arg.text}°, or switch to DEG."
                    }
                    n.args.forEach(::walk)
                }
                is Node.Bin -> {
                    if (n.implicit && n.a is Node.Bin && n.a.op == '/') {
                        out += "Read as ${MathSyntax.reading(n)}. For one over the whole thing, put it in brackets."
                    }
                    walk(n.a); walk(n.b)
                }
                is Node.Neg -> walk(n.x)
                is Node.Percent -> walk(n.x)
                is Node.Factorial -> walk(n.x)
                is Node.Degrees -> walk(n.x)
                else -> Unit
            }
        }
        walk(node)
        return out.distinct().take(2)
    }
}
