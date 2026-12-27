package app.localmind.assistant.domain.ink

/**
 * (2.83) A pen kept for one tap on the big tablet's palette: a drawing tool, its colour (one of
 * the six, or any colour as [argb], 0 for none) and its width (a scale on the tool's own).
 */
data class PenPreset(val tool: InkTool, val colour: InkColour, val argb: Int, val width: Float)

/** Kept as one short line in the notepad's settings; read back with every field checked. */
object PenPresets {
    const val MAX = 5

    val DEFAULT: List<PenPreset> = listOf(
        PenPreset(InkTool.PEN, InkColour.INK, 0, 0.6f),
        PenPreset(InkTool.PEN, InkColour.GREEN, 0, 1.2f),
        PenPreset(InkTool.HIGHLIGHTER, InkColour.YELLOW, 0, 1f)
    )

    fun encode(presets: List<PenPreset>): String =
        presets.take(MAX).joinToString(";") { "${it.tool.name},${it.colour.name},${it.argb},${it.width}" }

    /** Each part checked: a drawing tool, a known colour, a width within the slider's. Bad parts are dropped. */
    fun decode(s: String?): List<PenPreset> {
        if (s == null) return DEFAULT
        if (s.isBlank() || s.length > 400) return emptyList()
        return s.split(';').mapNotNull { part ->
            val f = part.split(',')
            if (f.size != 4) return@mapNotNull null
            val tool = InkTool.entries.firstOrNull { it.name == f[0] }?.takeIf { it.inks } ?: return@mapNotNull null
            val colour = InkColour.entries.firstOrNull { it.name == f[1] } ?: return@mapNotNull null
            val argb = f[2].toIntOrNull() ?: return@mapNotNull null
            val width = f[3].toFloatOrNull()?.takeIf { it.isFinite() && it in InkTools.MIN_WIDTH..InkTools.MAX_WIDTH } ?: return@mapNotNull null
            PenPreset(tool, colour, if (argb == 0) 0 else argb or OPAQUE, width)
        }.distinct().take(MAX)
    }

    /** [p] added at the end (once; the oldest goes when there are [MAX]). */
    fun add(all: List<PenPreset>, p: PenPreset): List<PenPreset> = (all.filter { it != p } + p).takeLast(MAX)

    fun remove(all: List<PenPreset>, index: Int): List<PenPreset> = all.filterIndexed { i, _ -> i != index }

    private const val OPAQUE = 0xFF shl 24
}
