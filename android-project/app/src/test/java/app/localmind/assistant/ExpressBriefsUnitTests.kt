package app.localmind.assistant

import app.localmind.assistant.domain.edition.Brief
import app.localmind.assistant.domain.edition.BriefLine
import app.localmind.assistant.domain.edition.BriefSource
import app.localmind.assistant.domain.edition.Briefs
import app.localmind.assistant.domain.edition.Coverages
import app.localmind.assistant.domain.edition.EdPara
import app.localmind.assistant.domain.edition.EdStory
import app.localmind.assistant.domain.edition.EditionSetup
import app.localmind.assistant.domain.edition.Editions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.9: summaries you can check. */
class ExpressBriefsUnitTests {

    private fun paras(vararg t: String) = t.map { EdPara(it) }

    private val story = EdStory(
        "ECB holds rates at 2%, ties a March cut to wage data", "https://reuters.example/1", "Reuters", at = 1_000,
        outlets = 4, also = listOf("Handelsblatt", "Le Monde", "NPR"),
        paras = paras(
            "The European Central Bank left its deposit rate at 2.0% on Thursday, its third hold in a row.",
            "President Christine Lagarde said the bank would look very closely at wage figures due in February before deciding on a cut in March."
        ),
        articles = listOf(
            EdStory("EZB lässt Zinsen unverändert", "https://handelsblatt.example/1", "Handelsblatt", at = 2_000,
                paras = paras("Die Europäische Zentralbank belässt den Einlagensatz bei 2,0 Prozent. Lagarde verweist auf die Lohndaten im Februar.")),
            EdStory("La BCE maintient ses taux", "https://lemonde.example/1", "Le Monde", at = 3_000, summary = "La BCE a maintenu ses taux à 2 %."),
            EdStory("Traders pull forward ECB cut bets", "https://npr.example/1", "NPR", at = 4_000)
        )
    )

    private val sources = Briefs.sourcesFor(story, EditionSetup(), 2_000)

    @Test
    fun `the model reads the clean sources first, numbered as on the story's page`() {
        assertEquals(listOf(1, 2, 3), sources.map { it.n })
        assertEquals("Reuters", sources[0].outlet)
        assertEquals("United Kingdom", sources[0].country)
        assertTrue(sources[2].text.startsWith("La BCE"))
        assertTrue(Briefs.enough(sources))
        val p = Briefs.prompt(story.title, sources)
        assertTrue("[2] Handelsblatt (Germany, de)" in p)
        assertTrue("WHAT WE KNOW" in p && "ACCOUNTS DIFFER" in p)
        // A long text is cut to its share of the budget, at a sentence.
        val long = Briefs.cut("One sentence here. ".repeat(400), 100)
        assertTrue(Briefs.tokens(long) <= 110 && long.endsWith("…"))
        assertEquals(3, Briefs.tokens("香港天"))
    }

    @Test
    fun `the answer is read into lines and their numbers, whatever the bullets`() {
        val d = Briefs.parse(
            """
            **WHAT WE KNOW**
            - The ECB kept its deposit rate at 2%. [1][2]
            • Lagarde tied a March cut to February's wage data [1, 2]
            3. A line without a source
            * Short [1]
            ACCOUNTS DIFFER:
            none
            """.trimIndent()
        )
        assertEquals(listOf("The ECB kept its deposit rate at 2%." to listOf(1, 2), "Lagarde tied a March cut to February's wage data" to listOf(1, 2)), d.lines)
        assertTrue(d.differ.isEmpty())
    }

    @Test
    fun `a line stays only where a source it cites says it, numbers and all`() {
        val draft = Briefs.parse(
            """
            WHAT WE KNOW
            - The European Central Bank left its deposit rate at 2% on Thursday. [1][3]
            - Lagarde will look at wage figures in February before a cut in March. [2]
            - The bank cut rates by 0.25 points. [1]
            - Inflation hit a record of 9% in the euro area. [1][2]
            - The European Central Bank left its rate unchanged on Thursday. [4][9]
            ACCOUNTS DIFFER
            - Reuters says the hold was unanimous, while Le Monde says two members dissented. [1][3]
            """.trimIndent()
        )
        val b = Briefs.check(draft, sources, Editions.storyKey(story), "gemma", 5)
        assertEquals(2, b.lines.size)
        // Le Monde (French) has the number but not "European Central Bank": the line keeps Reuters only.
        // The second line holds on Handelsblatt (German) by its one name and no numbers.
        assertEquals(listOf("https://reuters.example/1"), b.lines[0].cites)
        assertEquals(listOf("https://handelsblatt.example/1"), b.lines[1].cites)
        // The made-up cut, the made-up record and the line citing sources that weren't given are dropped,
        // and so is the disagreement no source states.
        assertEquals(4, b.dropped)
        assertTrue(b.differ.isEmpty())
        assertEquals("", b.none)
        assertEquals("gemma", b.by)
    }

    @Test
    fun `numbers are compared as written in either style`() {
        assertEquals(setOf("2", "2000", "0.25"), Briefs.numbers("2.0% of 2,000 by 0,25"))
        val s = BriefSource(1, "k", "X", "", "", "", "Die Zinsen bleiben bei 2,0 Prozent.")
        assertTrue(Briefs.supports("Rates stay at 2% for now, says the ECB in Frankfurt", s.copy(text = "ECB in Frankfurt: Die Zinsen bleiben bei 2,0 Prozent.")))
        assertFalse(Briefs.supports("Rates stay at 3% for now", s))
    }

    @Test
    fun `nothing that passes is said plainly`() {
        val b = Briefs.check(Briefs.parse("WHAT WE KNOW\n- Aliens landed in Paris on Monday. [1]"), sources, "k", "m", 1)
        assertTrue(b.lines.isEmpty())
        assertEquals(1, b.dropped)
        assertTrue(b.none.isNotBlank())
    }

    @Test
    fun `marks come from the checked lines and the coverage`() {
        val cov = Coverages.of(story, EditionSetup())
        val k1 = "https://reuters.example/1"
        val k2 = "https://handelsblatt.example/1"
        val k3 = "https://lemonde.example/1"
        val two = Brief("k", lines = listOf(BriefLine("a", listOf(k1, k2)), BriefLine("b", listOf(k2, k3))))
        assertEquals(Briefs.CORROBORATED, Briefs.mark(two, story, cov, corroboratedAt = 3, made = 10_000_000_000))
        assertEquals(Briefs.SINGLE, Briefs.mark(two.copy(lines = two.lines + BriefLine("c", listOf(k1))), story, cov, 3, 10_000_000_000))
        assertEquals(Briefs.DIFFER, Briefs.mark(two.copy(differ = listOf(BriefLine("d", listOf(k1, k3)))), story, cov, 3, 10_000_000_000))
        // Not yet widely carried: developing while fresh, partly single-source once it isn't.
        assertEquals(Briefs.DEVELOPING, Briefs.mark(two, story, cov, corroboratedAt = 6, made = 4_000 + 3_600_000))
        assertEquals(Briefs.SINGLE, Briefs.mark(two, story, cov, corroboratedAt = 6, made = 4_000 + 7 * 3_600_000))
        assertNull(Briefs.mark(null, story, cov, 3, 0))
        assertNull(Briefs.mark(Brief("k"), story, cov, 3, 0))
    }

    @Test
    fun `the citation sheet shows the sentence that says the line`() {
        assertEquals(
            "President Christine Lagarde said the bank would look very closely at wage figures due in February before deciding on a cut in March.",
            Briefs.passage("Lagarde will look at wage figures in February", story)
        )
        assertEquals("Traders pull forward ECB cut bets", Briefs.passage("anything", story.articles[2]))
    }

    @Test
    fun `a saved brief is kept within bounds`() {
        val b = Briefs.clean(Brief("k", lines = List(9) { BriefLine("x".repeat(400) + "\n", List(9) { "c$it" }) }, dropped = 99))
        assertEquals(Briefs.MAX_LINES, b.lines.size)
        assertEquals(280, b.lines[0].text.length)
        assertEquals(Briefs.MAX_SOURCES, b.lines[0].cites.size)
        assertEquals(20, b.dropped)
    }
}
