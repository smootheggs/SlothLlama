package app.localmind.assistant

import app.localmind.assistant.domain.calc.Checks
import app.localmind.assistant.domain.calc.Checks.Verdict
import app.localmind.assistant.domain.tools.ToolNames
import app.localmind.assistant.domain.tools.ToolRequest
import app.localmind.assistant.domain.tools.ToolRouter
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.59: the tutors' checks — "Check my working" and the sums under a reply. */
class ChecksUnitTests {

    private fun verdicts(text: String) = Checks.working(text)!!.map { it.verdict }

    @Test
    fun `solving an equation step by step`() {
        val ok = verdicts("Check my working:\n2x + 3 = 11\n2x = 8\nx = 4")
        assertEquals(listOf(Verdict.START, Verdict.FOLLOWS, Verdict.FOLLOWS), ok)
        // The ask can share the first line.
        assertEquals(ok, verdicts("Can you check my working please: 2x + 3 = 11\n2x = 8\nso x = 4."))
        val bad = Checks.working("2x + 3 = 11\n2x = 14\nx = 7")!!
        assertEquals(Verdict.DOESNT, bad[1].verdict)
        assertTrue(bad[1].note, bad[1].note.contains("x = 4") && bad[1].note.contains("x = 7"))
        // The last line follows from the wrong one: only the slip is flagged.
        assertEquals(Verdict.FOLLOWS, bad[2].verdict)
        assertTrue(Checks.describe(bad).first.contains("line 2"))
    }

    @Test
    fun `a quadratic and its two answers`() {
        val steps = verdicts("x^2 - 5x + 6 = 0\n(x - 2)(x - 3) = 0\nx = 2 or x = 3")
        assertEquals(listOf(Verdict.START, Verdict.FOLLOWS, Verdict.FOLLOWS), steps)
        // Dividing by x loses x = 0.
        val lost = Checks.working("x^2 = 3x\nx = 3")!!
        assertEquals(Verdict.DOESNT, lost[1].verdict)
        assertTrue(lost[1].note, lost[1].note.startsWith("Loses x = 0"))
        // A square root that forgets the negative answer.
        assertEquals(Verdict.DOESNT, verdicts("x^2 = 9\nx = 3")[1])
        assertEquals(Verdict.FOLLOWS, verdicts("x^2 = 9\nx = 3 or x = -3")[1])
    }

    @Test
    fun `rewriting a formula`() {
        assertEquals(
            listOf(Verdict.START, Verdict.FOLLOWS, Verdict.FOLLOWS),
            verdicts("(x + 1)^2 - 1\n= x^2 + 2x + 1 - 1\n= x^2 + 2x")
        )
        // The classic slip: (a + b)² isn't a² + b².
        val slip = Checks.working("(x + 1)^2\n= x^2 + 1")!!
        assertEquals(Verdict.DOESNT, slip[1].verdict)
        assertTrue(slip[1].note.contains("at x ="))
        // Two letters, each tried on its own.
        assertEquals(Verdict.FOLLOWS, verdicts("(a + b)(a - b)\na^2 - b^2")[1])
        assertEquals(Verdict.DOESNT, verdicts("(a + b)(a - b)\na^2 + b^2")[1])
        // A rewrite written as one line: both sides must agree.
        assertEquals(Verdict.DOESNT, verdicts("2(x + 3)\n2(x + 3) = 2x + 3")[1])
        assertEquals(Verdict.FOLLOWS, verdicts("2(x + 3)\n2x + 6")[1])
    }

    @Test
    fun `lines that can't be read are never called wrong`() {
        val mixed = Checks.working("x + 1 = 3\nsubtract one from both sides\nx = 2")!!
        assertEquals(Verdict.CANT_TELL, mixed[1].verdict)
        assertEquals(Verdict.CANT_TELL, mixed[2].verdict)
        // Notation still not read (limits, sums) isn't read as letters multiplied; the plain
        // lines after it still are. (d/dx and ∫ are read from 1.61: CalculusUnitTests.)
        val lim = Checks.working("lim x→0 (x^2 + x)/x\n= x + 1\n= 1 + x")!!
        assertEquals(Verdict.CANT_TELL, lim[1].verdict)
        assertEquals(Verdict.FOLLOWS, lim[2].verdict)
        assertEquals(listOf(Verdict.START, Verdict.CANT_TELL, Verdict.FOLLOWS), verdicts("Σ k for k = 1 to n\n= n(n + 1)/2\n= (n^2 + n)/2"))
        // Too little maths to call it working.
        assertNull(Checks.working("lim x→0 sin(x)/x\n1"))
        // An equation with another letter isn't solved for x.
        assertEquals(Verdict.CANT_TELL, verdicts("y = 2x + 1\ny - 1 = 2x")[1])
        // Not working at all.
        assertNull(Checks.working("Can you check my working on the essay?"))
        assertNull(Checks.working("Hello\nhow are you\ntoday"))
        assertEquals(listOf(Verdict.START, Verdict.FOLLOWS), verdicts("x^2 = 4\nx = 2 and x = -2"))
        assertNull(Checks.working(List(20) { "x = $it" }.joinToString("\n")))
    }

    @Test
    fun `sums in a reply`() {
        val s = Checks.sums("So 12 × 7 = 84, and 1,240 × 0.15 = 186. Then 84 + 2 = 87.")
        assertEquals(3, s.size)
        assertTrue(s[0].ok)
        assertTrue(s[1].ok)
        assertTrue(!s[2].ok)
        assertEquals("86", s[2].actual)
        // Rounded to the decimals written is fine; no decimals must be exact.
        assertTrue(Checks.sums("100/3 = 33.33")[0].ok)
        assertTrue(!Checks.sums("12/5 = 2")[0].ok)
        assertTrue(Checks.sums("12/5 ≈ 2.4")[0].ok)
        assertTrue(Checks.sums("3/20 = 15%")[0].ok)
        assertTrue(Checks.sums("1000 \\times 1.05^2 = 1102.50")[0].ok)
    }

    @Test
    fun `what isn't a sum is left alone`() {
        assertTrue(Checks.sums("x = 2 + 3y").isEmpty())
        assertTrue(Checks.sums("The answer is 42.").isEmpty())
        assertTrue(Checks.sums("a = 5").isEmpty())
        assertTrue(Checks.sums("if x == 2 + 2").isEmpty())
        assertTrue(Checks.sums("3 × 4 = 12 × 1").isEmpty())
        assertTrue(Checks.sums("2 × 3 = 1.2 × 10^6").isEmpty())
        assertTrue(Checks.sums("On 2024-11-28 = 5").isEmpty())
        assertTrue(Checks.sums("Read pages 10-12 = 3 pages").isEmpty())
        assertTrue(Checks.sums("10-4 = 6")[0].ok)
        assertNull(Checks.replyLine("No sums here."))
        assertEquals("✓ 1 sum checked by the calculator", Checks.replyLine("2 + 2 = 4"))
        assertTrue(Checks.replyLine("2 + 2 = 5")!!.startsWith("⚠ 2 + 2 is 4, not 5"))
    }

    @Test
    fun `the chat sends working to the check, not the calculator`() {
        val now = ZonedDateTime.now()
        val routed = ToolRouter.route("Check my working:\n3x - 2 = 10\n3x = 12\nx = 4", now)
        assertEquals(1, routed.size)
        val r = (routed[0] as ToolRequest.Computed).result
        assertEquals(ToolNames.WORKING, r.tool)
        assertEquals("Working checked: every line follows", r.label)
        assertTrue(r.text.contains("Trust this"))
        // Without the ask, a sum is still a sum.
        assertEquals(ToolNames.CALCULATOR, (ToolRouter.route("what's 12 × 7", now)[0] as ToolRequest.Computed).result.tool)
        // The ask with nothing to check falls through to the other tools.
        assertTrue(ToolRouter.route("can you check my work on this essay?", now).none { (it as? ToolRequest.Computed)?.result?.tool == ToolNames.WORKING })
    }
}
