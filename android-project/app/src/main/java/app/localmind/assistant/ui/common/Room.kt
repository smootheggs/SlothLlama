package app.localmind.assistant.ui.common

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * (1.69) The five rooms a screen can be in, decided once for the whole app instead of by each
 * screen's own numbers. A phone on its side is told apart by its height first (the S25+ is
 * about 891 × 412 dp), so it never gets a tablet's two panes in a 360 dp tall window.
 *
 * - [PHONE]: narrower than 600 dp (a phone upright).
 * - [PHONE_SIDEWAYS]: shorter than 480 dp and at least 600 dp wide.
 * - [TABLET]: 600 to 840 dp wide (the Y700 upright).
 * - [WIDE]: 840 to 1,360 dp (the Y700 on its side, the Ultra upright).
 * - [ULTRA]: 1,360 dp and wider (the Tab S11 Ultra on its side).
 */
enum class Room {
    PHONE, PHONE_SIDEWAYS, TABLET, WIDE, ULTRA;

    /** Room for panes side by side: what screens used to test as "840 dp or wider". */
    val wide: Boolean get() = this == WIDE || this == ULTRA

    /** A phone, upright or on its side. */
    val phone: Boolean get() = this == PHONE || this == PHONE_SIDEWAYS

    companion object {
        val TABLET_FROM: Dp = 600.dp
        val WIDE_FROM: Dp = 840.dp
        val ULTRA_FROM: Dp = 1360.dp
        val SIDEWAYS_BELOW: Dp = 480.dp

        fun of(width: Dp, height: Dp): Room = when {
            height < SIDEWAYS_BELOW && width >= TABLET_FROM -> PHONE_SIDEWAYS
            width >= ULTRA_FROM -> ULTRA
            width >= WIDE_FROM -> WIDE
            width >= TABLET_FROM -> TABLET
            else -> PHONE
        }
    }
}

/**
 * The room of the space this box was given: its own width, with the *window's* height. (2.87) The
 * keyboard shortens a page; measured by the page's height, a tablet on its side (about 800 dp tall)
 * became "a phone on its side" as you typed, and pages like Notes and Write swapped two panes for
 * one under the keyboard. Only a phone's window is that short.
 */
@Composable
fun BoxWithConstraintsScope.room(): Room = Room.of(maxWidth, LocalConfiguration.current.screenHeightDp.dp)

/** The room of the whole window, for a screen that decides before it lays anything out. */
@Composable
fun windowRoom(): Room {
    val c = LocalConfiguration.current
    return Room.of(c.screenWidthDp.dp, c.screenHeightDp.dp)
}
