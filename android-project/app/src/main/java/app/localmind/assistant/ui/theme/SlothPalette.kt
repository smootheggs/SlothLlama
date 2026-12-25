package app.localmind.assistant.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color

/**
 * Short names for the current theme's colours, usable anywhere inside a composable:
 * `import app.localmind.assistant.ui.theme.SlothPalette as P` then `P.Text`, `P.Accent`, …
 */
object SlothPalette {
    val Canvas: Color @Composable @ReadOnlyComposable get() = LocalSlothColors.current.canvas
    val Card: Color @Composable @ReadOnlyComposable get() = LocalSlothColors.current.surface
    val Elevated: Color @Composable @ReadOnlyComposable get() = LocalSlothColors.current.elevated
    val Border: Color @Composable @ReadOnlyComposable get() = LocalSlothColors.current.border
    val BorderStrong: Color @Composable @ReadOnlyComposable get() = LocalSlothColors.current.borderStrong
    /** (1.69) Outlines of things you can tap: 3:1 against the page, where Border is a hairline. */
    val Control: Color @Composable @ReadOnlyComposable get() = LocalSlothColors.current.control
    val Text: Color @Composable @ReadOnlyComposable get() = LocalSlothColors.current.text
    val Muted: Color @Composable @ReadOnlyComposable get() = LocalSlothColors.current.muted
    val Faint: Color @Composable @ReadOnlyComposable get() = LocalSlothColors.current.faint
    val Accent: Color @Composable @ReadOnlyComposable get() = LocalSlothColors.current.accent
    val OnAccent: Color @Composable @ReadOnlyComposable get() = LocalSlothColors.current.onAccent
    val AccentSoft: Color @Composable @ReadOnlyComposable get() = LocalSlothColors.current.accentSoft
    val Success: Color @Composable @ReadOnlyComposable get() = LocalSlothColors.current.success
    val Warning: Color @Composable @ReadOnlyComposable get() = LocalSlothColors.current.warning
    val Danger: Color @Composable @ReadOnlyComposable get() = LocalSlothColors.current.danger
    val DangerSoft: Color @Composable @ReadOnlyComposable get() = LocalSlothColors.current.dangerSoft
    val CodeBackground: Color @Composable @ReadOnlyComposable get() = LocalSlothColors.current.codeBackground
    val CodeText: Color @Composable @ReadOnlyComposable get() = LocalSlothColors.current.codeText
    val Lobster: Color @Composable @ReadOnlyComposable get() = LocalSlothColors.current.lobster
    /** (2.3) The sheet a page sits in beside the rail. */
    val Sheet: Color @Composable @ReadOnlyComposable get() = LocalSlothColors.current.sheet
    /** (2.31) The canvas around the sheet (inside it, the canvas is the sheet's colour). */
    val Frame: Color @Composable @ReadOnlyComposable get() =
        LocalSlothColors.current.let { if (it.frame == Color.Unspecified) it.canvas else it.frame }
    /** (2.3) Send, Stop, New chat: white on OLED black, black on White. */
    val Inverse: Color @Composable @ReadOnlyComposable get() = LocalSlothColors.current.inverse
    val OnInverse: Color @Composable @ReadOnlyComposable get() = LocalSlothColors.current.onInverse
}

/** (1.75) The Trader's Au, in gold, wherever its badge shows (Home, the chat list, the edition). */
val TraderGold = androidx.compose.ui.graphics.Color(0xFFE2C26B)
