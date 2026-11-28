package app.localmind.assistant.domain.math

/**
 * Reading a formula: text → tokens → a tree. The tree is built once and then worked out as many
 * times as needed (a graph works it out hundreds of times a second).
 *
 * The text is treated as data. It's never run as code, and its length and nesting are capped,
 * so a garbled formula from a chat or the Lobster fails with a message rather than hanging.
 */

/** A formula, read. */
sealed class Node {
    /** A number as written ("0.1", "2.5E3"), kept as text so it can be worked out exactly. */
    data class Num(val text: String, val value: Double) : Node()
    /** A constant or a variable: pi, e, ans, x, a… */
    data class Name(val name: String) : Node()
    data class Neg(val x: Node) : Node()
    /** + − × ÷ ^. [implicit]: a multiplication that wasn't written (2x, 3(a+b)). */
    data class Bin(val op: Char, val a: Node, val b: Node, val implicit: Boolean = false) : Node()
    data class Percent(val x: Node) : Node()
    data class Factorial(val x: Node) : Node()
    /** x°: degrees, whatever the angle setting. */
    data class Degrees(val x: Node) : Node()
    data class Call(val name: String, val args: List<Node>) : Node()
}

/** What a line says. */
sealed class Statement {
    data class Expression(val node: Node) : Statement()
    /** f(x) = … */
    data class Define(val name: String, val params: List<String>, val body: Node) : Statement()
    /** a = 1.5, or y = … */
    data class Assign(val name: String, val node: Node) : Statement()
    /** Both sides have something to work out: for solving. */
    data class Equation(val left: Node, val right: Node) : Statement()
}

object MathSyntax {
    const val MAX_LENGTH = 2_000
    const val MAX_DEPTH = 64

    /** Functions and how many arguments each takes (min..max). */
    val FUNCTIONS: Map<String, IntRange> = buildMap {
        listOf(
            "sin", "cos", "tan", "sec", "csc", "cot", "asin", "acos", "atan", "arcsin", "arccos", "arctan",
            "sinh", "cosh", "tanh", "sqrt", "cbrt", "abs", "ln", "exp", "floor", "ceil", "round", "sign"
        ).forEach { put(it, 1..1) }
        // (1.60) log(x) is base 10; log(x, b) is base b.
        put("log", 1..2)
        // (1.61) deriv(f, x, a): the slope of f at x = a (a left out: at x's own value).
        // integral(f, x, a, b), or integral(f, a, b) in x: the area under f from a to b; ±∞ allowed.
        put("deriv", 1..3)
        put("integral", 3..4)
        listOf("mod", "gcd", "lcm", "nCr", "nPr").forEach { put(it, 2..2) }
        listOf("min", "max").forEach { put(it, 1..8) }
    }
    /** inf (∞) only means something as an integral's limit. */
    val CONSTANTS = setOf("pi", "e", "ans", "inf")

    fun read(input: String, known: Set<String> = emptySet()): Statement {
        if (input.length > MAX_LENGTH) throw MathError(MathError.Kind.TOO_LONG, "That's too long to work out (over $MAX_LENGTH characters)")
        val tokens = Lexer(input).all()
        return Parser(tokens.toMutableList(), known).statement()
    }

    /** A formula as it was read, with every bracket and multiplication shown: "1/2x" → "(1 ⁄ 2)·x". */
    fun reading(n: Node): String = print(n, 0)

    private fun prec(n: Node): Int = when (n) {
        is Node.Bin -> when (n.op) { '+', '-' -> 1; '*', '/' -> 2; else -> 4 }
        is Node.Neg -> 3
        else -> 5
    }

    private fun print(n: Node, outer: Int): String {
        val s = when (n) {
            is Node.Num -> n.text
            is Node.Name -> if (n.name == "pi") "π" else n.name
            is Node.Neg -> "−" + print(n.x, 3)
            is Node.Percent -> print(n.x, 5) + "%"
            is Node.Factorial -> print(n.x, 5) + "!"
            is Node.Degrees -> print(n.x, 5) + "°"
            is Node.Call -> when {
                // (1.61) f''(x), as written.
                n.name == "prime" && n.args.size == 2 && n.args[1] is Node.Call ->
                    (n.args[1] as Node.Call).let { c -> c.name + "'".repeat(n.args[0].let { (it as? Node.Num)?.value?.toInt() ?: 1 }) + "(" + c.args.joinToString(", ") { print(it, 0) } + ")" }
                else -> n.name + "(" + n.args.joinToString(", ") { print(it, 0) } + ")"
            }
            is Node.Bin -> {
                val p = prec(n)
                // ^ groups to the right, the others to the left.
                val (left, rp) = if (n.op == '^') p + 1 to p else p to p + 1
                // Show how an unwritten × groups: 1/2x is (1 ⁄ 2)·x.
                val lp = if (n.implicit && n.a is Node.Bin && prec(n.a) <= 2) 3 else left
                val sym = when (n.op) { '*' -> if (n.implicit) "·" else " × "; '/' -> " ⁄ "; '+' -> " + "; '-' -> " − "; else -> "^" }
                print(n.a, lp) + sym + print(n.b, rp)
            }
        }
        return if (prec(n) < outer) "($s)" else s
    }

    // --- tokens ---

    internal enum class T { NUM, NAME, OP, END }
    internal data class Tok(val t: T, val text: String, val at: Int)

    private class Lexer(val s: String) {
        var i = 0
        fun all(): List<Tok> {
            val out = mutableListOf<Tok>()
            while (true) {
                val t = next()
                out += t
                if (t.t == T.END) return out
            }
        }

        fun next(): Tok {
            while (i < s.length && s[i].isWhitespace()) i++
            if (i >= s.length) return Tok(T.END, "", i)
            val start = i
            val c = s[i]
            if (c.isDigit() || (c == '.' && i + 1 < s.length && s[i + 1].isDigit())) {
                var dot = false
                while (i < s.length && (s[i].isDigit() || s[i] == '.')) {
                    if (s[i] == '.') {
                        if (dot) throw MathError(MathError.Kind.SYNTAX, "A number has two decimal points", i)
                        dot = true
                    }
                    i++
                }
                // 2.5E3, 2.5E-3 and (1.60) 1e-6: E or e right after a number, then digits with no
                // space, is "× 10 to the". Otherwise a small e is Euler's number: 2e, 2e^2, 3e − 2.
                if (i < s.length && (s[i] == 'E' || s[i] == 'e')) {
                    var j = i + 1
                    if (j < s.length && (s[j] == '+' || s[j] == '-')) j++
                    if (j < s.length && s[j].isDigit()) {
                        while (j < s.length && s[j].isDigit()) j++
                        val text = s.substring(start, j).replace('e', 'E')
                        i = j
                        return Tok(T.NUM, text, start)
                    }
                }
                return Tok(T.NUM, s.substring(start, i), start)
            }
            if (c.isLetter() && c != 'π') {
                while (i < s.length && s[i].isLetter() && s[i] != 'π') i++
                return Tok(T.NAME, s.substring(start, i), start)
            }
            i++
            val sym = when (c) {
                '×', '·', '*' -> "*"
                '÷', '/', '⁄' -> "/"
                '−', '–', '-' -> "-"
                '+', '^', '(', ')', ',', '=', '!', '%', '|', '°' -> c.toString()
                'π' -> return Tok(T.NAME, "pi", start)
                '∞' -> return Tok(T.NAME, "inf", start)
                '\'', '′' -> "'"
                '√' -> return Tok(T.NAME, "sqrt", start)
                '∛' -> return Tok(T.NAME, "cbrt", start)
                '²' -> "²"
                '³' -> "³"
                '[' -> "("
                ']' -> ")"
                else -> throw MathError(MathError.Kind.SYNTAX, "'$c' isn't something a formula can use", start)
            }
            return Tok(T.OP, sym, start)
        }
    }

    // --- the tree ---

    private class Parser(val toks: MutableList<Tok>, var known: Set<String>) {
        var p = 0
        var depth = 0
        var absOpen = 0

        val peek: Tok get() = toks[p]
        fun isOp(s: String) = peek.t == T.OP && peek.text == s
        fun take(): Tok = toks[p++]

        fun <R> nested(block: () -> R): R {
            if (++depth > MAX_DEPTH) throw MathError(MathError.Kind.TOO_DEEP, "Too many brackets inside brackets (over $MAX_DEPTH)", peek.at)
            try { return block() } finally { depth-- }
        }

        fun statement(): Statement {
            if (peek.t == T.END) throw MathError(MathError.Kind.SYNTAX, "Nothing to work out yet", 0)
            defineHead()?.let { (name, params) ->
                known = known + name + params
                val body = expr()
                expectEnd()
                return Statement.Define(name, params, body)
            }
            val left = expr()
            if (isOp("=")) {
                take()
                val right = expr()
                expectEnd()
                return when {
                    left is Node.Name && left.name !in CONSTANTS -> Statement.Assign(left.name, right)
                    else -> Statement.Equation(left, right)
                }
            }
            expectEnd()
            return Statement.Expression(left)
        }

        /** "f(x) =" or "g(a, b) =" at the start: a function being defined. */
        fun defineHead(): Pair<String, List<String>>? {
            fun op(i: Int, s: String) = toks.getOrNull(i)?.let { it.t == T.OP && it.text == s } == true
            val head = toks.getOrNull(0) ?: return null
            if (head.t != T.NAME || head.text in FUNCTIONS || head.text in CONSTANTS || !op(1, "(")) return null
            val params = mutableListOf<String>()
            var i = 2
            while (true) {
                val t = toks.getOrNull(i) ?: return null
                if (t.t != T.NAME || t.text in CONSTANTS || t.text in FUNCTIONS || t.text in params) return null
                params += t.text
                i++
                if (op(i, ",")) { i++; continue }
                if (op(i, ")") && op(i + 1, "=")) break
                return null
            }
            if (params.size > 8) return null
            p = i + 2
            return head.text to params
        }

        fun expectEnd() {
            if (peek.t == T.END) return
            if (isOp(")")) throw MathError(MathError.Kind.SYNTAX, "There's a ) without its (", peek.at)
            if (peek.t == T.NUM) throw MathError(MathError.Kind.SYNTAX, "Two numbers in a row: put × or + between them", peek.at)
            throw MathError(MathError.Kind.SYNTAX, "Didn't expect '${peek.text}' here", peek.at)
        }

        fun expr(): Node = nested {
            var v = term()
            while (isOp("+") || isOp("-")) {
                val op = take().text[0]
                v = Node.Bin(op, v, term())
            }
            v
        }

        /** Can the next token start a multiplication nobody wrote? (2x, 3(a+b), 2|x|; not 2 3.) */
        fun startsImplicit(): Boolean = when {
            peek.t == T.NAME -> true
            isOp("(") -> true
            isOp("|") -> absOpen == 0
            else -> false
        }

        fun term(): Node {
            var v = unary()
            while (true) {
                v = when {
                    isOp("*") -> { take(); Node.Bin('*', v, unary()) }
                    isOp("/") -> { take(); Node.Bin('/', v, unary()) }
                    startsImplicit() -> Node.Bin('*', v, power(), implicit = true)
                    else -> return v
                }
            }
        }

        // −2² is −(2²) = −4: the minus binds looser than the power.
        fun unary(): Node = when {
            isOp("-") -> { take(); Node.Neg(nested { unary() }) }
            isOp("+") -> { take(); nested { unary() } }
            else -> power()
        }

        fun power(): Node {
            val base = postfix(atom())
            return when {
                // 2^3^2 = 2^9: powers group to the right; 2^−1 works.
                isOp("^") -> { take(); Node.Bin('^', base, nested { unary() }) }
                else -> base
            }
        }

        fun postfix(start: Node): Node {
            var v = start
            while (true) {
                v = when {
                    isOp("!") -> { take(); Node.Factorial(v) }
                    isOp("%") -> { take(); Node.Percent(v) }
                    isOp("°") -> { take(); Node.Degrees(v) }
                    isOp("²") -> { take(); Node.Bin('^', v, Node.Num("2", 2.0)) }
                    isOp("³") -> { take(); Node.Bin('^', v, Node.Num("3", 3.0)) }
                    else -> return v
                }
            }
        }

        fun atom(): Node {
            val t = peek
            return when {
                t.t == T.NUM -> { take(); Node.Num(t.text, t.text.toDoubleOrNull() ?: throw MathError(MathError.Kind.SYNTAX, "Can't read the number ${t.text}", t.at)) }
                isOp("(") -> {
                    take()
                    val v = expr()
                    if (!isOp(")")) throw MathError(MathError.Kind.UNCLOSED, "One bracket isn't closed yet", t.at)
                    take()
                    v
                }
                isOp("|") -> {
                    take()
                    absOpen++
                    val v = try { expr() } finally { absOpen-- }
                    if (!isOp("|")) throw MathError(MathError.Kind.UNCLOSED, "The | around an absolute value isn't closed", t.at)
                    take()
                    Node.Call("abs", listOf(v))
                }
                t.t == T.NAME -> name()
                t.t == T.END -> throw MathError(MathError.Kind.SYNTAX, "Something's missing at the end", t.at)
                else -> throw MathError(MathError.Kind.SYNTAX, "Didn't expect '${t.text}' here", t.at)
            }
        }

        /**
         * A run of letters is split into known names, longest first, and single-letter variables:
         * "xy" → x·y, "pix" → π·x, "sinx" → sin x. The parts go back as separate tokens.
         */
        fun name(): Node {
            val t = peek
            val parts = split(t.text)
            if (parts.size > 1) {
                var at = t.at
                toks.removeAt(p)
                toks.addAll(p, parts.map { part -> Tok(T.NAME, part, at).also { at += part.length } })
            }
            val n = take()
            // (1.61) f'(x), f''(x): the slope of a function, by number.
            var primes = 0
            while (isOp("'")) { take(); primes++ }
            if (primes > 0) {
                val isFunction = FUNCTIONS[n.text]?.first == 1 || (n.text in known && n.text !in CONSTANTS)
                if (!isFunction || !isOp("(")) throw MathError(MathError.Kind.SYNTAX, "' means a slope: write f'(x) for a function f", n.at)
                if (primes > 3) throw MathError(MathError.Kind.SYNTAX, "Up to three marks: f'''(x)", n.at)
                val inner = call(n.text, n.at)
                if (inner !is Node.Call || inner.args.size != 1) throw MathError(MathError.Kind.ARGUMENTS, "f'(x) works for a function of one number", n.at)
                return Node.Call("prime", listOf(Node.Num("$primes", primes.toDouble()), inner))
            }
            return when {
                n.text in FUNCTIONS -> call(n.text, n.at)
                n.text in known && n.text !in CONSTANTS && isOp("(") -> call(n.text, n.at)
                else -> Node.Name(n.text)
            }
        }

        fun split(run: String): List<String> {
            val names = FUNCTIONS.keys + CONSTANTS + known
            val out = mutableListOf<String>()
            var i = 0
            while (i < run.length) {
                val best = names.filter { run.startsWith(it, i) }.maxByOrNull { it.length }
                if (best != null) { out += best; i += best.length } else { out += run[i].toString(); i++ }
            }
            return out
        }

        /** f(x, y), or a function written without brackets: sin 2x = sin(2x), sin²x = (sin x)². */
        fun call(name: String, at: Int): Node {
            var square: Node? = null
            if (isOp("²")) { take(); square = Node.Num("2", 2.0) }
            val args: List<Node> = if (isOp("(")) {
                take()
                val list = mutableListOf<Node>()
                if (!isOp(")")) {
                    list += expr()
                    while (isOp(",")) { take(); list += expr() }
                }
                if (!isOp(")")) throw MathError(MathError.Kind.UNCLOSED, "The bracket after $name isn't closed", at)
                take()
                list
            } else {
                if (peek.t == T.END || (peek.t == T.OP && peek.text !in setOf("-", "|"))) {
                    throw MathError(MathError.Kind.SYNTAX, "$name needs something to work on", at)
                }
                listOf(nested { tight() })
            }
            val range = FUNCTIONS[name]
            if (range != null && args.size !in range) {
                val want = if (range.first == range.last) "${range.first}" else "${range.first} to ${range.last}"
                throw MathError(MathError.Kind.ARGUMENTS, "$name takes $want ${if (range.last == 1) "number" else "numbers"}", at)
            }
            val node = Node.Call(name, args)
            return if (square != null) Node.Bin('^', node, square) else node
        }

        /** What a function takes without brackets: numbers and letters multiplied, up to the next + − or function. */
        fun tight(): Node {
            if (isOp("-")) { take(); return Node.Neg(tight()) }
            var v = power()
            while ((peek.t == T.NAME && split(peek.text).first() !in FUNCTIONS) || isOp("(")) {
                v = Node.Bin('*', v, power(), implicit = true)
            }
            return v
        }
    }
}
