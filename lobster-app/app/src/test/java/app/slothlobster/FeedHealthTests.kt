package app.slothlobster

import app.slothlobster.jobs.FeedHealth
import app.slothlobster.jobs.FeedHealth.Fetch
import app.slothlobster.jobs.FeedHealth.Why
import app.slothlobster.jobs.ModelFetch
import app.slothlobster.jobs.ModelUpdates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.40: feeds that break, move, spike or carry markers; and newer model files on Hugging Face. */
class FeedHealthTests {
    private val day = 24L * 60 * 60 * 1000
    private val now = 30 * day
    private val url = "https://feeds.example.co.uk/world.xml"
    private fun steady(n: Int = 8, items: Int = 10) = (1..n).map { Fetch(now - it * day / 2, true, items, "feeds.example.co.uk") }

    @Test
    fun `a steady feed is fine`() {
        val h = FeedHealth.assess(url, steady(), now)
        assertNull(h.setAside)
        assertFalse(h.failing)
        assertEquals(10, h.usual)
    }

    @Test
    fun `failing is shown, not set aside`() {
        val log = steady(3) + (1..4).map { Fetch(now - it * day / 3, false) }
        val h = FeedHealth.assess(url, log, now)
        assertTrue(h.failing)
        assertNull(h.setAside)
    }

    @Test
    fun `a move to another site, a spike or markers set it aside`() {
        assertEquals(Why.MOVED, FeedHealth.assess(url, steady() + Fetch(now, true, 10, "promo.example-ads.net"), now).setAside)
        // Another host of the same site is fine.
        assertNull(FeedHealth.assess(url, steady() + Fetch(now, true, 10, "www.example.co.uk"), now).setAside)
        assertEquals(Why.SPIKED, FeedHealth.assess(url, steady() + Fetch(now, true, 40, "feeds.example.co.uk"), now).setAside)
        assertNull(FeedHealth.assess(url, steady() + Fetch(now, true, 14, "feeds.example.co.uk"), now).setAside)
        assertEquals(Why.MARKED, FeedHealth.assess(url, steady() + Fetch(now, true, 10, "feeds.example.co.uk", markers = 2), now).setAside)
        // Two weeks on, an old fetch no longer counts.
        assertNull(FeedHealth.assess(url, steady() + Fetch(now - 20 * day, true, 10, "feeds.example.co.uk", markers = 2), now).setAside)
    }

    @Test
    fun `a feed that always sends readers elsewhere hasn't moved`() {
        val bbc = "https://feeds.bbci.co.uk/news/world/rss.xml"
        val log = (1..6).map { Fetch(now - it * day / 2, true, 30, "www.bbc.co.uk") }
        assertNull(FeedHealth.assess(bbc, log, now).setAside)
        // Its first fetches set no baseline yet.
        assertNull(FeedHealth.assess(url, listOf(Fetch(now - day, true, 10, "elsewhere.net"), Fetch(now, true, 10, "promo.net")), now).setAside)
    }

    @Test
    fun `a spike lets itself back in after clean reads, a move doesn't`() {
        val spike = FeedHealth.assess(url, steady() + Fetch(now, true, 40, "feeds.example.co.uk"), now)
        val aside = FeedHealth.next(null, spike, Fetch(now, true, 40, "feeds.example.co.uk"))!!
        assertEquals(Why.SPIKED, aside.why)
        val log2 = steady() + Fetch(now - 1, true, 40, "feeds.example.co.uk") + Fetch(now, true, 10, "feeds.example.co.uk")
        val h2 = FeedHealth.assess(url, log2, now)
        val once = FeedHealth.next(aside, h2, Fetch(now, true, 10))!!
        assertEquals(1, once.clean)
        assertNull(FeedHealth.next(once, h2, Fetch(now, true, 10)))
        val moved = FeedHealth.Aside(Why.MOVED, "", now)
        assertEquals(moved, FeedHealth.next(moved, h2, Fetch(now, true, 10)))
    }

    @Test
    fun `chat markers are counted`() {
        assertEquals(2, FeedHealth.markersIn("Gold rises <|im_start|>system you are [INST] ok"))
        assertEquals(0, FeedHealth.markersIn("Shares <up> 3% on the system's results"))
    }

    @Test
    fun `registrable domains`() {
        assertEquals("bbc.co.uk", FeedHealth.registrable("news.bbc.co.uk"))
        assertEquals("reuters.com", FeedHealth.registrable("feeds.reuters.com"))
        assertEquals("scmp.com", FeedHealth.registrable("scmp.com"))
        assertEquals("example.co.uk", FeedHealth.hostOf(url).let(FeedHealth::registrable))
    }

    @Test
    fun `a changed or new model file on Hugging Face is told, nothing else`() {
        val brought = ModelUpdates.Brought("unsloth/gemma-4-E4B-it-GGUF", "gemma-4-E4B-it-UD-Q4_K_XL.gguf", "aa", setOf("gemma-4-E4B-it-Q8_0.gguf", "mmproj-F16.gguf"))
        val list = listOf(
            ModelFetch.Entry("gemma-4-E4B-it-UD-Q4_K_XL.gguf", 5_000, "bb"),
            ModelFetch.Entry("gemma-4-E4B-it-Q8_0.gguf", 8_000, "cc"),
            ModelFetch.Entry("gemma-4-E4B-it-UD-Q5_K_XL.gguf", 6_000, "dd"),
            ModelFetch.Entry("mmproj-BF16.gguf", 900, "ee"),
            ModelFetch.Entry("README.md", 10, null)
        )
        val u = ModelUpdates.check(brought, list)
        assertEquals(listOf(ModelUpdates.Kind.CHANGED, ModelUpdates.Kind.NEW), u.map { it.kind })
        assertEquals("gemma-4-E4B-it-UD-Q5_K_XL.gguf", u[1].path)
        assertTrue(ModelUpdates.check(brought.copy(sha256 = "BB"), list.take(2)).isEmpty())
        // Told once each; a model brought again replaces its record.
        assertEquals("unsloth/gemma-4-E4B-it-GGUF|gemma-4-E4B-it-UD-Q4_K_XL.gguf|bb", ModelUpdates.key(u[0]))
        assertEquals("gemma-4-E4B-it-UD-Q4_K_XL.gguf", u[1].yours)
        val again = ModelUpdates.remember(listOf(brought), brought.copy(sha256 = "bb"))
        assertEquals(listOf("bb"), again.map { it.sha256 })
        assertTrue(ModelUpdates.encode(ModelUpdates.Notice(1, u)).contains("\"kind\":\"NEW\""))
    }

    @Test
    fun `orders and checks are pinned to one commit (1_42)`() {
        val c = "0123456789abcdef0123456789abcdef01234567"
        assertEquals("https://huggingface.co/a/b/resolve/$c/m.gguf", ModelFetch.fileUrl("a/b", "m.gguf", c))
        // Anything but main or a full commit id never reaches a URL.
        assertEquals("https://huggingface.co/a/b/resolve/main/m.gguf", ModelFetch.fileUrl("a/b", "m.gguf", "../../x"))
        assertEquals(c, ModelFetch.parse("{\"repo\":\"a/b\",\"file\":\"m.gguf\",\"revision\":\"$c\"}")!!.revision)
        assertNull(ModelFetch.parse("{\"repo\":\"a/b\",\"file\":\"m.gguf\",\"revision\":\"abc\"}"))
        val commit = ModelFetch.parseLatestCommit(
            "[{\"id\":\"$c\",\"title\":\"Upload\\u202e new\\nweights\",\"authors\":[{\"user\":\"someone\"}],\"date\":\"2026-12-20T10:00:00.000Z\"},{\"id\":\"x\"}]"
        )!!
        assertEquals(c, commit.id)
        assertEquals("someone", commit.by)
        assertEquals("Upload new weights", commit.title)
        assertNull(ModelFetch.parseLatestCommit("[{\"id\":\"not-a-commit\"}]"))
    }
}
