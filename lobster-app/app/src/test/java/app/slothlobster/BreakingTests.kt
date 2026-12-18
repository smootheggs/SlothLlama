package app.slothlobster

import app.slothlobster.jobs.Breaking
import app.slothlobster.jobs.BreakingPlan
import app.slothlobster.jobs.EditionCorner
import app.slothlobster.jobs.EditionPlan
import app.slothlobster.jobs.Editions
import app.slothlobster.jobs.Sift
import app.slothlobster.web.FeedItem
import app.slothlobster.web.Feeds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.29: breaking headlines between papers. */
class BreakingTests {

    private val now = 1_800_000_000_000L
    private val min = 60_000L

    private fun item(title: String, outlet: String, agoMin: Long, link: String = "https://${outlet.lowercase().replace(' ', '-')}.example/" + title.hashCode()) =
        outlet to FeedItem(title, link, "", at = now - agoMin * min, outlet = outlet)

    @Test
    fun `a look is due by the plan, and quiet hours may run past midnight`() {
        val on = EditionPlan(breaking = BreakingPlan(on = true, everyMin = 30))
        assertTrue(Breaking.due(on, 0, now))
        assertFalse(Breaking.due(on, now - 20 * min, now))
        assertTrue(Breaking.due(on, now - 29 * min, now))
        assertFalse(Breaking.due(on.copy(on = false), 0, now))
        assertFalse(Breaking.due(EditionPlan(), 0, now))
        val b = BreakingPlan(quietFrom = 23 * 60, quietTo = 7 * 60)
        assertTrue(Breaking.quiet(b, 23 * 60 + 30))
        assertTrue(Breaking.quiet(b, 3 * 60))
        assertFalse(Breaking.quiet(b, 7 * 60))
        assertFalse(Breaking.quiet(b.copy(quietFrom = 0, quietTo = 0), 3 * 60))
        // In bounds as it arrives.
        val wild = Breaking.bounded(BreakingPlan(outlets = 99, withinMin = 7, everyMin = 1, about = "everything", quietFrom = -5))
        assertEquals(10, wild.outlets)
        assertEquals(30, wild.withinMin)
        assertEquals(15, wild.everyMin)
        assertEquals(Breaking.ANY, wild.about)
        assertEquals(0, wild.quietFrom)
        // The paper's language, then its corners' that can be searched by their words.
        val p = EditionPlan(corners = listOf(EditionCorner("zh", "中文"), EditionCorner("de", "Deutsch"), EditionCorner("fr", "Français"), EditionCorner("es", "Español")))
        assertEquals(listOf("en", "de", "fr"), Breaking.langs(p))
    }

    @Test
    fun `fresh stories are searched for, not old, muted, round-ups or sent before`() {
        val items = listOf(
            item("Strong earthquake strikes off Hokkaido, tsunami warning issued", "NHK World", 20),
            item("Senate passes the spending bill after a late deal", "AP", 300),
            item("The week in review: Hokkaido, the Fed and gold", "Weekly", 10),
            item("Gold jumps as traders weigh the Fed's next move", "Reuters", 15),
            item("Hokkaido earthquake: tsunami warning issued for the coast", "Kyodo", 5),
        )
        val roundups = listOf("week in review").map(Sift::word)
        val c = Breaking.candidates(items, now, 60 * min, emptyList(), emptySet(), listOf(Sift.word("gold")), emptySet(), roundups)
        assertEquals(listOf("Kyodo", "NHK World"), c.map { it.first })
        // The same story sent before isn't a candidate again, by its words.
        val sent = listOf(Breaking.key("Strong earthquake strikes off Hokkaido, tsunami warning issued"))
        val again = Breaking.candidates(items, now, 60 * min, sent, emptySet(), emptyList(), emptySet(), roundups)
        assertTrue(again.none { it.first == "NHK World" })
        // In a paper already: not breaking.
        val inPaper = setOf(items[0].second.link.lowercase())
        assertTrue(Breaking.candidates(items, now, 60 * min, emptyList(), inPaper, emptyList(), emptySet(), roundups).none { it.first == "NHK World" })
    }

    @Test
    fun `it's breaking when enough outlets told it within the time`() {
        val lead = Editions.story("NHK World", items1[0].second)
        val found = listOf(
            item("Earthquake off Hokkaido prompts tsunami warning", "Reuters", 30),
            item("Hokkaido earthquake: tsunami warning for Japan's north", "BBC", 25),
            item("Tsunami warning after strong Hokkaido earthquake", "CNN", 40),
            item("Japan issues tsunami warning after Hokkaido earthquake", "Guardian", 50),
            item("Hokkaido earthquake tsunami warning, explained", "Old Times", 200),
            item("Gold jumps as traders weigh the Fed", "Bloomberg", 10),
        )
        val (story, n) = Breaking.counted(lead, found, now, 60 * min)
        assertEquals(5, n)
        assertEquals(5, story.outlets)
        assertTrue(story.articles.none { it.outlet == "Old Times" || it.outlet == "Bloomberg" })
        assertTrue(Breaking.breaking(BreakingPlan(outlets = 5), n))
        assertFalse(Breaking.breaking(BreakingPlan(outlets = 6), n))
        // An hour's search: "when:1h".
        assertTrue("when%3A1h" in Feeds.newsSearch("Hokkaido earthquake", hours = 1))
        // Sent as JSON in its own format.
        val out = Editions.encodeBreaking(app.slothlobster.jobs.BreakingOut(id = "b", at = now, outlets = n, withinMin = 60, story = story))
        assertTrue(out.startsWith("{\"format\":\"slothexpress-breaking\""))
    }

    private val items1 = listOf(item("Strong earthquake strikes off Hokkaido, tsunami warning issued", "NHK World", 20))
}
