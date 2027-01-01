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

    /** (2.87) Only the rail steps aside, for a page of writing; the system's bars stay. */
    var railAside by mutableStateOf(false)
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

/**
 * (2.87) Asks the rail to step aside while [on], so the page has its width. (3.0.2) Only Write on a phone on its
 * side while you type: on a tablet the rail stays, and full screen ([Immersive]) is what puts it away. The page's sheet and the system's bars stay as they are, and on a phone held
 * upright, where there's no rail, nothing changes.
 */
@Composable
fun RailAside(on: Boolean) {
    val state = LocalImmersive.current ?: return
    DisposableEffect(state, on) {
        state.railAside = on
        onDispose { state.railAside = false }
    }
}
