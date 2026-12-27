package app.localmind.assistant

import app.localmind.assistant.domain.edition.Breaking
import app.localmind.assistant.domain.edition.BreakingKept
import app.localmind.assistant.domain.edition.BreakingOut
import app.localmind.assistant.domain.edition.BreakingPlan
import app.localmind.assistant.domain.edition.Briefs
import app.localmind.assistant.domain.edition.EdSection
import app.localmind.assistant.domain.edition.EdStory
import app.localmind.assistant.domain.edition.EditionOut
import app.localmind.assistant.domain.edition.EditionPlan
import app.localmind.assistant.domain.edition.EditionSection
import app.localmind.assistant.domain.edition.EditionSetup
import app.localmind.assistant.domain.edition.Editions
import app.localmind.assistant.domain.edition.Roundups
import app.localmind.assistant.domain.edition.Timing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/** 2.12: breaking headlines between papers, and when a paper is ready. */
class ExpressBreakingUnitTests {

    private val utc = ZoneId.of("UTC")
    /** 18 December 2026, 09:12 UTC. */
    private val now = 1_797_585_120_000L

    private fun out(id: String, at: Long, title: String = "Strong earthquake strikes off Hokkaido") =
        BreakingOut(id = id, at = at, outlets = 9, withinMin = 60, story = EdStory(title, "https://nhk.example/1", "NHK World", at = at))

    @Test
    fun `what the Lobster sends is read in bounds`() {
        val text = Editions.json.encodeToString(
            BreakingOut.serializer(),
            out("b-1", now).copy(
                outlets = 400,
                story = EdStory("x".repeat(500), "javascript:alert(1)", "NHK", articles = List(40) { EdStory("a$it", "https://a.example/$it", "O$it") })
            )
        )
        val b = Breaking.parse(text)!!
        assertEquals(99, b.outlets)
        assertEquals(240, b.story.title.length)
        assertEquals("", b.story.url)
        assertEquals(Breaking.MAX_ARTICLES, b.story.articles.size)
        assertNull(Breaking.parse("""{"format":"slothexpress-plan","v":1}"""))
        assertNull(Breaking.parse("not json"))
    }

    @Test
    fun `kept two days, newest first, and the banner until dismissed`() {
        val old = out("old", now - 50L * 3_600_000)
        val earlier = out("earlier", now - 13L * 3_600_000, "Senate passes the bill")
        var list = Breaking.keep(emptyList(), old, now - 49L * 3_600_000)
        list = Breaking.keep(list, earlier, now)
        assertEquals(listOf("earlier"), list.map { it.out.id })
        // Half a day old: kept, but no banner.
        assertNull(Breaking.banner(list, now))
        list = Breaking.keep(list, out("new", now - 60_000), now)
        assertEquals("new", Breaking.banner(list, now)!!.out.id)
        // The same one again isn't kept twice.
        assertEquals(2, Breaking.keep(list, out("new", now - 60_000), now).size)
        val dismissed = list.map { if (it.out.id == "new") it.copy(dismissed = true) else it }
        assertNull(Breaking.banner(dismissed, now))
        assertEquals("Breaking · 9 outlets in the last hour · 09:11", Breaking.kicker(list.first().out, utc))
        // Its clean text opens from the breaking stories, by key.
        val key = Editions.storyKey(list.first().out.story)
        assertEquals("Strong earthquake strikes off Hokkaido", Editions.findByKey(Breaking.asPaper(list).edition, key)!!.title)
    }

    @Test
    fun `settings in bounds, and sent with the plan`() {
        val b = Breaking.bounded(BreakingPlan(on = true, outlets = 1, withinMin = 200, everyMin = 50, about = "?", quietTo = 9_999))
        assertEquals(3, b.outlets)
        assertEquals(120, b.withinMin)
        assertEquals(60, b.everyMin)
        assertEquals(Breaking.ANY, b.about)
        assertEquals(24 * 60 - 1, b.quietTo)
        val setup = EditionSetup(plan = EditionPlan(early = true, breaking = BreakingPlan(on = true, outlets = 6), sections = listOf(EditionSection(name = "World", sources = listOf("top")))))
        val text = Editions.planOrder(setup, now = false, at = 1)!!
        assertTrue("\"early\":true" in text && "\"breaking\":{" in text && "\"outlets\":6" in text)
        // Off and default: nothing extra is sent.
        val plain = Editions.planOrder(EditionSetup(plan = EditionPlan(sections = setup.plan.sections)), now = false, at = 1)!!
        assertFalse("early" in plain || "breaking" in plain)
        assertEquals(10, Editions.bounded(EditionSetup(plan = EditionPlan(breaking = BreakingPlan(outlets = 50)))).plan.breaking.outlets)
    }

    @Test
    fun `the dateline opens to when it was ready and how far the summaries are`() {
        val made = now
        val e = EditionOut(id = "p", name = "Morning", made = made, started = made - 12 * 60_000L)
        assertEquals(12 * 60_000L, Timing.took(e))
        assertEquals(12, Timing.usualMinutes(listOf(9 * 60_000L, 12 * 60_000L, 45 * 60_000L)))
        assertNull(Timing.usualMinutes(emptyList()))
        assertEquals(
            listOf("Ready" to "09:12", "Gathered" to "from 09:00, 12 min (usually 12)", "Summaries" to "5 of 7, the last at 09:20", "To listen" to "about 9 min"),
            Timing.details(e, 12, 5, 7, made + 8 * 60_000L, 9, utc)
        )
        // From an older Lobster: only the summaries; with nothing to say, nothing to open.
        assertEquals(listOf("Summaries" to "0 of 3"), Timing.details(e.copy(started = 0), null, 0, 3, 0, 0, utc))
        assertTrue(Timing.details(e.copy(started = 0), null, 0, 0, 0, 0, utc).isEmpty())
        assertEquals(0L, Timing.took(e.copy(started = 0)))
    }

    @Test
    fun `the stories that get a summary, never a round-up`() {
        fun st(t: String, outlets: Int, articles: Int) = EdStory(t, "https://x.example/" + t.hashCode(), "O", outlets = outlets, articles = List(articles) { EdStory("a$it", "https://a.example/$t$it", "A$it") })
        val e = EditionOut(
            id = "p", name = "Morning", made = 1,
            top = listOf(st("ECB holds rates", 5, 3), st("The week in review: ECB, gold", 4, 2), st("Quiet day", 1, 0)),
            sections = listOf(EdSection("Markets", listOf(st("Gold at a record", 3, 2), st("A lone story", 1, 0))))
        )
        val words = Roundups.words(EditionSetup())
        assertEquals(listOf("ECB holds rates"), Briefs.targets(e, Briefs.TOP, words).map { it.title })
        assertEquals(listOf("ECB holds rates", "Gold at a record"), Briefs.targets(e, Briefs.ALL, words).map { it.title })
        assertTrue(Briefs.targets(e, Briefs.OFF, words).isEmpty())
    }
}
