package app.localmind.assistant

import app.localmind.assistant.domain.japanese.Deinflect
import app.localmind.assistant.domain.japanese.JaWords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.63: Japanese words taken back to their dictionary forms, kept only where the dictionary agrees. */
class JapaneseUnitTests {
    /** A few dictionary words and their parts of speech, as JMdict gives them. */
    private val dict = mapOf(
        "食べる" to listOf("v1", "vt"), "書く" to listOf("v5k", "vt"), "飲む" to listOf("v5m", "vt"), "行く" to listOf("v5k-s", "vi"),
        "高い" to listOf("adj-i"), "勉強" to listOf("n", "vs", "vt"), "来る" to listOf("vk"),
        "読む" to listOf("v5m"), "話す" to listOf("v5s"), "見る" to listOf("v1"), "待つ" to listOf("v5t")
    )

    private fun base(word: String): String? =
        Deinflect.candidates(word).flatMap(Deinflect::lookupTerms)
            .firstOrNull { c -> dict[c.term]?.let { Deinflect.fits(c.kind, it) } == true && c.reasons.isNotEmpty() }?.term

    @Test
    fun `everyday forms go back to the dictionary form`() {
        assertEquals("食べる", base("食べました"))
        assertEquals("書く", base("書いて"))
        assertEquals("飲む", base("飲んだ"))
        assertEquals("行く", base("行った"))
        assertEquals("高い", base("高くなかった"))
        assertEquals("食べる", base("食べたくない"))
        // JMdict lists 勉強 as a noun that takes する.
        assertEquals("勉強", base("勉強しています"))
        assertEquals("来る", base("来ない"))
        assertEquals("読む", base("読めない"))
        assertEquals("話す", base("話しましょう"))
        assertEquals("見る", base("見られる"))
        assertEquals("書く", base("書いている"))
        assertEquals("待つ", base("待ったら"))
    }

    @Test
    fun `a rule only stands if the dictionary has that kind of word`() {
        // 高かった is the past of the adjective 高い, never a verb 高かる.
        val c = Deinflect.candidates("高かった").first { it.term == "高い" }
        assertTrue(Deinflect.fits(c.kind, dict.getValue("高い")))
        assertTrue(!Deinflect.fits(Deinflect.V1, dict.getValue("書く")))
        // The word as met is always a candidate, first.
        assertEquals("勉強", Deinflect.candidates("勉強").first().term)
    }

    @Test
    fun `Japanese text is told from other text`() {
        assertTrue("食べるカーテン々".all(Deinflect::isJapanese))
        assertTrue("abc 1。".none(Deinflect::isJapanese))
        // A tap is Japanese when kana are nearby; kanji alone stay Chinese.
        assertTrue(Deinflect.looksJapanese("昨日、寿司を食べました。", 5))
        assertTrue(!Deinflect.looksJapanese("我们今天去吃寿司。", 6))
        assertTrue(!Deinflect.looksJapanese("寿司\nです", 0))
    }

    @Test
    fun `entries read in plain words`() {
        assertEquals("taberu", JaWords.romaji("たべる"))
        assertEquals("kitte", JaWords.romaji("きって"))
        assertEquals("matcha", JaWords.romaji("まっちゃ"))
        assertEquals("benkyou", JaWords.romaji("べんきょう"))
        assertEquals("kon'ya", JaWords.romaji("こんや"))
        assertEquals("koohii", JaWords.romaji("コーヒー"))
        assertEquals("Ichidan verb · transitive", JaWords.posLine(listOf("v1", "vt")))
        assertEquals("Godan verb", JaWords.posLine(listOf("v5k")))
        assertEquals("past · negative", JaWords.reasonsLine(listOf("negative", "past")))
    }
}
