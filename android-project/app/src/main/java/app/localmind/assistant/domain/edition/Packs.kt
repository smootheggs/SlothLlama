package app.localmind.assistant.domain.edition

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.text.Normalizer

/*
 * (2.6) Source packs: sets of feeds for your sections, kept in the Express's settings, so adding
 * sources never needs a new build. A pack is yours ("Your feeds", added one at a time) or read from
 * a file: an OPML file from another news reader, Kagi News's list of community feeds
 * (kite_feeds.json), or a pack the Express saved. A file's feeds come in categories; you say which
 * of your sections each category feeds, and only those feeds are kept.
 *
 * The packs travel to the Lobster inside the plan as [PoolFeed]s (SlothLobster 1.25), each named for
 * its section; the Lobster reads them with the section's own links and judges them by its rules.
 * A file is data: read with plain string and JSON parsing (no XML parser, no DTDs, nothing run),
 * within the bounds below. Links are https only; the Lobster checks each again before reading it.
 */

/** A pack feed as sent to the Lobster: its link and its section's name. */
@Serializable
data class PoolFeed(val u: String, val s: String)

/** A feed in a pack: its link, its name if the file gave one, and the section it feeds (by id). */
@Serializable
data class PackFeed(val url: String, val name: String = "", val section: String = "")

@Serializable
data class SourcePack(
    val id: String,
    val name: String,
    /** Who made it, as the file says: shown with the pack, and kept when it's saved again. */
    val credit: String = "",
    val on: Boolean = true,
    val feeds: List<PackFeed> = emptyList(),
    val at: Long = 0
)

/** A file's category ("World", "Hong Kong") and its feeds, before you choose where they go. */
data class PackCategory(val name: String, val lang: String = "", val feeds: List<PackFeed>)

/** A file read for importing: what it's called, who made it, what kind of file, and its categories. */
data class ImportedPack(val name: String, val credit: String, val from: String, val categories: List<PackCategory>) {
    val feedCount: Int get() = categories.sumOf { it.feeds.size }
}

/**
 * The pack feeds as they'll be sent: [feeds] for the Lobster; per section (by id) how many it
 * reads, and how many were left over its allowance.
 */
data class Pool(val feeds: List<PoolFeed>, val read: Map<String, Int>, val over: Map<String, Int>)

/** (2.6) What a feed answered when the Lobster tested it (a "feed-test" catch). */
data class FeedTest(
    val url: String,
    val name: String = "",
    /** "feed", or "page" for a page that lists stories. */
    val kind: String = "",
    val items: Int = 0,
    val newest: Long = 0,
    val titles: List<String> = emptyList(),
    val outlets: List<String> = emptyList(),
    val clean: Boolean = false,
    val why: String = "",
    val problem: String = ""
)

object Packs {
    const val FORMAT = "slothexpress-pack"
    const val TEST_FORMAT = "slothexpress-feedtest"
    /** The pack your own feeds go to, one at a time. */
    const val MINE = "mine"
    const val MINE_NAME = "Your feeds"

    const val MAX_PACKS = 12
    const val MAX_PACK_FEEDS = 400
    /** A file to import: Kagi's list is about 750 KB; settings files are smaller. */
    const val MAX_FILE_CHARS = 4_000_000
    const val MAX_CATEGORIES = 3_000
    const val MAX_CATEGORY_FEEDS = 200
    /** What the Lobster reads of the packs: per section (besides its own links), and in all. */
    const val MAX_PER_SECTION = 16
    const val MAX_POOL = 240
    private const val MAX_NESTING = 50

    const val KAGI_CREDIT = "Kagi News community feeds (github.com/kagisearch/kite-public, MIT licence)"

    private val json = Json { ignoreUnknownKeys = true }

    /** A feed link as kept: https (an http link is asked for over https), a host with a dot, no spaces; else null. */
    fun feedUrl(raw: String): String? {
        val t = raw.trim()
        if (t.isEmpty() || t.length > 500 || t.any { it.isWhitespace() || it.isISOControl() }) return null
        val u = when {
            t.startsWith("https://", ignoreCase = true) -> "https://" + t.substring(8)
            t.startsWith("http://", ignoreCase = true) -> "https://" + t.substring(7)
            else -> return null
        }
        val host = u.substring(8).substringBefore('/').substringBefore('?').substringBefore('#')
        if (host.isEmpty() || '.' !in host || '@' in host || host.startsWith('.') || host.endsWith('.')) return null
        return u
    }

    /** One plain line of at most [max] characters. */
    fun plain(raw: String, max: Int = 60): String = raw.replace(Regex("[\\p{Cntrl}\\s]+"), " ").trim().take(max)

    fun fold(s: String): String =
        Normalizer.normalize(s.trim().lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").replace(Regex("\\s+"), " ")

    // --- reading a file ---

    /**
     * A file to import, read: an OPML file, Kagi's kite_feeds.json, or a pack the Express saved.
     * Throws [IllegalArgumentException] with a plain reason when it's none of them or has no feeds.
     */
    fun parse(text: String, fileName: String = ""): ImportedPack {
        require(text.length <= MAX_FILE_CHARS) { "That file is too big for a pack (4 MB at most)" }
        val t = text.trimStart('\uFEFF', ' ', '\n', '\r', '\t')
        val pack = when {
            t.startsWith("<") -> opml(t, fileName)
            t.startsWith("{") -> fromJson(
                runCatching { json.parseToJsonElement(t) }.getOrElse { throw IllegalArgumentException("That file isn't readable JSON") },
                fileName
            )
            else -> throw IllegalArgumentException(NOT_A_PACK)
        }
        require(pack.feedCount > 0) { "No https feed links in that file" }
        return pack
    }

    private const val NOT_A_PACK = "Not a pack: open an OPML file, Kagi's kite_feeds.json, or a pack the Express saved"

    internal fun fromJson(e: JsonElement, fileName: String): ImportedPack {
        val o = e as? JsonObject ?: throw IllegalArgumentException(NOT_A_PACK)
        if (str(o["format"]) == FORMAT) return ours(o)
        if (str(o["format"]) == Editions.SETTINGS_FORMAT) throw IllegalArgumentException("That's a settings file: open it with Open a settings file")
        // Kagi's list: an object of categories, each with "feeds" (links) and "source_language".
        if (o.values.any { (it as? JsonObject)?.get("feeds") is JsonArray }) return kagi(o, fileName)
        throw IllegalArgumentException(NOT_A_PACK)
    }

    private fun str(e: JsonElement?): String? = (e as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun arr(e: JsonElement?): List<JsonElement> = (e as? JsonArray) ?: emptyList()

    internal fun kagi(o: JsonObject, fileName: String): ImportedPack {
        val cats = ArrayList<PackCategory>()
        for ((key, v) in o) {
            if (cats.size >= MAX_CATEGORIES) break
            val c = v as? JsonObject ?: continue
            val feeds = arr(c["feeds"]).mapNotNull { str(it)?.let(::feedUrl) }.distinct().take(MAX_CATEGORY_FEEDS).map { PackFeed(it) }
            if (feeds.isEmpty()) continue
            cats += PackCategory(plain(key).ifBlank { "Feeds" }, plain(str(c["source_language"]).orEmpty(), 12), feeds)
        }
        // Credited as Kagi's only when it's their file; another list in the same shape is named for its file.
        val isKagi = fileName.contains("kite", ignoreCase = true)
        return ImportedPack(
            if (isKagi) "Kagi News feeds" else stem(fileName),
            if (isKagi) KAGI_CREDIT else "",
            "a list of feeds by category", cats
        )
    }

    internal fun ours(o: JsonObject): ImportedPack {
        val v = (o["v"] as? JsonPrimitive)?.content?.toIntOrNull() ?: 1
        require(v == 1) { "A newer pack than this SlothLlama reads (v$v): update it" }
        val cats = arr(o["categories"]).take(MAX_CATEGORIES).mapNotNull { ce ->
            val c = ce as? JsonObject ?: return@mapNotNull null
            val feeds = arr(c["feeds"]).mapNotNull { fe ->
                val f = fe as? JsonObject
                val u = (if (f != null) str(f["u"]) else str(fe))?.let(::feedUrl) ?: return@mapNotNull null
                PackFeed(u, plain(f?.let { str(it["n"]) }.orEmpty()))
            }.distinctBy { it.url }.take(MAX_CATEGORY_FEEDS)
            if (feeds.isEmpty()) null else PackCategory(plain(str(c["name"]).orEmpty()).ifBlank { "Feeds" }, plain(str(c["lang"]).orEmpty(), 12), feeds)
        }
        return ImportedPack(plain(str(o["name"]).orEmpty(), 40).ifBlank { "A pack" }, plain(str(o["credit"]).orEmpty(), 160), "a pack the Express saved", cats)
    }

    private val OUTLINE = Regex("<(/?)outline\\b([^>]*?)(/?)>", RegexOption.IGNORE_CASE)
    private val ATTR = Regex("([A-Za-z_:][-A-Za-z0-9_:.]*)\\s*=\\s*(\"([^\"]*)\"|'([^']*)')")
    private val TITLE = Regex("<title>([^<]{0,200})</title>", RegexOption.IGNORE_CASE)

    /**
     * An OPML file (what news readers export): each outline with an xmlUrl is a feed, in the
     * category of the nearest outline around it that isn't one. Read by its tags alone: entities
     * other than the five XML ones and numbers are dropped, and nothing outside the file is fetched.
     */
    internal fun opml(text: String, fileName: String): ImportedPack {
        require(Regex("<opml\\b", RegexOption.IGNORE_CASE).containsMatchIn(text.take(4_000))) { NOT_A_PACK }
        // The names of the outlines open around this point; null for a feed outline left open.
        val around = ArrayList<String?>()
        val cats = LinkedHashMap<String, MutableList<PackFeed>>()
        for (m in OUTLINE.findAll(text)) {
            if (m.groupValues[1] == "/") {
                if (around.isNotEmpty()) around.removeAt(around.lastIndex)
                continue
            }
            val attrs = ATTR.findAll(m.groupValues[2]).associate { a ->
                a.groupValues[1].lowercase() to unescape(a.groupValues[3].ifEmpty { a.groupValues[4] })
            }
            val leftOpen = m.groupValues[3] != "/"
            val link = attrs["xmlurl"]
            if (link != null) {
                feedUrl(link)?.let { u ->
                    val cat = around.lastOrNull { it != null } ?: "Feeds"
                    if (cat in cats || cats.size < MAX_CATEGORIES) {
                        val list = cats.getOrPut(cat) { ArrayList() }
                        if (list.size < MAX_CATEGORY_FEEDS && list.none { it.url == u }) list += PackFeed(u, plain(attrs["title"] ?: attrs["text"] ?: ""))
                    }
                }
                if (leftOpen) around += null
            } else if (leftOpen) {
                around += plain(attrs["text"] ?: attrs["title"] ?: "").takeIf { it.isNotBlank() }
            }
            require(around.size <= MAX_NESTING) { "That OPML file nests its outlines too deep" }
        }
        val title = TITLE.find(text.take(20_000))?.groupValues?.get(1)?.let { plain(unescape(it), 40) }?.takeIf { it.isNotBlank() }
        return ImportedPack(title ?: stem(fileName), "", "an OPML file", cats.filter { it.value.isNotEmpty() }.map { (n, f) -> PackCategory(n, "", f) })
    }

    private fun stem(fileName: String): String =
        plain(fileName.substringAfterLast('/').substringBeforeLast('.'), 40).ifBlank { "Imported feeds" }

    private val ENTITY = Regex("&(#x[0-9a-fA-F]{1,6}|#[0-9]{1,7}|amp|lt|gt|quot|apos);")

    internal fun unescape(s: String): String = s.replace(ENTITY) { m ->
        when (val e = m.groupValues[1]) {
            "amp" -> "&"
            "lt" -> "<"
            "gt" -> ">"
            "quot" -> "\""
            "apos" -> "'"
            else -> {
                val code = if (e.startsWith("#x")) e.drop(2).toIntOrNull(16) else e.drop(1).toIntOrNull()
                code?.takeIf { it in 0x20..0x10FFFF && it !in 0xD800..0xDFFF }?.let { String(Character.toChars(it)) }.orEmpty()
            }
        }
    }

    // --- choosing where a file's feeds go ---

    /** Each category whose name is one of your sections' (ignoring case and accents), to that section's id. */
    fun autoMap(pack: ImportedPack, sections: List<EditionSection>): Map<String, String> {
        val byName = sections.filter { it.id.isNotBlank() }.associateBy { fold(it.name) }
        return pack.categories.mapNotNull { c -> byName[fold(c.name)]?.let { c.name to it.id } }.toMap()
    }

    /**
     * The pack kept from a file: the feeds of the categories you sent somewhere ([map]: category
     * name to section id), each once a section, at most [MAX_PACK_FEEDS]. Throws when none are.
     */
    fun fromImport(pack: ImportedPack, map: Map<String, String>, id: String, at: Long): SourcePack {
        val feeds = pack.categories.flatMap { c ->
            val section = map[c.name] ?: return@flatMap emptyList()
            c.feeds.map { it.copy(section = section) }
        }.distinctBy { it.section + " " + it.url }.take(MAX_PACK_FEEDS)
        require(feeds.isNotEmpty()) { "Choose a section for at least one category" }
        return SourcePack(id = id, name = pack.name, credit = pack.credit, feeds = feeds, at = at)
    }

    /** A pack within bounds (from another device or a settings file). */
    fun clean(p: SourcePack): SourcePack = SourcePack(
        id = p.id.filter { it.isLetterOrDigit() || it == '-' }.take(40).ifBlank { "pack" },
        name = plain(p.name, 40).ifBlank { "A pack" },
        credit = plain(p.credit, 160),
        on = p.on,
        feeds = p.feeds.mapNotNull { f ->
            val u = feedUrl(f.url) ?: return@mapNotNull null
            PackFeed(u, plain(f.name), f.section.filter { it.isLetterOrDigit() || it == '-' }.take(20))
        }.take(MAX_PACK_FEEDS),
        at = p.at.coerceAtLeast(0)
    )

    // --- what the Lobster reads ---

    /**
     * The feeds of the packs switched on, for sections that exist, as they'll be sent: each once a
     * section, never one the section already reads itself, at most [MAX_PER_SECTION] a section and
     * [MAX_POOL] in all (the rest are counted in [Pool.over], so the page can say so).
     */
    fun pool(setup: EditionSetup): Pool {
        val byId = setup.plan.sections.filter { it.id.isNotBlank() }.associateBy { it.id }
        val read = LinkedHashMap<String, Int>()
        val over = LinkedHashMap<String, Int>()
        val seen = HashSet<String>()
        val out = ArrayList<PoolFeed>()
        for (p in setup.packs) {
            if (!p.on) continue
            for (f in p.feeds) {
                val s = byId[f.section] ?: continue
                if (!seen.add(s.id + " " + f.url) || f.url in s.sources) continue
                val n = read[s.id] ?: 0
                if (n >= MAX_PER_SECTION || out.size >= MAX_POOL) {
                    over[s.id] = (over[s.id] ?: 0) + 1
                    continue
                }
                read[s.id] = n + 1
                out += PoolFeed(f.url, s.name.trim().take(40))
            }
        }
        return Pool(out, read, over)
    }

    // --- changing the packs ---

    /** Adds a feed to "Your feeds" for a section (the pack is made the first time). */
    fun addMine(setup: EditionSetup, url: String, name: String, section: String, at: Long): EditionSetup {
        val u = feedUrl(url) ?: return setup
        val feed = PackFeed(u, plain(name), section)
        val mine = setup.packs.firstOrNull { it.id == MINE } ?: SourcePack(MINE, MINE_NAME, at = at)
        if (mine.feeds.any { it.url == u && it.section == section }) return setup
        val next = mine.copy(feeds = (mine.feeds + feed).takeLast(MAX_PACK_FEEDS), on = true)
        val others = setup.packs.filterNot { it.id == MINE }
        return setup.copy(packs = listOf(next) + others)
    }

    fun setOn(setup: EditionSetup, id: String, on: Boolean): EditionSetup =
        setup.copy(packs = setup.packs.map { if (it.id == id) it.copy(on = on) else it })

    fun remove(setup: EditionSetup, id: String): EditionSetup = setup.copy(packs = setup.packs.filterNot { it.id == id })

    fun removeFeed(setup: EditionSetup, id: String, feed: PackFeed): EditionSetup =
        setup.copy(packs = setup.packs.map { p -> if (p.id == id) p.copy(feeds = p.feeds.filterNot { it.url == feed.url && it.section == feed.section }) else p })

    /** A new pack from a file: added after "Your feeds", at most [MAX_PACKS] in all. */
    fun add(setup: EditionSetup, pack: SourcePack): EditionSetup {
        require(setup.packs.size < MAX_PACKS) { "That's $MAX_PACKS packs already: remove one first" }
        val (mine, others) = setup.packs.partition { it.id == MINE }
        return setup.copy(packs = mine + others + pack)
    }

    /** How many of a pack's feeds go to each section (by id), for its line on the page. */
    fun perSection(p: SourcePack): Map<String, Int> = p.feeds.groupingBy { it.section }.eachCount()

    // --- saving a pack ---

    /** A pack as a file the Express (or anyone) can import again: its feeds by their section's name. */
    fun export(p: SourcePack, sections: List<EditionSection>): String {
        val names = sections.associate { it.id to it.name }
        val cats = p.feeds.groupBy { names[it.section] ?: "Feeds" }
        return JsonObject(
            linkedMapOf(
                "format" to JsonPrimitive(FORMAT),
                "v" to JsonPrimitive(1),
                "name" to JsonPrimitive(p.name),
                "credit" to JsonPrimitive(p.credit),
                "categories" to JsonArray(cats.map { (n, fs) ->
                    JsonObject(
                        linkedMapOf(
                            "name" to JsonPrimitive(n),
                            "feeds" to JsonArray(fs.map { f -> JsonObject(linkedMapOf("u" to JsonPrimitive(f.url), "n" to JsonPrimitive(f.name))) })
                        )
                    )
                })
            )
        ).toString()
    }

    // --- a feed tested ---

    /** A "feed-test" catch's text, read within bounds; null if it isn't one. */
    fun parseTest(text: String): FeedTest? {
        if (text.length > 20_000) return null
        val o = runCatching { json.parseToJsonElement(text) }.getOrNull() as? JsonObject ?: return null
        if (str(o["format"]) != TEST_FORMAT) return null
        fun int(k: String) = (o[k] as? JsonPrimitive)?.content?.toLongOrNull() ?: 0L
        val url = str(o["url"])?.trim()?.take(500) ?: return null
        return FeedTest(
            url = url,
            name = plain(str(o["name"]).orEmpty(), 80),
            kind = str(o["kind"]).takeIf { it == "feed" || it == "page" }.orEmpty(),
            items = int("items").coerceIn(0, 10_000).toInt(),
            newest = int("newest").coerceAtLeast(0),
            titles = arr(o["titles"]).mapNotNull { str(it)?.let { t -> plain(t, 160) } }.take(3),
            outlets = arr(o["outlets"]).mapNotNull { str(it)?.let { t -> plain(t) } }.take(6),
            clean = (o["clean"] as? JsonPrimitive)?.content == "true",
            why = plain(str(o["why"]).orEmpty(), 160),
            problem = plain(str(o["problem"]).orEmpty(), 160)
        )
    }
}
