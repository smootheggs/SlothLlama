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

    @Test
    fun `context, timeline and impact are read and held to the same check`() {
        val d = Briefs.parse(
            """
            WHAT WE KNOW
            - The European Central Bank left its deposit rate at 2.0% on Thursday. [1][2]
            ACCOUNTS DIFFER
            none
            ### CONTEXT
            - It was the bank's third hold in a row on its deposit rate. [1]
            TIMELINE:
            1. February: wage figures are due before the bank decides on a cut. [1]
            2. The bank will look very closely at wage figures before a cut. [1]
            IMPACT
            - A cut in March now depends on the wage figures due in February. [1]
            - Unemployment in the euro area rose sharply to a record 14 per cent. [1]
            """.trimIndent()
        )
        assertEquals(1, d.lines.size)
        assertTrue(d.differ.isEmpty())
        assertEquals(1, d.context.size)
        assertEquals(2, d.timeline.size)
        assertEquals(2, d.impact.size)
        val b = Briefs.check(d, sources, "k", "gemma", 9)
        assertEquals(1, b.context.size)
        // A timeline line needs a date first; a line the sources don't hold goes too.
        assertEquals(listOf("February: wage figures are due before the bank decides on a cut."), b.timeline.map { it.text })
        assertEquals(1, b.impact.size)
        assertTrue(b.dropped >= 2)
        assertTrue(Briefs.startsWithDate("12 Dec: talks begin"))
        assertTrue(Briefs.startsWithDate("On Monday, the court ruled"))
        assertFalse(Briefs.startsWithDate("The court ruled on Monday"))
        // Kept through the store's bounds.
        assertEquals(b.timeline, Briefs.clean(b).timeline)
    }

    @Test
    fun `a whole story goes to Later as one text, its sources numbered and linked`() {
        val b = Brief(
            Editions.storyKey(story),
            lines = listOf(BriefLine("The ECB left its deposit rate at 2.0%.", listOf(Editions.storyKey(story), Editions.storyKey(story.articles[0])))),
            timeline = listOf(BriefLine("February: wage figures are due.", listOf(Editions.storyKey(story))))
        )
        val t = Briefs.storyText(story, b, Coverages.of(story, EditionSetup()))
        assertTrue("## What we know" in t && "[1][2]" in t)
        assertTrue("## Timeline" in t && "## Context" !in t)
        assertTrue("1. Reuters: ECB holds rates" in t && "(https://reuters.example/1)" in t)
        assertTrue("4. NPR: Traders pull forward ECB cut bets" in t)
        // Each article read clean follows under its outlet; a headline alone doesn't.
        assertTrue("## 2. Handelsblatt" in t && "Lohndaten" in t)
        assertFalse("## 4. NPR" in t)
        assertEquals("https://reuters.example/1#story", Briefs.storyLink(story))
        // "Read it here" looks for the passage's first words, as they stand in its paragraph.
        val passage = Briefs.passage("Lagarde said the bank would look closely at wage figures before a cut", story)
        val find = Briefs.findText(passage)
        assertEquals("President Christine Lagarde said the bank", find)
        assertTrue(story.paras.any { it.t.contains(find) })
        assertEquals("Die Zinsen", Briefs.findText("“Die Zinsen”"))
        // With no summary yet, still the sources.
        assertTrue(Briefs.storyText(story, null, Coverages.of(story, EditionSetup())).contains("## Sources"))
    }

    @Test
    fun `a brief from another device is held to its own story here (2_64)`() {
        val reuters = Editions.storyKey(story)
        val brief = Brief(
            "k", lines = listOf(
                BriefLine("The ECB left its deposit rate at 2.0% on Thursday.", listOf(reuters)),
                // Cites a source this story doesn't have: dropped.
                BriefLine("The ECB left rates at 2.0%.", listOf("https://elsewhere.example/9")),
                // Its source is here, read clean, and doesn't say it: dropped.
                BriefLine("The ECB cut its deposit rate to 1.75% on Thursday.", listOf(reuters)),
                // Invisible characters go.
                BriefLine("Lagarde\u200b said wage figures due in February will decide a March cut.\u202e", listOf(reuters))
            ), at = 5
        )
        val held = Briefs.boundTo(Briefs.clean(brief), story)!!
        assertEquals(2, held.lines.size)
        assertFalse(held.lines.any { l -> l.text.any { Character.getType(it) == Character.FORMAT.toInt() } })
        // Nothing left: not kept at all.
        assertNull(Briefs.boundTo(Brief("k", lines = listOf(BriefLine("Rates were cut.", listOf("https://elsewhere.example/9")))), story))
    }
}
