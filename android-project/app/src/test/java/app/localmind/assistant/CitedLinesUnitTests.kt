package app.localmind.assistant

import app.localmind.assistant.domain.library.CitedLines
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
}
