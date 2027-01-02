package app.localmind.assistant.domain.books

import app.localmind.assistant.domain.ink.InkColour
import kotlinx.serialization.Serializable

/** (3.1) A highlight's colours: the pen's own, in the shade that lets the words show through. */
@Serializable
enum class MarkColour(val label: String, val ink: InkColour) {
    YELLOW("Yellow", InkColour.YELLOW), GREEN("Green", InkColour.GREEN), BLUE("Blue", InkColour.BLUE), RED("Red", InkColour.RED);

    val argb: Int get() = ink.onDark
}

/** Words highlighted on page [page] (from 0) of a paper: kept beside it, never in its file. */
@Serializable
data class PaperMark(val id: String, val page: Int, val colour: MarkColour = MarkColour.YELLOW, val text: String = "", val boxes: List<PageBox> = emptyList(), val at: Long = 0)

/** (3.1) What's kept of a paper's highlights. */
object PaperMarks {
    const val MAX = 2_000
    const val MAX_TEXT = 2_000
    private const val MAX_BOXES = 400
    private val ID = Regex("[A-Za-z0-9-]{1,64}")

    /** Page by page, and down each page. */
    fun inOrder(marks: List<PaperMark>): List<PaperMark> = marks.sortedWith(compareBy({ it.page }, { it.boxes.firstOrNull()?.t ?: 0f }, { it.boxes.firstOrNull()?.l ?: 0f }))

    /** From a backup or the file: within limits, or not at all. */
    fun clean(m: PaperMark): PaperMark? {
        val boxes = m.boxes.take(MAX_BOXES).mapNotNull(PageBox::clean)
        if (!ID.matches(m.id) || m.page !in 0..100_000 || boxes.isEmpty()) return null
        return m.copy(text = m.text.filter { it == '\n' || !it.isISOControl() }.take(MAX_TEXT), boxes = boxes)
    }

    /** The highlight under a tap: the last made, where two overlap. */
    fun at(marks: List<PaperMark>, page: Int, x: Float, y: Float): PaperMark? =
        marks.filter { m -> m.page == page && m.boxes.any { x in it.l..it.r && y in it.t..it.b } }.maxByOrNull { it.at }

    /** "p. 12", as a note's source says it, and back to the page (from 0). */
    fun pageLabel(page: Int): String = "p. ${page + 1}"
    fun pageOf(label: String): Int? = Regex("^p{1,2}\\.?\\s*(\\d{1,6})").find(label.trim().lowercase())?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it > 0 }?.minus(1)

    fun merge(mine: List<PaperMark>, theirs: List<PaperMark>): List<PaperMark> = (mine + theirs).distinctBy { it.id }.take(MAX)
}
