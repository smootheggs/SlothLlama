package app.localmind.assistant

import app.localmind.assistant.domain.study.Reading
import app.localmind.assistant.domain.study.Reading.Found
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.65: how much of a text you know, and real sentences for cards. */
class ReadingUnitTests {
    private fun found(vararg t: String) = t.mapIndexed { i, w -> Found(w, i, w.length) }

    @Test
    fun `coverage counts words by occurrence, leaves out single kana, and lists new words by frequency`() {
        val words = found(*Array(10) { "日本" }, *Array(6) { "経済" }, "は", "が", "金利", "金利", "円安", "政府")
        val c = Reading.coverage(words, setOf("日本", "経済", "政府"))!!
        assertEquals(20, c.words)
        assertEquals(17.0 / 20, c.known, 1e-12)
        assertEquals(listOf("金利" to 2, "円安" to 1), c.newWords)
        assertNull(Reading.coverage(found("日本", "経済"), setOf("日本")))
    }

    @Test
    fun `grammar words are left out of the share unless counted, and never listed as new`() {
        // 20 content words (15 known) and 20 grammar words, of which only 的 is known.
        val words = found(*Array(15) { "经济" }, *Array(5) { "利率" }, *Array(10) { "的" }, *Array(10) { "了" })
        val c = Reading.coverage(words, setOf("经济", "的"), grammar = setOf("的", "了"))!!
        assertEquals(20, c.words)
        assertEquals(20, c.grammarWords)
        assertEquals(0.75, c.share(countGrammar = false), 1e-12)
        assertEquals(25.0 / 40, c.share(countGrammar = true), 1e-12)
        assertEquals(listOf("利率" to 5), c.newWords)
    }

    @Test
    fun `a card is known when it lasts three weeks and would still be recalled today`() {
        assertTrue(Reading.isKnown(30.0, 0.95))
        // Unreviewed for a long time: still "stable", but faded below 80% recall.
        assertTrue(!Reading.isKnown(30.0, 0.6))
        assertTrue(!Reading.isKnown(14.0, 1.0))
    }

    @Test
    fun `examples are the shortest whole sentence per source, newest first`() {
        val s1 = Reading.Source("NHK", "昨日は寿司を食べました。今日は家で晩ご飯を食べる予定です。", 2)
        val s2 = Reading.Source("Book", "彼は何も食べなかった。", 1)
        val s3 = Reading.Source("Old", "食べる。", 0)
        val ex = Reading.examples(setOf("食べる", "食べました", "食べなかった"), listOf(s2, s1, s3))
        assertEquals(listOf("昨日は寿司を食べました。", "彼は何も食べなかった。"), ex.map { it.sentence })
        assertEquals("NHK", ex[0].source)
        assertTrue(Reading.examples(emptySet(), listOf(s1)).isEmpty())
    }

    @Test
    fun `in a spaced language a form matches whole words only, in any case`() {
        val fr = Reading.Source("Le Monde", "Le Sénat va ratifier le traité. Un rat traverse la rue.", 1)
        assertEquals(listOf("Un rat traverse la rue."), Reading.examples(setOf("rat"), listOf(fr)).map { it.sentence })
        val up = Reading.Source("RFI", "Taux: la Banque centrale décide.", 1)
        assertEquals(1, Reading.examples(setOf("banque"), listOf(up)).size)
        assertTrue(Reading.examples(setOf("anque"), listOf(up)).isEmpty())
    }
}
