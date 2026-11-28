package app.localmind.assistant.domain.math

import java.math.BigDecimal
import java.math.BigInteger
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.round

/** Why a formula couldn't be worked out, in words for the person, and where if it's a typing slip. */
class MathError(val kind: Kind, message: String, val at: Int? = null) : Exception(message) {
    enum class Kind {
        SYNTAX, UNCLOSED, ARGUMENTS, UNKNOWN, TOO_LONG, TOO_DEEP, TOO_MANY_STEPS,
        DIVIDE_BY_ZERO, NOT_REAL, DOMAIN, UNDEFINED, OVERFLOW, LOOP
    }
}

enum class AngleUnit { RADIANS, DEGREES }

/** A function the person defined: f(x) = x² ⁄ 4 − a. */
data class UserFunction(val name: String, val params: List<String>, val body: Node)

/** What a formula can see: the angle setting, values (a = 1, ans) and defined functions. */
data class MathContext(
    val angle: AngleUnit = AngleUnit.RADIANS,
    val values: Map<String, Double> = emptyMap(),
    val functions: Map<String, UserFunction> = emptyMap()
)

/**
 * Works out a formula with ordinary (double) numbers.
 *
 * [strict] (the calculator): a sum that has no answer says why ("Can't divide by 0").
 * Not strict (a graph): it gives NaN for that point, so the curve just has a gap there.
 * Either way, the work is capped at [MAX_STEPS] so nothing runs away.
 */
class Evaluator(private val ctx: MathContext, private val strict: Boolean = true) {
    private var steps = 0
    private val active = ArrayDeque<String>()

    /** Works [n] out; [locals] are a function's arguments, or x for a graph. */
    fun eval(n: Node, locals: Map<String, Double> = emptyMap()): Double {
        steps = 0
        active.clear()
        return go(n, locals)
    }

    private fun go(n: Node, locals: Map<String, Double>): Double {
        if (++steps > MAX_STEPS) throw MathError(MathError.Kind.TOO_MANY_STEPS, "That takes too many steps to work out")
        val v = when (n) {
            is Node.Num -> n.value
            is Node.Name -> name(n.name, locals)
            is Node.Neg -> -go(n.x, locals)
            is Node.Percent -> go(n.x, locals) / 100
            is Node.Degrees -> go(n.x, locals).let { if (ctx.angle == AngleUnit.DEGREES) it else Math.toRadians(it) }
            is Node.Factorial -> factorial(go(n.x, locals))
            is Node.Bin -> bin(n, locals)
            is Node.Call -> call(n, locals)
        }
        if (v.isInfinite()) return fail(MathError.Kind.OVERFLOW, "Too large to show (beyond 10³⁰⁸)")
        return v
    }

    private fun fail(kind: MathError.Kind, message: String): Double {
        if (strict) throw MathError(kind, message)
        return Double.NaN
    }

    private fun name(name: String, locals: Map<String, Double>): Double {
        locals[name]?.let { return it }
        ctx.values[name]?.let { return it }
        return when (name) {
            "pi" -> Math.PI
            "e" -> Math.E
            "ans" -> throw MathError(MathError.Kind.UNKNOWN, "There's no earlier answer yet")
            "inf" -> throw MathError(MathError.Kind.UNKNOWN, "∞ only works as an integral's limit")
            else -> throw MathError(MathError.Kind.UNKNOWN, "$name has no value here")
        }
    }

    private fun bin(n: Node.Bin, locals: Map<String, Double>): Double {
        // 86.40 + 15% adds 15% of 86.40, as on any shop calculator; 86.40 × 15% is 12.96.
        if ((n.op == '+' || n.op == '-') && n.b is Node.Percent) {
            val a = go(n.a, locals)
            val p = go(n.b.x, locals) / 100
            return if (n.op == '+') a + a * p else a - a * p
        }
        val a = go(n.a, locals)
        val b = go(n.b, locals)
        return when (n.op) {
            '+' -> a + b
            '-' -> a - b
            '*' -> a * b
            '/' -> if (b == 0.0) fail(MathError.Kind.DIVIDE_BY_ZERO, "Can't divide by 0") else a / b
            '^' -> power(a, b)
            else -> throw MathError(MathError.Kind.SYNTAX, "Unknown operation ${n.op}")
        }
    }

    private fun power(a: Double, b: Double): Double {
        if (a == 0.0 && b < 0) return fail(MathError.Kind.DIVIDE_BY_ZERO, "0 to a negative power divides by 0")
        if (a < 0 && b != floor(b)) {
            // (−8)^(1/3) = −2: a negative number has a real odd root.
            val q = (1..99 step 2).firstOrNull { abs(b * it - round(b * it)) < 1e-9 }
                ?: return fail(MathError.Kind.NOT_REAL, "A negative number to that power isn't a real number")
            val pOdd = round(b * q).toLong() % 2L != 0L
            val m = (-a).pow(b)
            return if (pOdd) -m else m
        }
        return a.pow(b)
    }

    private fun factorial(x: Double): Double {
        if (x < 0 || x != floor(x)) return fail(MathError.Kind.DOMAIN, "n! needs a whole number of 0 or more")
        if (x > 170) return fail(MathError.Kind.OVERFLOW, "n! above 170! is too large to show")
        var f = 1.0
        for (i in 2..x.toInt()) f *= i
        return f
    }

    private fun angleIn(x: Double) = if (ctx.angle == AngleUnit.DEGREES) Math.toRadians(x) else x
    private fun angleOut(x: Double) = if (ctx.angle == AngleUnit.DEGREES) Math.toDegrees(x) else x

    /**
     * Whether [x] (radians) is a whole number of half-turns, within rounding: then sin x is exactly
     * 0. (1.60) The tolerance is fixed, not grown with the angle, which made every angle above
     * about 10¹³ snap to 0 (cos(6^18) showed 0; it's 0.791).
     */
    private fun nearMultipleOfPi(x: Double, offset: Double = 0.0): Boolean {
        val k = x / Math.PI - offset
        return abs(k - round(k)) < 1e-12 * maxOf(1.0, minOf(abs(k), 1e3))
    }

    /** Above 10¹⁵ radians a Double can't hold the angle to better than a quarter turn. */
    private fun turn(x: Double): Double =
        if (abs(x) > MAX_ANGLE) fail(MathError.Kind.OVERFLOW, "That angle is too large to work out accurately (over 10¹⁵)") else x

    private fun sin(x: Double) = turn(x).let { if (nearMultipleOfPi(it)) 0.0 else kotlin.math.sin(it) }
    private fun cos(x: Double) = turn(x).let { if (nearMultipleOfPi(it, 0.5)) 0.0 else kotlin.math.cos(it) }
    private fun tan(x: Double): Double {
        turn(x)
        if (nearMultipleOfPi(x)) return 0.0
        if (nearMultipleOfPi(x, 0.5)) return fail(MathError.Kind.UNDEFINED, "tan isn't defined there (a quarter turn)")
        return kotlin.math.tan(x)
    }

    private fun call(n: Node.Call, locals: Map<String, Double>): Double {
        ctx.functions[n.name]?.let { return user(it, n, locals) }
        when (n.name) {
            "deriv" -> return deriv(n, locals)
            "integral" -> return integral(n, locals)
            "prime" -> return prime(n, locals)
        }
        val a = n.args.map { go(it, locals) }
        val x = a.firstOrNull() ?: 0.0
        fun domain(ok: Boolean, why: String, f: () -> Double) = if (ok) f() else fail(MathError.Kind.DOMAIN, why)
        fun whole(v: Double) = v == floor(v) && abs(v) < 1e15
        return when (n.name) {
            "sin" -> sin(angleIn(x))
            "cos" -> cos(angleIn(x))
            "tan" -> tan(angleIn(x))
            "sec" -> cos(angleIn(x)).let { if (it == 0.0) fail(MathError.Kind.UNDEFINED, "sec isn't defined there") else 1 / it }
            "csc" -> sin(angleIn(x)).let { if (it == 0.0) fail(MathError.Kind.UNDEFINED, "csc isn't defined there") else 1 / it }
            "cot" -> sin(angleIn(x)).let { if (it == 0.0) fail(MathError.Kind.UNDEFINED, "cot isn't defined there") else cos(angleIn(x)) / it }
            "asin", "arcsin" -> domain(x in -1.0..1.0, "asin needs a number from −1 to 1") { angleOut(kotlin.math.asin(x)) }
            "acos", "arccos" -> domain(x in -1.0..1.0, "acos needs a number from −1 to 1") { angleOut(kotlin.math.acos(x)) }
            "atan", "arctan" -> angleOut(kotlin.math.atan(x))
            "sinh" -> kotlin.math.sinh(x)
            "cosh" -> kotlin.math.cosh(x)
            "tanh" -> kotlin.math.tanh(x)
            "sqrt" -> if (x < 0) fail(MathError.Kind.NOT_REAL, "√ of a negative number isn't a real number") else kotlin.math.sqrt(x)
            "cbrt" -> kotlin.math.cbrt(x)
            "abs" -> abs(x)
            "ln" -> domain(x > 0, "ln needs a number above 0") { kotlin.math.ln(x) }
            "log" -> if (a.size == 2) {
                domain(x > 0, "log needs a number above 0") {
                    domain(a[1] > 0 && a[1] != 1.0, "A log's base must be above 0 and not 1") { kotlin.math.ln(x) / kotlin.math.ln(a[1]) }
                }
            } else domain(x > 0, "log needs a number above 0") { kotlin.math.log10(x) }
            "exp" -> kotlin.math.exp(x)
            "floor" -> floor(x)
            "ceil" -> kotlin.math.ceil(x)
            // (1.60) Halves away from zero, as calculators and spreadsheets do (round(2.5) = 3);
            // kotlin's round() sends them to the even number.
            "round" -> if (x.isFinite()) floor(abs(x)).let { f -> kotlin.math.sign(x) * (if (abs(x) - f >= 0.5) f + 1 else f) } else x
            "sign" -> kotlin.math.sign(x)
            "mod" -> if (a[1] == 0.0) fail(MathError.Kind.DIVIDE_BY_ZERO, "mod by 0 divides by 0") else (a[0] % a[1]).let { if (it != 0.0 && (it < 0) != (a[1] < 0)) it + a[1] else it }
            "gcd", "lcm" -> domain(whole(a[0]) && whole(a[1]), "${n.name} needs whole numbers") {
                val g = BigInteger.valueOf(a[0].toLong()).gcd(BigInteger.valueOf(a[1].toLong())).toDouble()
                if (n.name == "gcd") g else if (g == 0.0) 0.0 else abs(a[0] / g * a[1])
            }
            "nCr", "nPr" -> domain(whole(a[0]) && whole(a[1]) && a[0] >= 0 && a[1] >= 0 && a[1] <= a[0], "${n.name} needs whole numbers, with the second no bigger than the first") {
                Exact.choose(n.name, a[0].toLong(), a[1].toLong())?.toDouble() ?: fail(MathError.Kind.OVERFLOW, "${n.name} of those is too large to show")
            }
            "min" -> a.min()
            "max" -> a.max()
            else -> throw MathError(MathError.Kind.UNKNOWN, "${n.name} isn't a function here")
        }
    }

    // --- (1.61) calculus: the formula is worked out at many values of its letter ---

    /** [node] as a function of [name]; a value it can't take (√ of −1) is NaN, not a stop. */
    private fun along(node: Node, name: String, locals: Map<String, Double>): (Double) -> Double = { t ->
        try {
            go(node, locals + (name to t))
        } catch (e: MathError) {
            // A letter with no value is a mistake in the formula, not a gap in it.
            if (e.kind == MathError.Kind.TOO_MANY_STEPS || e.kind == MathError.Kind.LOOP || e.kind == MathError.Kind.TOO_DEEP || e.kind == MathError.Kind.UNKNOWN) throw e
            Double.NaN
        }
    }

    private fun letterOf(n: Node, what: String): String =
        (n as? Node.Name)?.name?.takeIf { it !in MathSyntax.CONSTANTS }
            ?: throw MathError(MathError.Kind.ARGUMENTS, "$what's second part is the letter it works in, like x")

    private fun estimate(e: Calculus.Estimate, what: String): Double =
        if (e.ok) e.value else fail(MathError.Kind.UNDEFINED, "The $what ${e.why}")

    private fun deriv(n: Node.Call, locals: Map<String, Double>): Double {
        val letter = n.args.getOrNull(1)?.let { letterOf(it, "deriv") } ?: "x"
        val at = n.args.getOrNull(2)?.let { go(it, locals) } ?: name(letter, locals)
        return estimate(Calculus.derivative(along(n.args[0], letter, locals), at), "slope")
    }

    private fun limit(n: Node, locals: Map<String, Double>): Double = when {
        n is Node.Name && n.name == "inf" -> Double.POSITIVE_INFINITY
        n is Node.Neg && n.x is Node.Name && n.x.name == "inf" -> Double.NEGATIVE_INFINITY
        else -> go(n, locals)
    }

    private fun integral(n: Node.Call, locals: Map<String, Double>): Double {
        val (letter, a, b) = if (n.args.size == 4) Triple(letterOf(n.args[1], "integral"), n.args[2], n.args[3]) else Triple("x", n.args[1], n.args[2])
        return estimate(Calculus.integral(along(n.args[0], letter, locals), limit(a, locals), limit(b, locals)), "area")
    }

    /** f'(a): the slope of the one-number function f at a, up to the third. */
    private fun prime(n: Node.Call, locals: Map<String, Double>): Double {
        val order = (n.args[0] as Node.Num).value.toInt()
        val inner = n.args[1] as Node.Call
        val at = go(inner.args[0], locals)
        val t = "\u0000t"
        var f: (Double) -> Double = along(Node.Call(inner.name, listOf(Node.Name(t))), t, locals)
        repeat(order - 1) {
            val g = f
            f = { x -> Calculus.derivative(g, x).let { if (it.ok) it.value else Double.NaN } }
        }
        return estimate(Calculus.derivative(f, at), "slope")
    }

    private fun user(f: UserFunction, n: Node.Call, locals: Map<String, Double>): Double {
        if (n.args.size != f.params.size) {
            throw MathError(MathError.Kind.ARGUMENTS, "${f.name} takes ${f.params.size} ${if (f.params.size == 1) "number" else "numbers"}")
        }
        if (f.name in active) throw MathError(MathError.Kind.LOOP, "${f.name} uses itself, so it never finishes")
        if (active.size >= MAX_CALL_DEPTH) throw MathError(MathError.Kind.TOO_DEEP, "Too many functions inside functions")
        val args = n.args.map { go(it, locals) }
        active.addLast(f.name)
        try {
            return go(f.body, f.params.zip(args).toMap())
        } finally {
            active.removeLast()
        }
    }

    companion object {
        const val MAX_STEPS = 200_000
        const val MAX_ANGLE = 1e15
        const val MAX_CALL_DEPTH = 32
    }
}

/** An exact fraction n/d, d > 0, in lowest terms. */
class Fraction private constructor(val n: BigInteger, val d: BigInteger) {
    operator fun plus(o: Fraction) = of(n * o.d + o.n * d, d * o.d)
    operator fun minus(o: Fraction) = of(n * o.d - o.n * d, d * o.d)
    operator fun times(o: Fraction) = of(n * o.n, d * o.d)
    operator fun div(o: Fraction): Fraction? = if (o.n.signum() == 0) null else of(n * o.d, d * o.n)
    operator fun unaryMinus() = of(-n, d)
    val isWhole get() = d == BigInteger.ONE
    fun toDouble(): Double = BigDecimal(n).divide(BigDecimal(d), java.math.MathContext.DECIMAL64).toDouble()

    /** Whether it ends as a decimal (the bottom is made of 2s and 5s only). */
    val terminates: Boolean get() {
        var x = d
        for (p in listOf(BigInteger.TWO, BigInteger.valueOf(5))) while (x.mod(p).signum() == 0) x /= p
        return x == BigInteger.ONE
    }

    companion object {
        fun of(n: BigInteger, d: BigInteger): Fraction {
            require(d.signum() != 0)
            val g = n.gcd(d).let { if (it.signum() == 0) BigInteger.ONE else it }
            val s = if (d.signum() < 0) -1 else 1
            return Fraction(n / g * BigInteger.valueOf(s.toLong()), d / g * BigInteger.valueOf(s.toLong()))
        }
        fun whole(v: Long) = of(BigInteger.valueOf(v), BigInteger.ONE)
        fun parse(text: String): Fraction? = runCatching {
            val bd = BigDecimal(text)
            if (bd.scale() > 0) of(bd.unscaledValue(), BigInteger.TEN.pow(bd.scale()))
            else of(bd.toBigIntegerExact(), BigInteger.ONE)
        }.getOrNull()
    }
}

/**
 * Works a formula out exactly, as a fraction, when it's only + − × ÷, whole powers, %, n! and
 * nCr/nPr on written numbers: then 0.1 + 0.2 is exactly 0.3 and ¾ + ⅙ is 11⁄12. Anything else
 * (π, roots, sin…) gives null and the [Evaluator] works it out to 15 or so digits instead.
 * Numbers are capped at [MAX_BITS] so a power tower can't eat the memory.
 */
object Exact {
    const val MAX_BITS = 4_096

    fun of(n: Node): Fraction? = runCatching { go(n) }.getOrNull()

    private fun small(f: Fraction): Fraction? = f.takeIf { it.n.bitLength() <= MAX_BITS && it.d.bitLength() <= MAX_BITS }

    private fun go(n: Node): Fraction? = when (n) {
        is Node.Num -> Fraction.parse(n.text)
        is Node.Neg -> go(n.x)?.let { -it }
        is Node.Percent -> go(n.x)?.let { it * Fraction.of(BigInteger.ONE, BigInteger.valueOf(100)) }
        is Node.Factorial -> go(n.x)?.takeIf { it.isWhole && it.n.signum() >= 0 && it.n <= BigInteger.valueOf(170) }
            ?.let { f -> Fraction.of((2..f.n.toInt()).fold(BigInteger.ONE) { acc, i -> acc * BigInteger.valueOf(i.toLong()) }, BigInteger.ONE) }
        is Node.Bin -> bin(n)
        is Node.Call -> when (n.name) {
            "abs" -> go(n.args[0])?.let { if (it.n.signum() < 0) -it else it }
            "nCr", "nPr" -> {
                val a = go(n.args[0]); val b = go(n.args[1])
                if (a != null && b != null && a.isWhole && b.isWhole && a.n.signum() >= 0 && b.n.signum() >= 0 && a.n.bitLength() < 32 && b.n.bitLength() < 32) {
                    choose(n.name, a.n.toLong(), b.n.toLong())?.let { Fraction.of(it, BigInteger.ONE) }
                } else null
            }
            else -> null
        }
        else -> null
    }?.let(::small)

    private fun bin(n: Node.Bin): Fraction? {
        if ((n.op == '+' || n.op == '-') && n.b is Node.Percent) {
            val a = go(n.a) ?: return null
            val p = go(n.b.x)?.times(Fraction.of(BigInteger.ONE, BigInteger.valueOf(100))) ?: return null
            return if (n.op == '+') a + a * p else a - a * p
        }
        val a = go(n.a) ?: return null
        val b = go(n.b) ?: return null
        return when (n.op) {
            '+' -> a + b
            '-' -> a - b
            '*' -> a * b
            '/' -> a / b
            '^' -> {
                if (!b.isWhole || b.n.bitLength() > 31) return null
                val e = b.n.toInt()
                // Check the size before working it out: 9^9^9 is not a number to build.
                if (maxOf(a.n.bitLength(), a.d.bitLength()).toLong() * abs(e) > MAX_BITS) return null
                when {
                    e >= 0 -> Fraction.of(a.n.pow(e), a.d.pow(e))
                    a.n.signum() == 0 -> null
                    else -> Fraction.of(a.d.pow(-e), a.n.pow(-e))
                }
            }
            else -> null
        }
    }

    /** nCr or nPr exactly, or null when r > n or the answer would be enormous. */
    fun choose(kind: String, n: Long, r: Long): BigInteger? {
        if (r > n || n > 10_000) return null
        var out = BigInteger.ONE
        for (i in 0 until r) {
            out = out * BigInteger.valueOf(n - i)
            // nCr is at least nPr / r!; give up as soon as the product can't come back under the cap.
            if (out.bitLength() > MAX_BITS * 4) return null
        }
        if (kind == "nCr") for (i in 2..r) out /= BigInteger.valueOf(i)
        return out.takeIf { it.bitLength() <= MAX_BITS }
    }
}
