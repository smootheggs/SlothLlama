package app.localmind.assistant.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * The look SlothLlama and SlothLobster share (SlothLlama 2.3, SlothLobster 1.22). This file is the
 * same in both apps apart from its package line; scripts/check-shared-look.sh fails the build if
 * the two copies drift apart. Each app's theme takes its greys and sizes from here and adds its
 * own one colour: moss for the Llama, coral for the Lobster.
 *
 * The greys are neutral (no green or sea tint), so the two apps read as one family. Pages sit in
 * a rounded sheet on the canvas: inside the sheet, the theme's canvas is [Shade.sheet], so a page
 * that paints "the background" paints the sheet. Text contrast, lowest over canvas, sheet, card
 * and raised: OLED text 14.2:1, muted 6.3:1, faint 5.0:1; White text 15.9:1, muted 5.9:1,
 * faint 5.0:1. Control outlines are 3:1 or more on all four.
 */
object SharedLook {
    /** The neutral greys of one theme. */
    class Shade(
        val canvas: Color,
        /** The rounded sheet a page sits in, beside the rail. */
        val sheet: Color,
        /** Cards and panels on a page. */
        val card: Color,
        /** Writing boxes, bubbles, fields: a step above a card. */
        val raised: Color,
        val border: Color,
        val borderStrong: Color,
        val divider: Color,
        /** The outline of something you can tap: 3:1 or more. */
        val control: Color,
        val text: Color,
        val soft: Color,
        val muted: Color,
        val faint: Color,
        /** A button that can't be pressed yet, and the Lobster's quiet outlines. */
        val off: Color,
        /** The one main action (Send, New chat, New order): the text colour as a fill. */
        val inverse: Color,
        val onInverse: Color
    )

    val Oled = Shade(
        canvas = Color(0xFF000000),
        sheet = Color(0xFF111111),
        card = Color(0xFF1A1A1A),
        raised = Color(0xFF222222),
        border = Color(0xFF2A2A2A),
        borderStrong = Color(0xFF3A3A3A),
        divider = Color(0xFF242424),
        control = Color(0xFF6E6E68),
        text = Color(0xFFF2F2F0),
        soft = Color(0xFFD6D6D2),
        muted = Color(0xFFA3A39E),
        faint = Color(0xFF919189),
        off = Color(0xFF3A3A3A),
        inverse = Color(0xFFF2F2F0),
        onInverse = Color(0xFF000000)
    )

    val White = Shade(
        canvas = Color(0xFFFFFFFF),
        sheet = Color(0xFFF5F5F3),
        card = Color(0xFFFAFAF8),
        raised = Color(0xFFEEEEEB),
        border = Color(0xFFE3E3DF),
        borderStrong = Color(0xFFCDCDC8),
        divider = Color(0xFFE9E9E6),
        control = Color(0xFF7E7E78),
        text = Color(0xFF141414),
        soft = Color(0xFF2E2E2C),
        muted = Color(0xFF5B5B57),
        faint = Color(0xFF66665F),
        off = Color(0xFFCACAC5),
        inverse = Color(0xFF141414),
        onInverse = Color(0xFFFFFFFF)
    )

    /** The sheet's corners, and the gap around it. */
    val SheetCorner = 28.dp
    val SheetGap = 8.dp

    /** The rail: labels under the icons, or (compact, a setting) icons alone. */
    val RailWidth = 88.dp
    val RailCompactWidth = 72.dp
    /** The soft pill behind the chosen place's icon, in the rail and the bottom bar. */
    val PillWidth = 56.dp
    val PillHeight = 32.dp
    /** Round buttons: New chat or New order and Search at the rail's top, Settings at its foot. */
    val CircleButton = 44.dp
    /** (Llama 2.5, Lobster 1.24) The writing box's corners: the chat box, the order boxes, New chat. */
    val WritingBoxCorner = 24.dp

    /**
     * (Llama 2.26, Lobster 1.32) The writing box's insides, the same in both apps: more room where
     * the words begin than at the end, where Send sits in the corner; and a small gap between the
     * words and the row of buttons under them, so the box reads as one piece.
     */
    val WritingPadStart = 16.dp
    val WritingPadEnd = 8.dp
    val WritingPadTop = 12.dp
    val WritingPadBottom = 8.dp
    val WritingGap = 6.dp

    // --- (Llama 2.19, Lobster 1.31) One type and one set of corners for both apps ---

    /**
     * The type scale both apps use, set in the Roboto each app bundles (passed in as [sans] and
     * [mono], since each app's fonts are its own resources). Before, the Lobster bundled no font,
     * so each phone drew it in its own, with Material's letter spacing: its text read wider.
     *
     * - [Display] 28/34 semibold, [Title] 18/24 semibold, [Heading] 16/22 medium,
     * - [Body] 15/22, [Small] 13/18, [Label] 11/14 medium with 1.0 tracking,
     * - [Section] 13/18 medium, [Data] 14/20 mono.
     * - (Llama 2.26, Lobster 1.32) [Writing] 17/24: the words in the writing box, a size up so
     *   what you write reads easily as you write it.
     */
    class Type(sans: FontFamily, mono: FontFamily) {
        val Display = TextStyle(fontFamily = sans, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold)
        val Title = TextStyle(fontFamily = sans, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
        val Heading = TextStyle(fontFamily = sans, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
        val Body = TextStyle(fontFamily = sans, fontSize = 15.sp, lineHeight = 22.sp)
        val Small = TextStyle(fontFamily = sans, fontSize = 13.sp, lineHeight = 18.sp)
        val Label = TextStyle(fontFamily = sans, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Medium)
        val Section = TextStyle(fontFamily = sans, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
        val Data = TextStyle(fontFamily = mono, fontSize = 14.sp, lineHeight = 20.sp)
        val Writing = TextStyle(fontFamily = sans, fontSize = 17.sp, lineHeight = 24.sp)
    }

    /**
     * Material's text roles in the same Roboto, with no letter spacing, so a Text with no style
     * of its own, a dialog's title or a menu item matches the rest. A Text that sets only its
     * size takes [Typography.bodyLarge], whose line height is relative: 1.5× its size.
     *
     * (Llama 2.26.2, Lobster 1.32.1) [Typography.bodySmall]'s line height is relative too. A text
     * field's label slides between bodyLarge (resting in the box) and bodySmall (raised to its
     * edge) with `lerp`, which can't mix em and sp and throws: from Llama 2.19 / Lobster 1.31 every
     * field with a label crashed its page (Settings, the edit dialogs, the Lobster's settings).
     * The two must stay in the same unit; scripts/check-shared-look.sh checks.
     */
    fun typography(sans: FontFamily): Typography {
        val t = Typography()
        fun TextStyle.sans() = copy(fontFamily = sans, letterSpacing = 0.sp)
        return Typography(
            displayLarge = t.displayLarge.sans(), displayMedium = t.displayMedium.sans(), displaySmall = t.displaySmall.sans(),
            headlineLarge = t.headlineLarge.sans(), headlineMedium = t.headlineMedium.sans(), headlineSmall = t.headlineSmall.sans(),
            titleLarge = TextStyle(fontFamily = sans, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
            titleMedium = TextStyle(fontFamily = sans, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
            titleSmall = t.titleSmall.sans(),
            bodyLarge = TextStyle(fontFamily = sans, fontSize = 16.sp, lineHeight = 1.5.em),
            bodyMedium = TextStyle(fontFamily = sans, fontSize = 14.sp, lineHeight = 20.sp),
            // 18 sp at 13 sp, as before, in em so the label can slide from bodyLarge (see above).
            bodySmall = TextStyle(fontFamily = sans, fontSize = 13.sp, lineHeight = (18f / 13f).em),
            labelLarge = TextStyle(fontFamily = sans, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
            labelMedium = TextStyle(fontFamily = sans, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
            labelSmall = TextStyle(fontFamily = sans, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium)
        )
    }

    /** Five corners: 4 for bars and tags, 8 for rows, 12 for fields and menus, 16 for cards, round for chips and buttons. */
    val CornerTag = RoundedCornerShape(4.dp)
    val CornerRow = RoundedCornerShape(8.dp)
    val CornerField = RoundedCornerShape(12.dp)
    val CornerCard = RoundedCornerShape(16.dp)
    val CornerRound = RoundedCornerShape(percent = 50)

    /** Material's own shape roles, set to the same five so its menus, fields and sheets match. */
    val MaterialShapes = Shapes(
        extraSmall = CornerField,
        small = CornerRow,
        medium = CornerField,
        large = CornerCard,
        extraLarge = RoundedCornerShape(SheetCorner)
    )
}
