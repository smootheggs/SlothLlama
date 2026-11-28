package app.localmind.assistant.domain.calc

import app.localmind.assistant.domain.math.Evaluator
import app.localmind.assistant.domain.math.MathContext
import app.localmind.assistant.domain.math.MathEngine
import app.localmind.assistant.domain.math.MathError
import app.localmind.assistant.domain.math.MathSyntax
import app.localmind.assistant.domain.math.Node
import app.localmind.assistant.domain.math.Statement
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
        val read = lines.map(::readLine)
        if (read.count { it !is Line.Unreadable } < maxOf(2, (lines.size + 1) / 2)) return null
        val out = mutableListOf(Step(lines[0], Verdict.START))
        for (i in 1 until lines.size) out += compare(read[i - 1], read[i], lines[i])
        return out
    }

    /** Words, not maths: "subtract one from both sides" would otherwise read as s·u·b·t·r·…. */
    private fun prose(line: String): Boolean {
        val words = Regex("[A-Za-z]{3,}").findAll(line).map { it.value.lowercase() }
            .filter { it !in MathSyntax.FUNCTIONS && it !in MathSyntax.CONSTANTS && it != "and" }.toList()
        return words.any { it.length >= 4 } || words.size >= 2 || CALCULUS.containsMatchIn(line)
    }

    /** Notation the engine doesn't do (d/dx, ∫ … dx, limits, sums, f'(x)): it would misread it as letters multiplied. */
    private val CALCULUS = Regex("d\\s*/\\s*d[a-z]|∫|∑|Σ|\\blim\\b|['′]|→|\\bd[a-z]\\b")

    private fun readLine(raw: String): Line {
        // A step written as "= …" carries on the formula above.
        val line = raw.removePrefix("=").trim().replace('≈', '=')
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
        return when (val s = statement(line) ?: return Line.Unreadable) {
            is Statement.Expression -> Line.Expr(s.node)
            is Statement.Assign -> equation(Node.Name(s.name), s.node)
            is Statement.Equation -> equation(s.left, s.right)
            is Statement.Define -> Line.Unreadable
        }
    }

    private fun statement(s: String): Statement? = try { MathSyntax.read(s) } catch (e: MathError) { null } catch (e: RuntimeException) { null }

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
        for (k in POINTS.indices) {
            val p = point(names, k)
            val (va, vb) = at(a, p) to at(b, p)
            if (va.isFinite() && vb.isFinite() && !close(va, vb)) return Triple(p, va, vb)
        }
        return null
    }

    private fun n(v: Double) = MathEngine.format(v, 6)

    private fun compare(a: Line, b: Line, text: String): Step {
        if (a is Line.Unreadable) return Step(text, Verdict.CANT_TELL, "The line before couldn't be read as maths, so this one isn't compared with it.")
        if (b is Line.Unreadable) return Step(text, Verdict.CANT_TELL, "This line couldn't be read as maths, so it isn't checked.")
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
        val checked = steps.drop(1)
        val wrong = checked.indexOfFirst { it.verdict == Verdict.DOESNT }
        val label = when {
            wrong >= 0 -> "Working checked: line ${wrong + 2} doesn't follow"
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
            if (wrong >= 0) append("Point the learner to line ${wrong + 2} and ask what changed there; don't give the fix unless they ask for it.")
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
