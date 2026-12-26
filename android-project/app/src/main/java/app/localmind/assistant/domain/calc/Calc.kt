package app.localmind.assistant.domain.calc

import app.localmind.assistant.domain.math.AngleUnit
import app.localmind.assistant.domain.math.MathContext
import app.localmind.assistant.domain.math.MathEngine
import app.localmind.assistant.domain.math.MathError
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * (1.56) The calculator: what's typed, how each key changes it, and what's kept. Plain rules with
 * no Android in them, so they can be checked off the tablet; the sums themselves go to the number
 * engine ([MathEngine]).
 */
enum class CalcMode(val label: String) { SIMPLE("Simple"), SCIENTIFIC("Scientific"), GRAPHING("Graphing") }

/** A sum worked out, as kept in the history. */
@Serializable
data class CalcLine(
    val input: String,
    val text: String,
    val decimal: String,
    val exact: Boolean,
    val value: Double,
    val at: Long
)

/** What's kept on the tablet (calc/calc.json): the mode, degrees or radians, and the history. */
@Serializable
data class CalcSaved(
    val v: Int = 1,
    /** Null until chosen: then the phone opens in Simple and a tablet in Graphing (1.57; Scientific in 1.56). */
    val mode: CalcMode? = null,
    val degrees: Boolean = false,
    val history: List<CalcLine> = emptyList(),
    /** (1.57) The curves, their sliders and the view. */
    val graph: GraphSaved = GraphSaved()
)

/**
 * The sum being typed, as pieces, so ⌫ takes "sin(" away whole. [fresh]: an answer was just
 * worked out; a number starts a new sum, an operation carries on from the answer.
 */
data class CalcEntry(val pieces: List<String> = emptyList(), val fresh: Boolean = false) {
    val text: String get() = pieces.joinToString("")
    val isEmpty: Boolean get() = pieces.isEmpty()
}

object Calc {
    /**
     * (2.44.2) A keypad key's height: what [fits] in the room given (in dp), no taller than
     * [most], no shorter than [least] (below that the keypad scrolls instead).
     */
    fun keyHeight(fits: Float, most: Float, least: Float): Float = fits.coerceAtMost(most).coerceAtLeast(least)

    const val MAX_HISTORY = 100
    /** Under the engine's own 2,000: a typed sum this long is a stuck key, not a sum. */
    const val MAX_PIECES = 400

    private val JSON = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    fun encode(s: CalcSaved): String = JSON.encodeToString(CalcSaved.serializer(), s)
    fun decode(text: String): CalcSaved = JSON.decodeFromString(CalcSaved.serializer(), text)

    private val BINARY = setOf("+", "−", "×", "÷", "^")
    private val POSTFIX = setOf("%", "!", "²")
    private fun isNumberPiece(p: String) = p.isNotEmpty() && p.all { it.isDigit() || it == '.' }

    /**
     * What [key] does to [entry]. [answer] is the last answer as a piece to carry on from: its exact
     * form when it has one ("0.3", "(11⁄12)"), else "ans".
     */
    fun press(entry: CalcEntry, key: String, answer: String?): CalcEntry {
        val pieces = entry.pieces
        val carryOn = entry.fresh && answer != null
        return when {
            key == "C" -> CalcEntry()
            key == "⌫" -> if (entry.fresh) CalcEntry() else CalcEntry(pieces.dropLast(1))
            key == "±" -> CalcEntry(negate(if (carryOn) listOf(answer!!) else pieces))
            pieces.size >= MAX_PIECES -> entry
            key in BINARY -> {
                val base = when {
                    carryOn -> listOf(answer!!)
                    // A second operation replaces the first (5 + × → 5 ×), except a minus: 5 × −3.
                    pieces.lastOrNull() in BINARY && key != "−" -> pieces.dropLast(1)
                    // Nothing to work on yet: only a minus can start a sum.
                    pieces.isEmpty() && key != "−" -> return entry
                    else -> pieces
                }
                CalcEntry(base + key)
            }
            key in POSTFIX -> {
                val base = if (carryOn) listOf(answer!!) else pieces
                if (base.isEmpty() || base.last() in BINARY || base.last().endsWith("(")) entry else CalcEntry(base + key)
            }
            key == "." -> {
                val base = if (entry.fresh) emptyList() else pieces
                // One point to a number.
                val number = base.takeLastWhile(::isNumberPiece).joinToString("")
                if ('.' in number) entry.copy(fresh = false) else CalcEntry(base + if (number.isEmpty()) "0." else ".")
            }
            else -> CalcEntry((if (entry.fresh) emptyList() else pieces) + key)
        }
    }

    /** ±: puts (− before the number being typed, or takes it away again. */
    private fun negate(pieces: List<String>): List<String> {
        if (pieces.isEmpty()) return listOf("(−")
        var start = pieces.size
        while (start > 0 && (isNumberPiece(pieces[start - 1]) || pieces[start - 1].startsWith("(") && pieces[start - 1].endsWith(")") || pieces[start - 1] in setOf("π", "e", "ans"))) start--
        if (start == pieces.size) return pieces + "(−"
        return if (start > 0 && pieces[start - 1] == "(−") pieces.subList(0, start - 1) + pieces.subList(start, pieces.size)
        else pieces.subList(0, start) + "(−" + pieces.subList(start, pieces.size)
    }

    /** Closes any brackets left open, as a pocket calculator does: 2 × (3 + 4 works out as 2 × (3 + 4). */
    fun closed(text: String): String {
        val open = text.count { it == '(' } - text.count { it == ')' }
        return if (open > 0) text + ")".repeat(open) else text
    }

    fun context(saved: CalcSaved, ans: Double?): MathContext = MathContext(
        angle = if (saved.degrees) AngleUnit.DEGREES else AngleUnit.RADIANS,
        values = ans?.let { mapOf("ans" to it) } ?: emptyMap()
    )

    /** The answer so far, shown greyed under the sum while typing; null when there's nothing to add. */
    fun preview(entry: CalcEntry, ctx: MathContext): MathEngine.Answer? {
        if (entry.isEmpty || entry.fresh) return null
        // A lone number needs no preview.
        if (entry.pieces.all(::isNumberPiece)) return null
        return try { MathEngine.evaluate(closed(entry.text), ctx) } catch (e: MathError) { null }
    }

    /** What = gives: the answer, or the reason there isn't one. */
    fun equals(entry: CalcEntry, ctx: MathContext, now: Long): Result<CalcLine> = runCatching {
        val a = MathEngine.evaluate(closed(entry.text), ctx)
        CalcLine(entry.text.take(500), a.text, a.decimal, a.exact, a.value, now)
    }

    /** The answer as a piece to carry on from, exact where it can be. */
    fun piece(line: CalcLine): String = when {
        // Not exact, or too long to write back as digits (1.234568 × 10¹⁵): carry on from ans.
        !line.exact || '×' in line.decimal -> "ans"
        line.text == line.decimal -> line.decimal.replace(",", "").replace("−", "(−") + if (line.decimal.startsWith("−")) ")" else ""
        else -> "(" + line.text + ")"
    }

    /** An answer's own digits, to 15 places (2.5E-7 for small ones), for a line older than ans. */
    fun digits(line: CalcLine): String {
        val bd = java.math.BigDecimal(line.value).round(java.math.MathContext(15)).stripTrailingZeros()
        val s = if (bd.abs() >= java.math.BigDecimal("1E15") || (bd.signum() != 0 && bd.abs() < java.math.BigDecimal("1E-6"))) bd.toString() else bd.toPlainString()
        return if (s.startsWith("-")) "(−" + s.drop(1) + ")" else s
    }

    fun remember(saved: CalcSaved, line: CalcLine): CalcSaved =
        saved.copy(history = (saved.history + line).takeLast(MAX_HISTORY))

    /** Keys typed on a keyboard (a tablet's keyboard case): the character, as a key, or null. */
    fun keyFor(c: Char): String? = when (c) {
        in '0'..'9' -> c.toString()
        '.', ',' -> "."
        '+' -> "+"
        '-' -> "−"
        '*', 'x', 'X' -> "×"
        '/' -> "÷"
        '^' -> "^"
        '(' -> "("
        ')' -> ")"
        '%' -> "%"
        '!' -> "!"
        else -> null
    }
}
