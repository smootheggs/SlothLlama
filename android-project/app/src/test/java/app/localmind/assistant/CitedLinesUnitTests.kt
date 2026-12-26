package app.localmind.assistant

import app.localmind.assistant.domain.library.CitedLines
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.62: a reply citing the library is held to its passages line by line. */
class CitedLinesUnitTests {
    private val passages = listOf(
        "The Basel III framework sets a minimum Common Equity Tier 1 ratio of 4.5% of risk-weighted assets. " +
            "Regulators ruled out lowering it for systemic banks.",
        "Gold is quoted in US dollars per troy ounce; one troy ounce is 31.1035 grams."
    )

    @Test
    fun `lines are judged by the passages they cite`() {
        val reply = "Basel III sets a minimum Common Equity Tier 1 ratio of 4.5% of risk-weighted assets [1]. " +
            "A troy ounce is 31.1035 grams [2]. " +
            "The minimum Common Equity Tier 1 ratio is 6% [1]. " +
            "Regulators will lower it for systemic banks [1]. " +
            "This matters for bank lending. " +
            "Gold is quoted per troy ounce [3]."
        val c = CitedLines.check(reply, passages)
        assertEquals(listOf(true, true, false, false, null, false), c.map { it.holds })
        assertEquals(3, CitedLines.unsupported(c))
        assertNull(c[4].holds)
    }

    @Test
    fun `a marked line shows what isn't there and where it sits`() {
        val line = "The minimum Common Equity Tier 1 ratio is 6% [1]."
        assertEquals("The Basel III framework sets a minimum Common Equity Tier 1 ratio of 4.5% of risk-weighted assets.", CitedLines.nearest(line, passages[0]))
        assertEquals("6", CitedLines.missing(line, passages[0]).first())
        val shown = "Basel III sets it at 4.5% [1]. The minimum Common Equity Tier 1 ratio is 6% [1]. Done."
        val r = CitedLines.rangesIn(shown, listOf("The minimum **Common Equity** Tier 1 ratio is 6% [1]."))
        assertEquals("The minimum Common Equity Tier 1 ratio is 6% [1].", shown.substring(r.single().first, r.single().last + 1))
    }

    @Test
    fun `honest paraphrase holds, a lead-in isn't judged (2_64)`() {
        val p = "The Basel III framework sets a minimum Common Equity Tier 1 ratio of 4.5% of risk-weighted assets."
        // Paraphrased, a third of its words its own: holds.
        assertTrue(CitedLines.check("Under Basel III, banks must keep core equity of at least 4.5% against risky assets [1].", listOf(p)).single().holds == true)
        // Its figure isn't there: still marked.
        assertTrue(CitedLines.check("Under Basel III, banks must keep core equity of at least 6% against risky assets [1].", listOf(p)).single().holds == false)
        // A lead-in with a citation isn't counted either way.
        assertNull(CitedLines.check("As follows [1].", listOf(p)).single().holds)
    }
}
