package app.localmind.assistant.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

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
}
