package app.localmind.assistant

import app.localmind.assistant.domain.math.AngleUnit
import app.localmind.assistant.domain.math.MathContext
import app.localmind.assistant.domain.math.MathEngine
import app.localmind.assistant.domain.math.MathError
import app.localmind.assistant.domain.math.MathSyntax
import app.localmind.assistant.domain.math.Statement
import app.localmind.assistant.domain.math.UserFunction
import app.localmind.assistant.domain.tools.Calculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.55: the number engine. Each case is one a student, a shop or a careless paste would hit. */
class MathEngineUnitTests {

    private fun v(s: String, ctx: MathContext = MathContext()) = MathEngine.evaluate(s, ctx).value
    private fun text(s: String, ctx: MathContext = MathContext()) = MathEngine.evaluate(s, ctx).text
    private val deg = MathContext(angle = AngleUnit.DEGREES)

    private fun fails(s: String, kind: MathError.Kind, ctx: MathContext = MathContext()): MathError {
        try {
            MathEngine.evaluate(s, ctx)
        } catch (e: MathError) {
            assertEquals("kind for $s", kind, e.kind)
            return e
        }
        throw AssertionError("$s should have failed with $kind")
    }

    @Test
    fun `order of operations`() {
        assertEquals(-4.0, v("-2^2"), 0.0)
        assertEquals(4.0, v("(-2)^2"), 0.0)
        assertEquals(512.0, v("2^3^2"), 0.0)
        assertEquals(0.5, v("2^-1"), 0.0)
        assertEquals(14.0, v("2+3*4"), 0.0)
        assertEquals(2.0, v("8/2/2"), 0.0)
        assertEquals(-6.0, v("-3!"), 0.0)
        assertEquals(64.0, v("2^3!"), 0.0)
        assertEquals(21.0, v("144/12+3^2"), 0.0)
    }

    @Test
    fun `multiplication nobody wrote`() {
        val x = MathContext(values = mapOf("x" to 3.0, "y" to 2.0))
        assertEquals(6.0, v("2x", x), 0.0)
        assertEquals(6.0, v("xy", x), 0.0)
        assertEquals(14.0, v("2(3+4)"), 0.0)
        assertEquals(21.0, v("(1+2)(3+4)"), 0.0)
        assertEquals(2 * Math.PI, v("2pi"), 1e-12)
        assertEquals(3 * Math.PI, v("pix", x), 1e-12)
        assertEquals(6.0, v("2|-3|"), 0.0)
        // 1/2x reads as (1/2)·x, and says so.
        val a = MathEngine.evaluate("1/2x", x)
        assertEquals(1.5, a.value, 0.0)
        assertTrue(a.hints.any { "Read as" in it })
        assertEquals("(1 ⁄ 2)·x", a.reading)
    }

    @Test
    fun `functions with and without brackets`() {
        val x = MathContext(values = mapOf("x" to 0.5))
        assertEquals(kotlin.math.sin(1.0), v("sin 2x", x), 1e-15)
        assertEquals(kotlin.math.sin(1.0), v("sin(2x)", x), 1e-15)
        assertEquals(kotlin.math.sin(0.5) * kotlin.math.cos(0.5), v("sin x cos x", x), 1e-15)
        assertEquals(kotlin.math.sin(0.5).let { it * it }, v("sin²x", x), 1e-15)
        assertEquals(kotlin.math.sin(0.5), v("sinx", x), 1e-15)
        assertEquals(kotlin.math.sqrt(2.0) + 1, v("√2+1"), 1e-15)
        assertEquals(3.0, v("|−3|"), 0.0)
        assertEquals(5.0, v("max(1, 5, 3)"), 0.0)
        assertEquals(60.0, v("nPr(5, 3)"), 0.0)
        assertEquals(10.0, v("nCr(5, 2)"), 0.0)
        assertEquals(1.0, v("mod(-5, 3)"), 0.0)
        assertEquals(-2.0, v("(-8)^(1/3)"), 1e-12)
        assertEquals(-2.0, v("cbrt(-8)"), 1e-12)
    }

    @Test
    fun `exact where it can be`() {
        assertEquals("0.3", text("0.1+0.2"))
        assertTrue(MathEngine.evaluate("0.1+0.2").exact)
        assertEquals("11⁄12", text("3/4+1/6"))
        assertEquals("0.9166666667", MathEngine.evaluate("3/4+1/6").decimal)
        assertEquals("0.75", text("3/4"))
        assertEquals("1,000,000", text("10^6"))
        assertEquals("3,628,800", text("10!"))
        assertEquals("0.001", text("10^-3"))
        assertFalse(MathEngine.evaluate("sqrt 2").exact)
        assertEquals("1.414213562", text("sqrt 2"))
        assertEquals("0.3", text("0.1*3"))
    }

    @Test
    fun `percent like a shop calculator`() {
        assertEquals(115.0, v("100+15%"), 1e-12)
        assertEquals("99.36", text("86.40+15%"))
        assertEquals(85.0, v("100-15%"), 1e-12)
        assertEquals(12.96, v("86.40*15%"), 1e-12)
        assertEquals(0.15, v("15%"), 1e-12)
    }

    @Test
    fun `trig snaps to clean answers and knows degrees`() {
        assertEquals(0.0, v("sin pi"), 0.0)
        assertEquals(0.0, v("cos(pi/2)"), 0.0)
        assertEquals(0.5, v("sin 30", deg), 1e-15)
        assertEquals(0.0, v("sin 180", deg), 0.0)
        assertEquals(0.5, v("sin 30°"), 1e-15)
        assertEquals(30.0, v("asin 0.5", deg), 1e-12)
        fails("tan 90", MathError.Kind.UNDEFINED, deg)
        fails("tan(pi/2)", MathError.Kind.UNDEFINED)
        // sin 30 in radians is allowed, with a note.
        assertTrue(MathEngine.evaluate("sin 30").hints.any { "radians" in it })
    }

    @Test
    fun `sums with no answer say why`() {
        assertEquals("Can't divide by 0", fails("1/0", MathError.Kind.DIVIDE_BY_ZERO).message)
        fails("sqrt(-1)", MathError.Kind.NOT_REAL)
        fails("(-8)^0.25", MathError.Kind.NOT_REAL)
        fails("ln 0", MathError.Kind.DOMAIN)
        fails("asin 2", MathError.Kind.DOMAIN)
        fails("2.5!", MathError.Kind.DOMAIN)
        fails("171!", MathError.Kind.OVERFLOW)
        fails("10^400", MathError.Kind.OVERFLOW)
        fails("nCr(2, 5)", MathError.Kind.DOMAIN)
        fails("0^-1", MathError.Kind.DIVIDE_BY_ZERO)
    }

    @Test
    fun `typing slips point to the spot`() {
        val e = fails("1/(x-1", MathError.Kind.UNCLOSED, MathContext(values = mapOf("x" to 2.0)))
        assertEquals("One bracket isn't closed yet", e.message)
        assertEquals(2, e.at)
        fails("2 3", MathError.Kind.SYNTAX)
        fails("1.2.3", MathError.Kind.SYNTAX)
        fails("3+", MathError.Kind.SYNTAX)
        fails("2)", MathError.Kind.SYNTAX)
        fails("sin", MathError.Kind.SYNTAX)
        fails("q", MathError.Kind.UNKNOWN)
        fails("ans", MathError.Kind.UNKNOWN)
        fails("2 # 3", MathError.Kind.SYNTAX)
        fails("max()", MathError.Kind.ARGUMENTS)
        fails("nCr(5)", MathError.Kind.ARGUMENTS)
    }

    @Test
    fun `numbers in scientific notation, and e is Euler's`() {
        assertEquals(2500.0, v("2.5E3"), 0.0)
        assertEquals(0.0025, v("2.5E-3"), 1e-18)
        assertEquals(2 * Math.E, v("2e"), 1e-12)
        assertEquals("1.234568 × 10¹⁵", MathEngine.format(1_234_567_890_123_456.0))
        assertEquals("1 × 10⁻⁷", MathEngine.format(1e-7))
        assertEquals("−0.5", MathEngine.format(-0.5))
    }

    @Test
    fun `defining functions and values`() {
        val f = MathSyntax.read("f(x) = x^2/4 - a")
        assertTrue(f is Statement.Define)
        f as Statement.Define
        assertEquals(listOf("x"), f.params)
        val ctx = MathContext(values = mapOf("a" to 1.0), functions = mapOf("f" to UserFunction("f", f.params, f.body)))
        assertEquals(0.0, v("f(2)", ctx), 0.0)
        assertEquals(3.0, v("f(4)", ctx), 0.0)
        assertTrue(MathSyntax.read("a = 1.5") is Statement.Assign)
        assertTrue(MathSyntax.read("x^2 = 4") is Statement.Equation)
        // A function that uses itself is caught, not run forever.
        val loop = MathSyntax.read("g(x) = g(x) + 1") as Statement.Define
        val lctx = MathContext(functions = mapOf("g" to UserFunction("g", loop.params, loop.body)))
        fails("g(1)", MathError.Kind.LOOP, lctx)
    }

    @Test
    fun `a curve has gaps, not errors, where it has no value`() {
        val c = MathEngine.curve("1/(x-1)")
        assertTrue(c(1.0).isNaN())
        assertEquals(1.0, c(2.0), 0.0)
        val s = MathEngine.curve("sqrt x")
        assertTrue(s(-1.0).isNaN())
        val g = MathEngine.curve("y = x^2/4 - a", MathContext(values = mapOf("a" to 1.0)))
        assertEquals(0.0, g(2.0), 0.0)
    }

    @Test
    fun `hostile or garbled input fails fast`() {
        fails("1+".repeat(1_500) + "1", MathError.Kind.TOO_LONG)
        fails("(".repeat(100) + "1" + ")".repeat(100), MathError.Kind.TOO_DEEP)
        fails("-".repeat(200) + "1", MathError.Kind.TOO_DEEP)
        // A power tower is refused, not built.
        fails("9^9^9", MathError.Kind.OVERFLOW)
        fails("nCr(10000, 5000)", MathError.Kind.OVERFLOW)
        // Nothing but numbers and names: no code is ever run.
        fails("Runtime.exec(1)", MathError.Kind.SYNTAX)
    }

    @Test
    fun `chats get the same answers as the calculator`() {
        assertEquals(-4.0, Calculator.evaluate("-2^2"), 0.0)
        assertEquals(0.5, Calculator.evaluate("sin(30)"), 1e-15)
        assertEquals(115.0, Calculator.find("what's 100 + 15%?")!!.value, 1e-12)
        assertTrue(Calculator.find("what is 0.1 + 0.2")!!.exact)
        assertFalse(Calculator.find("square root of 2")!!.exact)
    }

    @Test
    fun `exact only when it can be shown`() {
        // 1.05^30 is 21^30 / 20^30: forty digits a side, so it's shown to 10 digits and not called exact.
        val compound = MathEngine.evaluate("1.05^30")
        assertEquals("4.321942375", compound.text)
        assertFalse(compound.exact)
        assertFalse(MathEngine.evaluate("1.005^-360").text.length > 20)
        // Short fractions and long terminating decimals that fit still are.
        assertEquals("1⁄3", MathEngine.evaluate("1/3").text)
        assertEquals("355⁄113", MathEngine.evaluate("355/113").text)
        assertEquals("1.157625", MathEngine.evaluate("1.05^3").text)
        assertTrue(MathEngine.evaluate("1.05^3").exact)
    }
}
