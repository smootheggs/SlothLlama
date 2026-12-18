package app.localmind.assistant.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * (2.14) The spectrum's colours, left to right, the usual blue-to-red; middle tones that read on
 * both the white and the black looks. Never alone: every bar comes with its words and counts.
 */
object SpectrumColors {
    val Left = Color(0xFF2B6CB0)
    val LeanLeft = Color(0xFF7AAEE0)
    val Center = Color(0xFF9E9E98)
    val LeanRight = Color(0xFFE59393)
    val Right = Color(0xFFB83A3A)
    val all = listOf(Left, LeanLeft, Center, LeanRight, Right)
}
