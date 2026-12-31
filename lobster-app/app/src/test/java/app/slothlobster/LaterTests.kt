package app.slothlobster

import app.slothlobster.jobs.EditionSection
import app.slothlobster.jobs.Editions
import app.slothlobster.web.FeedItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.19: a "Later only" section's stories stay out of the top stories. */
class LaterTests {

    // (1.46.7) Since 1.26 each other outlet comes with its own article (others); also only names
    // them. The test gave AP in also alone, so the pool could never hold AP: it failed from 1.26,
    // unseen until 2.92.0 made these tests stop the build.
    private fun kept(vararg titles: String) = Editions.Sifted(
        kept = titles.map {
            val slug = it.lowercase().replace(' ', '-')
            Editions.Candidate(
                "Reuters", FeedItem(it, "https://example.com/$slug"), also = listOf("AP"),
                others = listOf("AP" to FeedItem(it, "https://ap.example.com/$slug"))
            )
        },
        left = emptyList(), folded = 0, looked = titles.size
    )

    @Test
    fun `a later-only section gives nothing to the top stories`() {
        val sections = listOf(
            EditionSection("Markets", count = 2),
            EditionSection("Long reads", count = 2, to = "later"),
            EditionSection("Tech", count = 1, to = "both")
        )
        val pool = Editions.topPool(sections, listOf(kept("Gold up", "Silver up", "Copper up", "Tin up", "Zinc up"), kept("A long read"), kept("Chips", "Phones", "Laptops")))
        val titles = pool.map { it.second.title }.distinct()
        // Twice what each section shows, every outlet that told it.
        assertEquals(listOf("Gold up", "Silver up", "Copper up", "Tin up", "Chips", "Phones"), titles)
        assertTrue(pool.none { it.second.title == "A long read" })
        assertEquals(setOf("Reuters", "AP"), pool.map { it.first }.toSet())
    }
}
