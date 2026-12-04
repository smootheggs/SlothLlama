package app.localmind.assistant.ui.sync

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.localmind.assistant.data.lobster.LobsterMailbox
import app.localmind.assistant.data.lobster.MailboxState
import app.localmind.assistant.data.sync.DeviceSync
import app.localmind.assistant.data.sync.DevicesState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** (1.89) Settings → Devices in step. */
@HiltViewModel
class DevicesViewModel @Inject constructor(
    private val sync: DeviceSync,
    mailbox: LobsterMailbox
) : ViewModel() {
    val state: StateFlow<DevicesState> = sync.state
    val lobster: StateFlow<MailboxState> = mailbox.state

    fun syncNow() {
        viewModelScope.launch { sync.syncNow(force = true) }
    }

    fun code(): String? = sync.code()

    fun startNew() = sync.startNew()

    /** False when [code] isn't a pairing code (or has a typo). */
    fun join(code: String): Boolean = sync.join(code)

    fun leave() = sync.leave()

    fun setKind(kind: String, on: Boolean) = sync.setKind(kind, on)
}
