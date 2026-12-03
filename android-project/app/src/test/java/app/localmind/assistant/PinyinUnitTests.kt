package app.localmind.assistant

import app.localmind.assistant.domain.pinyin.PinyinTable
import app.localmind.assistant.domain.pinyin.PinyinTable.CharReading
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** (1.77) The Pinyin table: its syllables, tone marks and example characters. */
class PinyinUnitTests {

    private val all = PinyinTable.ROWS.flatMap { it.syllables }

    @Test
    fun theTableHoldsEachSyllableOnce() {
        assertEquals(all.size, all.toSet().size)
        assertTrue("about 400 syllables, not ${all.size}", all.size in 380..420)
        assertTrue(all.all { s -> s.isNotEmpty() && s.all { it in 'a'..'z' || it == 'ü' } })
    }

    @Test
    fun syllablesStartWithTheirInitial() {
        PinyinTable.ROWS.filter { it.initial.isNotEmpty() }.forEach { row ->
            row.syllables.forEach { s -> assertTrue("$s under ${row.initial}", s.startsWith(row.initial)) }
        }
        // zh, ch, sh have rows of their own.
        assertTrue(PinyinTable.ROWS.first { it.initial == "z" }.syllables.none { it.startsWith("zh") })
    }

    @Test
    fun toneMarksGoWhereTheRulesPutThem() {
        assertEquals("mā", PinyinTable.marked("ma", 1))
        assertEquals("lǚ", PinyinTable.marked("lü", 3))
        assertEquals("lüè", PinyinTable.marked("lüe", 4))
        assertEquals("guì", PinyinTable.marked("gui", 4))
        assertEquals("liú", PinyinTable.marked("liu", 2))
        assertEquals("ér", PinyinTable.marked("er", 2))
        assertEquals("xiōng", PinyinTable.marked("xiong", 1))
        assertEquals("dōu", PinyinTable.marked("dou", 1))
        assertEquals("ma", PinyinTable.marked("ma", 5))
    }

    @Test
    fun keysMatchCedictsNumberedPinyin() {
        assertEquals("lv3", PinyinTable.key("lü", 3))
        assertEquals("lv3", PinyinTable.keyOf("lu:3"))
        assertEquals("hao3", PinyinTable.keyOf(" hao3 "))
        assertNull(PinyinTable.keyOf("ni3 hao3"))
        assertNull(PinyinTable.keyOf("hao"))
    }

    @Test
    fun theUsualReadingWinsSoTheVoiceReadsWhatsShown() {
        val readings = listOf(
            CharReading("的", "的", "de5", listOf("of; ~'s (possessive particle)")),
            CharReading("的", "的", "di2", listOf("really and truly")),
            CharReading("的", "的", "di4", listOf("aim; clear")),
            CharReading("敌", "敵", "di2", listOf("enemy; to be a match for"))
        )
        val examples = PinyinTable.examples(readings, usual = mapOf("的" to "de5"))
        assertEquals("的", examples["de5"]?.simplified)
        assertEquals("敌", examples["di2"]?.simplified)
        assertEquals("敵", examples["di2"]?.traditional)
        assertEquals("enemy", examples["di2"]?.gloss)
        // 的 is still the only character for dì here: better than nothing.
        assertEquals("的", examples["di4"]?.simplified)
    }

    @Test
    fun namesAndVariantsDoNotStandForASyllable() {
        val readings = listOf(
            CharReading("李", "李", "Li3", listOf("surname Li")),
            CharReading("裡", "裡", "li3", listOf("variant of 裏|里[li3]")),
            CharReading("里", "裡", "li3", listOf("inside; internal"))
        )
        val examples = PinyinTable.examples(readings, usual = emptyMap())
        assertEquals("里", examples["li3"]?.simplified)
    }

    @Test
    fun aCharacterWithOneReadingBeatsOneWithSeveral() {
        val readings = listOf(
            CharReading("行", "行", "xing2", listOf("to walk; to go")),
            CharReading("行", "行", "hang2", listOf("row; line")),
            CharReading("形", "形", "xing2", listOf("to appear; to look"))
        )
        assertEquals("形", PinyinTable.examples(readings, usual = emptyMap())["xing2"]?.simplified)
        // Unless Core words says that reading is its usual one.
        assertEquals("行", PinyinTable.examples(readings, usual = mapOf("行" to "xing2"))["xing2"]?.simplified)
    }

    @Test
    fun glossesAreShort() {
        val long = "a very long first meaning that goes on and on past the limit"
        val examples = PinyinTable.examples(listOf(CharReading("吃", "吃", "chi1", listOf("$long; to eat"))), emptyMap())
        val gloss = examples.getValue("chi1").gloss
        assertTrue(gloss.length <= 36 && gloss.endsWith("…"))
    }

    @Test
    fun onlyCharactersTheVoiceReadsInThatToneArePlayed() {
        // 啊 is the only character for á, ǎ, à and a: read alone it's always said one way (a).
        val readings = listOf(
            CharReading("吖", "吖", "a1", listOf("(used in transliterating chemical names)")),
            CharReading("啊", "啊", "a5", listOf("modal particle")),
            CharReading("啊", "啊", "a2", listOf("interjection expressing doubt")),
            CharReading("啊", "啊", "a3", listOf("interjection of surprise")),
            CharReading("啊", "啊", "a4", listOf("interjection of agreement"))
        )
        val examples = PinyinTable.examples(readings, usual = mapOf("啊" to "a5"))
        assertTrue(examples.getValue("a1").speakable)
        assertTrue(examples.getValue("a5").speakable)
        listOf("a2", "a3", "a4").forEach { assertFalse(it, examples.getValue(it).speakable) }
        // A character with one reading is played; so is a polyphone in its everyday reading.
        val ma = PinyinTable.examples(
            listOf(CharReading("妈", "媽", "ma1", listOf("mum")), CharReading("马", "馬", "ma3", listOf("horse"))),
            usual = emptyMap()
        )
        assertTrue(ma.values.all { it.speakable })
    }

    @Test
    fun aWordsPinyinSplitsIntoSyllablesThatOpen() {
        val parts = PinyinTable.syllablesIn("ni3 hao3")
        assertEquals(listOf("ni3" to ("ni" to 3), "hao3" to ("hao" to 3)), parts)
        assertEquals("lü" to 4, PinyinTable.syllablesIn("lu:4").single().second)
        assertEquals("li" to 3, PinyinTable.syllablesIn("Li3").single().second)
        // Erhua and spellings outside the table are kept, but don't open.
        assertNull(PinyinTable.syllablesIn("wan2 r5").last().second)
        assertNull(PinyinTable.syllablesIn("xx5").single().second)
        assertEquals(3, PinyinTable.syllablesIn(" yi1  ge4 ren2 ").size)
    }
}
