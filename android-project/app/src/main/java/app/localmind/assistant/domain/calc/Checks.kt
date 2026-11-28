package app.localmind.assistant.domain.calc

import app.localmind.assistant.domain.math.Evaluator
import app.localmind.assistant.domain.math.MathContext
import app.localmind.assistant.domain.math.MathEngine
import app.localmind.assistant.domain.math.MathError
import app.localmind.assistant.domain.math.MathSyntax
import app.localmind.assistant.domain.math.Node
import app.localmind.assistant.domain.math.Statement
import app.localmind.assistant.domain.math.UserFunction
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.round

/**
 * (1.59) The checks behind the maths tutors, done by the number engine rather than the model:
 * whether each line of someone's working follows from the one before ([working]), and whether the
 * sums written in a reply are right ([sums]). Both only ever say "follows", "doesn't follow" or
 * "can't tell": a line that can't be read is never called wrong.
 */
object Checks {

    // --- Check my working ---

    enum class Verdict { START, FOLLOWS, DOESNT, CANT_TELL }

    data class Step(val line: String, val verdict: Verdict, val note: String = "")

    /** Awkward values to try the letters at, so a lucky match is unlikely. */
    private val POINTS = listOf(0.37, 1.91, -1.23, 2.64, -0.58, 3.17, -2.71)

    /**
     * Equations are solved for x in these ranges, widening (1.60): only between −50 and 50 at first,
     * so finance answers like 1,199.10 passed by default. A periodic equation with many solutions
     * near 0 isn't searched further out.
     */
    private val RANGES = listOf(50.0, 1e4, 1e7)
    private const val MANY = 20
    private const val MAX_LINES = 12
    private const val MAX_LINE = 300
    private const val MAX_LETTERS = 4

    private sealed class Line {
        /** A formula, or the last part of "… = …" when both sides are always equal. */
        data class Expr(val node: Node) : Line()
        /** An equation in x, kept as its solutions; [letters] other than x make it uncheckable. */
        data class Eq(val solutions: List<Sol>, val letters: Set<String>, val left: Node? = null, val right: Node? = null) : Line()
        /** "x = 2 or x = 3". */
        data class Answers(val solutions: List<Sol>) : Line()
        /** (1.61) ∫ f dx with no limits: what follows should have f as its slope. */
        data class Anti(val integrand: Node, val letter: String) : Line()
        /** (1.61) A line that can be judged alone, "f'(x) = 3x² + 1"; [then] is what the next line is compared with. */
        data class Claim(val verdict: Verdict, val note: String, val then: Line) : Line()
        object Unreadable : Line()
    }

    /**
     * A solution, and how near another must be to count as the same: (1.60) an answer written to
     * [decimals] places matches anything that rounds to it, so ln x = 1 → x = 2.718 follows.
     */
    private data class Sol(val x: Double, val decimals: Int? = null) {
        val tol: Double get() = maxOf(1e-6 * (1 + abs(x)), decimals?.let { 0.5 * 10.0.pow(-it) * 1.0001 } ?: 0.0)
    }

    /** The decimals written in a plain number, 2.718 or −2.718; null for anything else. */
    private fun decimals(n: Node): Int? = when (n) {
        is Node.Num -> n.text.takeIf { '.' in it && 'E' !in it }?.substringAfter('.')?.length
        is Node.Neg -> decimals(n.x)
        else -> null
    }

    /** The phrases that ask for a check; the button in chat writes the first. */
    val ASK = Regex("\\bcheck (?:my|the|this) (?:working|work|steps|algebra)\\b", RegexOption.IGNORE_CASE)

    private val ASK_LINE = Regex("^.*?" + ASK.pattern + "(?:\\s+(?:please|for me))?\\s*[:,.?!-]*", RegexOption.IGNORE_CASE)

    private val LEAD = Regex("^(?:(?:so|then|thus|therefore|hence|which gives|giving|and)\\b[,:]?|⇒|=>|->|→|∴)\\s*", RegexOption.IGNORE_CASE)

    /** Reads lines of working, one step per line: 2 to 12 lines, most of them maths. Null otherwise. */
    fun working(text: String): List<Step>? {
        val lines = text.lines()
            .map { it.replace(ASK_LINE, "").trim().trimEnd('.', ',', ';').replace(LEAD, "").trim() }
            .filter { it.isNotEmpty() }
        if (lines.size < 2 || lines.size > MAX_LINES || lines.any { it.length > MAX_LINE }) return null
        // (1.61) Functions defined on the way ("f(x) = x³ + x") are known to the lines after.
        val fns = mutableMapOf<String, UserFunction>()
        val read = lines.map { readLine(it, fns) }
        if (read.count { it !is Line.Unreadable } < maxOf(2, (lines.size + 1) / 2)) return null
        val out = mutableListOf(
            (read[0] as? Line.Claim)?.let { Step(lines[0], it.verdict, it.note) } ?: Step(lines[0], Verdict.START)
        )
        for (i in 1 until lines.size) {
            val b = read[i]
            out += if (b is Line.Claim) Step(lines[i], b.verdict, b.note) else compare(after(read[i - 1]), b, lines[i])
        }
        return out
    }

    /** Words, not maths: "subtract one from both sides" would otherwise read as s·u·b·t·r·…. */
    private fun prose(line: String): Boolean {
        val words = Regex("[A-Za-z]{3,}").findAll(line).map { it.value.lowercase() }
            .filter { it !in MathSyntax.FUNCTIONS && it !in MathSyntax.CONSTANTS && it != "and" }.toList()
        return words.any { it.length >= 4 } || words.size >= 2 || CALCULUS.containsMatchIn(line)
    }

    /**
     * Notation still not read (limits, sums, arrows, and d/dx or ∫ in a form not recognised): it
     * would be misread as letters multiplied, so the line is left unchecked.
     */
    private val CALCULUS = Regex("d\\s*/\\s*d[a-z]|∫|∑|Σ|\\blim\\b|→|\\bd[a-z]\\b")

    // --- (1.61) calculus, as the engine's deriv and integral ---

    private val D_BY = Regex("""(?<![A-Za-z])d\s*/\s*d([a-z])""")
    private val DY_BY = Regex("""(?<![A-Za-z])d([a-z])\s*/\s*d([a-z])(?![A-Za-z])""")
    private val BOUNDED = Regex("""∫\s*_\s*\(?([^\s()^]+?)\)?\s*\^\s*\(?([^\s()]+?)\)?\s+(.+?)\s*d([a-z])(?![A-Za-z])""")
    private val FROM_TO = Regex("""∫\s*from\s+(\S+)\s+to\s+(\S+)\s+(?:of\s+)?(.+?)\s*d([a-z])(?![A-Za-z])""", RegexOption.IGNORE_CASE)
    private val INDEFINITE = Regex("""^∫(?!\s*_)(?!\s*from\b)\s*(.+?)\s*d([a-z])(?![A-Za-z])\s*(?:=\s*(.*))?$""")

    private fun closing(t: String, open: Int): Int? {
        var depth = 0
        for (i in open until t.length) {
            when (t[i]) { '(', '[' -> depth++; ')', ']' -> if (--depth == 0) return i }
        }
        return null
    }

    /** d/dx (…), dy/dx (y given earlier), ∫_a^b … dx and ∫ from a to b … dx, written for the engine. */
    private fun calculus(line: String, given: Map<String, String>): String {
        var t = line
        t = DY_BY.replace(t) { m -> given[m.groupValues[1]]?.let { "deriv(($it), ${m.groupValues[2]})" } ?: m.value }
        repeat(4) {
            val m = D_BY.find(t) ?: return@repeat
            var i = m.range.last + 1
            while (i < t.length && t[i] == ' ') i++
            val (inner, end) = if (i < t.length && t[i] in "([") {
                val c = closing(t, i) ?: return t
                t.substring(i + 1, c) to c + 1
            } else {
                val e = t.indexOf('=', i).let { if (it < 0) t.length else it }
                t.substring(i, e).trim() to e
            }
            if (inner.isBlank()) return t
            t = t.substring(0, m.range.first) + "deriv(($inner), ${m.groupValues[1]})" + (if (end < t.length) " " else "") + t.substring(end)
        }
        t = BOUNDED.replace(t) { m -> "integral((${m.groupValues[3]}), ${m.groupValues[4]}, ${m.groupValues[1]}, ${m.groupValues[2]})" }
        t = FROM_TO.replace(t) { m -> "integral((${m.groupValues[3]}), ${m.groupValues[4]}, ${m.groupValues[1]}, ${m.groupValues[2]})" }
        return t
    }

    /** What a line is compared with by the next: a claim's right side, or the line itself. */
    private fun after(l: Line): Line = if (l is Line.Claim) l.then else l

    /** A function's calls replaced by its formula, and f'(a) by deriv, so no context is needed. */
    private fun expand(n: Node, fns: Map<String, UserFunction>, depth: Int = 0): Node {
        if (depth > 8) return n
        fun go(m: Node) = expand(m, fns, depth)
        return when (n) {
            is Node.Call -> {
                val f = fns[n.name]
                when {
                    n.name == "prime" -> {
                        val order = (n.args[0] as? Node.Num)?.value?.toInt() ?: 1
                        val inner = n.args[1] as? Node.Call ?: return n
                        val at = go(inner.args[0])
                        var body = expand(Node.Call(inner.name, listOf(Node.Name(fresh(0)))), fns, depth + 1)
                        for (k in 1 until order) body = Node.Call("deriv", listOf(body, Node.Name(fresh(k - 1)), Node.Name(fresh(k))))
                        Node.Call("deriv", listOf(body, Node.Name(fresh(order - 1)), at))
                    }
                    f != null && n.args.size == f.params.size ->
                        expand(substitute(f.body, f.params.zip(n.args.map(::go)).toMap()), fns, depth + 1)
                    else -> Node.Call(n.name, n.args.map(::go))
                }
            }
            is Node.Neg -> Node.Neg(go(n.x))
            is Node.Bin -> Node.Bin(n.op, go(n.a), go(n.b), n.implicit)
            is Node.Percent -> Node.Percent(go(n.x))
            is Node.Factorial -> Node.Factorial(go(n.x))
            is Node.Degrees -> Node.Degrees(go(n.x))
            else -> n
        }
    }

    private fun fresh(k: Int) = "\u0000$k"

    /** [body] with its letters replaced; a slope's or an area's own letter is left alone inside it. */
    private fun substitute(body: Node, with: Map<String, Node>): Node = when (body) {
        is Node.Name -> with[body.name] ?: body
        is Node.Neg -> Node.Neg(substitute(body.x, with))
        is Node.Bin -> Node.Bin(body.op, substitute(body.a, with), substitute(body.b, with), body.implicit)
        is Node.Percent -> Node.Percent(substitute(body.x, with))
        is Node.Factorial -> Node.Factorial(substitute(body.x, with))
        is Node.Degrees -> Node.Degrees(substitute(body.x, with))
        is Node.Call -> {
            val letter = when {
                body.name == "deriv" && body.args.size >= 2 -> (body.args[1] as? Node.Name)?.name
                body.name == "integral" && body.args.size == 4 -> (body.args[1] as? Node.Name)?.name
                else -> null
            }
            if (letter == null) Node.Call(body.name, body.args.map { substitute(it, with) })
            else {
                val inner = substitute(body.args[0], with - letter)
                val rest = body.args.drop(2).map { substitute(it, with) }
                // deriv(e, x) means "at x": once x is given a value, say so.
                val at = if (body.name == "deriv" && body.args.size == 2) listOfNotNull(with[letter]) else emptyList()
                Node.Call(body.name, listOf(inner, body.args[1]) + rest + at)
            }
        }
        else -> body
    }

    private fun hasCalculus(n: Node): Boolean = when (n) {
        is Node.Call -> n.name == "deriv" || n.name == "integral" || n.name == "prime" || n.args.any(::hasCalculus)
        is Node.Neg -> hasCalculus(n.x)
        is Node.Bin -> hasCalculus(n.a) || hasCalculus(n.b)
        is Node.Percent -> hasCalculus(n.x)
        is Node.Factorial -> hasCalculus(n.x)
        is Node.Degrees -> hasCalculus(n.x)
        else -> false
    }

    /** "f'(x) = 3x² + 1", "∫_0^1 2x dx = 1", "f(2) = 10": both sides should agree wherever they're tried. */
    private fun claim(left: Node, right: Node): Line.Claim {
        val then = Line.Expr(right)
        val names = (letters(left) + letters(right)).sorted()
        if (names.size > MAX_LETTERS) return Line.Claim(Verdict.CANT_TELL, "Too many letters to check.", then)
        val dec = decimals(right)
        var tried = 0
        var rounded = false
        for (k in POINTS.indices) {
            val p = point(names, k)
            val (va, vb) = at(left, p) to at(right, p)
            if (!va.isFinite() || !vb.isFinite()) continue
            tried++
            val tight = 1e-7 * (1 + abs(va) + abs(vb))
            val tol = maxOf(tight, dec?.let { 0.5 * 10.0.pow(-it) * 1.0001 } ?: 0.0)
            if (abs(va - vb) > tol) {
                return Line.Claim(Verdict.DOESNT, "Not right: ${where(p)}the left side is ${n(va)} but the right is ${n(vb)}.", then)
            }
            if (abs(va - vb) > tight) rounded = true
            if (names.isEmpty()) break
        }
        val enough = if (names.isEmpty()) tried >= 1 else tried >= 3
        return when {
            !enough -> Line.Claim(Verdict.CANT_TELL, "Couldn't try enough values to be sure.", then)
            rounded -> Line.Claim(Verdict.FOLLOWS, "Right, rounded to $dec decimal${if (dec == 1) "" else "s"}.", then)
            else -> Line.Claim(Verdict.FOLLOWS, "Right: both sides agree at every value tried.", then)
        }
    }

    /** Whether [f] is a slope of [big]: its derivative should be [f] wherever both are tried. */
    private fun antiderivative(f: Node, letter: String, big: Node, text: String): Step {
        val slope = Node.Call("deriv", listOf(big, Node.Name(letter)))
        val d = difference(slope, f)
        val constant = letters(big).any { it in setOf("C", "c", "K", "k") }
        return when {
            d != null -> Step(text, Verdict.DOESNT, "Its slope isn't the one being integrated: ${where(d.first)}the slope of this line is ${n(d.second)} but the integrand is ${n(d.third)}.")
            tries(slope, f) < 3 -> Step(text, Verdict.CANT_TELL, "Couldn't try enough values to be sure.")
            constant -> Step(text, Verdict.FOLLOWS, "Its slope is the integrand, so it's an antiderivative.")
            else -> Step(text, Verdict.FOLLOWS, "Its slope is the integrand, so it's an antiderivative. Add + C for the constant.")
        }
    }

    private fun readLine(raw: String, fns: MutableMap<String, UserFunction>): Line {
        // A step written as "= …" carries on the formula above.
        val stripped = raw.removePrefix("=").trim().replace('≈', '=')
        // ∫ f dx, with or without "= F" after it.
        INDEFINITE.find(stripped)?.let { m ->
            val f = statement(m.groupValues[1], fns) as? Statement.Expression ?: return Line.Unreadable
            val letter = m.groupValues[2]
            val integrand = expand(f.node, fns)
            val rhs = m.groupValues[3].trim()
            if (rhs.isEmpty()) return Line.Anti(integrand, letter)
            val big = (statement(rhs, fns) as? Statement.Expression)?.let { expand(it.node, fns) } ?: return Line.Unreadable
            val step = antiderivative(integrand, letter, big, raw)
            return Line.Claim(step.verdict, step.note, Line.Expr(big))
        }
        val given = fns.mapValues { (_, f) -> MathSyntax.reading(f.body) }
        val line = calculus(stripped, given)
        if (prose(line)) return Line.Unreadable
        val parts = line.split(Regex("\\s+(?:or|and)\\s+|,\\s*(?=x\\s*=)|;\\s*")).map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size > 1) {
            val xs = parts.map { p ->
                val s = statement(p) as? Statement.Assign ?: return Line.Unreadable
                if (s.name != "x" || letters(s.node).isNotEmpty()) return Line.Unreadable
                Sol(value(s.node) ?: return Line.Unreadable, decimals(s.node))
            }
            return Line.Answers(xs.sortedBy { it.x })
        }
        return when (val s = statement(line, fns) ?: return Line.Unreadable) {
            is Statement.Expression -> Line.Expr(expand(s.node, fns))
            is Statement.Assign -> {
                val right = expand(s.node, fns)
                // y = x³ + x: y can be used in dy/dx later.
                if (s.name != "x" && letters(right) == setOf("x")) {
                    fns[s.name] = UserFunction(s.name, emptyList(), right)
                    Line.Expr(right)
                } else equation(Node.Name(s.name), right)
            }
            is Statement.Equation -> {
                val left = expand(s.left, fns)
                val right = expand(s.right, fns)
                // f'(x) = …, f(2) = …, ∫… = …: a line that can be judged on its own.
                if (hasCalculus(s.left) || (s.left is Node.Call && s.left.name in fns)) claim(left, right) else equation(left, right)
            }
            is Statement.Define -> {
                // f(x) = x³ + x: f is known from here on, and the line is its formula.
                if (s.params.size != 1) return Line.Unreadable
                val body = expand(s.body, fns)
                fns[s.name] = UserFunction(s.name, s.params, body)
                Line.Expr(if (s.params[0] == "x") body else substitute(body, mapOf(s.params[0] to Node.Name("x"))))
            }
        }
    }

    private fun statement(s: String, fns: Map<String, UserFunction> = emptyMap()): Statement? =
        try { MathSyntax.read(s, fns.keys) } catch (e: MathError) { null } catch (e: RuntimeException) { null }

    private fun value(n: Node): Double? = try { MathEngine.answer(n, MathContext()).value.takeIf { it.isFinite() } } catch (e: MathError) { null }

    private fun equation(left: Node, right: Node): Line {
        val names = letters(left) + letters(right)
        // Both sides always equal: a rewrite written on one line, "(x+1)² = x² + 2x + 1".
        if (sameEverywhere(left, right) == true) return Line.Expr(right)
        if (names != setOf("x")) return Line.Eq(emptyList(), names, left, right)
        // x = 1,199.10: the answer itself, exactly, wherever it is.
        if (left is Node.Name && left.name == "x" && letters(right).isEmpty()) value(right)?.let { return Line.Eq(listOf(Sol(it, decimals(right))), names, left, right) }
        if (right is Node.Name && right.name == "x" && letters(left).isEmpty()) value(left)?.let { return Line.Eq(listOf(Sol(it, decimals(left))), names, left, right) }
        val l = MathEngine.curveOf(left, MathContext())
        val r = MathEngine.curveOf(right, MathContext())
        val found = mutableListOf<Double>()
        for (range in RANGES) {
            Graph.roots({ x -> l(x) - r(x) }, Window(-range, range, -1.0, 1.0), 8_000).forEach { x ->
                if (found.none { abs(it - x) < 1e-6 * (1 + abs(x)) }) found += x
            }
            if (found.size > MANY) break
        }
        return Line.Eq(found.sorted().map { Sol(it) }, names, left, right)
    }

    /** All the letters a formula uses, x included, constants (π, e) left out. */
    private fun letters(n: Node): Set<String> = Graph.letters(n, emptySet()) + if (uses(n, "x")) setOf("x") else emptySet()

    private fun uses(n: Node, name: String): Boolean = when (n) {
        is Node.Name -> n.name == name
        is Node.Neg -> uses(n.x, name)
        is Node.Bin -> uses(n.a, name) || uses(n.b, name)
        is Node.Percent -> uses(n.x, name)
        is Node.Factorial -> uses(n.x, name)
        is Node.Degrees -> uses(n.x, name)
        is Node.Call -> n.args.any { uses(it, name) }
        is Node.Num -> false
    }

    private fun at(n: Node, values: Map<String, Double>): Double = try {
        Evaluator(MathContext(values = values), strict = false).eval(n)
    } catch (e: MathError) {
        Double.NaN
    }

    private fun close(a: Double, b: Double) = abs(a - b) <= 1e-9 * (1 + abs(a) + abs(b))

    /** The values tried for round [k]: each letter its own, so x and y never move together. */
    private fun point(names: List<String>, k: Int) = names.mapIndexed { i, n -> n to POINTS[(k + 2 * i) % POINTS.size] * (1 + 0.13 * i) }.toMap()

    /** True when [a] and [b] agree wherever both have a value (at least 3 tries), false at the first miss. */
    private fun sameEverywhere(a: Node, b: Node): Boolean? {
        if ((letters(a) + letters(b)).size > MAX_LETTERS) return null
        if (difference(a, b) != null) return false
        return if (tries(a, b) >= 3) true else null
    }

    private fun tries(a: Node, b: Node): Int {
        val names = (letters(a) + letters(b)).sorted()
        return POINTS.indices.count { k -> val p = point(names, k); at(a, p).isFinite() && at(b, p).isFinite() }
    }

    /** The first values where [a] and [b] differ, with both answers; null when they don't. */
    private fun difference(a: Node, b: Node): Triple<Map<String, Double>, Double, Double>? {
        val names = (letters(a) + letters(b)).sorted()
        if (names.size > MAX_LETTERS) return null
        // Slopes and areas are found by number, good to about 10 digits, not 15.
        val loose = hasCalculus(a) || hasCalculus(b)
        for (k in POINTS.indices) {
            val p = point(names, k)
            val (va, vb) = at(a, p) to at(b, p)
            val same = if (loose) abs(va - vb) <= 1e-7 * (1 + abs(va) + abs(vb)) else close(va, vb)
            if (va.isFinite() && vb.isFinite() && !same) return Triple(p, va, vb)
        }
        return null
    }

    private fun n(v: Double) = MathEngine.format(v, 6)

    private fun compare(a: Line, b: Line, text: String): Step {
        if (a is Line.Unreadable) return Step(text, Verdict.CANT_TELL, "The line before couldn't be read as maths, so this one isn't compared with it.")
        if (b is Line.Unreadable) return Step(text, Verdict.CANT_TELL, "This line couldn't be read as maths, so it isn't checked.")
        if (a is Line.Anti) {
            return if (b is Line.Expr) antiderivative(a.integrand, a.letter, b.node, text)
            else Step(text, Verdict.CANT_TELL, "After an integral, the next line should be its answer, like x² + C.")
        }
        if (b is Line.Anti) return Step(text, Verdict.CANT_TELL, "A new integral starts here.")
        return when {
            a is Line.Expr && b is Line.Expr -> sameExpression(a.node, b.node, text)
            a is Line.Expr && b is Line.Eq && b.left != null && b.right != null -> {
                // "… = …" under a formula: the left side should be the formula above.
                if (sameEverywhere(a.node, b.left) == true) {
                    val d = difference(b.left, b.right)
                    if (d != null) Step(text, Verdict.DOESNT, "The two sides aren't equal: ${where(d.first)}the left is ${n(d.second)} but the right is ${n(d.third)}.")
                    else Step(text, Verdict.CANT_TELL, "Couldn't try enough values to be sure.")
                } else Step(text, Verdict.CANT_TELL, "The formula above becomes an equation here, so the two can't be compared.")
            }
            a is Line.Expr || b is Line.Expr -> Step(text, Verdict.CANT_TELL, "One line is an equation and the other a formula, so they can't be compared.")
            else -> {
                val (sa, la) = solutions(a)
                val (sb, lb) = solutions(b)
                if (la != setOf("x") || lb != setOf("x")) Step(text, Verdict.CANT_TELL, "Only equations in x alone are checked; this one has ${(la + lb - "x").sorted().joinToString(", ").ifEmpty { "no x" }}.")
                else sameSolutions(sa, sb, text)
            }
        }
    }

    private fun solutions(l: Line): Pair<List<Sol>, Set<String>> = when (l) {
        is Line.Eq -> l.solutions to l.letters
        is Line.Answers -> l.solutions to setOf("x")
        else -> emptyList<Sol>() to emptySet()
    }

    private fun where(p: Map<String, Double>) =
        if (p.isEmpty()) "" else "at " + p.entries.joinToString(", ") { "${it.key} = ${MathEngine.format(it.value, 4)}" } + ", "

    private fun sameExpression(a: Node, b: Node, text: String): Step {
        if ((letters(a) + letters(b)).size > MAX_LETTERS) return Step(text, Verdict.CANT_TELL, "Too many letters to check.")
        // (1.61) A number rounded to the decimals it shows: 1/3 → 0.333 follows.
        val dec = decimals(b)
        if (dec != null && (letters(a) + letters(b)).isEmpty()) {
            val (va, vb) = at(a, emptyMap()) to at(b, emptyMap())
            if (va.isFinite() && vb.isFinite() && !close(va, vb) && abs(va - vb) <= 0.5 * 10.0.pow(-dec) * 1.0001) {
                return Step(text, Verdict.FOLLOWS, "Equal to the line before, rounded to $dec decimal${if (dec == 1) "" else "s"}.")
            }
        }
        val d = difference(a, b)
        return when {
            d != null -> Step(text, Verdict.DOESNT, "Not equal to the line before: ${where(d.first)}the line before is ${n(d.second)} but this one is ${n(d.third)}.")
            tries(a, b) >= 3 -> Step(text, Verdict.FOLLOWS, "Equal to the line before.")
            else -> Step(text, Verdict.CANT_TELL, "Couldn't try enough values to be sure.")
        }
    }

    private fun sameSolutions(a: List<Sol>, b: List<Sol>, text: String): Step {
        fun same(p: Sol, q: Sol) = abs(p.x - q.x) <= maxOf(p.tol, q.tol)
        fun has(list: List<Sol>, x: Sol) = list.any { same(it, x) }
        val lost = a.filter { !has(b, it) }
        val gained = b.filter { !has(a, it) }
        if (a.isEmpty() && b.isEmpty()) {
            // (1.60) Nothing found isn't the same as nothing there: say so rather than "follows".
            return Step(text, Verdict.CANT_TELL, "Neither line has a solution the check could find (it looks from −10,000,000 to 10,000,000), so they can't be compared.")
        }
        if (lost.isEmpty() && gained.isEmpty()) {
            val rounded = b.filter { q -> q.decimals != null && a.any { p -> same(p, q) && abs(p.x - q.x) > 1e-6 * (1 + abs(p.x)) } }
            return Step(
                text, Verdict.FOLLOWS,
                if (rounded.isEmpty()) "Same solutions as the line before."
                else "Same solutions as the line before, with x = ${rounded.joinToString(" and ") { n(it.x) }} rounded to ${rounded.first().decimals} decimal${if (rounded.first().decimals == 1) "" else "s"}."
            )
        }
        val what = buildList {
            if (lost.isNotEmpty()) add("loses x = ${lost.joinToString(" and ") { n(it.x) }}")
            if (gained.isNotEmpty()) add("gains x = ${gained.joinToString(" and ") { n(it.x) }}")
        }.joinToString(" and ")
        return Step(text, Verdict.DOESNT, what.replaceFirstChar { it.uppercase() } + " compared with the line before.")
    }

    /** The chip's words and the plain text the model is given, which it's told to trust. */
    fun describe(steps: List<Step>): Pair<String, String> {
        val checked = steps.filter { it.verdict != Verdict.START }
        val wrong = steps.indexOfFirst { it.verdict == Verdict.DOESNT }
        val label = when {
            wrong >= 0 -> "Working checked: line ${wrong + 1} doesn't follow"
            checked.all { it.verdict == Verdict.FOLLOWS } -> "Working checked: every line follows"
            else -> "Working checked: ${checked.count { it.verdict == Verdict.FOLLOWS }} of ${checked.size} lines follow"
        }
        val text = buildString {
            append("The app checked the learner's working line by line with its number engine, by trying values. Trust this over your own reading:\n")
            steps.forEachIndexed { i, s ->
                append("Line ${i + 1}: ${s.line} — ")
                append(
                    when (s.verdict) {
                        Verdict.START -> "the start."
                        Verdict.FOLLOWS -> "follows. ${s.note}"
                        Verdict.DOESNT -> "DOESN'T FOLLOW. ${s.note}"
                        Verdict.CANT_TELL -> "not checked. ${s.note}"
                    }
                )
                append('\n')
            }
            if (wrong >= 0) append("Point the learner to line ${wrong + 1} and ask what changed there; don't give the fix unless they ask for it.")
        }
        return label to text.trim()
    }

    // --- Sums in a reply ---

    data class Sum(val written: String, val claimed: String, val ok: Boolean, val actual: String)

    private const val MAX_SUMS = 20
    private const val MAX_TEXT = 20_000
    private val LEFT = Regex("[0-9.,+\\-−×÷*/^()%√π ]{3,120}$")
    private val RIGHT = Regex("^\\s*(−|-)?\\s*([0-9][0-9,]*(?:\\.[0-9]+)?)")
    /** After the number: a power of ten, more sum, or a letter that's part of the number (1.2e6). */
    private val NOT_DONE = Regex("^\\s*(?:[×x*·]\\s*10|[eE][+\\-]?\\d|[+\\-−×÷*/^(]\\s*[0-9(]|\\d)")
    private val TIGHT_HYPHEN = Regex("\\d[-–]\\d")
    private val DATE = Regex("\\d{1,4}[-/]\\d{1,2}[-/]\\d{1,4}")

    /**
     * The plain number sums written out in [text] ("12 × 7 = 84", "1,240 × 0.15 = 186") and
     * whether each is right. Sums with letters, units in the middle or a power of ten after the
     * answer are left alone. A rounded answer is right when the sum rounds to it at the decimals
     * given ("100/3 = 33.33"); one with no decimals must be exact unless written with ≈.
     */
    fun sums(text: String): List<Sum> {
        val t = PlainMaths.text(text.take(MAX_TEXT), forSums = true)
            .replace("\\times", "×").replace("\\cdot", "×").replace("·", "×").replace("\\div", "÷")
            .replace("$", "").replace("**", "").replace("\\approx", "≈")
        val out = mutableListOf<Sum>()
        for (i in t.indices) {
            if (out.size >= MAX_SUMS) break
            val c = t[i]
            if (c != '=' && c != '≈') continue
            if (t.getOrNull(i + 1) == '=' || (i > 0 && t[i - 1] in "=<>!")) continue
            val base = maxOf(0, i - 120)
            val m = LEFT.find(t.substring(base, i)) ?: continue
            if (partOfAlgebra(t, base + m.range.first, i)) continue
            val rest = t.substring(i + 1, minOf(t.length, i + 61))
            val r = RIGHT.find(rest) ?: continue
            if (NOT_DONE.containsMatchIn(rest.substring(r.range.last + 1))) continue
            // "= 3x + 1", "= 2π": the answer is a term, not a number.
            val after = rest.getOrNull(r.range.last + 1)
            if (after != null && (after.isLetter() || after in "²³π√")) continue
            val left = m.value.substringAfterLast(", ").trim().trimStart('+', ')', ' ').trim()
            if (left.drop(1).none { it in "+-−×÷*/^%√" } || !left.any(Char::isDigit) || DATE.containsMatchIn(left)) continue
            val percent = rest.substring(r.range.last + 1).trimStart().startsWith("%")
            val claimed = (if (r.groupValues[1].isNotEmpty()) "−" else "") + r.groupValues[2].trimEnd(',')
            val sum = check(left, claimed, approx = c == '≈', percent = percent) ?: continue
            // "pages 10-12 = 3": a tight hyphen is often a range, so it's never called wrong.
            if (!sum.ok && TIGHT_HYPHEN.containsMatchIn(left)) continue
            out += sum
        }
        return out.distinctBy { it.written + "=" + it.claimed }
    }

    /**
     * (1.60) Whether the numbers before an = are the tail of something with letters in it:
     * "3x − 2 + 1 = 5", "a² + 2 × 3", "2x(3 + 4)". Checked alone they'd be called wrong.
     */
    private fun partOfAlgebra(t: String, start: Int, end: Int): Boolean {
        fun term(c: Char?) = c != null && (c.isLetterOrDigit() || c in "²³)]}!|′'")
        var k = start
        while (k < end && t[k] == ' ') k++
        if (k >= end) return true
        var p = k - 1
        while (p >= 0 && t[p] == ' ') p--
        // Starts with an operator after a term: the sum carries on from what's before it.
        if (t[k] in "+−-×÷*/^" && term(t.getOrNull(p))) return true
        // Touching a letter or power with no space: a product, 2x(3 + 4), or a function, f(3).
        return k == start && term(t.getOrNull(start - 1))
    }

    private fun check(left: String, claimedText: String, approx: Boolean, percent: Boolean): Sum? {
        val expr = left.replace(Regex("(?<=\\d),(?=\\d{3}(?!\\d))"), "")
        if (',' in expr) return null
        val actual = try { MathEngine.evaluate(expr) } catch (e: MathError) { return null } catch (e: RuntimeException) { return null }
        if (!actual.value.isFinite()) return null
        val number = claimedText.replace(",", "").replace("−", "-").toDoubleOrNull() ?: return null
        val decimals = if ('.' in claimedText) claimedText.substringAfter('.').length else 0
        fun fits(claimed: Double): Boolean {
            val v = actual.value
            return when {
                approx -> abs(v - claimed) <= maxOf(0.005 * abs(v), 0.5 * 10.0.pow(-decimals))
                decimals == 0 -> close(v, claimed)
                else -> close(round(v * 10.0.pow(decimals)) / 10.0.pow(decimals), claimed) || close(v, claimed)
            }
        }
        val ok = fits(number) || (percent && fits(number / 100))
        return Sum(left, claimedText + if (percent) "%" else "", ok, actual.text)
    }

    /** Recent replies' lines, so scrolling back doesn't work them out again. */
    private val lines = object : LinkedHashMap<String, Optional>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Optional>?) = size > 64
    }

    private class Optional(val line: String?)

    /** [replyLine], remembered for the last 64 replies; safe from any thread. */
    fun replyLineCached(text: String): String? {
        synchronized(lines) { lines[text]?.let { return it.line } }
        val line = runCatching { replyLine(text) }.getOrNull()
        synchronized(lines) { lines[text] = Optional(line) }
        return line
    }

    /** The line under a reply: null when it has no sums to check. */
    fun replyLine(text: String): String? {
        val found = sums(text)
        if (found.isEmpty()) return null
        val off = found.filter { !it.ok }
        return if (off.isEmpty()) "✓ ${found.size} ${if (found.size == 1) "sum" else "sums"} checked by the calculator"
        else "⚠ " + off.take(2).joinToString("; ") { "${it.written} is ${it.actual}, not ${it.claimed}" } +
            (if (off.size > 2) " (and ${off.size - 2} more)" else "") + " — by the calculator"
    }
}
