package app.localmind.assistant.data.write

import android.content.res.Resources
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.graphics.fonts.FontStyle
import app.localmind.assistant.R
import app.localmind.assistant.domain.write.WriteFont

/**
 * (2.80) Write's font files, and exact typefaces made from them for the PDF: the variable fonts
 * asked for the weight wanted, the static ones in their own files. Bundled, never downloaded.
 */
object FontFiles {
    /** The font files for [f]: upright and italic, with whether they're variable (one file, any weight). */
    data class Files(val regular: Int, val italic: Int, val bold: Int, val boldItalic: Int, val variable: Boolean)

    fun of(f: WriteFont): Files = when (f) {
        WriteFont.LITERATA -> Files(R.font.literata, R.font.literata_italic, R.font.literata, R.font.literata_italic, true)
        WriteFont.GARAMOND -> Files(R.font.eb_garamond, R.font.eb_garamond_italic, R.font.eb_garamond, R.font.eb_garamond_italic, true)
        WriteFont.LORA -> Files(R.font.lora, R.font.lora_italic, R.font.lora, R.font.lora_italic, true)
        WriteFont.NOTO_SERIF -> Files(R.font.noto_serif_regular, R.font.noto_serif_italic, R.font.noto_serif_medium, R.font.noto_serif_italic, false)
        WriteFont.QUATTRO -> Files(R.font.ia_writer_quattro_regular, R.font.ia_writer_quattro_italic, R.font.ia_writer_quattro_bold, R.font.ia_writer_quattro_bold_italic, false)
        WriteFont.ATKINSON -> Files(R.font.atkinson_hyperlegible_regular, R.font.atkinson_hyperlegible_italic, R.font.atkinson_hyperlegible_bold, R.font.atkinson_hyperlegible_bold_italic, false)
        WriteFont.ROBOTO -> Files(R.font.roboto_regular, R.font.roboto_regular, R.font.roboto_semibold, R.font.roboto_semibold, false)
        WriteFont.COURIER -> Files(R.font.courier_prime_regular, R.font.courier_prime_italic, R.font.courier_prime_bold, R.font.courier_prime_bold_italic, false)
        WriteFont.ROBOTO_MONO -> Files(R.font.roboto_mono_regular, R.font.roboto_mono_regular, R.font.roboto_mono_medium, R.font.roboto_mono_medium, false)
    }

    /** [f] as four typefaces (regular, bold, italic, bold italic) for Compile's PDF; null if they can't be made. */
    fun faces(res: Resources, f: WriteFont): BookPdf.Faces? = runCatching {
        val files = of(f)
        fun face(id: Int, weight: Int, italic: Boolean): Typeface {
            val slant = if (italic) FontStyle.FONT_SLANT_ITALIC else FontStyle.FONT_SLANT_UPRIGHT
            val font = Font.Builder(res, id).setWeight(weight).setSlant(slant)
                .apply { if (files.variable) setFontVariationSettings("'wght' $weight") }
                .build()
            return Typeface.CustomFallbackBuilder(FontFamily.Builder(font).build()).setStyle(FontStyle(weight, slant)).build()
        }
        BookPdf.Faces(
            regular = face(files.regular, FontStyle.FONT_WEIGHT_NORMAL, false),
            bold = face(files.bold, FontStyle.FONT_WEIGHT_BOLD, false),
            italic = face(files.italic, FontStyle.FONT_WEIGHT_NORMAL, true),
            boldItalic = face(files.boldItalic, FontStyle.FONT_WEIGHT_BOLD, true)
        )
    }.getOrNull()
}
