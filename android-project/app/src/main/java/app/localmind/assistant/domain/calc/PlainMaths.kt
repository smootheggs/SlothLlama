package app.localmind.assistant.domain.calc

/**
 * (1.60) LaTeX in a reply, as plain text. Small models write `$\sin(x) = 0$` and `\frac{3\pi}{4}`
 * however they're asked not to, and the chat showed the dollars and backslashes as they came.
 * Only maths segments are touched — `$…$`, `$$…$$`, `\(…\)`, `\[…\]` — so prices ("$5 and $10")
 * stay as written. [forSums] writes powers as ^(…) rather than superscripts, for the calculator.
 */
object PlainMaths {

    private const val MAX_TEXT = 40_000
    private const val MAX_SEGMENT = 400

    private val SEGMENT = Regex("""\$\$(.{1,400}?)\$\$|\\\[(.{1,400}?)\\]|\\\((.{1,400}?)\\\)|\$([^$\n]{1,200}?)\$""", RegexOption.DOT_MATCHES_ALL)
    private val NUMBER_ONLY = Regex("""^[-−]?\d+(?:[.,]\d+)*$""")

    /** Whether `$…$` holds maths rather than two prices: commands, operators, or a short word with no spaces. */
    private fun isMaths(inner: String): Boolean =
        inner.any { it in "\\^_{}=<>±" } || NUMBER_ONLY.matches(inner) ||
            (inner.isNotBlank() && inner.none { it.isWhitespace() } && inner.length <= 12 && !inner.first().isDigit())

    fun text(input: String, forSums: Boolean = false): String {
        if ('$' !in input && "\\(" !in input && "\\[" !in input) return input
        // Code blocks are left exactly as written: a shell's $HOME isn't maths.
        if ("```" in input) return input.split("```").mapIndexed { i, part -> if (i % 2 == 0) text(part, forSums) else part }.joinToString("```")
        val s = input.take(MAX_TEXT)
        val out = SEGMENT.replace(s) { m ->
            val v = m.groupValues
            val (inner, display) = when {
                v[1].isNotEmpty() -> v[1] to true
                v[2].isNotEmpty() -> v[2] to true
                v[3].isNotEmpty() -> v[3] to false
                else -> v[4] to false
            }
            if (!display && v[4].isNotEmpty() && !isMaths(inner)) m.value
            else convert(inner.take(MAX_SEGMENT), forSums).trim()
        }
        return out + input.drop(MAX_TEXT)
    }

    private val SYMBOLS = linkedMapOf(
        "\\times" to "×", "\\cdot" to "·", "\\div" to "÷", "\\pm" to "±", "\\mp" to "∓", "\\approx" to "≈",
        "\\neq" to "≠", "\\ne" to "≠", "\\leq" to "≤", "\\le" to "≤", "\\geq" to "≥", "\\ge" to "≥",
        "\\rightarrow" to "→", "\\to" to "→", "\\Rightarrow" to "⇒", "\\implies" to "⇒", "\\iff" to "⇔",
        "\\infty" to "∞", "\\int" to "∫", "\\sum" to "Σ", "\\prod" to "Π", "\\partial" to "∂", "\\nabla" to "∇",
        "\\circ" to "°", "\\degree" to "°", "\\ldots" to "…", "\\cdots" to "⋯", "\\dots" to "…",
        "\\alpha" to "α", "\\beta" to "β", "\\gamma" to "γ", "\\Gamma" to "Γ", "\\delta" to "δ", "\\Delta" to "Δ",
        "\\epsilon" to "ε", "\\varepsilon" to "ε", "\\theta" to "θ", "\\lambda" to "λ", "\\mu" to "μ",
        "\\pi" to "π", "\\rho" to "ρ", "\\sigma" to "σ", "\\Sigma" to "Σ", "\\tau" to "τ", "\\phi" to "φ",
        "\\varphi" to "φ", "\\omega" to "ω", "\\Omega" to "Ω", "\\in" to "∈", "\\notin" to "∉",
        "\\%" to "%", "\\$" to "$", "\\{" to "{", "\\}" to "}", "\\," to " ", "\\;" to " ", "\\:" to " ",
        "\\!" to "", "\\quad" to "  ", "\\qquad" to "  ", "\\left" to "", "\\right" to "", "\\displaystyle" to "",
        "\\big" to "", "\\Big" to "", "\\lvert" to "|", "\\rvert" to "|", "\\mid" to "|"
    )
    private val NAMES = listOf("arcsin", "arccos", "arctan", "sinh", "cosh", "tanh", "sin", "cos", "tan", "sec", "csc", "cot", "ln", "log", "exp", "lim", "max", "min", "det")
    private val WRAPPERS = listOf("text", "mathrm", "mathbf", "mathit", "operatorname", "boxed", "textbf", "mathbb")

    private const val SUPER = "⁰¹²³⁴⁵⁶⁷⁸⁹⁺⁻⁼⁽⁾ⁿⁱ"
    private const val SUPER_FROM = "0123456789+-=()ni"

    private fun convert(src: String, forSums: Boolean): String {
        var t = src
        // Symbols first, so \frac{3\pi}{4} sees 3π; escaped braces wait, as they'd look like groups.
        for ((k, v) in SYMBOLS.entries.filter { it.key != "\\{" && it.key != "\\}" }.sortedByDescending { it.key.length }) {
            t = t.replace(Regex(Regex.escape(k) + "(?![A-Za-z])"), Regex.escapeReplacement(v))
        }
        for (n in NAMES) t = t.replace(Regex("""\\$n(?![A-Za-z])"""), n)
        // Structures, innermost out, a few rounds for nesting.
        repeat(4) {
            t = Regex("""\\[dt]?frac\s*\{([^{}]*)\}\s*\{([^{}]*)\}""").replace(t) { m -> fraction(m.groupValues[1], m.groupValues[2]) }
            t = Regex("""\\sqrt\s*\[([^\]]*)]\s*\{([^{}]*)\}""").replace(t) { m -> "(${m.groupValues[2]})^(1/${m.groupValues[1]})" }
            t = Regex("""\\sqrt\s*\{([^{}]*)\}""").replace(t) { m -> m.groupValues[1].let { if (simple(it)) "√$it" else "√($it)" } }
            for (w in WRAPPERS) t = Regex("""\\$w\s*\{([^{}]*)\}""").replace(t) { it.groupValues[1] }
            t = Regex("""\^\s*\{([^{}]*)\}""").replace(t) { m -> power(m.groupValues[1], forSums) }
            t = Regex("""_\s*\{([^{}]*)\}""").replace(t) { m -> "_" + m.groupValues[1].let { if (it.length == 1) it else "($it)" } }
        }
        t = t.replace("\\{", "(").replace("\\}", ")")
        // Single-character powers: x^2 → x²; leave the rest as written.
        if (!forSums) t = Regex("""\^([0-9n])""").replace(t) { power(it.groupValues[1], false) }
        // Anything left: drop the backslash, keep the word; drop stray braces.
        t = Regex("""\\([A-Za-z]+)""").replace(t) { it.groupValues[1] }
        return t.replace("{", "").replace("}", "").replace(Regex(" {2,}"), " ")
    }

    private fun simple(s: String) = s.trim().let { it.isNotEmpty() && it.all { c -> c.isLetterOrDigit() || c == '.' || c == 'π' } }

    private fun fraction(a: String, b: String) = (if (simple(a)) a.trim() else "(${a.trim()})") + "/" + (if (simple(b)) b.trim() else "(${b.trim()})")

    private fun power(p: String, forSums: Boolean): String {
        val q = p.trim()
        if (!forSums && q.isNotEmpty() && q.all { it in SUPER_FROM }) return q.map { SUPER[SUPER_FROM.indexOf(it)] }.joinToString("")
        return if (q.length == 1) "^$q" else "^($q)"
    }
}
