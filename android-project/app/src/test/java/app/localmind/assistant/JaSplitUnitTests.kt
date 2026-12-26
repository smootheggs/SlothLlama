package app.localmind.assistant

import app.localmind.assistant.domain.japanese.JaSplit
import org.junit.Assert.assertEquals
import org.junit.Test

/** 2.69: Japanese text as dictionary words, broken where TinySegmenter allows. */
class JaSplitUnitTests {
    // A stand-in dictionary: the form as met → its dictionary form.
    private val dict = mapOf(
        "彼" to "彼", "は" to "は", "東京" to "東京", "に" to "に", "住んで" to "住む", "住んでいる" to "住む",
        "いる" to "居る", "はな" to "花", "ない" to "無い", "こと" to "事", "日本" to "日本", "銀行" to "銀行", "日本銀行" to "日本銀行"
    )

    private fun split(text: String) = JaSplit.words(text) { dict[it] }.map { it.entry }

    @Test
    fun `the longest word that ends on a break, endings undone`() {
        assertEquals(listOf("彼", "は", "東京", "に", "住む"), split("彼は東京に住んでいる"))
        assertEquals(listOf("日本銀行"), split("日本銀行"))
    }

    @Test
    fun `a word isn't read across a break, nor across punctuation`() {
        // は|ない, never 花 + い.
        assertEquals(listOf("事", "は", "無い"), split("ことはない"))
        assertEquals(listOf("東京", "東京"), split("東京、東京"))
        assertEquals(emptyList<String>(), split("ABC 123"))
    }

    @Test
    fun `each hit says where it was met`() {
        val hits = JaSplit.words("彼は東京に住んでいる") { dict[it] }
        assertEquals(5 to 5, hits.last().let { it.at to it.length })
    }
}
