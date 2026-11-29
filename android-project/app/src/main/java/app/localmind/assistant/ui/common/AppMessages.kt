package app.localmind.assistant.ui.common

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.collectLatest

/**
 * (1.69) One way to say "done" for the whole app, in place of Android's Toasts: a short line
 * shown as the app's own snackbar (a raised card in the theme's colours, over the keyboard),
 * from a screen or from code that has no screen of its own (read-aloud, the tutor's voice).
 * Problems that belong to a field still show beside it, in amber.
 */
object AppMessages {
    data class Message(val text: String, val long: Boolean)

    private val _messages = MutableSharedFlow<Message>(extraBufferCapacity = 8, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val messages: SharedFlow<Message> = _messages.asSharedFlow()

    /** Shows [text] for a few seconds ([long]: a little longer, for a sentence to read). */
    fun show(text: String, long: Boolean = false) {
        val t = text.filter { it == '\n' || !it.isISOControl() }.trim().take(300)
        if (t.isNotEmpty()) _messages.tryEmit(Message(t, long))
    }
}

/** The host for [AppMessages]: one, at the root of the app. */
@Composable
fun AppMessageHost(modifier: Modifier = Modifier) {
    val state = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        // A new message takes the place of the one showing.
        AppMessages.messages.collectLatest { m ->
            state.showSnackbar(m.text, duration = if (m.long) SnackbarDuration.Long else SnackbarDuration.Short)
        }
    }
    SnackbarHost(state, modifier)
}
