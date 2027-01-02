package app.localmind.assistant.domain.books

import app.localmind.assistant.domain.ocr.OcrPage
import kotlinx.serialization.Serializable

/** A box on a page, as shares of its width and height (0 to 1), so it's right at any zoom. */
@Serializable
data class PageBox(val l: Float, val t: Float, val r: Float, val b: Float) {
    operator fun plus(o: PageBox) = PageBox(minOf(l, o.l), minOf(t, o.t), maxOf(r, o.r), maxOf(b, o.b))
    /** Kept on the page and the right way round; null when there's nothing of it. */
    fun clean(): PageBox? = if (listOf(l, t, r, b).any { !it.isFinite() }) null
        else PageBox(l.coerceIn(0f, 1f), t.coerceIn(0f, 1f), r.coerceIn(0f, 1f), b.coerceIn(0f, 1f)).takeIf { it.r > it.l && it.b > it.t }
}

/** One letter (or a few joined ones) as a PDF places it. */
data class Glyph(val text: String, val box: PageBox)

/** Letters that stand together; [line] goes up by one at each new line, and [space] says whether there's one before it. */
data class GlyphRun(val glyphs: List<Glyph>, val line: Int, val space: Boolean)

/** (3.1) A word on a page, or one character of a language written without spaces. */
data class PageWord(val text: String, val box: PageBox, val line: Int, val space: Boolean)

/** Words picked on a page: what they say, and where they are, a box for each line. */
data class Picked(val text: String, val boxes: List<PageBox>)

/**
 * (3.1) A page's words in reading order, for picking some with a finger. [ratio] is the page's width over its height:
 * boxes are shares of each, and nearness has to be measured in one unit.
 */
class PageWords(val words: List<PageWord>, private val ratio: Float = 0.75f) {
    val isEmpty: Boolean get() = words.isEmpty()

    private fun away(w: PageWord, x: Float, y: Float): Pair<Float, Float> =
        maxOf(w.box.l - x, 0f, x - w.box.r) to maxOf(w.box.t - y, 0f, y - w.box.b) / ratio

    /** The word a press at ([x], [y]) is on, or just beside; null off the words. */
    fun at(x: Float, y: Float): Int? {
        val i = words.indices.minByOrNull { val (dx, dy) = away(words[it], x, y); dx * dx + dy * dy } ?: return null
        val (dx, dy) = away(words[i], x, y)
        return i.takeIf { dx <= BESIDE && dy <= BESIDE }
    }

    /** How far across the page each line goes. */
    private val spans: Map<Int, PageBox> by lazy { words.groupBy { it.line }.mapValues { (_, l) -> l.map { it.box }.reduce(PageBox::plus) } }

    /**
     * The word nearest a finger that's dragging. Level with a line, it's that line's, however far past its end the finger
     * is, unless the line is in another column than the words the finger is among.
     */
    fun nearest(x: Float, y: Float): Int? {
        val close = words.indices.minByOrNull { val (dx, dy) = away(words[it], x, y); dx * dx + dy * dy * LEVEL } ?: return null
        val level = words.indices.filter { y in words[it].box.t..words[it].box.b }.minByOrNull { away(words[it], x, y).first } ?: return close
        val here = spans.getValue(words[close].line); val there = spans.getValue(words[level].line)
        return if (there.l < here.r && here.l < there.r) level else close
    }

    /** The words from [a] to [b], whichever comes first. */
    fun pick(a: Int, b: Int): Picked {
        val from = minOf(a, b).coerceIn(words.indices); val to = maxOf(a, b).coerceIn(words.indices)
        val out = StringBuilder()
        val boxes = ArrayList<PageBox>()
        for (i in from..to) {
            val w = words[i]
            val before = if (i > from) words[i - 1] else null
            if (before != null) when {
                before.line == w.line -> if (w.space) out.append(' ')
                // A word broken over two lines is one word again.
                out.length > 1 && out.last() in HYPHENS && out[out.length - 2].isLetter() && w.text.first().isLowerCase() -> out.setLength(out.length - 1)
                // Well below the line before it: another paragraph.
                w.box.t - before.box.b > (before.box.b - before.box.t) * PARAGRAPH -> out.append('\n')
                unspaced(before.text.last()) && unspaced(w.text.first()) -> Unit
                else -> out.append(' ')
            }
            out.append(w.text)
            if (before != null && before.line == w.line) boxes[boxes.lastIndex] += w.box else boxes += w.box
        }
        return Picked(out.toString().trim().take(MAX_PICKED), boxes)
    }

    companion object {
        /** How far off a word a press still means it, in page widths. */
        private const val BESIDE = 0.025f
        private const val LEVEL = 9f
        private const val PARAGRAPH = 0.75f
        private const val MAX_WORDS = 30_000
        /** As much as a note's quote holds. */
        const val MAX_PICKED = 10_000
        private const val HYPHENS = "-\u00AD\u2010"

        private fun unspaced(c: Char) = c in '\u3000'..'\u30ff' || c in '\u3400'..'\u9fff' || c in '\uff00'..'\uffef'
        /** Nothing that can't be seen: control characters, and marks that turn text about. */
        private fun tidy(s: String) = s.filterNot { it.isISOControl() || it in '\u200B'..'\u200F' || it in '\u202A'..'\u202E' || it in '\u2066'..'\u2069' || it == '\uFEFF' || it == '\uFFFD' }

        /** From a PDF's own text. */
        fun of(runs: List<GlyphRun>, ratio: Float): PageWords {
            val out = ArrayList<PageWord>()
            for (run in runs) {
                var text = StringBuilder(); var box: PageBox? = null; var space = run.space
                fun end() {
                    val b = box?.clean()
                    if (b != null && text.isNotBlank() && out.size < MAX_WORDS) { out += PageWord(text.toString().trim(), b, run.line, space); space = false }
                    text = StringBuilder(); box = null
                }
                for (g in run.glyphs) {
                    val t = tidy(g.text)
                    if (g.text.isBlank()) { end(); if (g.text.isNotEmpty()) space = true; continue }
                    // A mark that can't be seen doesn't part a word.
                    if (t.isBlank()) continue
                    if (t.any(::unspaced) || text.isNotEmpty() && unspaced(text.last())) end()
                    text.append(t); box = box?.plus(g.box) ?: g.box
                }
                end()
            }
            return PageWords(out, ratio)
        }

        /** From a page read as a picture. */
        fun of(page: OcrPage): PageWords {
            val w = page.width.toFloat().coerceAtLeast(1f); val h = page.height.toFloat().coerceAtLeast(1f)
            val runs = page.lines.mapIndexed { n, line ->
                var at = 0
                val glyphs = ArrayList<Glyph>()
                for (s in line.symbols.sortedBy { it.start }) {
                    // What the reader left between two letters is a space (or nothing it placed).
                    if (s.start > at && line.text.substring(at, s.start).isBlank()) glyphs += Glyph(" ", PageBox(0f, 0f, 0f, 0f))
                    glyphs += Glyph(line.text.substring(s.start, s.end), PageBox(s.box.left / w, line.box.top / h, s.box.right / w, line.box.bottom / h))
                    at = s.end
                }
                GlyphRun(glyphs, n, true)
            }
            return of(runs, w / h)
        }
    }
}
