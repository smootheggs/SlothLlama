package app.localmind.assistant.domain.econ

import app.localmind.assistant.domain.math.Evaluator
import app.localmind.assistant.domain.math.MathContext
import app.localmind.assistant.domain.math.MathError
import app.localmind.assistant.domain.math.MathSyntax
import app.localmind.assistant.domain.math.Node
import app.localmind.assistant.domain.math.Statement

/**
 * (1.62) A model written as R and statsmodels write it: `ret ~ mkt + log(size) + C(region)`.
 * Terms are formulas in the columns (worked out by the calculator's engine, row by row), with
 * C(name) for groups (one 0/1 column per level but the first), a:b for a product, a*b for
 * a + b + a:b, I(…) for a formula with + inside, lag(x, k) and diff(x) for time series, and
 * − 1 (or + 0) for no intercept. Rows with a value missing anywhere in the model are left out,
 * and counted.
 */
data class Design(
    val yName: String,
    val y: DoubleArray,
    /** The regressors as columns, the intercept first when there is one. */
    val x: List<DoubleArray>,
    val names: List<String>,
    val intercept: Boolean,
    /** Which data rows were used, in order (for residual plots and time order). */
    val rows: IntArray,
    val dropped: Int,
    val formula: String
) {
    val n: Int get() = y.size
    val k: Int get() = x.size
}

object Formula {

    const val MAX_LENGTH = 600
    const val MAX_TERMS = 40

    /**
     * [filter]: which rows to use, as Stata's `if` and EViews' `smpl`: "year >= 1950 & region == "West"".
     * [present]: rows that must also hold (a row with no cluster, say), left out like a missing value.
     */
    fun design(data: Dataset, formula: String, filter: String? = null, present: BooleanArray? = null): Design {
        val use = filter?.takeIf { it.isNotBlank() }?.let { condition(data, it) }
        if (formula.length > MAX_LENGTH) throw DataError("That model is too long (over $MAX_LENGTH characters)")
        var depth = 0
        for (c in formula) { if (c == '(') depth++ else if (c == ')') depth--; if (depth < 0) break }
        if (depth != 0) throw DataError("A bracket in the model isn't closed")
        val parts = formula.split("~")
        if (parts.size != 2) throw DataError("Write the model as y ~ x1 + x2: what's explained, a ~, then what explains it")
        var working = data
        val (lhs, lhsData) = derived(parts[0].trim(), working).also { working = it.second }
        val (rhs, rhsData) = derived(parts[1].trim(), working).also { working = it.second }
        if (lhs.isEmpty()) throw DataError("Put what's explained before the ~")
        val y = values(lhs, rhsData, "the left side")
        var intercept = true
        val terms = mutableListOf<String>()
        for ((sign, term) in split(rhs)) {
            when {
                term == "1" -> if (sign < 0) intercept = false
                term == "0" -> intercept = false
                sign < 0 -> throw DataError("Only − 1 (no intercept) can be taken away; leave $term out instead")
                else -> terms += expand(term)
            }
        }
        val columns = mutableListOf<Pair<String, DoubleArray>>()
        if (intercept) columns += "Intercept" to DoubleArray(data.rows) { 1.0 }
        for (t in terms.distinct()) columns += term(t, rhsData)
        if (columns.isEmpty()) throw DataError("The model needs something on the right of the ~")
        if (columns.size > MAX_TERMS) throw DataError("Up to $MAX_TERMS columns in a model (this makes ${columns.size})")
        // A column with no value in any row is a formula that can't be worked out here.
        if (y.none { it.isFinite() }) throw DataError("${parts[0].trim()} can't be worked out for any row")
        columns.firstOrNull { (_, c) -> c.none { it.isFinite() } }?.let { (name, _) -> throw DataError("$name can't be worked out for any row (a log of 0, a division by 0, a root of a negative…)") }
        // Listwise: a row with anything missing is left out.
        val keep = (0 until data.rows).filter { i -> (use == null || use[i]) && (present == null || present[i]) && y[i].isFinite() && columns.all { it.second[i].isFinite() } }
        if (keep.size <= columns.size) throw DataError("Only ${keep.size} complete rows for ${columns.size} coefficients: a model needs more rows than coefficients")
        val rows = keep.toIntArray()
        return Design(
            yName = parts[0].trim(),
            y = DoubleArray(rows.size) { y[rows[it]] },
            x = columns.map { (_, c) -> DoubleArray(rows.size) { c[rows[it]] } },
            names = columns.map { it.first },
            intercept = intercept,
            rows = rows,
            dropped = data.rows - rows.size,
            formula = formula.trim()
        )
    }

    // --- (1.62) choosing rows, and making new columns ---

    private val COMPARE = Regex("""(<=|>=|==|!=|<>|<|>|=)""")

    /**
     * Which rows a condition holds for: comparisons (<, <=, >, >=, ==, !=) of formulas or of a
     * text column with a quoted value, joined by & (and) and | (or), & first. A row where a side
     * is missing is left out, as Stata does for comparisons with missing (but without its trap
     * of missing counting as larger than every number).
     */
    fun condition(data: Dataset, text: String): BooleanArray {
        if (text.length > MAX_LENGTH) throw DataError("That condition is too long")
        val any = text.split(Regex("""\s*(?:\||\bor\b)\s*""", RegexOption.IGNORE_CASE)).map { it.trim() }.filter { it.isNotEmpty() }
        if (any.isEmpty()) throw DataError("Write which rows to use, like year >= 1950")
        val out = BooleanArray(data.rows)
        for (alternative in any) {
            val all = alternative.split(Regex("""\s*(?:&|\band\b)\s*""", RegexOption.IGNORE_CASE)).map { it.trim() }.filter { it.isNotEmpty() }
            val hold = BooleanArray(data.rows) { true }
            for (c in all) {
                val r = comparison(data, c)
                for (i in hold.indices) hold[i] = hold[i] && r[i]
            }
            for (i in out.indices) out[i] = out[i] || hold[i]
        }
        return out
    }

    private fun comparison(data: Dataset, text: String): BooleanArray {
        val m = COMPARE.find(text) ?: throw DataError("A condition compares two things, like year >= 1950: $text")
        val op = m.value
        val left = text.substring(0, m.range.first).trim()
        val right = text.substring(m.range.last + 1).trim()
        if (left.isEmpty() || right.isEmpty()) throw DataError("Something's missing in $text")
        val textColumn = data.column(left)?.takeIf { !it.isNumber }
        val quoted = Regex("""^["'](.*)["']$""").find(right)?.groupValues?.get(1)
        if (textColumn != null || quoted != null) {
            val col = textColumn ?: throw DataError("$left is numbers: compare it with a number, not text")
            val value = quoted ?: right
            if (op !in setOf("==", "=", "!=", "<>")) throw DataError("Text can only be compared with == or !=")
            return BooleanArray(data.rows) { i -> val t = col.text!![i]; t.isNotEmpty() && ((t == value) == (op == "==" || op == "=")) }
        }
        val (l, dl) = derived(left, data)
        val (r, dr) = derived(right, dl)
        val a = values(l, dr, left)
        val b = values(r, dr, right)
        return BooleanArray(data.rows) { i ->
            val (x, y) = a[i] to b[i]
            if (x.isNaN() || y.isNaN()) false else when (op) {
                "<" -> x < y; "<=" -> x <= y; ">" -> x > y; ">=" -> x >= y
                "==", "=" -> x == y
                else -> x != y
            }
        }
    }

    private val NEW = Regex("""^\s*([A-Za-z][A-Za-z0-9_]{0,39})\s*=(?!=)\s*(.+)$""")

    /**
     * A new column from a formula, as Stata's generate, EViews' genr and R's mutate:
     * "lnp = log(price)", "ret = diff(lnp)", "lag2 = lag(x, 2)". A name that's taken is replaced
     * (Stata's replace).
     */
    fun generate(data: Dataset, text: String): Pair<Dataset, String> {
        val m = NEW.find(text) ?: throw DataError("Write a new column as name = formula, like lnp = log(price)")
        val name = m.groupValues[1]
        val (expr, d) = derived(m.groupValues[2].trim(), data)
        val v = values(expr, d, m.groupValues[2].trim())
        if (v.none { it.isFinite() }) throw DataError("${m.groupValues[2].trim()} can't be worked out for any row")
        val replaced = data.column(name) != null
        if (replaced && data.column(name)?.isNumber == false) throw DataError("$name is a text column: pick another name")
        if (!replaced && data.columns.size >= EconData.MAX_COLUMNS) throw DataError("Up to ${EconData.MAX_COLUMNS} columns")
        val col = Column(name, v, null)
        val cols = if (replaced) data.columns.map { if (it.name == name) col else it } else data.columns + col
        val missing = v.count { it.isNaN() }
        return data.copy(columns = cols) to (if (replaced) "Replaced $name" else "Added $name") + if (missing > 0) " ($missing missing)" else ""
    }

    /** "a + b - 1" as signed terms, split at + and − outside brackets. */
    private fun split(s: String): List<Pair<Int, String>> {
        val out = mutableListOf<Pair<Int, String>>()
        var depth = 0
        var sign = 1
        val cur = StringBuilder()
        fun flush() { val t = cur.toString().trim(); if (t.isNotEmpty()) out += sign to t; cur.setLength(0) }
        for (c in s) {
            when {
                c == '(' -> { depth++; cur.append(c) }
                c == ')' -> { depth--; cur.append(c) }
                depth == 0 && (c == '+' || c == '-' || c == '−') -> { flush(); sign = if (c == '+') 1 else -1 }
                else -> cur.append(c)
            }
        }
        flush()
        return out
    }

    /** a*b → a, b, a:b (and a*b*c → all products). */
    private fun expand(term: String): List<String> {
        val factors = topLevel(term, '*')
        if (factors.size == 1) return listOf(term)
        val out = mutableListOf<String>()
        for (mask in 1 until (1 shl factors.size)) {
            out += factors.indices.filter { mask and (1 shl it) != 0 }.joinToString(":") { factors[it] }
        }
        return out.sortedBy { it.count { c -> c == ':' } }
    }

    private fun topLevel(s: String, sep: Char): List<String> {
        val out = mutableListOf<String>()
        var depth = 0
        val cur = StringBuilder()
        for (c in s) {
            when {
                c == '(' -> { depth++; cur.append(c) }
                c == ')' -> { depth--; cur.append(c) }
                depth == 0 && c == sep -> { out += cur.toString().trim(); cur.setLength(0) }
                else -> cur.append(c)
            }
        }
        out += cur.toString().trim()
        return out.filter { it.isNotEmpty() }
    }

    /** A term's columns: one for a formula, one per level but the first for a group, products for a:b. */
    private fun term(term: String, data: Dataset): List<Pair<String, DoubleArray>> {
        val parts = topLevel(term, ':')
        val pieces = parts.map { piece(it, data) }
        return pieces.reduce { acc, next ->
            acc.flatMap { (an, av) -> next.map { (bn, bv) -> "$an:$bn" to DoubleArray(av.size) { av[it] * bv[it] } } }
        }
    }

    private val GROUP = Regex("""^C\((\w+)\)$""")
    private val AS_IS = Regex("""^I\((.*)\)$""")

    private fun piece(text: String, data: Dataset): List<Pair<String, DoubleArray>> {
        GROUP.find(text)?.let { m ->
            val name = m.groupValues[1]
            val col = data.column(name) ?: throw DataError("There's no column called $name")
            val labels = col.text ?: col.numbers!!.map { if (it.isNaN()) "" else app.localmind.assistant.domain.math.MathEngine.format(it, 10) }
            val levels = labels.filter { it.isNotEmpty() }.distinct()
            if (levels.size < 2) throw DataError("$name has only one group, so it can't explain anything")
            if (levels.size > EconData.MAX_LEVELS) throw DataError("$name has ${levels.size} groups; up to ${EconData.MAX_LEVELS}")
            // The first level is the base the others are compared with.
            return levels.drop(1).map { level ->
                "$name: $level" to DoubleArray(labels.size) { i -> if (labels[i].isEmpty()) Double.NaN else if (labels[i] == level) 1.0 else 0.0 }
            }
        }
        val inner = AS_IS.find(text)?.groupValues?.get(1) ?: text
        return listOf(text to values(inner, data, text))
    }

    /** A formula in the columns, worked out row by row; a value it can't take is missing. */
    fun values(expr: String, data: Dataset, what: String): DoubleArray {
        val numbers = data.columns.filter { it.isNumber }
        // A word that's neither a column nor a function is a typo, not letters multiplied.
        val known = data.columns.map { it.name }.toSet() + MathSyntax.FUNCTIONS.keys + MathSyntax.CONSTANTS + "pi" + "log10"
        Regex("""(?<![A-Za-z0-9_])[A-Za-z_][A-Za-z0-9_]*""").findAll(expr).map { it.value }.firstOrNull { it !in known }?.let {
            throw DataError("There's no column called $it")
        }
        // Column names can hold digits and _ (x1, log_ret), which the engine reads as products,
        // so each becomes a letters-only stand-in first, longest names first.
        val alias = numbers.sortedByDescending { it.name.length }.mapIndexed { i, c -> c.name to stand(i) }.toMap()
        var t = expr
        for ((name, a) in alias) t = t.replace(Regex("""(?<![A-Za-z0-9_])${Regex.escape(name)}(?![A-Za-z0-9_])"""), a)
        data.columns.filter { !it.isNumber }.forEach { c ->
            if (Regex("""(?<![A-Za-z0-9_])${Regex.escape(c.name)}(?![A-Za-z0-9_])""").containsMatchIn(t)) {
                throw DataError("${c.name} is text: use C(${c.name}) to compare its groups")
            }
        }
        t = naturalLogs(t)
        val node: Node = try {
            (MathSyntax.read(t, alias.values.toSet()) as? Statement.Expression)?.node
                ?: throw DataError("$what isn't a formula: ${expr.trim()}")
        } catch (e: MathError) {
            throw DataError("Can't read $what: ${e.message}")
        }
        val byAlias = numbers.associate { alias.getValue(it.name) to it.numbers!! }
        val used = names(node)
        val unknown = used - byAlias.keys
        if (unknown.isNotEmpty()) throw DataError("There's no column called ${unknown.first()}")
        val n = data.rows
        // A plain column is copied as it is.
        if (node is Node.Name) return byAlias.getValue(node.name).copyOf()
        val ctx = MathContext()
        val out = DoubleArray(n)
        val row = HashMap<String, Double>(used.size * 2)
        for (i in 0 until n) {
            var missing = false
            for (u in used) { val v = byAlias.getValue(u)[i]; if (v.isNaN()) missing = true; row[u] = v }
            out[i] = if (missing) Double.NaN
            else try { Evaluator(ctx.copy(values = row), strict = false).eval(node) } catch (e: MathError) { Double.NaN }
            if (!out[i].isFinite()) out[i] = Double.NaN
        }
        return out
    }

    /**
     * In a model, log is the natural log, as in R, statsmodels and Stata (the calculator's log is
     * base 10). log10(x) and log(x, b) keep their bases.
     */
    fun naturalLogs(text: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < text.length) {
            val atWord = i == 0 || !(text[i - 1].isLetterOrDigit() || text[i - 1] == '_')
            when {
                atWord && text.startsWith("log10(", i) -> { out.append("log("); i += 6 }
                atWord && text.startsWith("log(", i) -> {
                    // One argument: ln. Two (a base): left as log.
                    var depth = 0
                    var comma = false
                    var j = i + 3
                    while (j < text.length) {
                        when (text[j]) { '(' -> depth++; ')' -> { depth--; if (depth == 0) break }; ',' -> if (depth == 1) comma = true }
                        j++
                    }
                    out.append(if (comma) "log(" else "ln(")
                    i += 4
                }
                else -> { out.append(text[i]); i++ }
            }
        }
        return out.toString()
    }

    /** The names a formula uses, constants (π, e) aside. */
    private fun names(n: Node): Set<String> = when (n) {
        is Node.Name -> if (n.name in MathSyntax.CONSTANTS) emptySet() else setOf(n.name)
        is Node.Neg -> names(n.x)
        is Node.Bin -> names(n.a) + names(n.b)
        is Node.Percent -> names(n.x)
        is Node.Factorial -> names(n.x)
        is Node.Degrees -> names(n.x)
        is Node.Call -> n.args.flatMap { names(it) }.toSet()
        is Node.Num -> emptySet()
    }

    /** A letters-only name the engine can't confuse with a function: qqaa, qqab, … */
    private fun stand(i: Int) = "qq" + ('a' + i / 26) + ('a' + i % 26)

    private val LAG = Regex("""lag\(\s*([A-Za-z]\w*)\s*(?:,\s*(\d{1,3})\s*)?\)""")
    private val DIFF = Regex("""diff\(\s*([A-Za-z]\w*)\s*\)""")

    /** lag(x, k) and diff(x) as new columns, since they look at other rows. */
    internal fun derived(text: String, data: Dataset): Pair<String, Dataset> {
        var t = text
        var d = data
        fun add(name: String, values: DoubleArray) { if (d.column(name) == null) d = d.copy(columns = d.columns + Column(name, values, null)) }
        t = LAG.replace(t) { m ->
            val src = d.column(m.groupValues[1])?.numbers ?: throw DataError("lag needs a column of numbers: ${m.groupValues[1]}")
            val k = m.groupValues[2].ifEmpty { "1" }.toInt()
            if (k < 1 || k >= src.size) throw DataError("lag's step must be from 1 to ${src.size - 1}")
            val name = "${m.groupValues[1]}_lag$k"
            add(name, DoubleArray(src.size) { i -> if (i - k >= 0) src[i - k] else Double.NaN })
            name
        }
        t = DIFF.replace(t) { m ->
            val src = d.column(m.groupValues[1])?.numbers ?: throw DataError("diff needs a column of numbers: ${m.groupValues[1]}")
            val name = "${m.groupValues[1]}_diff"
            add(name, DoubleArray(src.size) { i -> if (i >= 1) src[i] - src[i - 1] else Double.NaN })
            name
        }
        return t to d
    }
}
