package app.localmind.assistant.domain.ink

import java.security.MessageDigest

/**
 * (2.94) Your writing on a PDF's pages. It's kept as a handwritten doc of its own, beside the
 * paper (the PDF itself is never changed), in the same files as handwritten notes, so backups
 * carry it and a file from a newer SlothLlama is never written over.
 *
 * - The doc's id comes from the paper's id ([idFor]): `paper-` and 32 hex characters, a plain
 *   name for a file whatever the paper's id holds.
 * - Only pages you've written on are kept, each with the PDF page's number in its id
 *   ([pageId]), so a 400-page paper with notes on three pages keeps three.
 * - A page is the PDF page's shape: [PAGE_W] units wide and as tall as its shape makes it
 *   ([heightOf]), so the ink stays on the words it was written over at any zoom.
 */
object PaperInk {
    const val PREFIX = "paper-"
    const val PAGE_W = InkRules.PAGE_W

    /** The most pages of one paper you can write on: a doc's pages, as for a note. */
    const val MAX_WRITTEN = InkRules.MAX_PAGES

    /**
     * A page's width over its height as shown and written on. Tall pages stop where the file's
     * positions do (3,000 units); wide ones at three to one.
     */
    const val MIN_RATIO = 0.34f
    const val MAX_RATIO = 3f

    private val HEX = "0123456789abcdef".toCharArray()

    /** The doc for the paper [bookId]. */
    fun idFor(bookId: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bookId.toByteArray(Charsets.UTF_8))
        val out = StringBuilder(PREFIX.length + 32).append(PREFIX)
        for (i in 0 until 16) {
            val b = digest[i].toInt() and 0xFF
            out.append(HEX[b ushr 4]).append(HEX[b and 0x0F])
        }
        return out.toString()
    }

    fun isPaperId(id: String?): Boolean = id != null && id.startsWith(PREFIX)

    fun pageId(index: Int): String = "p$index"

    /** The PDF page a kept page is on, or null when its id isn't one of ours. */
    fun indexOf(pageId: String): Int? {
        if (pageId.length < 2 || pageId[0] != 'p' || pageId.length > 7) return null
        val digits = pageId.substring(1)
        if (digits.any { it !in '0'..'9' } || (digits.length > 1 && digits[0] == '0')) return null
        return digits.toIntOrNull()
    }

    fun ratio(raw: Float): Float = (if (raw.isFinite() && raw > 0f) raw else 0.75f).coerceIn(MIN_RATIO, MAX_RATIO)

    /** A page's height in units, from its PDF page's width over height. */
    fun heightOf(rawRatio: Float): Float = PAGE_W / ratio(rawRatio)

    /** What was opened: every page of the paper, and the written pages past its end (kept, not shown). */
    data class Opened(val doc: InkDoc, val beyond: List<InkPage>)

    /**
     * The doc to write in: one page for each of the paper's [pageCount] pages, the written ones
     * from [saved]. Pages written past the end (the paper's file was replaced by a shorter one)
     * are set aside in [Opened.beyond], so saving keeps them.
     */
    fun open(id: String, saved: InkDoc?, pageCount: Int, now: Long): Opened {
        val written = HashMap<Int, InkPage>()
        saved?.pages?.forEach { p -> indexOf(p.id)?.let { i -> if (i !in written) written[i] = p } }
        val count = pageCount.coerceAtLeast(0)
        val pages = (0 until count).map { i -> written[i] ?: InkRules.newPage(pageId(i)) }
        val beyond = written.filterKeys { it >= count }.toSortedMap().values.toList()
        val doc = InkDoc(
            id = id, pages = pages, paper = Paper.WHITE,
            createdAt = saved?.createdAt?.takeIf { it > 0 } ?: now,
            updatedAt = saved?.updatedAt?.takeIf { it > 0 } ?: now
        )
        return Opened(doc, beyond)
    }

    /** The PDF pages with writing on them, from the first. */
    fun written(doc: InkDoc): List<Int> = doc.pages.mapNotNull { p -> if (hasInk(p)) indexOf(p.id) else null }.sorted()

    fun hasInk(page: InkPage): Boolean = page.strokes.isNotEmpty()

    /**
     * What's kept: the written pages in page order, with [beyond]; null when nothing's written
     * (then the file goes). At most [MAX_WRITTEN] pages, the first ones, as a doc can't hold more.
     */
    fun forSaving(doc: InkDoc, beyond: List<InkPage>): InkDoc? {
        val kept = (doc.pages.filter(::hasInk) + beyond.filter(::hasInk))
            .mapNotNull { p -> indexOf(p.id)?.let { it to p } }
            .distinctBy { it.first }
            .sortedBy { it.first }
            .take(MAX_WRITTEN)
            .map { it.second }
        if (kept.isEmpty()) return null
        return doc.copy(pages = kept)
    }

    /** True when writing on [page] of [doc] would be one page more than a paper can keep. */
    fun full(doc: InkDoc, beyond: List<InkPage>, page: Int): Boolean {
        val p = doc.pages.getOrNull(page) ?: return true
        if (hasInk(p)) return false
        return written(doc).size + beyond.count(::hasInk) >= MAX_WRITTEN
    }
}
