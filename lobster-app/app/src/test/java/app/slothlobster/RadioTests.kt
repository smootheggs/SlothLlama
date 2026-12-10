package app.slothlobster

import app.slothlobster.core.Radio
import app.slothlobster.core.RadioWake
import app.slothlobster.core.Station
import app.slothlobster.radio.Found
import app.slothlobster.radio.RadioAccess
import app.slothlobster.radio.RadioBook
import app.slothlobster.radio.RadioBrowser
import app.slothlobster.radio.StationSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLDecoder
import java.util.Calendar
import java.util.TimeZone

/** 1.21: the radio's plain parts. */
class RadioTests {

    private fun st(id: String, name: String = id.uppercase()) = Station(id = id, name = name, stream = "https://example.com/$id")

    // --- Radio Browser ---

    @Test
    fun onlyRadioBrowsersOwnServersAreTaken() {
        val body = """[{"ip":"1.2.3.4","name":"de1.api.radio-browser.info"},{"name":"NL1.api.radio-browser.info"},
            {"name":"evil.example.com"},{"name":"de1.api.radio-browser.info.evil.com"},{"name":"de1.api.radio-browser.info"}]"""
        assertEquals(listOf("de1.api.radio-browser.info", "nl1.api.radio-browser.info"), RadioBrowser.parseServers(body))
        assertEquals(emptyList<String>(), RadioBrowser.parseServers("not json"))
    }

    @Test
    fun theSearchAsksForWorkingStationsMostVotedFirst() {
        val url = URLDecoder.decode(RadioBrowser.searchUrl("de1.api.radio-browser.info", StationSearch(name = "rthk radio", tag = "news"), "cantonese"), "UTF-8")
        assertTrue(url, url.startsWith("https://de1.api.radio-browser.info/json/stations/search?name=rthk radio&language=cantonese&tag=news&"))
        assertTrue(url, "hidebroken=true" in url && "order=votes" in url && "reverse=true" in url && "limit=100" in url)
        assertEquals("https://de1.api.radio-browser.info/json/url/9617a958-0601-11e8-ae97-52543be04c81",
            RadioBrowser.clickUrl("de1.api.radio-browser.info", "9617a958-0601-11e8-ae97-52543be04c81"))
    }

    @Test
    fun onlyHttpsStationsAreKept() {
        val body = """[
          {"stationuuid":"aaaaaaaa-0000-0000-0000-000000000001","name":"  Deutschlandfunk  ","url":"http://x","url_resolved":"https://st01.dlf.de/dlf/01/128/mp3/stream.mp3",
           "homepage":"https://www.deutschlandfunk.de","codec":"MP3","bitrate":128,"language":"german","countrycode":"de","tags":"news,Talk,culture","hls":0,"lastcheckok":1,"votes":900},
          {"stationuuid":"aaaaaaaa-0000-0000-0000-000000000002","name":"Old Radio","url_resolved":"http://old.example.com/stream","lastcheckok":1},
          {"stationuuid":"aaaaaaaa-0000-0000-0000-000000000003","name":"Broken","url_resolved":"https://b.example.com/s","lastcheckok":0},
          {"stationuuid":"aaaaaaaa-0000-0000-0000-000000000004","name":"Local","url_resolved":"https://192.168.1.10/s","lastcheckok":1},
          {"stationuuid":"not a uuid!","name":"Odd","url_resolved":"https://odd.example.com/s","lastcheckok":1},
          {"stationuuid":"aaaaaaaa-0000-0000-0000-000000000005","name":"HLS Radio","url_resolved":"https://h.example.com/live/index.m3u8","codec":"UNKNOWN","bitrate":"64","lastcheckok":true}
        ]"""
        val f = RadioBrowser.parseStations(body)
        assertEquals(listOf("Deutschlandfunk", "HLS Radio"), f.stations.map { it.name })
        assertEquals(2, f.leftOut) // the unencrypted one and the private address
        val dlf = f.stations[0]
        assertEquals("https://st01.dlf.de/dlf/01/128/mp3/stream.mp3", dlf.stream)
        assertEquals("DE", dlf.country)
        assertEquals("news,talk,culture", dlf.tags)
        assertEquals(128, dlf.bitrate)
        assertFalse(dlf.hls)
        val hls = f.stations[1]
        assertTrue(hls.hls)
        assertEquals("", hls.codec)
        assertEquals(64, hls.bitrate)
    }

    @Test
    fun languagesMergeWithoutRepeats() {
        val a = Found(listOf(st("a"), st("b")), 1)
        val b = Found(listOf(st("b"), st("c"), st("d")), 2)
        val m = RadioBrowser.merge(listOf(a, b))
        assertEquals(listOf("a", "b", "c", "d"), m.stations.map { it.id })
        assertEquals(3, m.leftOut)
    }

    // --- favourites, recent, the queue ---

    @Test
    fun favouritesAndRecentKeepTheirOrder() {
        var r = Radio()
        r = RadioBook.favourite(r, st("a"), true)
        r = RadioBook.favourite(r, st("b"), true)
        r = RadioBook.favourite(r, st("a"), true)
        assertEquals(listOf("a", "b"), r.favourites.map { it.id })
        r = RadioBook.move(r, "b", -1)
        assertEquals(listOf("b", "a"), r.favourites.map { it.id })
        r = RadioBook.played(r, st("c"))
        r = RadioBook.played(r, st("a", "A renamed"))
        r = RadioBook.played(r, st("c"))
        assertEquals(listOf("c", "a"), r.recent.map { it.id })
        assertEquals("A renamed", r.favourites.first { it.id == "a" }.name)
        assertEquals(listOf("b", "a", "c"), RadioBook.known(r).map { it.id })
        r = RadioBook.favourite(r, st("b"), false)
        assertEquals(listOf("a"), r.favourites.map { it.id })
        var many = Radio()
        repeat(30) { many = RadioBook.played(many, st("s$it")) }
        assertEquals(RadioBook.MAX_RECENT, many.recent.size)
        assertEquals("s29", many.recent.first().id)
    }

    @Test
    fun nextAndPreviousMoveThroughFavourites() {
        val r = Radio(favourites = listOf(st("a"), st("b"), st("c")))
        assertEquals(listOf("a", "b", "c") to 1, RadioBook.queue(r, st("b")))
        assertEquals(listOf("x", "a", "b", "c") to 0, RadioBook.queue(r, st("x")))
        assertNull(RadioBook.find(r, "x"))
    }

    // --- the radio alarm ---

    private fun at(y: Int, m: Int, d: Int, h: Int, min: Int, zone: String = "America/Chicago"): Calendar =
        Calendar.getInstance(TimeZone.getTimeZone(zone)).apply { clear(); set(y, m - 1, d, h, min, 0) }

    private fun fmt(ms: Long, zone: String = "America/Chicago"): String {
        val c = Calendar.getInstance(TimeZone.getTimeZone(zone)).apply { timeInMillis = ms }
        return "%04d-%02d-%02d %02d:%02d %d".format(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH),
            c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), c.get(Calendar.DAY_OF_WEEK))
    }

    @Test
    fun theAlarmFindsItsNextDay() {
        val weekdays = RadioWake(on = true, hour = 7, minute = 0, stationId = "a")
        // Thursday 10 Dec 2026, 10:00: tomorrow (Friday) at 07:00.
        assertEquals("2026-12-11 07:00 6", fmt(RadioBook.nextWake(weekdays, at(2026, 12, 10, 10, 0))!!))
        // Thursday 06:59: today.
        assertEquals("2026-12-10 07:00 5", fmt(RadioBook.nextWake(weekdays, at(2026, 12, 10, 6, 59))!!))
        // Friday 08:00: Monday.
        assertEquals("2026-12-14 07:00 2", fmt(RadioBook.nextWake(weekdays, at(2026, 12, 11, 8, 0))!!))
        // Exactly at the time: the next one, not now.
        assertEquals("2026-12-11 07:00 6", fmt(RadioBook.nextWake(weekdays, at(2026, 12, 10, 7, 0))!!))
        // Across the spring change of clocks (8 March 2026 in the US), still 07:00 by the wall clock.
        val sunday = RadioWake(on = true, hour = 7, minute = 30, days = setOf(1), stationId = "a")
        assertEquals("2026-03-08 07:30 1", fmt(RadioBook.nextWake(sunday, at(2026, 3, 7, 22, 0))!!))
        // Off, no days or no station: none.
        assertNull(RadioBook.nextWake(weekdays.copy(on = false), at(2026, 12, 10, 10, 0)))
        assertNull(RadioBook.nextWake(weekdays.copy(days = emptySet()), at(2026, 12, 10, 10, 0)))
        assertNull(RadioBook.nextWake(weekdays.copy(stationId = ""), at(2026, 12, 10, 10, 0)))
        assertEquals("Weekdays 07:00", RadioBook.wakeLabel(weekdays))
        val thu = at(2026, 12, 10, 10, 0)
        assertEquals("tomorrow at 07:00", RadioBook.ringsAt(RadioBook.nextWake(weekdays, thu)!!, thu))
        assertEquals("on Monday at 07:00", RadioBook.ringsAt(RadioBook.nextWake(weekdays, at(2026, 12, 11, 8, 0))!!, at(2026, 12, 11, 8, 0)))
        assertEquals("today at 07:00", RadioBook.ringsAt(RadioBook.nextWake(weekdays, at(2026, 12, 10, 6, 0))!!, at(2026, 12, 10, 6, 0)))
        assertEquals("Weekends 09:05", RadioBook.wakeLabel(RadioWake(hour = 9, minute = 5, days = setOf(7, 1))))
        assertEquals("Mon, Wed 06:30", RadioBook.wakeLabel(RadioWake(hour = 6, minute = 30, days = setOf(4, 2))))
    }

    // --- playing ---

    @Test
    fun reconnectingWaitsLongerEachTime() {
        assertEquals(listOf(2, 4, 8, 15, 30, 60, 60, 60, 60, 60), (0 until RadioBook.MAX_RETRIES).map { RadioBook.retryAfter(it) })
        assertNull(RadioBook.retryAfter(RadioBook.MAX_RETRIES))
        assertTrue(RadioAccess.retryable(2001))
        assertTrue(RadioAccess.retryable(1000))
        assertFalse(RadioAccess.retryable(3001))
        assertFalse(RadioAccess.retryable(4003))
        assertEquals("The internet dropped", RadioAccess.why(2001))
    }

    @Test
    fun onAirTextIsTidy() {
        assertEquals("Miles Davis - So What", RadioBook.clean("  Miles Davis -  So What \u0000‮"))
        assertEquals("", RadioBook.clean("Unknown"))
        assertEquals("", RadioBook.clean(" - "))
        assertEquals("", RadioBook.clean(null))
        val long = RadioBook.clean("x".repeat(500))
        assertEquals(160, long.length)
        assertTrue(long.endsWith("…"))
        assertEquals("千禧年代", RadioBook.clean("千禧年代"))
    }

    @Test
    fun smallLabels() {
        assertEquals("CNR", RadioBook.initials("CNR China Voice"))
        assertEquals("RTHK", RadioBook.initials("RTHK Radio 1"))
        assertEquals("DK", RadioBook.initials("Deutschlandfunk Kultur"))
        assertEquals("♪", RadioBook.initials("--"))
        assertEquals(43, RadioBook.megabytesPerHour(96))
        assertNull(RadioBook.megabytesPerHour(0))
        assertEquals("news, talk · AAC 96 kbps · HK", RadioBook.line(Station("a", "A", "https://a", codec = "AAC", bitrate = 96, country = "HK", tags = "news,talk,culture")))
    }

    // --- access ---

    @Test
    fun onlyThisAppPicksWhatPlays() {
        val own = "app.slothlobster"
        val legacy = "android.media.session.MediaController"
        assertEquals(RadioAccess.Level.FULL, RadioAccess.level(own, own, 10123, false, legacy))
        assertEquals(RadioAccess.Level.FULL, RadioAccess.level("whatever", own, 10123, true, legacy))
        assertEquals(RadioAccess.Level.BUTTONS, RadioAccess.level("com.android.systemui", own, 10050, false, legacy))
        assertEquals(RadioAccess.Level.BUTTONS, RadioAccess.level(legacy, own, 10999, false, legacy))
        assertEquals(RadioAccess.Level.BUTTONS, RadioAccess.level("com.android.bluetooth", own, 1002, false, legacy))
        assertEquals(RadioAccess.Level.NONE, RadioAccess.level("com.example.snoop", own, 10444, false, legacy))
    }

    // --- a station added by its link ---

    @Test
    fun playlistsGiveTheirStream() {
        assertEquals("https://s.example.com/live", RadioBook.streamInPlaylist("[playlist]\nNumberOfEntries=2\nFile1=http://old.example.com/a\nFile2=https://s.example.com/live\n"))
        assertEquals("https://s.example.com/a.mp3", RadioBook.streamInPlaylist("#EXTM3U\n#EXTINF:-1,Radio\nhttps://s.example.com/a.mp3\n"))
        assertNull(RadioBook.streamInPlaylist("#EXTM3U\nhttp://only.example.com/a\n"))
        assertTrue(RadioBook.isPlaylistLink("https://x.example.com/listen.pls?x=1"))
        assertTrue(RadioBook.isPlaylistLink("https://x.example.com/a.M3U"))
        assertFalse(RadioBook.isPlaylistLink("https://x.example.com/a.m3u8"))
        assertTrue(RadioBook.isHlsLink("https://x.example.com/a.m3u8?token=1"))
        assertEquals(RadioBook.linkId("https://a"), RadioBook.linkId("https://a"))
        assertTrue(RadioBook.linkId("https://a").matches(Regex("^link:[0-9a-f]{12}$")))
    }

    @Test fun onAirDropsTrackingFields() {
        // As sent by 94.5 The Buzz (iHeartMedia), cut off at the end as it arrives.
        val raw = "Chevelle - text=\"Send The Pain Below\" song_spot=\"M\" MediaBaseId=\"1240860\" itunesTrackId=\"0\" " +
            "amgTrackId=\"-1\" amgArtistId=\"0\" TAID=\"26382\" TPID=\"2019345\" cartcutId=\"07"
        assertEquals("Chevelle - Send The Pain Below", RadioBook.onAir(raw))
        assertEquals("Send The Pain Below", RadioBook.onAir("text=\"Send The Pain Below\" song_spot=\"M\""))
        assertEquals("Muse - Uprising", RadioBook.onAir("title=\"Uprising\" artist=\"Muse\" length=\"00:05:03\""))
        assertEquals("", RadioBook.onAir("text=\"Spot Block End\" amgTrackId=\"-1\""))
    }

    @Test fun onAirLeavesOrdinaryTitlesAlone() {
        assertEquals("Chevelle - Send The Pain Below", RadioBook.onAir("Chevelle - Send The Pain Below"))
        assertEquals("Prince - Song called \"Purple\"", RadioBook.onAir("Prince - Song called \"Purple\""))
        assertEquals("a=\"b\" style", RadioBook.onAir("a=\"b\" style"))
        assertEquals("", RadioBook.onAir(null))
    }
}
