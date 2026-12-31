package app.localmind.assistant.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CoroutineScope

/**
 * (2.95.12) Runs [block] while the page can be seen: it's cancelled when the app goes to the
 * background and starts again when it's back. For anything that repeats on a clock. A plain
 * LaunchedEffect keeps going behind other apps for as long as the page is open.
 */
@Composable
fun WhileShown(block: suspend CoroutineScope.() -> Unit) {
    val owner = LocalLifecycleOwner.current
    val now by rememberUpdatedState(block)
    LaunchedEffect(owner) { owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { now() } }
}
