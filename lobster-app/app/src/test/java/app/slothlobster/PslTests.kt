package app.slothlobster

import app.slothlobster.jobs.FeedHealth
import app.slothlobster.jobs.FeedHealth.Fetch
import app.slothlobster.jobs.Psl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

/** 1.42: the pinned Public Suffix List, and feeds whose stories drift to a new site. */
class PslTests {
    private fun asset(name: String): File =
        listOf("src/main/assets/psl/$name", "main/assets/psl/$name", "app/src/main/assets/psl/$name").map(::File).first { it.isFile }

    @Test
    fun `the bundled list is the pinned one`() {
        val pinned = asset("PINNED").readLines().first { it.startsWith("public_suffix_list.dat sha256 ") }.substringAfterLast(' ')
        val sha = MessageDigest.getInstance("SHA-256").digest(asset("public_suffix_list.dat").readBytes()).joinToString("") { "%02x".format(it) }
        assertEquals(pinned, sha)
    }

    @Test
    fun `the list's rules, exceptions and private section`() {
        val r = Psl.parse(asset("public_suffix_list.dat").readText())
        assertEquals("bbc.co.uk", Psl.registrable("news.bbc.co.uk", r))
        assertEquals("rthk.gov.hk", Psl.registrable("news.rthk.gov.hk", r))
        assertEquals("nikkei.co.jp", Psl.registrable("asia.nikkei.co.jp", r))
        assertEquals("folha.com.br", Psl.registrable("www1.folha.com.br", r))
        assertEquals("reuters.com", Psl.registrable("feeds.reuters.com", r))
        // Private section: each publisher on a blogging host is its own site.
        assertEquals("someone.blogspot.com", Psl.registrable("someone.blogspot.com", r))
        // Not every host is in it: substack.com isn't, so all of it is one site.
        assertEquals("substack.com", Psl.registrable("someone.substack.com", r))
        assertEquals("me.github.io", Psl.registrable("me.github.io", r))
        // A suffix alone owns nothing.
        assertNull(Psl.registrable("co.uk", r))
        // Wildcards and their exceptions (from the list's own test cases).
        val t = Psl.parse("ck\n*.ck\n!www.ck\nkobe.jp\n*.kobe.jp\n!city.kobe.jp")
        assertEquals("www.ck", Psl.registrable("www.ck", t))
        assertEquals("b.test.ck", Psl.registrable("a.b.test.ck", t))
        assertEquals("city.kobe.jp", Psl.registrable("www.city.kobe.jp", t))
        assertEquals("example.com", Psl.registrable("a.example.com", t))
    }

    @Test
    fun `a feed whose stories suddenly link elsewhere has moved`() {
        val now = 100L * 24 * 60 * 60 * 1000
        val day = 24L * 60 * 60 * 1000
        val url = "https://example.co.uk/rss"
        val steady = (1..6).map { Fetch(now - it * day / 2, true, 12, "example.co.uk", linkTop = "example.co.uk", linkShare = 0.9f) }.reversed()
        val h = FeedHealth.assess(url, steady + Fetch(now, true, 12, "example.co.uk", linkTop = "promo.net", linkShare = 0.8f), now)
        assertEquals(FeedHealth.Why.MOVED, h.setAside)
        assertTrue(h.detail.contains("promo.net"))
        // An aggregator, whose links were never mostly one site, isn't flagged.
        val agg = (1..6).map { Fetch(now - it * day / 2, true, 30, "news.google.com", linkTop = "a.com", linkShare = 0.2f) }.reversed()
        assertNull(FeedHealth.assess(url, agg + Fetch(now, true, 30, "news.google.com", linkTop = "b.com", linkShare = 0.6f), now).setAside)
    }
}
