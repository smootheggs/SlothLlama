package app.localmind.assistant

import app.localmind.assistant.domain.edition.Briefs
import app.localmind.assistant.domain.edition.Coverage
import app.localmind.assistant.domain.edition.Coverages
import app.localmind.assistant.domain.edition.EdStory
import app.localmind.assistant.domain.edition.EditionSetup
import app.localmind.assistant.domain.edition.SpectrumSetup
import app.localmind.assistant.domain.edition.Wires
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.59: an agency's dispatch and its pickups are one report; the mark says only what's shown. */
class ExpressWiresUnitTests {
    private val t = "Gold hits record high as dollar slips on Fed bets"
    private fun art(outlet: String, title: String = t, summary: String = "LONDON (Reuters) - Gold hit a record") =
        EdStory(title, "https://example.org/$outlet", outlet, at = 1, summary = summary)

    @Test
    fun `the same rules as the Lobster's`() {
        assertEquals("Reuters", Wires.agencyOf(Wires.Piece("Yahoo", "x", "LONDON (Reuters) - Gold")))
        assertEquals(1, Wires.independent(listOf(Wires.Piece("Reuters", t, ""), Wires.Piece("Yahoo", t, ""))))
    }

    @Test
    fun `pickups are told apart in the coverage line`() {
        val wireOnly = art("Reuters").copy(articles = listOf(art("Yahoo"), art("MarketScreener"), art("Investing.com")), outlets = 4)
        val c = Coverages.of(wireOnly, EditionSetup())
        assertEquals(1, c.independent)
        assertTrue(c.line.startsWith("1 Reuters report · 3 pickups"))
        val mixed = wireOnly.copy(articles = wireOnly.articles + art("Financial Times", "Bullion's surge tests central banks", "Central banks have been buying"), outlets = 5)
        assertTrue(Coverages.of(mixed, EditionSetup()).line.startsWith("2 independent of 5 outlets"))
    }

    @Test
    fun `the mark is Multi-source only with independent reports, and says how many`() {
        val c = Coverage(outlets = 6, countries = emptyList(), langs = emptyList(), unknown = 0, independent = 4)
        assertEquals("Multi-source · 4 independent", Briefs.label(Briefs.CORROBORATED, c))
        assertEquals(Briefs.DIFFER, Briefs.label(Briefs.DIFFER, c))
    }

    @Test
    fun `a summary reads each independent report before more pickups, and at most about 400 words of each`() {
        val pickups = (1..7).map { art("Pickup $it") }
        val ft = art("Financial Times", "Bullion's surge tests central banks", "Central banks have been buying. " + "More detail here. ".repeat(400))
        val scmp = art("SCMP", "Hong Kong dealers see queues", "Queues formed in Central as buyers lined up.")
        val story = art("Reuters").copy(articles = pickups + ft + scmp, outlets = 10)
        val picked = Briefs.sourcesFor(story, EditionSetup(), budget = 6_000)
        assertEquals(Briefs.MAX_SOURCES, picked.size)
        assertTrue(picked.any { it.outlet == "Financial Times" } && picked.any { it.outlet == "SCMP" })
        val long = picked.first { it.outlet == "Financial Times" }.text
        assertTrue(long.length < Briefs.SOURCE_TOKENS * 4 + 10)
    }

    @Test
    fun `the 2019 ratings are off unless you switch them on`() {
        assertFalse(SpectrumSetup().useBuiltIn)
        // Saved before 2.59 with it on, without anyone choosing: still off.
        assertFalse(SpectrumSetup(builtIn = true).useBuiltIn)
        assertTrue(SpectrumSetup(builtIn = true, builtInChosen = true).useBuiltIn)
    }
}
