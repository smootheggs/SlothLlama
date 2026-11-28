package app.localmind.assistant

import app.localmind.assistant.domain.calc.Calc
import app.localmind.assistant.domain.calc.CalcEntry
import app.localmind.assistant.domain.calc.CalcLine
import app.localmind.assistant.domain.calc.CalcSaved
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.56: the calculator's keys, as a person presses them. */
class CalcUnitTests {

    private fun type(vararg keys: String, start: CalcEntry = CalcEntry(), answer: String? = null): CalcEntry =
        keys.fold(start) { e, k -> Calc.press(e, k, answer) }

    private val ctx = Calc.context(CalcSaved(), null)

    @Test
    fun `typing a sum and working it out`() {
        val e = type("8", "6", ".", "4", "0", "+", "1", "5", "%")
        assertEquals("86.40+15%", e.text)
        val line = Calc.equals(e, ctx, 0).getOrThrow()
        assertEquals("99.36", line.text)
        assertTrue(line.exact)
    }

    @Test
    fun `a second operation replaces the first, except a minus`() {
        assertEquals("5×", type("5", "+", "×").text)
        assertEquals("5×−", type("5", "×", "−").text)
        assertEquals("", type("×").text)
        assertEquals("−", type("−").text)
    }

    @Test
    fun `one decimal point per number, and a leading point gets its zero`() {
        assertEquals("0.5", type(".", "5").text)
        assertEquals("1.25", type("1", ".", "2", ".", "5").text)
        assertEquals("1.2+0.5", type("1", ".", "2", "+", ".", "5").text)
    }

    @Test
    fun `delete takes a function away whole`() {
        assertEquals("2×", type("2", "×", "sin(", "⌫").text)
    }

    @Test
    fun `plus-minus flips the number being typed`() {
        assertEquals("5×(−3", type("5", "×", "3", "±").text)
        assertEquals("5×3", type("5", "×", "3", "±", "±").text)
        assertEquals(-15.0, Calc.equals(type("5", "×", "3", "±"), ctx, 0).getOrThrow().value, 0.0)
    }

    @Test
    fun `open brackets close themselves`() {
        assertEquals("2×(3+4)", Calc.closed("2×(3+4"))
        assertEquals(14.0, Calc.equals(type("2", "×", "(", "3", "+", "4"), ctx, 0).getOrThrow().value, 0.0)
    }

    @Test
    fun `after an answer, a number starts afresh and an operation carries on exactly`() {
        val third = CalcLine("1÷3", "1⁄3", "0.3333333333", true, 1.0 / 3, 0)
        val answer = Calc.piece(third)
        assertEquals("(1⁄3)", answer)
        val fresh = CalcEntry(fresh = true)
        assertEquals("7", type("7", start = fresh, answer = answer).text)
        val on = type("×", "3", start = fresh, answer = answer)
        assertEquals("(1⁄3)×3", on.text)
        assertEquals("1", Calc.equals(on, ctx, 0).getOrThrow().text)
        assertEquals("(−0.5)", Calc.piece(CalcLine("", "−0.5", "−0.5", true, -0.5, 0)))
        assertEquals("ans", Calc.piece(CalcLine("", "1.414213562", "1.414213562", false, 1.414, 0)))
    }

    @Test
    fun `an older answer comes back with its own digits`() {
        assertEquals("1.4142135623731", Calc.digits(CalcLine("", "", "", false, kotlin.math.sqrt(2.0), 0)))
        assertEquals("(−2.5E-7)", Calc.digits(CalcLine("", "", "", false, -2.5e-7, 0)))
        assertEquals(2.5e-7, Calc.equals(CalcEntry(listOf("2.5E-7")), ctx, 0).getOrThrow().value, 1e-20)
    }

    @Test
    fun `the preview stays quiet until there's something to add`() {
        assertNull(Calc.preview(type("4", "2"), ctx))
        assertNull(Calc.preview(type("4", "÷", "0"), ctx))
        assertEquals("6", Calc.preview(type("4", "+", "2"), ctx)?.text)
    }

    @Test
    fun `history keeps the last hundred`() {
        var saved = CalcSaved()
        repeat(120) { saved = Calc.remember(saved, CalcLine("$it", "$it", "$it", true, it.toDouble(), it.toLong())) }
        assertEquals(100, saved.history.size)
        assertEquals("119", saved.history.last().text)
        assertEquals(saved, Calc.decode(Calc.encode(saved)))
    }

    @Test
    fun `a stuck key can't grow a sum forever`() {
        val e = (1..1_000).fold(CalcEntry()) { acc, _ -> Calc.press(acc, "9", null) }
        assertEquals(Calc.MAX_PIECES, e.pieces.size)
    }

    @Test
    fun `a keyboard types the same keys`() {
        assertEquals("×", Calc.keyFor('*'))
        assertEquals("−", Calc.keyFor('-'))
        assertEquals(".", Calc.keyFor(','))
        assertNull(Calc.keyFor('q'))
    }
}
