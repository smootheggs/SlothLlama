package app.localmind.assistant

import app.localmind.assistant.domain.books.PaperOrders
import app.localmind.assistant.domain.books.PaperOrders.From
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.2: Papers orders for the Lobster, and the cards of the papers it brings. */
class PaperOrdersUnitTests {

    @Test
    fun `orders are written the way the Lobster reads them`() {
        // The same words SlothLobster 1.20's Papers.compose writes (its tests read them back).
        assertEquals(
            "monetary policy and inflation expectations · 10 papers · since 2021 · OpenAlex and arXiv",
            PaperOrders.compose("monetary policy and inflation expectations", From.BOTH, 10, 5, 2026)
        )
        assertEquals("\"rough volatility\" · 5 papers · arXiv", PaperOrders.compose("  \"rough volatility\" ", From.ARXIV, 5, 0, 2026))
        assertEquals("Dilemma not Trilemma · 1 paper · OpenAlex", PaperOrders.compose("Dilemma not Trilemma", From.OPENALEX, 1, 0, 2026))
        // One paper keeps only where to look.
        assertEquals("2310.01234 · arXiv", PaperOrders.compose("2310.01234", From.ARXIV, 10, 5, 2026))
        assertEquals("10.1257/aer.20131029 · OpenAlex", PaperOrders.compose("10.1257/aer.20131029", From.OPENALEX, 10, 5, 2026))
    }

    @Test
    fun `one paper is a DOI or an arXiv link or number`() {
        assertTrue(PaperOrders.single("10.1257/aer.20131029"))
        assertTrue(PaperOrders.single("https://arxiv.org/abs/2310.01234v2"))
        assertTrue(PaperOrders.single("arXiv:2310.01234"))
        assertTrue(PaperOrders.single("2310.01234"))
        assertFalse(PaperOrders.single("central bank independence since 2015"))
        assertFalse(PaperOrders.single("https://example.com/report-2015.12345"))
        assertTrue(PaperOrders.onArxiv("10.48550/arXiv.2310.01234"))
        assertFalse(PaperOrders.onArxiv("10.1257/aer.20131029"))
    }

    @Test
    fun `the description says what the Lobster will bring`() {
        assertEquals(
            "The Lobster brings 10 free papers with these words in the title or abstract, since 2021: " +
                "the most cited from OpenAlex, then the most relevant from arXiv.",
            PaperOrders.describe("monetary policy", From.BOTH, 10, 5, 2026)
        )
        assertTrue(PaperOrders.describe("2310.01234", From.BOTH, 10, 0, 2026).startsWith("An arXiv paper"))
        assertTrue(PaperOrders.describe("10.1257/aer.20131029", From.BOTH, 10, 0, 2026).startsWith("A DOI"))
        assertTrue(PaperOrders.describe("", From.BOTH, 10, 0, 2026).startsWith("A topic"))
    }

    @Test
    fun `a paper's card is filled from what the Lobster sends`() {
        assertEquals("Kaplan, Moll and Violante", PaperOrders.author(listOf("Kaplan", "Moll", "Violante")))
        assertEquals("Coibion et al.", PaperOrders.author(listOf("Coibion", "Gorodnichenko", "Kumar", "Pedemonte")))
        assertEquals("Rey", PaperOrders.author(listOf(" Rey ", "")))
        assertEquals(
            "Cited 2,310 times · American Economic Review · doi:10.1257/aer.20160042",
            PaperOrders.notes(2310, "American Economic Review", "10.1257/aer.20160042", "", "")
        )
        assertEquals("arXiv econ.GN · arXiv:2310.01234", PaperOrders.notes(null, "", "", "2310.01234", "econ.GN"))
        val long = "word ".repeat(200)
        val about = PaperOrders.about(long)
        assertTrue(about.length <= 601)
        assertTrue(about.endsWith("…"))
        assertEquals("Short abstract.", PaperOrders.about("  Short   abstract. "))
    }

    @Test
    fun `the same paper isn't filed twice`() {
        assertTrue(PaperOrders.sameTitle("Monetary Policy According to HANK", "monetary policy according to hank!"))
        assertFalse(PaperOrders.sameTitle("Monetary Policy According to HANK", "Monetary Policy According to RANK"))
        // Too short to tell.
        assertFalse(PaperOrders.sameTitle("Notes", "notes"))
    }
}
