package app.slothlobster.jobs

/**
 * (1.40) How each feed has behaved lately, and when one is set aside. A feed is a source the
 * Lobster doesn't control: it can break, move, or be taken over and start pushing stories. Each
 * fetch is logged ([Fetch]); [assess] reads the last two weeks of them:
 *
 * - **failing**: half or more of at least six fetches failed (shown, never set aside: it just
 *   brings nothing);
 * - **set aside** (quarantined) when it moved to another site (it now ends at a different
 *   registrable domain from where its earlier fetches ended), spiked (its latest fetch brought
 *   three times its usual number of stories, and at least 15), or carried a model's chat markers
 *   in its text.
 *
 * A feed set aside is still read, so it can show it's well again, but brings nothing into a
 * paper. A spike lets itself back in after [CLEAN_TO_RELEASE] clean reads in a row; a move or
 * markers only when you say so. Plain arithmetic on counts: nothing a feed sends is run or obeyed.
 */
object FeedHealth {
    /** One fetch of a feed: when, whether it worked, how many stories, the host it ended at, and chat markers found in it. */
    @kotlinx.serialization.Serializable
    data class Fetch(val at: Long, val ok: Boolean, val items: Int = 0, val host: String = "", val markers: Int = 0)

    /** (1.40) A feed set aside: why, what was seen, since when, and the clean reads since. */
    @kotlinx.serialization.Serializable
    data class Aside(val why: Why, val detail: String, val since: Long, val clean: Int = 0)

    @kotlinx.serialization.Serializable
    enum class Why { MOVED, SPIKED, MARKED }

    const val CLEAN_TO_RELEASE = 2
    /** Fetches kept per feed, and feeds kept. */
    const val MAX_FETCHES = 40
    const val MAX_FEEDS = 200

    /**
     * Model chat markers, which no news story carries: a feed with them is trying to speak to a
     * model. Counted, never obeyed (SlothLlama also defuses them in anything it reads).
     */
    private val MARKERS = Regex(
        "<\\|(?:im_start|im_end|eot_id|start_header_id|end_header_id|system|user|assistant|endoftext)\\|>|\\[/?INST]|<<SYS>>|</?start_of_turn>|<end_of_turn>",
        RegexOption.IGNORE_CASE
    )

    /** How many model chat markers [text] holds. */
    fun markersIn(text: String): Int = MARKERS.findAll(text).count()

    /** [log] with [fetch] added: only the last two weeks, at most [MAX_FETCHES]. */
    fun record(log: List<Fetch>, fetch: Fetch): List<Fetch> =
        (log + fetch).filter { fetch.at - it.at in 0..WINDOW_MS }.takeLast(MAX_FETCHES)

    /**
     * What's set aside after a fetch: [was] (or null) and [health] from [assess] with that fetch.
     * A new reason sets it aside; a spike counts clean reads and lets itself back in.
     */
    fun next(was: Aside?, health: Health, latest: Fetch): Aside? {
        health.setAside?.let { why -> return if (was != null && was.why == why) was.copy(clean = 0, detail = health.detail) else Aside(why, health.detail, latest.at) }
        if (was == null) return null
        if (was.why != Why.SPIKED) return was
        if (!latest.ok) return was
        val clean = was.clean + 1
        return if (clean >= CLEAN_TO_RELEASE) null else was.copy(clean = clean)
    }

    data class Health(
        val fetches: Int,
        val failures: Int,
        /** Its usual number of stories a fetch (the median of the fetches before the latest that worked). */
        val usual: Int,
        val latest: Int,
        val failing: Boolean,
        /** Why it should be set aside now, or null. */
        val setAside: Why?,
        val detail: String
    )

    const val WINDOW_MS = 14L * 24 * 60 * 60 * 1000
    const val MIN_FOR_FAILING = 6
    const val SPIKE_TIMES = 3
    const val SPIKE_LEAST = 15
    const val MIN_FOR_SPIKE = 5
    const val MIN_FOR_MOVED = 3

    fun assess(feedUrl: String, log: List<Fetch>, now: Long): Health {
        val recent = log.filter { now - it.at in 0..WINDOW_MS }.sortedBy { it.at }
        val failures = recent.count { !it.ok }
        val worked = recent.filter { it.ok }
        val latest = worked.lastOrNull()
        val before = worked.dropLast(1).map { it.items }.sorted()
        val usual = if (before.isEmpty()) 0 else before[before.size / 2]
        val failing = recent.size >= MIN_FOR_FAILING && failures * 2 >= recent.size
        // Where its earlier fetches ended (the feed's own site, or the site it has always sent
        // readers to): a feed that always redirects isn't "moved", one that starts to is.
        val earlierHosts = worked.dropLast(1).map { registrable(it.host) }.filter { it.isNotBlank() }
        val home = earlierHosts.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key?.takeIf { earlierHosts.size >= MIN_FOR_MOVED }
        val feedHome = registrable(hostOf(feedUrl))
        val moved = latest?.takeIf { home != null && it.host.isNotBlank() && registrable(it.host).let { r -> r != home && r != feedHome } }
        val spiked = latest != null && before.size >= MIN_FOR_SPIKE && latest.items >= SPIKE_LEAST && latest.items > SPIKE_TIMES * maxOf(usual, 1)
        val marked = recent.firstOrNull { it.markers > 0 }
        val why = when {
            moved != null -> Why.MOVED
            marked != null -> Why.MARKED
            spiked -> Why.SPIKED
            else -> null
        }
        val detail = when (why) {
            Why.MOVED -> "It now sends the Lobster to ${moved!!.host.take(60)}"
            Why.MARKED -> "${marked!!.markers} model marker${if (marked.markers == 1) "" else "s"} found in its text"
            Why.SPIKED -> "${latest!!.items} stories at once, against a usual $usual"
            null -> if (failing) "$failures of ${recent.size} fetches failed" else ""
        }
        return Health(recent.size, failures, usual, latest?.items ?: 0, failing, why, detail)
    }

    /** The host part of a link, lower case ("" if it has none). */
    fun hostOf(url: String): String =
        url.substringAfter("://", "").substringBefore('/').substringBefore('?').substringBefore(':').lowercase().removePrefix("www.")

    /** The part of a host that a site owns: "news.bbc.co.uk" is "bbc.co.uk", "feeds.reuters.com" is "reuters.com". */
    fun registrable(host: String): String {
        val labels = host.lowercase().trim('.').split('.').filter { it.isNotEmpty() }
        if (labels.size <= 2) return labels.joinToString(".")
        val lastTwo = labels.takeLast(2).joinToString(".")
        return if (lastTwo in SECOND_LEVEL) labels.takeLast(3).joinToString(".") else lastTwo
    }

    /** Two-part suffixes under which a site's own name is the third label. */
    private val SECOND_LEVEL = setOf(
        "co.uk", "org.uk", "ac.uk", "gov.uk", "com.au", "net.au", "org.au", "co.jp", "ne.jp", "or.jp", "com.hk", "org.hk",
        "com.cn", "com.tw", "co.kr", "com.sg", "com.br", "com.mx", "com.ar", "com.co", "com.ve", "com.pe", "co.nz", "co.in",
        "co.za", "com.tr", "com.es", "gob.mx", "gob.es", "gov.hk"
    )
}
