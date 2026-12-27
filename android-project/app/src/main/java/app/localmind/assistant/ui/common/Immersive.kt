package app.localmind.assistant.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * (2.77) A page that wants the whole screen, such as Writing's full screen: while it asks, the
 * app's places (the rail on the left, or the bar along the bottom) and the system's status and
 * navigation bars hide. A swipe from the edge shows the system's bars for a moment, as with the
 * Full screen setting. Leaving the page (or Back) gives everything back.
 */
class ImmersiveState {
    var on by mutableStateOf(false)
        internal set
}

val LocalImmersive = staticCompositionLocalOf<ImmersiveState?> { null }

/** Asks for the whole screen while [on]; let go when the page leaves. */
@Composable
fun Immersive(on: Boolean) {
    val state = LocalImmersive.current ?: return
    DisposableEffect(state, on) {
        state.on = on
        onDispose { state.on = false }
    }
}
