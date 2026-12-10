package app.slothlobster.ui

import android.app.Application
import android.content.ComponentName
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import app.slothlobster.core.Lobster
import app.slothlobster.core.RadioWake
import app.slothlobster.core.Station
import app.slothlobster.radio.RadioAlarm
import app.slothlobster.radio.RadioBook
import app.slothlobster.radio.RadioBrowser
import app.slothlobster.radio.RadioLive
import app.slothlobster.radio.RadioService
import app.slothlobster.radio.StationSearch
import app.slothlobster.web.Web
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * (1.21) The Listen tab: station searches (Radio Browser), favourites and the radio alarm, and
 * commands to the player through a MediaController bound to [RadioService] in this app.
 */
class ListenViewModel(app: Application) : AndroidViewModel(app) {

    private val lobster = Lobster.get(app)
    val now: StateFlow<RadioLive.Now> = RadioLive.now

    data class Results(
        /** What was searched, in words ("Mandarin", "“rthk”"); "" before any search. */
        val title: String = "",
        val stations: List<Station> = emptyList(),
        val leftOut: Int = 0,
        val loading: Boolean = false,
        val problem: String = ""
    )

    private val _results = MutableStateFlow(Results())
    val results: StateFlow<Results> = _results.asStateFlow()

    /** A line to show once ("Added to your favourites"), then cleared. */
    private val _note = MutableStateFlow<String?>(null)
    val note: StateFlow<String?> = _note.asStateFlow()
    fun noteShown() { _note.value = null }

    private var searching: Job? = null
    private var lastSearch: StationSearch? = null
    private var lastAt = 0L
    private var controller: MediaController? = null
    private var connecting: ListenableFuture<MediaController>? = null
    private val waiting = mutableListOf<(MediaController) -> Unit>()

    init {
        // Already playing (from the alarm, or before the screen was closed): take the controls back.
        if (RadioLive.now.value.station != null) connect()
    }

    // --- searching ---

    /** Stations by name, by a language chip or by a tag chip; a blank search clears the list. */
    fun search(name: String, language: String?, tag: String?) {
        val langs = RadioBrowser.LANGUAGES.firstOrNull { it.first == language }?.second.orEmpty()
        val tagValue = RadioBrowser.TAGS.firstOrNull { it.first == tag }?.second.orEmpty()
        val q = StationSearch(name = name.trim(), languages = langs, tag = tagValue)
        // The same search again soon (coming back to the tab) keeps what it found.
        val r = _results.value
        if (q == lastSearch && r.problem.isEmpty() && !r.loading && System.currentTimeMillis() - lastAt < FRESH_MS) return
        lastSearch = q
        lastAt = System.currentTimeMillis()
        searching?.cancel()
        if (q.blank) {
            _results.value = Results()
            return
        }
        val title = listOfNotNull(language, tag, name.trim().takeIf { it.isNotEmpty() }?.let { "“$it”" }).joinToString(" · ")
        _results.value = _results.value.copy(title = title, loading = true, problem = "")
        searching = viewModelScope.launch {
            try {
                lobster.offlineReason()?.let { throw IllegalStateException(it) }
                val found = RadioBrowser.search(q)
                _results.value = Results(title, found.stations, found.leftOut)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _results.value = Results(title, problem = e.message ?: "Radio Browser didn't answer")
            }
        }
    }

    // --- playing ---

    /** Plays [station]; ⏮ ⏭ then move through your favourites. */
    fun play(station: Station) {
        // The service plays only stations it can find here: this one goes in Recent first.
        lobster.store.update { s -> s.copy(radio = RadioBook.played(s.radio, station)) }
        val (ids, at) = RadioBook.queue(lobster.store.value.radio, station)
        RadioLive.set { it.copy(station = station, buffering = true, onAir = "", problem = "", retryIn = 0) }
        withController { c ->
            c.setMediaItems(ids.map { MediaItem.Builder().setMediaId(it).build() }, at, C.TIME_UNSET)
            c.prepare()
            c.play()
        }
    }

    fun toggle(): Unit = withController { c ->
        if (c.playWhenReady && c.mediaItemCount > 0) c.pause()
        else {
            val station = RadioLive.now.value.station
            if (c.mediaItemCount == 0 && station != null) play(station)
            else {
                c.prepare()
                c.play()
            }
        }
    }

    fun next(): Unit = withController { it.seekToNext() }
    fun previous(): Unit = withController { it.seekToPrevious() }

    fun stop() {
        withController { c ->
            c.stop()
            c.clearMediaItems()
        }
        RadioLive.set { RadioLive.Now(station = it.station) }
    }

    /** Stops in [minutes]; 0 turns the sleep timer off. */
    fun sleep(minutes: Int): Unit = RadioLive.sleepIn(minutes)

    // --- favourites ---

    fun favourite(station: Station, on: Boolean) {
        lobster.store.update { s -> s.copy(radio = RadioBook.favourite(s.radio, station, on)) }
        val wake = lobster.store.value.radio.wake
        if (!on && wake.on && wake.stationId == station.id) _note.value = "The radio alarm still plays it; choose another station for the alarm to be sure."
    }

    fun moveFavourite(id: String, by: Int) {
        lobster.store.update { s -> s.copy(radio = RadioBook.move(s.radio, id, by)) }
    }

    /**
     * Adds a station by its link (a stream, or a PLS/M3U playlist that names one), as Transistor
     * does. Only HTTPS links to public sites; a playlist is read for its first HTTPS stream.
     */
    fun addByLink(name: String, link: String) {
        viewModelScope.launch {
            try {
                val safe = link.trim().takeIf { it.startsWith("https://", ignoreCase = true) }?.let { Web.safeUrl(it) }
                    ?: throw IllegalArgumentException("Only an https:// link to a public site can be added")
                val stream = if (RadioBook.isPlaylistLink(safe)) {
                    RadioBook.streamInPlaylist(Web.get(safe, asBrowser = false, maxBytes = 64 * 1024).text)?.let { Web.safeUrl(it) }
                        ?: throw IllegalArgumentException("That playlist names no https:// stream")
                } else safe
                val station = Station(
                    id = RadioBook.linkId(stream),
                    name = RadioBook.clean(name, 120).ifBlank { Web.site(stream) },
                    stream = stream,
                    hls = RadioBook.isHlsLink(stream)
                )
                lobster.store.update { s -> s.copy(radio = RadioBook.favourite(RadioBook.played(s.radio, station), station, true)) }
                _note.value = "Added ${station.name} to your favourites"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _note.value = e.message ?: "That link couldn't be added"
            }
        }
    }

    fun setCountClicks(on: Boolean) {
        lobster.store.update { s -> s.copy(radio = s.radio.copy(countClicks = on)) }
    }

    // --- the radio alarm ---

    /** Sets the radio alarm (its station becomes a favourite, so it stays known) and says when it rings. */
    fun setWake(wake: RadioWake, station: Station?) {
        lobster.store.update { s ->
            val r = if (station != null) RadioBook.favourite(s.radio, station, true) else s.radio
            s.copy(radio = r.copy(wake = wake.copy(stationId = station?.id ?: wake.stationId)))
        }
        val at = RadioAlarm.arm(getApplication())
        _note.value = if (at > 0) "The radio alarm rings " + RadioBook.ringsAt(at, java.util.Calendar.getInstance()) else "The radio alarm is off"
    }

    // --- the controller ---

    private fun withController(block: (MediaController) -> Unit) {
        val c = controller
        if (c != null && c.isConnected) {
            block(c)
            return
        }
        waiting += block
        connect()
    }

    private fun connect() {
        if (connecting != null) return
        val app = getApplication<Application>()
        val token = SessionToken(app, ComponentName(app, RadioService::class.java))
        val future = MediaController.Builder(app, token).buildAsync()
        connecting = future
        future.addListener({
            connecting = null
            controller = runCatching { future.get() }.getOrNull()
            val c = controller
            val run = waiting.toList()
            waiting.clear()
            if (c == null) {
                RadioLive.set { it.copy(buffering = false, problem = "The radio couldn't start") }
                return@addListener
            }
            run.forEach { it(c) }
        }, ContextCompat.getMainExecutor(app))
    }

    private companion object {
        const val FRESH_MS = 10 * 60 * 1000L
    }

    override fun onCleared() {
        connecting?.let { MediaController.releaseFuture(it) }
        controller?.release()
        controller = null
        super.onCleared()
    }
}
