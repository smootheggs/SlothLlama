package app.localmind.assistant

import app.localmind.assistant.domain.ink.InkCodec
import app.localmind.assistant.domain.ink.InkDoc
import app.localmind.assistant.domain.ink.InkPage
import app.localmind.assistant.domain.ink.InkRules
import app.localmind.assistant.domain.ink.InkTemplate
import app.localmind.assistant.domain.ink.TraceCell
import app.localmind.assistant.domain.ink.TraceReadings
import app.localmind.assistant.domain.ink.TraceRow
import app.localmind.assistant.domain.ink.TraceRules
import app.localmind.assistant.domain.ink.TraceSheet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** (2.23) Trace sheets: which characters, how they're laid out, and what a file may carry. */
class TraceSheetUnitTests {

    @Test
    fun onlyChineseCharactersAreTakenEachOnce() {
        assertEquals(listOf("凍", "檸", "茶"), TraceRules.chars("凍檸茶 lemon tea 茶!"))
        assertEquals(emptyList<String>(), TraceRules.chars("abc 123"))
        assertEquals(TraceRules.MAX_CHARS, TraceRules.chars((0 until 100).map { (0x4E00 + it).toChar() }.joinToString("")).size)
    }

    @Test
    fun charactersBeyondTheBasicPlaneCountAsOne() {
        val rare = String(Character.toChars(0x20BB7)) // 𠮷
        assertEquals(listOf(rare), TraceRules.chars(rare + rare))
    }

    @Test
    fun eachRowIsOneSolidThenTracesThenEmptySquares() {
        val sheet = TraceSheet(listOf(TraceRow("水"), TraceRow("火")), traces = 2)
        val cells = TraceRules.cells(sheet)
        assertEquals(2 * TraceRules.COLS, cells.size)
        val row = cells.filter { it.row == 0 }.map { it.kind }
        assertEquals(listOf(TraceCell.Kind.SOLID, TraceCell.Kind.TRACE, TraceCell.Kind.TRACE, TraceCell.Kind.EMPTY, TraceCell.Kind.EMPTY, TraceCell.Kind.EMPTY), row)
        assertTrue(cells.all { it.left >= 0f && it.left + it.size <= InkRules.PAGE_W && it.top + it.size <= InkRules.PAGE_H })
    }

    @Test
    fun longListsRunOverSeveralPages() {
        val rows = TraceRules.chars("一二三四五六七八九十百千万").map { TraceRow(it) }
        val pages = TraceRules.pages(rows, InkTemplate.TIAN, 3, TraceReadings.PINYIN)
        assertEquals(rows.size, pages.sumOf { it.rows.size })
        assertTrue(pages.all { it.rows.size <= TraceRules.ROWS_PER_PAGE })
        assertTrue(pages.all { it.square == "tian" && it.traces == 3 && it.readings == "pinyin" })
        val last = pages.last()
        val bottom = TraceRules.cells(last).maxOf { it.top + it.size }
        assertTrue(bottom <= InkRules.PAGE_H)
    }

    @Test
    fun aSheetFromAFileIsCleaned() {
        val wild = TraceSheet(
            rows = (0 until 500).map { TraceRow("水x", pinyin = "shuǐ<script>", jyutping = "seoi2\u0000") } + TraceRow("abc"),
            square = "../../evil", traces = 99, readings = "everything"
        )
        val clean = TraceRules.clean(wild)!!
        assertTrue(clean.rows.size <= TraceRules.MAX_CHARS)
        assertEquals("水", clean.rows[0].char)
        assertEquals("shuǐscript", clean.rows[0].pinyin)
        assertEquals("seoi2", clean.rows[0].jyutping)
        assertEquals(InkTemplate.MI.id, clean.square)
        assertEquals(TraceRules.MAX_TRACES, clean.traces)
        assertEquals(TraceReadings.BOTH.id, clean.readings)
        assertNull(TraceRules.clean(TraceSheet(listOf(TraceRow("abc")))))
    }

    @Test
    fun aTraceSheetComesBackFromItsFile() {
        val sheet = TraceSheet(listOf(TraceRow("茶", "chá", "caa4")), "hui", 1, "jyutping")
        val doc = InkDoc("d1", listOf(InkPage("p1", emptyList(), InkRules.BLANK, sheet)))
        val back = InkCodec.decode(InkCodec.encode(doc))!!
        assertEquals(sheet, back.pages[0].trace)
    }

    @Test
    fun sheetsTakeAnEmptyPagesPlaceOrGoAfterTheOneYoureOn() {
        var n = 0
        val ids = { "new${n++}" }
        val sheet = TraceSheet(listOf(TraceRow("水")))
        val empty = InkDoc("d", listOf(InkPage("p1")))
        val (a, at) = InkRules.placeSheets(empty, 0, listOf(sheet, sheet), ids, now = 5)
        assertEquals(listOf("new0", "new1"), a.pages.map { it.id })
        assertEquals(0, at)
        val written = InkDoc("d", listOf(InkPage("p1", listOf(app.localmind.assistant.domain.ink.InkStroke(
            app.localmind.assistant.domain.ink.InkTool.PEN, app.localmind.assistant.domain.ink.InkColour.INK, 2f,
            listOf(app.localmind.assistant.domain.ink.InkPoint(1f, 1f, 0))
        )))))
        val (b, at2) = InkRules.placeSheets(written, 0, listOf(sheet), ids, now = 6)
        assertEquals(listOf("p1", "new2"), b.pages.map { it.id })
        assertEquals(1, at2)
    }
}
