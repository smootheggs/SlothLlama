package app.localmind.assistant.ui.desk

import android.util.Base64
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.localmind.assistant.data.desk.MarketsStore
import app.localmind.assistant.data.lobster.LobsterMailbox
import app.localmind.assistant.data.lobster.OrderKind
import app.localmind.assistant.domain.desk.Markets
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/**
 * (2.67) SlothDesk › Markets: takes in the Lobster's "markets" catches (yields and positioning)
 * and asks for them: three years of history once, then every morning. The page's numbers are
 * worked out from the kept data in [Markets]; nothing here is sent anywhere but the order.
 */
@HiltViewModel
class MarketsViewModel @Inject constructor(
    private val mailbox: LobsterMailbox,
    private val store: MarketsStore,
    private val desk: app.localmind.assistant.data.desk.DeskStore
) : ViewModel() {

    val yields: StateFlow<Markets.Yields?> = store.data.map { Markets.yields(it) }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val positions: StateFlow<List<Markets.Position>> = store.data.map { Markets.positions(it) }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    /** (2.69) SOFR, fed funds, €STR and SONIA, as the Lobster brings them (SlothLobster 1.45). */
    val overnight: StateFlow<List<Markets.Overnight>> = store.data.map { Markets.overnight(it) }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** (2.69) Gold against silver and platinum, from SlothDesk's spot prices (Tiingo's XAUUSD, XAGUSD, XPTUSD). */
    val ratios: StateFlow<List<Markets.Ratio>> = desk.prices.map { b ->
        fun closes(name: String): Map<String, Double> = b?.series?.get(name)?.let { s -> s.dates.zip(s.closes).toMap() }.orEmpty()
        val gold = closes("XAUUSD")
        listOfNotNull(Markets.ratio("Gold / silver", gold, closes("XAGUSD")), Markets.ratio("Gold / platinum", gold, closes("XPTUSD")))
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val asked: StateFlow<MarketsStore.Asked> = store.askedState
    val lobsterOn: Boolean get() = mailbox.state.value.enabled

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun clearMessage() {
        _message.value = null
    }

    /** The page is shown: read what's kept, and take in anything the Lobster brought. */
    fun refresh() = viewModelScope.launch {
        store.load()
        desk.load()
        if (!mailbox.state.value.enabled) return@launch
        runCatching { mailbox.refresh() }
        for (ci in mailbox.state.value.catch) {
            val c = ci.item ?: continue
            if (c.kind != "markets") continue
            val b64 = c.fileBase64 ?: continue
            try {
                store.take(String(Base64.decode(b64, Base64.DEFAULT), Charsets.UTF_8))
                _message.value = "New markets data from the Lobster 🦞"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _message.value = "The Lobster's markets file couldn't be read: ${e.message ?: "unknown problem"}"
            }
            runCatching { mailbox.remove(ci) }
        }
    }

    /** Three years of history the first time (for the positions' percentile), then every morning. */
    fun askLobster() = viewModelScope.launch {
        store.load()
        val a = store.askedState.value
        try {
            // (2.69) Overnight rates joined the order: one asked before them gets a backfill and a daily order with them.
            if (!a.backfill || !a.rates || store.data.value == null) {
                mailbox.send(OrderKind.MARKETS, "$ORDER from ${LocalDate.now().minusYears(3).withDayOfYear(1)}", deliver = "desk")
            } else {
                mailbox.send(OrderKind.MARKETS, ORDER, deliver = "desk")
            }
            if (!a.daily || !a.rates) mailbox.send(OrderKind.MARKETS, "$ORDER every day at 07:10", deliver = "desk")
            store.setAsked(MarketsStore.Asked(backfill = true, daily = true, at = System.currentTimeMillis(), rates = true))
            _message.value = "Asked the Lobster 🦞 Yields and rates come in a few minutes, positions on the first run (overnight rates need SlothLobster 1.45)."
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            _message.value = "Couldn't reach the Lobster's mailbox: ${e.message ?: "unknown problem"}"
        }
    }

    private companion object {
        const val ORDER = "Markets for SlothDesk: yields positions rates"
    }
}
