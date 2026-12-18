package app.localmind.assistant.data.edition

import android.content.Context
import app.localmind.assistant.data.lobster.LobsterMailbox
import app.localmind.assistant.data.lobster.OrderKind
import app.localmind.assistant.domain.edition.EditionSetup
import app.localmind.assistant.domain.edition.Editions
import app.localmind.assistant.domain.edition.OneExpress
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * (1.96) Sends the Express's settings to this device's Lobster: when you send them, and on its own
 * a little after they change (here or, through devices in step, on another device), so every
 * Lobster has the same sections. The device that prints the paper gets them as they are; any other
 * gets them "quiet", so its Lobster makes no paper of its own unless asked (Make one here).
 * It only sends on its own where the Express was set up before (sent once), or on the press.
 */
@OptIn(FlowPreview::class)
@Singleton
class ExpressSender @Inject constructor(
    @ApplicationContext context: Context,
    private val store: EditionStore,
    private val mailbox: LobsterMailbox,
    private val sync: dagger.Lazy<app.localmind.assistant.data.sync.DeviceSync>
) {
    private val prefs = context.getSharedPreferences("express", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    @Volatile private var started = false

    /** Starts watching the settings (once). */
    fun start() {
        if (started) return
        started = true
        scope.launch {
            store.load()
            val me = sync.get().state.map { it.paired to it.deviceId }.distinctUntilChanged()
            // (2.11) The Lobster's version too, so one updated to read round-ups gets their words.
            val version = mailbox.state.map { it.status?.version }.distinctUntilChanged()
            combine(store.setup, me, version) { s, (paired, id), _ -> Triple(s, paired, id) }
                .debounce(AUTO_SEND_MS)
                .collect { (s, paired, id) -> runCatching { autoSend(s, paired, id) } }
        }
    }

    /** Whether this device's Lobster should stay quiet: paired, and another device prints the paper. */
    fun quiet(setup: EditionSetup): Boolean {
        val st = sync.get().state.value
        return st.paired && OneExpress.quiet(setup, st.deviceId)
    }

    /** Whether this device prints the paper for your other devices. */
    fun pressing(setup: EditionSetup): Boolean {
        val st = sync.get().state.value
        return st.paired && OneExpress.pressing(setup, st.deviceId)
    }

    private suspend fun autoSend(setup: EditionSetup, paired: Boolean, me: String) {
        if (!mailbox.isReady) return
        val quiet = paired && OneExpress.quiet(setup, me)
        val pressing = paired && OneExpress.pressing(setup, me)
        // Never set up here: the Lobster's daily brief stays until you send the settings yourself.
        if (setup.sentAt == 0L && !pressing) return
        val roleChanged = prefs.getBoolean(KEY_QUIET, false) != quiet
        // (2.11, 2.12) A Lobster just updated gets the plan again, with what it now reads
        // (round-up words, ready by the time, breaking headlines).
        val version = mailbox.state.value.status?.version
        val upgraded = !version.isNullOrBlank() && prefs.getString(KEY_SENT_TO, null) != version
        if (!setup.unsent && !roleChanged && !upgraded) return
        send(now = false)
    }

    /**
     * Puts the settings in the mailbox (with [now], the Lobster makes an edition straight away,
     * quiet or not). Returns what to tell you; throws with a readable message if it can't.
     */
    suspend fun send(now: Boolean): String = lock.withLock {
        val s = store.setup.value
        val quiet = quiet(s)
        // An older Lobster cuts every order at 4,000 characters: refuse rather than send half.
        val version = mailbox.state.value.status?.version
        val old = !Editions.lobsterAtLeast(version, 1, 17)
        // (2.6) SlothLobster 1.25 reads pack feeds and takes up to 64,000 characters; an older one
        // gets the plan without them (it would ignore them anyway). Until the Lobster has said which
        // version it is, the plan goes without them, so it's never cut short.
        val packs = !version.isNullOrBlank() && Editions.lobsterAtLeast(version, 1, 25)
        val max = when {
            old -> Editions.OLD_LOBSTER_PLAN_CHARS
            packs -> Editions.BIG_PLAN_CHARS
            else -> Editions.MAX_PLAN_CHARS
        }
        val at = System.currentTimeMillis()
        // (2.11) SlothLobster 1.28 leaves round-ups out itself, given the words.
        val roundups = !version.isNullOrBlank() && Editions.lobsterAtLeast(version, 1, 28)
        val text = Editions.planOrder(s, now, at, max, quiet = quiet, packs = packs, roundups = roundups)
            ?: error(if (old) "Too long for this Lobster: update it to 1.17, or take a few words out" else "Too many sources or words for one order: take a few out")
        mailbox.send(OrderKind.EDITION, text, deliver = "edition")
        store.saveSetup { it.copy(sentAt = at) }
        prefs.edit().putBoolean(KEY_QUIET, quiet).putString(KEY_SENT_TO, version.orEmpty()).apply()
        when {
            now && quiet -> "Sent: this device's Lobster makes one now"
            now -> "Sent: the Lobster will make an edition now"
            else -> "Sent to the Lobster"
        }
    }

    private companion object {
        const val KEY_QUIET = "sent_quiet"
        /** The Lobster's version the plan was last sent to. */
        const val KEY_SENT_TO = "sent_to_version"
        /** A little after the last change, so a section being edited isn't sent at every tap. */
        const val AUTO_SEND_MS = 20_000L
    }
}
