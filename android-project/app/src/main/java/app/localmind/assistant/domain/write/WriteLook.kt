package app.localmind.assistant.domain.write

/**
 * (2.80) How Write's page looks on this device: its font, the text's size, the space between
 * lines and how wide the column runs. All nine fonts are bundled with the app (SIL Open Font
 * Licence, in docs/fonts, each file pinned by its SHA-256); none is ever downloaded. Characters a
 * font doesn't have (Chinese, Japanese, Korean) come from the device's own fonts.
 */
enum class WriteFont(val label: String, val blurb: String, val family: String, val fallback: String, val bundled: Boolean) {
    LITERATA("Literata", "A book face made for reading on screens. Google Play Books' own.", "Literata", "serif", true),
    GARAMOND("EB Garamond", "Classic book type: a 16th-century face, revived.", "EB Garamond", "serif", true),
    LORA("Lora", "Warm, with a brushed hand to it. Good for essays.", "Lora", "serif", true),
    NOTO_SERIF("Noto Serif", "Plain, even serif. The app's own.", "Noto Serif", "serif", false),
    QUATTRO("iA Writer Quattro", "The writers' favourite: calm, a touch of typewriter.", "iA Writer Quattro S", "sans-serif", true),
    ATKINSON("Atkinson Hyperlegible", "Made to be read easily, letter by letter.", "Atkinson Hyperlegible", "sans-serif", true),
    ROBOTO("Roboto", "The app's own sans.", "Roboto", "sans-serif", false),
    COURIER("Courier Prime", "A typewriter. Screenplays and first drafts.", "Courier Prime", "monospace", true),
    ROBOTO_MONO("Roboto Mono", "Even widths. For notes with code in them.", "Roboto Mono", "monospace", false);

    val serif: Boolean get() = fallback == "serif"

    companion object {
        /** Noto Serif: what Write used before 2.80. */
        val DEFAULT = NOTO_SERIF

        fun of(name: String?): WriteFont = entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}

/** The text's size, as a scale on Write's own type size. */
enum class WriteSize(val label: String, val scale: Float) { S("S", 0.88f), M("M", 1f), L("L", 1.14f), XL("XL", 1.3f) }

/** The space between lines, as a multiple of the text's size. */
enum class WriteSpacing(val label: String, val lineHeight: Float) { SNUG("Snug", 1.35f), EASY("Easy", 1.6f), AIRY("Airy", 1.9f) }

/**
 * How wide the column of text runs at most, in dp (a phone is narrower anyway). (2.82) Book is
 * 640: with the side padding, about 65 characters a line at the middle size, a book's measure
 * (it was 720, nearer 80).
 */
enum class WriteWidth(val label: String, val dp: Int) { NARROW("Narrow", 560), BOOK("Book", 640), WIDE("Wide", 960) }

data class WriteLook(
    val font: WriteFont = WriteFont.DEFAULT,
    val size: WriteSize = WriteSize.M,
    val spacing: WriteSpacing = WriteSpacing.EASY,
    val width: WriteWidth = WriteWidth.BOOK
)
