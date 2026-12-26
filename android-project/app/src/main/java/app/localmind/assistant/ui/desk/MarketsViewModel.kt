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
    private val store: MarketsStore
) : ViewModel() {

    val yields: StateFlow<Markets.Yields?> = store.data.map { Markets.yields(it) }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val positions: StateFlow<List<Markets.Position>> = store.data.map { Markets.positions(it) }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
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
        if (!mailbox.state.value.enabled) return@launch
        runCatching { mailbox.refresh() }
        for (ci in mailbox.state.value.catch) {
            val c = ci.item ?: continue
            if (c.kind != "markets") continue
            val b64 = c.fileBase64 ?: continue
            try {
                store.take(String(Base64.decode(b64, Base64.DEFAULT), Charsets.UTF_8))
                _message.value = "New yields and positions from the Lobster 🦞"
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
            if (!a.backfill || store.data.value == null) {
                mailbox.send(OrderKind.MARKETS, "Markets for SlothDesk: yields positions from ${LocalDate.now().minusYears(3).withDayOfYear(1)}", deliver = "desk")
            } else {
                mailbox.send(OrderKind.MARKETS, "Markets for SlothDesk: yields positions", deliver = "desk")
            }
            if (!a.daily) mailbox.send(OrderKind.MARKETS, "Markets for SlothDesk: yields positions every day at 07:10", deliver = "desk")
            store.setAsked(MarketsStore.Asked(backfill = true, daily = true, at = System.currentTimeMillis()))
            _message.value = "Asked the Lobster 🦞 Yields come in a few minutes, positions on the first run (it needs SlothLobster 1.44)."
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            _message.value = "Couldn't reach the Lobster's mailbox: ${e.message ?: "unknown problem"}"
        }
    }
}
