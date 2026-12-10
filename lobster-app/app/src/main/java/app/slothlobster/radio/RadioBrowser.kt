package app.slothlobster.radio

import app.slothlobster.core.Station
import app.slothlobster.web.Web
import app.slothlobster.web.WebException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import java.net.URLEncoder
import java.util.Locale

/** (1.21) What a station search found: HTTPS stations, and how many were left out for being unencrypted. */
data class Found(val stations: List<Station>, val leftOut: Int)

/** (1.21) A search: words in the name, a language, or a tag ("news"). */
data class StationSearch(val name: String = "", val languages: List<String> = emptyList(), val tag: String = "") {
    val blank: Boolean get() = name.isBlank() && languages.isEmpty() && tag.isBlank()
}

/**
 * (1.21) Radio Browser (radio-browser.info): the free, community-kept directory of internet radio
 * that RadioDroid and Transistor use too. Done as the project asks: its servers are found from
 * its own list (only *.api.radio-browser.info names are taken), tried in a shuffled order with the
 * next one on failure; the Lobster says who it is; ids are station ids; and a play is counted.
 * Only stations that stream over HTTPS are kept, since the Lobster never goes unencrypted.
 */
object RadioBrowser {

    private val json = Json { ignoreUnknownKeys = true }

    /** Used when the server list can't be had. */
    val FALLBACK = listOf("de1.api.radio-browser.info", "nl1.api.radio-browser.info", "at1.api.radio-browser.info", "de2.api.radio-browser.info")

    private const val LIST = "https://all.api.radio-browser.info/json/servers"
    private const val LIMIT = 100

    /** Chips: languages first (as Radio Browser names them), then a few kinds of station. */
    val LANGUAGES: List<Pair<String, List<String>>> = listOf(
        "Mandarin" to listOf("mandarin", "chinese"),
        "Cantonese" to listOf("cantonese"),
        "Japanese" to listOf("japanese"),
        "German" to listOf("german"),
        "French" to listOf("french"),
        "Spanish" to listOf("spanish"),
        "Italian" to listOf("italian"),
        "English" to listOf("english")
    )
    val TAGS: List<Pair<String, String>> = listOf("News" to "news", "Talk" to "talk", "Jazz" to "jazz", "Classical" to "classical")

    // --- plain parts (tested) ---

    /** The server names in Radio Browser's list, only its own, without repeats. */
    fun parseServers(body: String): List<String> {
        val arr = runCatching { json.parseToJsonElement(body) as? JsonArray }.getOrNull() ?: return emptyList()
        return arr.mapNotNull { (it as? JsonObject)?.str("name")?.lowercase(Locale.ROOT) }
            .filter { Regex("""^[a-z0-9-]+\.api\.radio-browser\.info$""").matches(it) }
            .distinct()
    }

    /** The search's address on [server]: broken stations left out, the most voted first. */
    fun searchUrl(server: String, search: StationSearch, language: String?): String {
        val p = mutableListOf<Pair<String, String>>()
        if (search.name.isNotBlank()) p += "name" to search.name.trim().take(80)
        if (language != null) p += "language" to language
        if (search.tag.isNotBlank()) p += "tag" to search.tag
        p += "hidebroken" to "true"
        p += "order" to "votes"
        p += "reverse" to "true"
        p += "limit" to LIMIT.toString()
        return "https://$server/json/stations/search?" + p.joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, "UTF-8")}" }
    }

    /** Where a play is counted for [id] (Radio Browser ranks stations by these). */
    fun clickUrl(server: String, id: String): String = "https://$server/json/url/${URLEncoder.encode(id, "UTF-8")}"

    /** Radio Browser's answer as HTTPS stations (most voted first), and how many weren't HTTPS. */
    fun parseStations(body: String): Found {
        val arr = runCatching { json.parseToJsonElement(body) as? JsonArray }.getOrNull() ?: return Found(emptyList(), 0)
        var leftOut = 0
        val out = mutableListOf<Pair<Station, Int>>()
        for (e in arr) {
            val o = e as? JsonObject ?: continue
            val id = o.str("stationuuid").takeIf { Regex("""^[0-9a-fA-F-]{8,64}$""").matches(it) } ?: continue
            val name = RadioBook.clean(o.str("name"), 120)
            if (name.isBlank()) continue
            val raw = o.str("url_resolved").ifBlank { o.str("url") }.trim()
            if (o.int("lastcheckok") == 0) continue
            // Only a stream that is HTTPS as given: an http:// one may not answer over https.
            val stream = raw.takeIf { it.startsWith("https://", ignoreCase = true) }?.let { Web.safeUrl(it) }
            if (stream == null) {
                leftOut++
                continue
            }
            out += Station(
                id = id.lowercase(Locale.ROOT),
                name = name,
                stream = stream,
                homepage = o.str("homepage").takeIf { it.startsWith("https://", true) || it.startsWith("http://", true) }.orEmpty().take(300),
                codec = o.str("codec").uppercase(Locale.ROOT).take(12).takeIf { it != "UNKNOWN" }.orEmpty(),
                bitrate = (o.int("bitrate") ?: 0).coerceIn(0, 10_000),
                language = o.str("language").lowercase(Locale.ROOT).take(80),
                country = o.str("countrycode").uppercase(Locale.ROOT).takeIf { Regex("^[A-Z]{2}$").matches(it) }.orEmpty(),
                tags = o.str("tags").lowercase(Locale.ROOT).split(',').map { it.trim() }.filter { it.isNotEmpty() && it.length <= 30 }.take(6).joinToString(","),
                hls = o.int("hls") == 1 || RadioBook.isHlsLink(stream)
            ) to (o.int("votes") ?: 0)
        }
        val stations = out.distinctBy { it.first.id }.distinctBy { it.first.stream }.map { it.first }
        return Found(stations, leftOut)
    }

    /** Several searches' stations together (one per language), without repeats, keeping each list's order. */
    fun merge(found: List<Found>): Found {
        val seen = HashSet<String>()
        val out = mutableListOf<Station>()
        val longest = found.maxOfOrNull { it.stations.size } ?: 0
        for (i in 0 until longest) for (f in found) {
            val s = f.stations.getOrNull(i) ?: continue
            if (seen.add(s.id)) out += s
        }
        return Found(out, found.sumOf { it.leftOut })
    }

    // --- the network ---

    @Volatile private var servers: List<String> = emptyList()
    @Volatile private var serversAt = 0L

    /** The servers to try, in a shuffled order, from Radio Browser's list (asked once a day). */
    private suspend fun servers(): List<String> {
        val now = System.currentTimeMillis()
        if (servers.isEmpty() || now - serversAt > 24 * 60 * 60 * 1000L) {
            val listed = runCatching { parseServers(Web.get(LIST, asBrowser = false, maxBytes = 256 * 1024).text) }.getOrDefault(emptyList())
            servers = listed.ifEmpty { FALLBACK }
            serversAt = now
        }
        return servers.shuffled()
    }

    /** Asks one server after another (at most three) until one answers. */
    private suspend fun ask(path: (String) -> String, maxBytes: Long): String {
        var last: Exception? = null
        for (server in servers().take(3)) {
            try {
                return Web.get(path(server), asBrowser = false, maxBytes = maxBytes).text
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                last = e
            }
        }
        throw WebException("Radio Browser didn't answer" + (last?.message?.let { ": $it" } ?: ""))
    }

    /** Stations for [search]: one ask per language (Mandarin is two), merged. */
    suspend fun search(search: StationSearch): Found {
        if (search.blank) return Found(emptyList(), 0)
        val langs: List<String?> = search.languages.ifEmpty { listOf(null) }
        val found = langs.map { lang -> parseStations(ask({ server -> searchUrl(server, search, lang) }, maxBytes = 3L * 1024 * 1024)) }
        return merge(found)
    }

    /** Counts a play of [id], as Radio Browser asks; failures don't matter. */
    suspend fun click(id: String) {
        if (id.startsWith("link:")) return
        runCatching { ask({ server -> clickUrl(server, id) }, maxBytes = 64 * 1024) }
    }

    private fun JsonObject.str(key: String): String =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty()

    private fun JsonObject.int(key: String): Int? {
        val p = this[key] as? JsonPrimitive ?: return null
        return p.intOrNull ?: p.content.toIntOrNull() ?: when (p.content) { "true" -> 1; "false" -> 0; else -> null }
    }
}
