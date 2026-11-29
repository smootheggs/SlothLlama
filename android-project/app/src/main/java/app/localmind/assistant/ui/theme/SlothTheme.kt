package app.localmind.assistant.ui.theme

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

enum class ThemeMode(val label: String) {
    SYSTEM("Match system"),
    LIGHT("White"),
    OLED("OLED black")
}

/**
 * Every colour the UI uses. Screens read these through [SlothPalette] (or LocalSlothColors);
 * nothing in the UI should hard-code a hex value.
 */
@Immutable
data class SlothColors(
    val isDark: Boolean,
    val canvas: Color,        // app background
    val surface: Color,       // cards, drawer
    val elevated: Color,      // composer, user bubble, inputs
    val border: Color,        // hairlines
    val borderStrong: Color,  // focused / emphasized outlines
    /** (1.69) The outline of a control you can tap (chips, outlined buttons, steppers, fields): 3:1 or more. */
    val control: Color,
    val text: Color,
    val muted: Color,         // secondary text
    val faint: Color,         // tertiary text, inactive icons
    val accent: Color,
    val onAccent: Color,
    val accentSoft: Color,    // selected states, chips
    val success: Color,
    val warning: Color,
    val danger: Color,
    val dangerSoft: Color,
    val codeBackground: Color,
    val codeText: Color,
    val scrim: Color,
    /** SlothLobster's coral, used only for Lobster things (it's the sister app's own colour). */
    val lobster: Color
)

/**
 * OLED black with a moss-green accent: the sloth's moss, calm and warm next to the mascot, and a
 * land-and-forest twin to SlothLobster's sea coral. Neutrals lean slightly green to match.
 * Contrast on black: text 18.7:1, muted 9.2:1, faint 6.0:1, accent 11.1:1.
 */
val OledColors = SlothColors(
    isDark = true,
    canvas = Color(0xFF000000),
    surface = Color(0xFF0C0E0D),
    elevated = Color(0xFF161917),
    border = Color(0xFF222624),
    borderStrong = Color(0xFF333833),
    control = Color(0xFF636A62),      // 3.8:1 on black, 3.2:1 on elevated
    text = Color(0xFFF2F2EF),
    muted = Color(0xFFA9ADA7),
    faint = Color(0xFF858A83),
    accent = Color(0xFF9CC98A),
    onAccent = Color(0xFF10200B),
    accentSoft = Color(0xFF1A2416),
    success = Color(0xFF9CC98A),      // (1.70) moss: one green, not a second one
    warning = Color(0xFFFBBF24),
    danger = Color(0xFFF87171),
    dangerSoft = Color(0xFF2A1517),
    codeBackground = Color(0xFF0E1014),
    codeText = Color(0xFFE4E7EC),
    scrim = Color(0x99000000),
    lobster = Color(0xFFF0937A)
)

val LightColors = SlothColors(
    isDark = false,
    canvas = Color(0xFFFFFFFF),
    surface = Color(0xFFF7F7F8),
    elevated = Color(0xFFF1F2F4),
    border = Color(0xFFE3E5E8),
    borderStrong = Color(0xFFCDD1D6),
    control = Color(0xFF7E847C),      // 3.8:1 on white, 3.6:1 on surface
    text = Color(0xFF131418),
    muted = Color(0xFF5A6058),
    faint = Color(0xFF646962),        // 5.0:1 on elevated (was 4.3:1)
    accent = Color(0xFF3D6B2C),       // deep moss: 6.3:1 on white (the dark theme's moss is too pale)
    onAccent = Color(0xFFFFFFFF),
    accentSoft = Color(0xFFEEF4EA),
    success = Color(0xFF3D6B2C),      // (1.70) moss
    warning = Color(0xFFB45309),
    danger = Color(0xFFB91C1C),       // 5.8:1 on elevated (was 4.3:1)
    dangerSoft = Color(0xFFFDECEC),
    codeBackground = Color(0xFFF5F6F8),
    codeText = Color(0xFF1F2328),
    scrim = Color(0x66000000),
    lobster = Color(0xFFB4492E)
)

val LocalSlothColors = staticCompositionLocalOf { OledColors }

// (1.70) Material's own text roles, in the bundled Roboto, so a Text with no style of its own,
// a dialog's title or a menu item matches the rest. Screens use SlothType's seven styles.
private val SlothTypography = Typography().let { t ->
    fun TextStyle.sans() = copy(fontFamily = SlothFonts.Sans)
    Typography(
        displayLarge = t.displayLarge.sans(), displayMedium = t.displayMedium.sans(), displaySmall = t.displaySmall.sans(),
        headlineLarge = t.headlineLarge.sans(), headlineMedium = t.headlineMedium.sans(), headlineSmall = t.headlineSmall.sans(),
        titleLarge = TextStyle(fontFamily = SlothFonts.Sans, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
        titleMedium = TextStyle(fontFamily = SlothFonts.Sans, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
        titleSmall = t.titleSmall.sans(),
        bodyLarge = TextStyle(fontFamily = SlothFonts.Sans, fontSize = 16.sp, lineHeight = 24.sp),
        bodyMedium = TextStyle(fontFamily = SlothFonts.Sans, fontSize = 14.sp, lineHeight = 20.sp),
        bodySmall = TextStyle(fontFamily = SlothFonts.Sans, fontSize = 12.sp, lineHeight = 16.sp),
        labelLarge = TextStyle(fontFamily = SlothFonts.Sans, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
        labelMedium = TextStyle(fontFamily = SlothFonts.Sans, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
        labelSmall = TextStyle(fontFamily = SlothFonts.Sans, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium)
    )
}

@Composable
fun resolveColors(mode: ThemeMode): SlothColors = when (mode) {
    ThemeMode.LIGHT -> LightColors
    ThemeMode.OLED -> OledColors
    ThemeMode.SYSTEM -> if (isSystemInDarkTheme()) OledColors else LightColors
}

@Composable
fun SlothTheme(colors: SlothColors, content: @Composable () -> Unit) {
    val scheme = if (colors.isDark) {
        darkColorScheme(
            primary = colors.accent, onPrimary = colors.onAccent,
            primaryContainer = colors.accentSoft, onPrimaryContainer = colors.accent,
            inversePrimary = colors.accent,
            // (1.69) Every role is set, so nothing falls back to Material's own purples: the
            // secondary and tertiary roles (sliders, filter chips, the time picker's AM/PM) are
            // the moss and its quiet neutrals, and the inverse ones (snackbars) a raised card.
            secondary = colors.accent, onSecondary = colors.onAccent,
            secondaryContainer = colors.accentSoft, onSecondaryContainer = colors.accent,
            tertiary = colors.accent, onTertiary = colors.onAccent,
            tertiaryContainer = colors.accentSoft, onTertiaryContainer = colors.accent,
            background = colors.canvas, onBackground = colors.text,
            surface = colors.canvas, onSurface = colors.text,
            surfaceVariant = colors.elevated, onSurfaceVariant = colors.muted,
            surfaceTint = colors.canvas,
            inverseSurface = colors.elevated, inverseOnSurface = colors.text,
            surfaceBright = colors.elevated, surfaceDim = colors.canvas,
            surfaceContainerLowest = colors.canvas,
            surfaceContainer = colors.surface, surfaceContainerHigh = colors.elevated,
            surfaceContainerHighest = colors.elevated, surfaceContainerLow = colors.surface,
            outline = colors.control, outlineVariant = colors.border,
            error = colors.danger, onError = colors.canvas,
            errorContainer = colors.dangerSoft, onErrorContainer = colors.danger,
            scrim = colors.scrim
        )
    } else {
        lightColorScheme(
            primary = colors.accent, onPrimary = colors.onAccent,
            primaryContainer = colors.accentSoft, onPrimaryContainer = colors.accent,
            inversePrimary = colors.accent,
            // (1.69) Every role is set, so nothing falls back to Material's own purples: the
            // secondary and tertiary roles (sliders, filter chips, the time picker's AM/PM) are
            // the moss and its quiet neutrals, and the inverse ones (snackbars) a raised card.
            secondary = colors.accent, onSecondary = colors.onAccent,
            secondaryContainer = colors.accentSoft, onSecondaryContainer = colors.accent,
            tertiary = colors.accent, onTertiary = colors.onAccent,
            tertiaryContainer = colors.accentSoft, onTertiaryContainer = colors.accent,
            background = colors.canvas, onBackground = colors.text,
            surface = colors.canvas, onSurface = colors.text,
            surfaceVariant = colors.elevated, onSurfaceVariant = colors.muted,
            surfaceTint = colors.canvas,
            inverseSurface = colors.elevated, inverseOnSurface = colors.text,
            surfaceBright = colors.elevated, surfaceDim = colors.canvas,
            surfaceContainerLowest = colors.canvas,
            surfaceContainer = colors.surface, surfaceContainerHigh = colors.elevated,
            surfaceContainerHighest = colors.elevated, surfaceContainerLow = colors.surface,
            outline = colors.control, outlineVariant = colors.border,
            error = colors.danger, onError = colors.canvas,
            errorContainer = colors.dangerSoft, onErrorContainer = colors.danger,
            scrim = colors.scrim
        )
    }
    CompositionLocalProvider(LocalSlothColors provides colors) {
        MaterialTheme(colorScheme = scheme, typography = SlothTypography, shapes = SlothShapes.material, content = content)
    }
}

/** Remembers the chosen theme across launches. */
@Singleton
class AppearanceStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)
    private val _mode = MutableStateFlow(
        ThemeMode.entries.firstOrNull { it.name == prefs.getString(KEY, null) } ?: ThemeMode.OLED
    )
    val mode: StateFlow<ThemeMode> = _mode.asStateFlow()

    fun set(mode: ThemeMode) {
        prefs.edit().putString(KEY, mode.name).apply()
        _mode.value = mode
    }

    private val _privacyScreen = MutableStateFlow(prefs.getBoolean(KEY_PRIVACY, false))
    /** Blocks screenshots / screen recording and blanks the app in Recents. */
    val privacyScreen: StateFlow<Boolean> = _privacyScreen.asStateFlow()

    fun setPrivacyScreen(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PRIVACY, enabled).apply()
        _privacyScreen.value = enabled
    }

    private val _fullScreen = MutableStateFlow(prefs.getBoolean(KEY_FULL_SCREEN, false))
    /** Hides the status bar and the tablet's taskbar; a swipe from the edge brings them back for a moment. */
    val fullScreen: StateFlow<Boolean> = _fullScreen.asStateFlow()

    fun setFullScreen(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_FULL_SCREEN, enabled).apply()
        _fullScreen.value = enabled
    }

    private companion object {
        const val KEY = "theme_mode"
        const val KEY_PRIVACY = "privacy_screen"
        const val KEY_FULL_SCREEN = "full_screen"
    }
}
