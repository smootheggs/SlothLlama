package app.localmind.assistant.ui.common

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowInsetsControllerCompat

/**
 * (2.82) The status bar's icons for a page with colours of its own (the Atlas's White and Paper,
 * the Reader's white page): dark over a light page, light over a dark one.
 *
 * Only where the page itself is under the status bar, a phone held upright. Beside the rail the
 * page sits in its sheet *below* the status bar, over the app's own canvas, so the icons stay
 * the app's: until 2.82 a Paper Atlas there turned them dark over OLED black, where they all
 * but vanished.
 */
@Composable
fun PageStatusBar(pageIsLight: Boolean, enabled: Boolean = true) {
    if (!enabled || LocalRailShown.current) return
    val view = LocalView.current
    DisposableEffect(pageIsLight) {
        val window = view.context.activity()?.window
        val bars = window?.let { WindowInsetsControllerCompat(it, view) }
        val before = bars?.isAppearanceLightStatusBars
        bars?.isAppearanceLightStatusBars = pageIsLight
        onDispose { if (before != null) bars.isAppearanceLightStatusBars = before }
    }
}

/** The activity behind a context, if there is one. */
internal fun Context.activity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}
