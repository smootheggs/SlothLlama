package app.localmind.assistant.domain.ocr

import kotlin.math.abs

/**
 * Text found in a photo (1.64): lines in reading order, each with its box on the photo and the
 * box of each character (a letter group for Latin), so a tap on the photo lands on a character.
 * Plain data, read on the device; the text is treated as untrusted content wherever it goes.
 */

/** Which recognizer reads the photo. Chinese also reads Latin letters; Japanese reads kana and kanji. */
enum class OcrScript(val label: String) {
    CHINESE("中文"), JAPANESE("日本語"), LATIN("Latin");

    companion object {
        /** The script [text] is mostly in: kana means Japanese, Han means Chinese, else Latin. */
        fun guess(text: String): OcrScript {
            var han = 0
            var kana = 0
            var latin = 0
            for (c in text) {
                when {
                    c in '぀'..'ヿ' -> kana++
                    c in '一'..'鿿' || c in '㐀'..'䶿' -> han++
                    c.isLetter() -> latin++
                }
            }
            return when {
                kana >= 2 && kana * 5 >= han -> JAPANESE
                han >= 2 && han * 3 >= latin -> CHINESE
                else -> LATIN
            }
        }
    }
}

/** A box in the photo's pixels. */
data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val centerX: Float get() = (left + right) / 2
    val centerY: Float get() = (top + bottom) / 2
    fun contains(x: Float, y: Float, pad: Float = 0f) = x >= left - pad && x <= right + pad && y >= top - pad && y <= bottom + pad
}

/** One character (or letter group) of a line: characters [start, end) of the line's text. */
data class OcrSymbol(val start: Int, val end: Int, val box: Box)

data class OcrLine(val text: String, val box: Box, val symbols: List<OcrSymbol>)

/** A tap's place: line [line], character [offset] of its text. */
data class OcrHit(val line: Int, val offset: Int)

data class OcrPage(val width: Int, val height: Int, val lines: List<OcrLine>) {

    val text: String get() = lines.joinToString("\n") { it.text }
    val isEmpty: Boolean get() = lines.isEmpty()

    /**
     * Where a tap at ([x], [y]) in photo pixels lands: the line under it (or the nearest one within
     * half a line's height), then the character nearest it along the line. Null off the text.
     */
    fun hit(x: Float, y: Float): OcrHit? {
        var best = -1
        var bestDistance = Float.MAX_VALUE
        lines.forEachIndexed { i, line ->
            val pad = line.box.height / 2
            if (!line.box.contains(x, y, pad)) return@forEachIndexed
            val d = abs(y - line.box.centerY) + if (line.box.contains(x, y)) 0f else pad
            if (d < bestDistance) {
                bestDistance = d
                best = i
            }
        }
        if (best < 0) return null
        val line = lines[best]
        val symbol = line.symbols.minByOrNull { s -> if (s.box.contains(x, y)) 0f else abs(x - s.box.centerX) + abs(y - s.box.centerY) }
        val offset = symbol?.start
            ?: (((x - line.box.left) / line.box.width.coerceAtLeast(1f)) * line.text.length).toInt()
        return OcrHit(best, offset.coerceIn(0, (line.text.length - 1).coerceAtLeast(0)))
    }

    /** The boxes of characters [start, end) of line [line], for drawing a selection. */
    fun boxesOf(line: Int, start: Int, end: Int): List<Box> =
        lines.getOrNull(line)?.symbols?.filter { it.start < end && it.end > start }?.map { it.box }.orEmpty()
}

object OcrText {
    /** The most lines and characters kept from one photo or page. */
    const val MAX_LINES = 400
    const val MAX_CHARS = 20_000

    /**
     * Offsets of each symbol's text in [lineText], in order; a symbol that can't be found there
     * is dropped. Recognizers give a line's text and its symbols separately (Latin words are
     * separated by spaces the symbols don't have), so they are matched up here.
     */
    fun offsets(lineText: String, symbols: List<String>): List<IntRange?> {
        var cursor = 0
        return symbols.map { s ->
            if (s.isEmpty()) return@map null
            val at = lineText.indexOf(s, cursor)
            if (at < 0) null else {
                cursor = at + s.length
                at until cursor
            }
        }
    }

    /** Text from a recognizer made safe to show and pass on: no control characters, capped. */
    fun clean(text: String): String =
        text.filter { it == '\n' || it == '\t' || !it.isISOControl() }
            .replace(Regex("[\\u200B-\\u200F\\u202A-\\u202E\\u2066-\\u2069]"), "")
            .trim()
            .take(MAX_CHARS)

    /**
     * Lines in reading order: top to bottom, and left to right among lines that share a row
     * (their middles within half a line's height of each other).
     */
    fun readingOrder(lines: List<OcrLine>): List<OcrLine> {
        val rows = ArrayList<MutableList<OcrLine>>()
        for (line in lines.sortedBy { it.box.centerY }) {
            val row = rows.lastOrNull()
            val ref = row?.first()
            if (ref != null && abs(line.box.centerY - ref.box.centerY) <= minOf(line.box.height, ref.box.height) / 2) row.add(line)
            else rows.add(mutableListOf(line))
        }
        return rows.flatMap { row -> row.sortedBy { it.box.left } }.take(MAX_LINES)
    }

    /** The word around [offset] in a Latin line (letters, digits, apostrophes and hyphens). */
    fun wordAt(text: String, offset: Int): IntRange? {
        if (text.isEmpty()) return null
        val i = offset.coerceIn(0, text.length - 1)
        fun inWord(c: Char) = c.isLetterOrDigit() || c == '\'' || c == '’' || c == '-'
        if (!inWord(text[i])) return null
        var a = i
        var b = i + 1
        while (a > 0 && inWord(text[a - 1])) a--
        while (b < text.length && inWord(text[b])) b++
        return a until b
    }

    /** A line's gloss from its dictionary words ("latte 32"): each word's first sense, other text as it is. */
    fun gloss(parts: List<Pair<String, String?>>): String =
        parts.mapNotNull { (text, meaning) ->
            (meaning?.substringBefore(';')?.substringBefore(" (")?.trim()?.take(32) ?: text.trim()).takeIf { it.isNotEmpty() }
        }.joinToString(" ").replace(Regex("\\s+"), " ").trim()
}
