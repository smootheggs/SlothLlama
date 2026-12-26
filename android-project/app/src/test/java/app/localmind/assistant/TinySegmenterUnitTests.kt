package app.localmind.assistant

import app.localmind.assistant.domain.japanese.TinySegmenter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.69: TinySegmenter's word breaks, as its own reference sentences have them. */
class TinySegmenterUnitTests {
    @Test
    fun `the reference sentences break where the original breaks them`() {
        assertEquals(listOf("私", "の", "名前", "は", "中野", "です"), TinySegmenter.segment("私の名前は中野です"))
        assertEquals(listOf("東京", "に", "住む"), TinySegmenter.segment("東京に住む"))
    }

    @Test
    fun `the pieces join back into the text, and breaks are inside it`() {
        val text = "日本銀行は金利を据え置くことを決めた。円安が続いている。"
        val parts = TinySegmenter.segment(text)
        assertEquals(text, parts.joinToString(""))
        assertTrue(TinySegmenter.breaks(text).all { it in 1 until text.length })
        assertEquals(emptyList<String>(), TinySegmenter.segment(""))
        assertEquals(listOf("円"), TinySegmenter.segment("円"))
    }
}
