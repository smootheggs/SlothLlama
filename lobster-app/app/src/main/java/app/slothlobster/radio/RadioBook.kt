package app.slothlobster.radio

import app.slothlobster.core.Radio
import app.slothlobster.core.RadioWake
import app.slothlobster.core.Station
import java.security.MessageDigest
import java.util.Calendar
import java.util.Locale

/**
 * (1.21) The radio's bookkeeping, as plain functions: favourites, recent stations, the order ⏮ ⏭
 * move through, the radio alarm's next time, and the small rules that keep untrusted text
 * (station names, "now playing") tidy. Nothing here touches the network or Android.
 */
object RadioBook {

    const val MAX_FAVOURITES = 60
    const val MAX_RECENT = 20

    /** Every station the radio may play: favourites first, then recent ones. */
    fun known(radio: Radio): List<Station> = (radio.favourites + radio.recent).distinctBy { it.id }

    fun find(radio: Radio, id: String): Station? = known(radio).firstOrNull { it.id == id }

    fun isFavourite(radio: Radio, id: String): Boolean = radio.favourites.any { it.id == id }

    /** Adds [station] to the favourites (at the end) or takes it out. */
    fun favourite(radio: Radio, station: Station, on: Boolean): Radio =
        if (on) {
            if (isFavourite(radio, station.id)) radio
            else radio.copy(favourites = (radio.favourites + station).take(MAX_FAVOURITES))
        } else {
            radio.copy(favourites = radio.favourites.filterNot { it.id == station.id })
        }

    /** Moves a favourite one place up (-1) or down (+1). */
    fun move(radio: Radio, id: String, by: Int): Radio {
        val list = radio.favourites.toMutableList()
        val i = list.indexOfFirst { it.id == id }
        val j = i + by
        if (i < 0 || j !in list.indices) return radio
        list.add(j, list.removeAt(i))
        return radio.copy(favourites = list)
    }

    /** [station] was just played: first in Recent (and a favourite's details kept up to date). */
    fun played(radio: Radio, station: Station): Radio = radio.copy(
        recent = (listOf(station) + radio.recent.filterNot { it.id == station.id }).take(MAX_RECENT),
        favourites = radio.favourites.map { if (it.id == station.id) station else it }
    )

    /**
     * What ⏮ ⏭ move through when [station] plays: the favourites in your order when it's one of
     * them, else this station and then the favourites. Returns the ids and where to start.
     */
    fun queue(radio: Radio, station: Station): Pair<List<String>, Int> {
        val ids = radio.favourites.map { it.id }
        val at = ids.indexOf(station.id)
        return if (at >= 0) ids to at else (listOf(station.id) + ids) to 0
    }

    // --- the radio alarm ---

    /** When the radio alarm goes off next, or null when it's off or has no days or station. */
    fun nextWake(wake: RadioWake, now: Calendar): Long? {
        if (!wake.on || wake.days.isEmpty() || wake.stationId.isBlank()) return null
        if (wake.hour !in 0..23 || wake.minute !in 0..59) return null
        for (ahead in 0..7) {
            val c = (now.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, ahead)
                set(Calendar.HOUR_OF_DAY, wake.hour)
                set(Calendar.MINUTE, wake.minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (c.get(Calendar.DAY_OF_WEEK) in wake.days && c.timeInMillis > now.timeInMillis) return c.timeInMillis
        }
        return null
    }

    /** "Weekdays 07:00", "Every day 06:30", "Sat, Sun 09:00". */
    fun wakeLabel(wake: RadioWake): String {
        val time = String.format(Locale.ENGLISH, "%02d:%02d", wake.hour, wake.minute)
        val days = when (wake.days) {
            setOf(2, 3, 4, 5, 6) -> "Weekdays"
            setOf(1, 7) -> "Weekends"
            (1..7).toSet() -> "Every day"
            else -> DAY_ORDER.filter { it in wake.days }.joinToString(", ") { DAY_NAMES.getValue(it) }
        }
        return "$days $time"
    }

    /** "today at 07:00", "tomorrow at 07:00", "on Monday at 07:00", for a time within the coming week. */
    fun ringsAt(at: Long, now: Calendar): String {
        val then = (now.clone() as Calendar).apply { timeInMillis = at }
        val today = (now.clone() as Calendar).apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
        val days = ((then.timeInMillis - today.timeInMillis) / (24 * 60 * 60 * 1000L)).toInt()
        val time = String.format(Locale.ENGLISH, "%02d:%02d", then.get(Calendar.HOUR_OF_DAY), then.get(Calendar.MINUTE))
        val day = when (days) {
            0 -> "today"
            1 -> "tomorrow"
            else -> "on " + FULL_DAYS.getValue(then.get(Calendar.DAY_OF_WEEK))
        }
        return "$day at $time"
    }

    private val FULL_DAYS = mapOf(1 to "Sunday", 2 to "Monday", 3 to "Tuesday", 4 to "Wednesday", 5 to "Thursday", 6 to "Friday", 7 to "Saturday")

    /** Monday first, as the week is shown. */
    val DAY_ORDER = listOf(2, 3, 4, 5, 6, 7, 1)
    val DAY_NAMES = mapOf(1 to "Sun", 2 to "Mon", 3 to "Tue", 4 to "Wed", 5 to "Thu", 6 to "Fri", 7 to "Sat")

    // --- playing ---

    /** Seconds to wait before reconnect try [n] (0-based): 2, 4, 8, 15, 30, then a minute; null after [MAX_RETRIES]. */
    fun retryAfter(n: Int): Int? = if (n !in 0 until MAX_RETRIES) null else listOf(2, 4, 8, 15, 30).getOrElse(n) { 60 }

    const val MAX_RETRIES = 10

    /** Megabytes an hour at [kbps] ("about 43 MB an hour" at 96 kbps); null when not known. */
    fun megabytesPerHour(kbps: Int): Int? = if (kbps <= 0) null else (kbps * 3600L / 8 / 1000).toInt()

    /**
     * Text a station or stream sent (its name, the programme or song now playing), safe to show:
     * no control characters or doubled spaces, at most [max] characters. Streams often send
     * "Artist - Title" or the station's own name; empty or placeholder titles become "".
     */
    fun clean(text: String?, max: Int = 160): String {
        val t = text.orEmpty()
            .replace(Regex("""[\p{Cc}\p{Cf}&&[^\t]]"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trim('-', '|', '·', ' ')
        if (t.length < 2 || t.lowercase() in PLACEHOLDERS) return ""
        return if (t.length <= max) t else t.take(max - 1).trimEnd() + "…"
    }

    private val PLACEHOLDERS = setOf("unknown", "unknown - unknown", "-", "n/a", "null", "live", "stream", "untitled", "spot block end")

    /**
     * (1.21.2) What's on air, from a stream's title. iHeartMedia stations (and a few others) pack
     * tracking fields into it: `Chevelle - text="Send The Pain Below" song_spot="M" MediaBaseId="1240860" …`.
     * Then the artist is the part before the first field and the title is `text` (or `title`); every
     * other field is dropped, as is a last one cut off without its closing quote. A title with
     * one quoted word in it isn't touched: two or more fields, or a `text`/`title` field, are needed.
     */
    fun onAir(raw: String?): String {
        val t = raw.orEmpty()
        val fields = FIELD.findAll(t).toList()
        val named = fields.associate { it.groupValues[1].lowercase(Locale.ROOT) to it.groupValues[2] }
        if (fields.size < 2 && "text" !in named && "title" !in named) return clean(t)
        val before = if (fields.isEmpty()) t else t.substring(0, fields.first().range.first)
        val artist = before.replace(CUT_FIELD, "").trim().trim('-', '|', '·', ' ').ifBlank { named["artist"].orEmpty() }
        val title = named["text"] ?: named["title"] ?: ""
        val shown = listOf(clean(artist), clean(title)).filter { it.isNotEmpty() }.distinct()
        return clean(shown.joinToString(" - "))
    }

    private val FIELD = Regex("""\b([A-Za-z_][A-Za-z0-9_]*)="([^"]*)"""")
    private val CUT_FIELD = Regex("""\s[A-Za-z_][A-Za-z0-9_]*="[^"]*$""")

    /** "CNR" for "CNR China Voice", "DLF" for "Deutschlandfunk Kultur", "RT" for "RTHK Radio 1". */
    fun initials(name: String): String {
        val words = name.split(Regex("""[\s\-_/·|]+""")).filter { it.isNotBlank() }
        val first = words.firstOrNull().orEmpty()
        if (first.length in 2..4 && first.all { it.isUpperCase() || it.isDigit() }) return first
        val letters = words.take(3).mapNotNull { w -> w.firstOrNull { it.isLetterOrDigit() } }.joinToString("")
        return letters.uppercase(Locale.ROOT).ifBlank { "♪" }
    }

    /** One line under a station's name: "news, talk · AAC 96 kbps · DE". */
    fun line(s: Station): String = listOfNotNull(
        s.tags.split(',').map { it.trim() }.filter { it.isNotEmpty() }.take(2).joinToString(", ").ifBlank { null },
        listOfNotNull(s.codec.ifBlank { null }, s.bitrate.takeIf { it > 0 }?.let { "$it kbps" }).joinToString(" ").ifBlank { null },
        s.country.ifBlank { null }
    ).joinToString(" · ")

    // --- a station added by its link ---

    /** An id for a station added by link: "link:" and the first 12 hex digits of its SHA-256. */
    fun linkId(stream: String): String {
        val d = MessageDigest.getInstance("SHA-256").digest(stream.toByteArray())
        return "link:" + d.take(6).joinToString("") { "%02x".format(it) }
    }

    /**
     * The first HTTPS stream in a PLS or M3U playlist ("File1=https://…" or a bare line), as some
     * stations give a playlist instead of the stream. HLS (.m3u8) is played as it is, not read here.
     */
    fun streamInPlaylist(text: String): String? =
        text.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") && !it.startsWith("[") }
            .map { line -> if (Regex("""^File\d+=""", RegexOption.IGNORE_CASE).containsMatchIn(line)) line.substringAfter('=') else line }
            .firstOrNull { it.startsWith("https://", ignoreCase = true) }

    /** Links that are playlists to read first, rather than streams. */
    fun isPlaylistLink(url: String): Boolean {
        val path = url.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)
        return path.endsWith(".pls") || path.endsWith(".m3u")
    }

    fun isHlsLink(url: String): Boolean = url.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT).endsWith(".m3u8")
}
