package app.slothlobster

import app.slothlobster.core.Delivered
import app.slothlobster.core.Find
import app.slothlobster.core.Job
import app.slothlobster.core.Radio
import app.slothlobster.core.Saved
import app.slothlobster.core.Station
import app.slothlobster.core.Watch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** (1.23) Search everything: matching, order, recents and groups. */
class FindTests {
    private fun saved() = Saved(
        delivered = listOf(
            Delivered("d1", "ECB rate decision", "research", at = 100, subtitle = "12 sources"),
            Delivered("d2", "Zürich gold vaults", "document", at = 300),
            Delivered("d3", "Why the ECB waited", "document", at = 200)
        ),
        jobs = listOf(
            Job(id = "j1", kind = "research", text = "ECB rate decision\nextra search", createdAt = 50),
            Job(id = "j2", kind = "fetch", text = "https://example.com/zurich", createdAt = 60)
        ),
        watches = listOf(Watch(id = "w1", target = "https://www.hkma.gov.hk/eng/news", title = "HKMA press releases", createdAt = 10)),
        radio = Radio(
            favourites = listOf(Station(id = "s1", name = "RTHK Radio 1", stream = "https://a", language = "cantonese", country = "HK", tags = "news, talk, public")),
            recent = listOf(
                Station(id = "s1", name = "RTHK Radio 1", stream = "https://a"),
                Station(id = "s2", name = "Deutschlandfunk", stream = "https://b", language = "german", tags = "news")
            )
        )
    )

    @Test fun everyWordMustAppearInAnyOrderAndCase() {
        val hits = Find.search(saved(), "decision ecb")
        assertEquals(listOf("d1", "j1"), hits.map { it.id })
        assertTrue(Find.search(saved(), "ecb nothing-like-this").isEmpty())
        assertTrue(Find.search(saved(), "   ").isEmpty())
    }

    @Test fun accentsAreIgnored() {
        assertEquals(listOf("d2", "j2"), Find.search(saved(), "zurich").map { it.id })
        assertEquals(listOf("d2"), Find.search(saved(), "ZÜRICH vaults").map { it.id })
    }

    @Test fun aTitleStartingWithTheWordComesFirstThenNewest() {
        // "ECB rate decision" starts with ecb; "Why the ECB waited" is newer but only has it.
        assertEquals(listOf("d1", "j1", "d3"), Find.search(saved(), "ecb").map { it.id })
    }

    @Test fun watchesAndStationsAreFoundByWhatTheyreAbout() {
        assertEquals(listOf("w1"), Find.search(saved(), "hkma").map { it.id })
        val news = Find.search(saved(), "news")
        assertEquals(listOf("w1", "s1", "s2"), news.map { it.id })
        val rthk = news.first { it.id == "s1" }
        assertEquals("cantonese · HK · news, talk", rthk.detail)
    }

    @Test fun anOrderShowsItsFirstLineAndKind() {
        val j = Find.search(saved(), "extra search").single()
        assertEquals(Find.Kind.ORDER, j.kind)
        assertEquals("ECB rate decision", j.title)
        assertEquals("Research", j.detail)
    }

    @Test fun recentsAreTheLatestCatchesThenOrders() {
        assertEquals(listOf("d2", "d3", "d1", "j2", "j1"), Find.recent(saved()).map { it.id })
    }

    /** (1.46.5) An order and what it brought back are one thing, and so are repeats by name. */
    @Test fun recentsSayEachThingOnce() {
        val s = Saved(
            delivered = listOf(
                Delivered("p1", "Morning edition", "edition", at = 100, jobId = "e1"),
                Delivered("p2", "Morning edition", "edition", at = 200, jobId = "e2"),
                Delivered("c1", "Gold in Asia", "research", at = 150, jobId = "r1")
            ),
            jobs = listOf(
                Job(id = "e2", kind = "brief", text = "Morning edition", createdAt = 190),
                Job(id = "r1", kind = "research", text = "Gold in Asia", createdAt = 140),
                Job(id = "r2", kind = "research", text = "Silver demand", createdAt = 160),
                Job(id = "r3", kind = "research", text = "silver demand", createdAt = 170),
                Job(id = "f1", kind = "fetch", text = "Silver demand", createdAt = 120)
            )
        )
        assertEquals(listOf("p2", "c1", "r3", "f1"), Find.recent(s).map { it.id })
    }

    @Test fun groupsFollowTheKindsOrder() {
        val g = Find.grouped(Find.search(saved(), "news"))
        assertEquals(listOf(Find.Kind.WATCH, Find.Kind.STATION), g.map { it.first })
        assertEquals(2, g[1].second.size)
    }

    @Test fun manyHitsAreCut() {
        val many = Saved(delivered = (1..100).map { Delivered("d$it", "Gold note $it", "note", at = it.toLong()) })
        assertEquals(Find.MAX_HITS, Find.search(many, "gold").size)
        assertEquals("d100", Find.search(many, "gold").first().id)
    }
}
