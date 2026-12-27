package app.localmind.assistant.ui.write

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import app.localmind.assistant.R
import app.localmind.assistant.domain.write.WriteFont
import app.localmind.assistant.ui.theme.SlothFonts

/**
 * (2.80) Write's fonts as Compose families. The variable ones (Literata, EB Garamond, Lora) are
 * one file each for upright and italic: each weight below asks the file for that weight. The
 * static ones have a file per style. Made once, when first asked for.
 */
object WriteFonts {
    private fun variable(upright: Int, italic: Int): FontFamily = FontFamily(
        listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).flatMap { w ->
            listOf(Font(upright, w, FontStyle.Normal), Font(italic, w, FontStyle.Italic))
        }
    )

    private fun four(regular: Int, italic: Int, bold: Int, boldItalic: Int): FontFamily = FontFamily(
        Font(regular, FontWeight.Normal, FontStyle.Normal),
        Font(italic, FontWeight.Normal, FontStyle.Italic),
        Font(bold, FontWeight.Bold, FontStyle.Normal),
        Font(boldItalic, FontWeight.Bold, FontStyle.Italic)
    )

    private val families = HashMap<WriteFont, FontFamily>()

    fun family(f: WriteFont): FontFamily = synchronized(families) {
        families.getOrPut(f) {
            when (f) {
                WriteFont.LITERATA -> variable(R.font.literata, R.font.literata_italic)
                WriteFont.GARAMOND -> variable(R.font.eb_garamond, R.font.eb_garamond_italic)
                WriteFont.LORA -> variable(R.font.lora, R.font.lora_italic)
                WriteFont.NOTO_SERIF -> SlothFonts.Serif
                WriteFont.QUATTRO -> four(R.font.ia_writer_quattro_regular, R.font.ia_writer_quattro_italic, R.font.ia_writer_quattro_bold, R.font.ia_writer_quattro_bold_italic)
                WriteFont.ATKINSON -> four(R.font.atkinson_hyperlegible_regular, R.font.atkinson_hyperlegible_italic, R.font.atkinson_hyperlegible_bold, R.font.atkinson_hyperlegible_bold_italic)
                WriteFont.ROBOTO -> SlothFonts.Sans
                WriteFont.COURIER -> four(R.font.courier_prime_regular, R.font.courier_prime_italic, R.font.courier_prime_bold, R.font.courier_prime_bold_italic)
                WriteFont.ROBOTO_MONO -> SlothFonts.Mono
            }
        }
    }
}
