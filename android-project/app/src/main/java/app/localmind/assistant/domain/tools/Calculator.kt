package app.localmind.assistant.domain.tools

import app.localmind.assistant.domain.math.AngleUnit
import app.localmind.assistant.domain.math.MathContext
import app.localmind.assistant.domain.math.MathEngine
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10

/**
 * Exact arithmetic for the assistant, so sums are computed rather than guessed: + − × ÷ ^,
 * brackets, percentages, n!, square/cube roots, logs and trigonometry (in degrees), π and e.
 * [find] picks the calculation out of a message ("what's 18% of 2,450?", "12 times 7.5").
 */
object Calculator {

    /** [exact]: worked out as an exact fraction, not to a number of digits (1.55). */
    class Result(val expression: String, val value: Double, val exact: Boolean = false) {
        val formatted: String get() = format(value)
    }

    /** The calculation in [message], or null if there's none worth doing. */
    fun find(message: String): Result? {
        val text = normalize(message)
        percentOf(text)?.let { return it }
        val cue = MATH_CUE.containsMatchIn(message)
        return CANDIDATE.findAll(text)
            .map { it.value.trim().trimEnd('=', '?', ' ') }
            .filter { looksLikeMath(it, cue) }
            .sortedByDescending { it.length }
            .firstNotNullOfOrNull { expr ->
                runCatching { MathEngine.evaluate(expr, DEGREES).let { Result(pretty(expr), it.value, it.exact) } }.getOrNull()?.takeIf { it.value.isFinite() }
            }
    }

    /**
     * Evaluates [expression], angles in degrees; throws on anything it can't read or work out.
     * (1.55) The app's number engine does the work, so a chat and the calculator always agree:
     * −2² is −4, 100 + 15% is 115, and 0.1 + 0.2 is exactly 0.3.
     */
    fun evaluate(expression: String): Double = MathEngine.evaluate(expression, DEGREES).value

    private val DEGREES = MathContext(angle = AngleUnit.DEGREES)

    fun format(value: Double): String {
        if (value == floor(value) && abs(value) < 1e15) return "%,d".format(Locale.US, value.toLong())
        val abs = abs(value)
        if (abs >= 1e15 || abs < 1e-6) return "%.6g".format(Locale.US, value)
        // Up to 10 significant digits, without trailing zeros.
        val decimals = (9 - floor(log10(abs)).toInt()).coerceIn(0, 12)
        val s = "%,.${decimals}f".format(Locale.US, value)
        return if (s.contains('.')) s.trimEnd('0').trimEnd('.') else s
    }

    // --- reading the message ---

    private val MATH_CUE = Regex(
        "(?i)\\b(calculate|calc|compute|what(?:'s| is)|how much is|solve|equals?|plus|minus|times|divided|multiplied|squared|cubed|root|percent)\\b|="
    )

    /** Runs of calculator characters (digits, operators, brackets, function names). */
    private val CANDIDATE = Regex(
        "(?:(?:\\d+(?:\\.\\d+)?|(?<![a-z])(?:sqrt|cbrt|abs|ln|log|sin|cos|tan|round|pi)(?![a-z])|π|(?<![a-z])e(?![a-z])|[-+*/^%!()])\\s*)+"
    )

    private val PERCENT_OF = Regex("(\\d+(?:\\.\\d+)?)\\s*%\\s*of\\s*(\\d+(?:\\.\\d+)?)")

    private fun percentOf(text: String): Result? {
        val m = PERCENT_OF.find(text) ?: return null
        val p = m.groupValues[1].toDouble()
        val of = m.groupValues[2].toDouble()
        return Result("${format(p)}% of ${format(of)}", p / 100 * of, exact = true)
    }

    private fun looksLikeMath(expr: String, cue: Boolean): Boolean {
        val numbers = Regex("\\d+(?:\\.\\d+)?").findAll(expr).count()
        val hasFunction = Regex("sqrt|cbrt|abs|ln|log|sin|cos|tan").containsMatchIn(expr)
        val strongOp = Regex("[+*^%!]").containsMatchIn(expr)
        val weakOp = Regex("\\d\\s*[-/]\\s*[\\d(]").containsMatchIn(expr)
        // Letters left over mean words, not a formula ("e" and "pi" are fine).
        if (Regex("[a-z]").containsMatchIn(expr.replace(Regex("sqrt|cbrt|abs|ln|log|sin|cos|tan|round|pi|\\be\\b"), ""))) return false
        if (DATE_LIKE.matches(expr.trim())) return false
        return when {
            hasFunction && numbers >= 1 -> true
            numbers < 2 -> expr.contains('!') && numbers == 1 && cue
            strongOp -> true
            // "5-10" or "24/7" alone are ranges and times; with spaces or a cue word they're sums.
            weakOp -> cue || Regex("\\d\\s+[-/]\\s+[\\d(]").containsMatchIn(expr)
            else -> false
        }
    }

    private val DATE_LIKE = Regex("\\d{4}-\\d{1,2}-\\d{1,2}|\\d{1,2}/\\d{1,2}/\\d{2,4}|\\d{1,2}-\\d{1,2}-\\d{2,4}")

    /** Lower-case, words to symbols, "1,250.5" → "1250.5", × ÷ − → * / -. */
    private fun normalize(message: String): String {
        var t = message.lowercase()
            .replace('×', '*').replace('÷', '/').replace('−', '-').replace('–', '-').replace('·', '*')
            .replace(Regex("(?<=\\d),(?=\\d{3}\\b)"), "")
        WORDS.forEach { (pattern, symbol) -> t = t.replace(pattern, symbol) }
        // "3 x 4" (a letter x between numbers) is multiplication.
        t = t.replace(Regex("(?<=\\d)\\s*x\\s*(?=\\d)"), "*")
        return t
    }

    private val WORDS = listOf(
        Regex("\\bsquare root of\\s+") to "sqrt ",
        Regex("\\bcube root of\\s+") to "cbrt ",
        Regex("\\s+to the power of\\s+") to "^",
        Regex("\\s+multiplied by\\s+") to "*",
        Regex("\\s+divided by\\s+") to "/",
        Regex("\\s+over\\s+(?=\\d)") to "/",
        Regex("\\s+times\\s+") to "*",
        Regex("\\s+plus\\s+") to "+",
        Regex("\\s+minus\\s+") to "-",
        Regex("\\s+squared\\b") to "^2",
        Regex("\\s+cubed\\b") to "^3",
        Regex("(?<=\\d)\\s*percent\\b") to "%",
        Regex("\\bsqrt\\s+(\\d+(?:\\.\\d+)?)") to "sqrt($1)",
        Regex("\\bcbrt\\s+(\\d+(?:\\.\\d+)?)") to "cbrt($1)"
    )

    private fun pretty(expr: String): String =
        expr.replace("*", " × ").replace("/", " ÷ ").replace("+", " + ")
            .replace(Regex("(?<=[\\d)])-"), " − ")
            .replace(Regex("\\s+"), " ").trim()
}
