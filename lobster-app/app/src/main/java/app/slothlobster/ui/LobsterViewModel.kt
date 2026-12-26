package app.slothlobster.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.slothlobster.core.KeptCatch
import app.slothlobster.core.Live
import app.slothlobster.core.Lobster
import app.slothlobster.core.Saved
import app.slothlobster.core.Settings
import app.slothlobster.jobs.RepeatRule
import app.slothlobster.mailbox.OrderKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LobsterViewModel(app: Application) : AndroidViewModel(app) {

    val lobster = Lobster.get(app)
    val saved: StateFlow<Saved> = lobster.store.saved
    val live: StateFlow<Live> = lobster.live

    /** Ticks every 20 seconds, for "2 min ago" and to notice SlothLlama filing a catch. */
    private val _now = MutableStateFlow(System.currentTimeMillis())
    val now: StateFlow<Long> = _now.asStateFlow()

    /** (1.21) Counts up each time the radio's notification or alarm asks for the player. */
    private val _listenAsked = MutableStateFlow(0)
    val listenAsked: StateFlow<Int> = _listenAsked.asStateFlow()
    fun openListen() { _listenAsked.value += 1 }
    fun listenUsed() { _listenAsked.value = 0 }

    /** (1.33) Debug builds only: a page to open by name, for the screen check (see MainActivity). */
    private val _screenAsked = MutableStateFlow<String?>(null)
    val screenAsked: StateFlow<String?> = _screenAsked.asStateFlow()
    fun openScreen(name: String) { _screenAsked.value = name }

    /** (1.22) The rail's + asks for a new order: the Deck puts the cursor in its order box. */
    private val _orderAsked = MutableStateFlow(0)
    val orderAsked: StateFlow<Int> = _orderAsked.asStateFlow()
    fun askOrder() { _orderAsked.value += 1 }
    fun orderUsed() { _orderAsked.value = 0 }

    /** Text shared to the Lobster from another app, waiting in the order box. */
    private val _shared = MutableStateFlow<String?>(null)
    val shared: StateFlow<String?> = _shared.asStateFlow()

    init {
        lobster.applyAwake()
        viewModelScope.launch(Dispatchers.IO) {
            while (isActive) {
                lobster.refreshLive()
                _now.value = System.currentTimeMillis()
                delay(20_000)
            }
        }
    }

    fun refresh() {
        viewModelScope.launch(Dispatchers.IO) { lobster.refreshLive() }
        lobster.engine.poke()
    }

    fun share(text: String?) {
        if (!text.isNullOrBlank()) _shared.value = text.trim()
    }

    fun sharedUsed() {
        _shared.value = null
    }

    fun send(kind: OrderKind, text: String, deep: Boolean, repeat: RepeatRule?) = lobster.newOrder(kind, text, deep, repeat)
    fun setRepeatOn(id: String, on: Boolean) = lobster.setRepeatOn(id, on)
    fun removeRepeat(id: String) = lobster.removeRepeat(id)
    fun cancel(id: String) = lobster.cancel(id)
    fun sendNow(id: String) = lobster.sendNow(id)
    fun again(id: String) = lobster.again(id)
    fun remove(id: String) = lobster.remove(id)

    fun setPaused(on: Boolean) = lobster.setPaused(on)
    fun stopEverything() = lobster.stopEverything()

    fun addWatch(target: String, hours: Int, keywords: List<String>) = lobster.addWatch(target, hours, keywords)
    fun setWatchFilter(id: String, section: String, keywords: List<String>) = lobster.setWatchFilter(id, section, keywords)
    fun setWatchOn(id: String, on: Boolean) = lobster.setWatchOn(id, on)
    fun setWatchEvery(id: String, hours: Int) = lobster.setWatchEvery(id, hours)
    fun checkWatchNow(id: String) = lobster.checkWatchNow(id)

    /** (1.40) The feed being tested now, and the last test's answer, for the Feed health page. */
    private val _feedTest = MutableStateFlow<Pair<String, String?>?>(null)
    val feedTest: StateFlow<Pair<String, String?>?> = _feedTest.asStateFlow()

    /** (1.40) A feed read now (not when offline or paused: a test that can't go out would count against it). */
    fun testFeed(url: String) {
        if (_feedTest.value?.second == null && _feedTest.value != null) return
        val why = lobster.offlineReason() ?: if (lobster.isPaused()) "The Lobster is paused" else null
        if (why != null) { _feedTest.value = url to why; return }
        _feedTest.value = url to null
        viewModelScope.launch(Dispatchers.IO) {
            val aside = runCatching { lobster.engine.readFeedNow(url) }.getOrNull()
            val last = lobster.store.value.feedLog[url]?.lastOrNull()
            _feedTest.value = url to when {
                last == null || !last.ok -> "Couldn't read it just now"
                aside != null -> "Read it: still set aside (${aside.detail})"
                else -> "Read it: ${last.items} stories, nothing wrong"
            }
        }
    }

    /** (1.40) A feed let back in by hand. */
    fun releaseFeed(url: String) {
        viewModelScope.launch(Dispatchers.IO) { lobster.engine.releaseFeed(url) }
    }
    fun removeWatch(id: String) = lobster.removeWatch(id)

    fun pair(code: String): Boolean = lobster.pair(code)
    fun unpair() = lobster.unpair()
    fun setFolder(uri: Uri) = lobster.setFolder(uri)
    fun settings(change: (Settings) -> Settings) = lobster.settings(change)
    fun briefNow() = lobster.briefNow()

    private val _dataKey = MutableStateFlow(lobster.hasTiingoKey())
    /** A Tiingo key is saved (SlothDesk's prices). */
    val dataKey: StateFlow<Boolean> = _dataKey.asStateFlow()

    fun setDataKey(key: String?): Boolean = lobster.setTiingoKey(key).also { _dataKey.value = lobster.hasTiingoKey() }

    private val _paperKey = MutableStateFlow(lobster.hasOpenAlexKey())
    /** (1.20) An OpenAlex key is saved (Papers orders). */
    val paperKey: StateFlow<Boolean> = _paperKey.asStateFlow()

    fun setPaperKey(key: String?): Boolean = lobster.setOpenAlexKey(key).also { _paperKey.value = lobster.hasOpenAlexKey() }
    fun setFeeds(text: String) = lobster.setFeeds(text)
    fun importOpml(uri: Uri) = lobster.importOpml(uri)

    suspend fun loadCatch(id: String): KeptCatch? = withContext(Dispatchers.IO) { lobster.loadCatch(id) }
}
