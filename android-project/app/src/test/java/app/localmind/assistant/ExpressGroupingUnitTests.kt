package app.localmind.assistant

import app.localmind.assistant.domain.edition.EdSection
import app.localmind.assistant.domain.edition.EdStory
import app.localmind.assistant.domain.edition.EditionOut
import app.localmind.assistant.domain.edition.EditionPlan
import app.localmind.assistant.domain.edition.EditionSetup
import app.localmind.assistant.domain.edition.Editions
import app.localmind.assistant.domain.edition.Grouping
import app.localmind.assistant.domain.edition.Joins
import app.localmind.assistant.domain.edition.SavedEdition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

/** 2.8: the same story across languages, joined by meaning (vectors made up here). */
class ExpressGroupingUnitTests {

    /** A unit vector [cos] away from the first axis, in the plane of the first and [axis]. */
    private fun vec(cos: Float, axis: Int = 1): FloatArray {
        val v = FloatArray(8)
        v[0] = cos
        v[axis] = sqrt(1f - cos * cos)
        return v
    }

    private val ecb = EdStory("ECB's Lagarde keeps rates on hold", "https://reuters.example/1", "Reuters", outlets = 2, also = listOf("NPR"),
        articles = listOf(EdStory("ECB holds", "https://npr.example/1", "NPR")),
        maybe = listOf(
            EdStory("Lagarde hält die Zinsen", "https://faz.example/1", "FAZ"),
            EdStory("Lagarde im Interview über Mode", "https://bunte.example/1", "Bunte"),
            EdStory("Lagarde speaks", "https://npr.example/9", "NPR")
        ))
    private val ezb = EdStory("EZB lässt Zinsen unverändert", "https://handelsblatt.example/1", "Handelsblatt")
    private val bce = EdStory("La BCE maintient ses taux, Lagarde prudente", "https://lemonde.example/1", "Le Monde")
    private val zh = EdStory("欧洲央行维持利率不变", "https://xinhua.example/1", "Xinhua")
    private val gold = EdStory("Gold steadies near record", "https://kitco.example/1", "Kitco")

    private val paper = EditionOut(
        id = "p1", name = "Morning", made = 1,
        top = listOf(ecb),
        sections = listOf(EdSection("Europe", listOf(ezb, bce, zh)), EdSection("Markets", listOf(gold)))
    )

    private val vectors = mapOf(
        "https://reuters.example/1" to vec(1f),
        "https://handelsblatt.example/1" to vec(0.90f),           // clearly the same: joins on meaning alone
        "https://lemonde.example/1" to vec(0.82f, 2),             // near: joins because it shares "Lagarde"
        "https://xinhua.example/1" to vec(0.82f, 3),              // near, another script, no shared name: stays
        "https://kitco.example/1" to vec(0.2f, 4),
        "https://faz.example/1" to vec(0.88f, 5),                 // a candidate that's the same story
        "https://bunte.example/1" to vec(0.5f, 6),                // a candidate about something else
        "https://npr.example/9" to vec(0.95f, 7)                  // an outlet the story already has
    )

    @Test
    fun `stories close in meaning join their lead, near ones only with a shared name`() {
        val j = Grouping.plan(paper, vectors, Grouping.USUAL, "gemma", 5)
        val g = j.groups.single()
        assertEquals("https://reuters.example/1", g.lead)
        assertEquals(listOf("https://handelsblatt.example/1", "https://lemonde.example/1"), g.members)
        assertEquals(listOf("https://faz.example/1"), g.maybe)
        assertEquals("meaning 0.90", g.why["https://handelsblatt.example/1"])
        assertEquals("meaning 0.82 · lagarde", g.why["https://lemonde.example/1"])
        assertEquals("gemma", j.by)
        // Stricter: Handelsblatt (0.90) now needs a shared name and has none (EZB isn't ECB); the
        // candidate (0.88) shares Lagarde, the first word of its headline but not of the story's.
        val strict = Grouping.plan(paper, vectors, Grouping.STRICT, "gemma", 5).groups.single()
        assertTrue(strict.members.isEmpty())
        assertEquals(listOf("https://faz.example/1"), strict.maybe)
        // Looser: the Chinese story joins too (0.82 is past 0.74 + 0.05 on meaning alone).
        assertTrue("https://xinhua.example/1" in Grouping.plan(paper, vectors, Grouping.LOOSE, "gemma", 5).groups.single().members)
    }

    @Test
    fun `joins are laid over the paper, which itself stays as it was`() {
        val j = Grouping.plan(paper, vectors, Grouping.USUAL, "gemma", 5)
        val shown = Grouping.apply(paper, j)
        val top = shown.top.single()
        assertEquals(listOf("NPR", "Handelsblatt", "Le Monde", "FAZ"), top.articles.map { it.outlet })
        assertEquals("meaning 0.90", top.articles[1].joined)
        assertEquals("", top.articles[0].joined)
        assertEquals(5, top.outlets)
        assertEquals(listOf("欧洲央行维持利率不变"), shown.sections[0].stories.map { it.title })
        assertEquals(4, paper.sections[0].stories.size + paper.sections[1].stories.size)
        // A joined story counts once in the saved paper.
        val saved = SavedEdition(paper, joins = j)
        assertEquals(5, SavedEdition(paper).stories.size)
        assertEquals(3, saved.stories.size)
        assertEquals(paper, Grouping.apply(paper, null))
        assertEquals(paper, Grouping.apply(paper, Joins()))
    }

    @Test
    fun `a story from the lead's own outlet never joins it, and stories without vectors stay`() {
        val same = EdStory("Lagarde keeps rates on hold again", "https://reuters.example/2", "Reuters")
        val p = paper.copy(sections = listOf(EdSection("Europe", listOf(same, ezb))))
        val j = Grouping.plan(p, mapOf("https://reuters.example/1" to vec(1f), "https://reuters.example/2" to vec(0.99f, 2)), Grouping.USUAL, "g", 1)
        assertTrue(j.groups.isEmpty())
    }

    @Test
    fun `names are a headline's capitalised words but the first, its acronyms and numbers`() {
        assertEquals(setOf("ecb", "lagarde", "2027"), Grouping.names("ECB's Lagarde sees cut in 2027, not March"))
        assertEquals(setOf("hong", "kong", "observatory"), Grouping.names("Typhoon nears Hong Kong as Observatory weighs signal"))
        assertTrue(Grouping.names("欧洲央行维持利率不变").isEmpty())
        assertNull(Grouping.why(0.79f, ecb, bce, 0.80f))
        assertEquals("meaning 0.86", Grouping.why(0.86f, ecb, zh, 0.80f))
        // Two headlines that only start alike share nothing; a name later in one of them counts.
        assertTrue(Grouping.shared("Gold steadies near record", "Gold slips as dollar firms").isEmpty())
        assertEquals(setOf("lagarde"), Grouping.shared("Lagarde hält die Zinsen", "ECB's Lagarde keeps rates"))
        assertNull(Grouping.why(0.82f, ecb, zh, 0.80f))
    }

    @Test
    fun `the model is given each story and candidate once, with the clustering prompt`() {
        val t = Grouping.toEmbed(paper)
        assertEquals(8, t.size)
        assertTrue(t.values.all { it.startsWith("task: clustering | query: ") })
        assertEquals("task: clustering | query: Gold steadies near record", t["https://kitco.example/1"])
    }

    @Test
    fun `candidates arrive as headlines and links, and the settings keep coverage and strictness within bounds`() {
        val text = """{"format":"slothexpress-edition","v":1,"id":"p","name":"M","made":1,"top":[{"title":"T","url":"https://a.example/1",
            "maybe":[{"title":"M1","url":"https://b.example/1","outlet":"B","paras":[{"t":"x"}],"maybe":[{"title":"deep","url":"https://c.example/"}]},
                     {"title":"","url":"https://empty.example/"}],"joined":"forged"}]}"""
        val st = Editions.parse(text).top.single()
        assertEquals(listOf("M1"), st.maybe.map { it.title })
        assertTrue(st.maybe.single().paras.isEmpty() && st.maybe.single().maybe.isEmpty())
        assertEquals("", st.joined)
        val b = Editions.bounded(EditionSetup(plan = EditionPlan(coverage = listOf("de|DE|de", "nonsense", "fr|FR|fr", "de|DE|de", "es|ES|es", "it|IT|it", "ja|JP|ja")), group = "wild"))
        assertEquals(listOf("de|DE|de", "fr|FR|fr", "es|ES|es", "it|IT|it"), b.plan.coverage)
        assertEquals(Grouping.USUAL, b.group)
    }
}
