package app.localmind.assistant.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.localmind.assistant.R

/**
 * (1.70) The app's fonts, bundled so the S25+, the Y700 and the Ultra draw the same letters
 * (each phone maker ships its own system fonts). Roboto for reading, Noto Serif for formula
 * terms, chart axes and the papers' headlines, Roboto Mono for numbers that line up. Letters
 * they don't have (Chinese, Japanese, emoji) come from the system's fonts as before. All three
 * are under the SIL Open Font License (docs/fonts).
 */
object SlothFonts {
    val Sans = FontFamily(
        Font(R.font.roboto_regular, FontWeight.Normal),
        Font(R.font.roboto_medium, FontWeight.Medium),
        Font(R.font.roboto_semibold, FontWeight.SemiBold)
    )
    val Serif = FontFamily(
        Font(R.font.noto_serif_regular, FontWeight.Normal),
        Font(R.font.noto_serif_italic, FontWeight.Normal, FontStyle.Italic),
        Font(R.font.noto_serif_medium, FontWeight.Medium)
    )
    val Mono = FontFamily(
        Font(R.font.roboto_mono_regular, FontWeight.Normal),
        Font(R.font.roboto_mono_medium, FontWeight.Medium)
    )
}

/**
 * (1.70) Seven text styles in place of sizes typed screen by screen. Colour is left to the
 * caller (Text, Muted or Faint from [SlothPalette]); a style sets size, line height, weight and
 * letter spacing.
 *
 * - [Display] 28/34 semibold: Home's hello, a page's one big line.
 * - [Title] 18/24 semibold: top bars, a sheet's title.
 * - [Heading] 16/22 medium: a card's or a section's title.
 * - [Body] 15/22: everything you read.
 * - [Small] 13/18: details, readings under a result.
 * - [Label] 11/14, 1.0 tracking: small tags and badges.
 * - [Section] 13/18 medium (2.4): a section's name in plain words, over its rows ("Today").
 * - [Data] 14 mono: numbers that line up in tables and figures.
 */
object SlothType {
    val Display = TextStyle(fontFamily = SlothFonts.Sans, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold)
    val Title = TextStyle(fontFamily = SlothFonts.Sans, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
    val Heading = TextStyle(fontFamily = SlothFonts.Sans, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
    val Body = TextStyle(fontFamily = SlothFonts.Sans, fontSize = 15.sp, lineHeight = 22.sp)
    val Small = TextStyle(fontFamily = SlothFonts.Sans, fontSize = 13.sp, lineHeight = 18.sp)
    val Label = TextStyle(fontFamily = SlothFonts.Sans, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Medium)
    val Section = TextStyle(fontFamily = SlothFonts.Sans, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
    val Data = TextStyle(fontFamily = SlothFonts.Mono, fontSize = 14.sp, lineHeight = 20.sp)

    /** Formula terms and axis names: Noto Serif italic, at the size of the text around them. */
    val Term = TextStyle(fontFamily = SlothFonts.Serif, fontStyle = FontStyle.Italic)
}

/**
 * (1.70) Five corners: [Tag] 4 for bars and tags, [Row] 8 for rows and small boxes, [Field] 12
 * for fields, menus and snackbars, [Card] 16 for cards, and round (50%) for chips and buttons.
 */
object SlothShapes {
    val Tag = RoundedCornerShape(4.dp)
    val Row = RoundedCornerShape(8.dp)
    val Field = RoundedCornerShape(12.dp)
    val Card = RoundedCornerShape(16.dp)
    val Round = RoundedCornerShape(percent = 50)

    /** Material's own shape roles, set to the same five so its menus, fields and sheets match. */
    val material = Shapes(
        extraSmall = Field,
        small = Row,
        medium = Field,
        large = Card,
        extraLarge = RoundedCornerShape(28.dp)
    )
}

/**
 * (1.70) Colours for charts, kept apart from the status colours so a line on a chart never reads
 * as a warning: moss, sky, ochre, rose and stone, in that order, then the text colours.
 * Tuned for black (and, darker, for white): each is 4.5:1 or more on its page.
 */
object SlothChart {
    private val dark = listOf(Color(0xFF9CC98A), Color(0xFF86B6E0), Color(0xFFC9B27A), Color(0xFFD99AAE), Color(0xFFB8B2A7))
    private val light = listOf(Color(0xFF3D6B2C), Color(0xFF2F6EA8), Color(0xFF7A5D1A), Color(0xFFA34D6B), Color(0xFF6B665E))

    fun series(isDark: Boolean): List<Color> = if (isDark) dark else light
}
