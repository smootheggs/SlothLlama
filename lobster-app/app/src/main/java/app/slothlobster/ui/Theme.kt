package app.slothlobster.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import app.slothlobster.R

/** Settings → Look. Stored by name in the Lobster's settings. */
enum class ThemeChoice(val id: String, val label: String) {
    SYSTEM("system", "Match the tablet"),
    WHITE("white", "White"),
    OLED("oled", "OLED black");

    companion object {
        fun of(id: String?): ThemeChoice = entries.firstOrNull { it.id == id } ?: OLED
    }
}

/**
 * Every colour the Lobster's screens use. The greys come from [SharedLook], the same as
 * SlothLlama's (1.22); coral is the Lobster's own: the chosen tab, new things and progress, and
 * (1.46) the dot while it's diving. Awake is a quiet grey dot (until 1.46 sea teal: a third
 * colour, where the two apps' story is moss and coral); problems are a soft red. The main action (Send) is [inverse]: white on
 * OLED black, black on White. Text contrast is at least 4.5:1 in both themes.
 */
@Immutable
data class SeaColors(
    val isDark: Boolean,
    val canvas: Color,
    /** (1.22) The rounded sheet a page sits in beside the rail; inside it, [canvas] is this. */
    val sheet: Color,
    val card: Color,
    val raised: Color,
    val border: Color,
    val borderStrong: Color,
    val divider: Color,
    val text: Color,
    val soft: Color,
    val muted: Color,
    val faint: Color,
    val coral: Color,
    val onCoral: Color,
    val coralSoft: Color,
    val off: Color,
    val danger: Color,
    val dangerSoft: Color,
    val dangerLine: Color,
    val bubble: Color,
    val awake: Color,
    /** (1.22) Send and the other main actions. */
    val inverse: Color,
    val onInverse: Color
) {
    /** (1.22) The colours inside the sheet: the sheet is the page's background. */
    fun inSheet(): SeaColors = copy(canvas = sheet)
}

private fun sea(isDark: Boolean, g: SharedLook.Shade, coral: Color, onCoral: Color, coralSoft: Color, danger: Color,
                dangerSoft: Color, dangerLine: Color, bubble: Color) = SeaColors(
    isDark = isDark, canvas = g.canvas, sheet = g.sheet, card = g.card, raised = g.raised, border = g.border,
    borderStrong = g.borderStrong, divider = g.divider, text = g.text, soft = g.soft, muted = g.muted, faint = g.faint,
    coral = coral, onCoral = onCoral, coralSoft = coralSoft, off = g.off, danger = danger, dangerSoft = dangerSoft,
    dangerLine = dangerLine, bubble = bubble, awake = g.soft, inverse = g.inverse, onInverse = g.onInverse
)

/** OLED black: coral 6.4:1 even on a raised box. */
val OledSea = sea(
    isDark = true, g = SharedLook.Oled,
    coral = Color(0xFFFF7F66), onCoral = Color(0xFF1A0A06), coralSoft = Color(0xFF2B1814),
    danger = Color(0xFFF59B9B), dangerSoft = Color(0xFF2A1416), dangerLine = Color(0xFF7F1D1D),
    bubble = Color(0xFF7DD3FC)
)

/** White: a deeper coral (4.8:1 even on a raised box) so everything still reads. */
val WhiteSea = sea(
    isDark = false, g = SharedLook.White,
    coral = Color(0xFFB83F27), onCoral = Color(0xFFFFFFFF), coralSoft = Color(0xFFFAE6E0),
    danger = Color(0xFFB42318), dangerSoft = Color(0xFFFDECEA), dangerLine = Color(0xFFF3B5AE),
    bubble = Color(0xFF0369A1)
)

val LocalSea = staticCompositionLocalOf { OledSea }

/** The current theme's colours, by name: `Sea.Coral`, `Sea.Text`, … (inside composables). */
object Sea {
    val Canvas: Color @Composable @ReadOnlyComposable get() = LocalSea.current.canvas
    val Card: Color @Composable @ReadOnlyComposable get() = LocalSea.current.card
    val Raised: Color @Composable @ReadOnlyComposable get() = LocalSea.current.raised
    val Border: Color @Composable @ReadOnlyComposable get() = LocalSea.current.border
    val BorderStrong: Color @Composable @ReadOnlyComposable get() = LocalSea.current.borderStrong
    val Divider: Color @Composable @ReadOnlyComposable get() = LocalSea.current.divider
    val Text: Color @Composable @ReadOnlyComposable get() = LocalSea.current.text
    val Soft: Color @Composable @ReadOnlyComposable get() = LocalSea.current.soft
    val Muted: Color @Composable @ReadOnlyComposable get() = LocalSea.current.muted
    val Faint: Color @Composable @ReadOnlyComposable get() = LocalSea.current.faint
    val Coral: Color @Composable @ReadOnlyComposable get() = LocalSea.current.coral
    val OnCoral: Color @Composable @ReadOnlyComposable get() = LocalSea.current.onCoral
    val CoralSoft: Color @Composable @ReadOnlyComposable get() = LocalSea.current.coralSoft
    val Off: Color @Composable @ReadOnlyComposable get() = LocalSea.current.off
    val Danger: Color @Composable @ReadOnlyComposable get() = LocalSea.current.danger
    val DangerSoft: Color @Composable @ReadOnlyComposable get() = LocalSea.current.dangerSoft
    val DangerLine: Color @Composable @ReadOnlyComposable get() = LocalSea.current.dangerLine
    val Bubble: Color @Composable @ReadOnlyComposable get() = LocalSea.current.bubble
    val Awake: Color @Composable @ReadOnlyComposable get() = LocalSea.current.awake
    val Sheet: Color @Composable @ReadOnlyComposable get() = LocalSea.current.sheet
    val Inverse: Color @Composable @ReadOnlyComposable get() = LocalSea.current.inverse
    val OnInverse: Color @Composable @ReadOnlyComposable get() = LocalSea.current.onInverse
}

@Composable
fun seaColors(choice: ThemeChoice): SeaColors = when (choice) {
    ThemeChoice.WHITE -> WhiteSea
    ThemeChoice.OLED -> OledSea
    ThemeChoice.SYSTEM -> if (isSystemInDarkTheme()) OledSea else WhiteSea
}

/**
 * (1.31) Roboto, bundled as SlothLlama's is, so both apps draw the same letters on every phone
 * (before, each phone used its own font, with Material's letter spacing). SIL Open Font License
 * (docs/fonts). Numbers that line up keep the system's monospace.
 */
object LobsterFonts {
    val Sans = FontFamily(
        Font(R.font.roboto_regular, FontWeight.Normal),
        Font(R.font.roboto_medium, FontWeight.Medium),
        Font(R.font.roboto_semibold, FontWeight.SemiBold)
    )
}

/** (1.31) The type scale SlothLlama uses, from [SharedLook]: Display, Title, Heading, Body, Small, Label, Section, Data. */
val LobsterType = SharedLook.Type(LobsterFonts.Sans, FontFamily.Monospace)

private val LobsterTypography = SharedLook.typography(LobsterFonts.Sans)

@Composable
fun LobsterTheme(colors: SeaColors, content: @Composable () -> Unit) {
    val scheme = if (colors.isDark) {
        darkColorScheme(
            primary = colors.coral, onPrimary = colors.onCoral,
            background = colors.canvas, onBackground = colors.text,
            surface = colors.card, onSurface = colors.text,
            surfaceVariant = colors.raised, onSurfaceVariant = colors.muted,
            surfaceContainerHigh = colors.raised, surfaceContainer = colors.card,
            outline = colors.off, outlineVariant = colors.border,
            error = colors.danger
        )
    } else {
        lightColorScheme(
            primary = colors.coral, onPrimary = colors.onCoral,
            background = colors.canvas, onBackground = colors.text,
            surface = colors.card, onSurface = colors.text,
            surfaceVariant = colors.raised, onSurfaceVariant = colors.muted,
            surfaceContainerHigh = colors.raised, surfaceContainer = colors.card,
            outline = colors.off, outlineVariant = colors.border,
            error = colors.danger
        )
    }
    CompositionLocalProvider(LocalSea provides colors) {
        MaterialTheme(colorScheme = scheme, typography = LobsterTypography, shapes = SharedLook.MaterialShapes, content = content)
    }
}
