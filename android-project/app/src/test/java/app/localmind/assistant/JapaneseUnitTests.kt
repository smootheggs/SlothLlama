package app.localmind.assistant

import app.localmind.assistant.domain.japanese.Deinflect
import app.localmind.assistant.domain.japanese.JaWords
import app.localmind.assistant.domain.japanese.Pitch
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
    fun `honorifics, contractions and news forms (2_64)`() {
        val more = dict + mapOf(
            "いらっしゃる" to listOf("v5aru"), "おっしゃる" to listOf("v5aru"), "ござる" to listOf("v5aru"), "くださる" to listOf("v5aru"),
            "知る" to listOf("v5r"), "止まる" to listOf("v5r"), "発表" to listOf("n", "vs"), "静か" to listOf("adj-na"), "有名" to listOf("adj-na", "n")
        )
        fun base2(w: String) = Deinflect.candidates(w).flatMap(Deinflect::lookupTerms)
            .firstOrNull { c -> more[c.term]?.let { Deinflect.fits(c.kind, it) } == true && c.reasons.isNotEmpty() }?.term
        assertEquals("いらっしゃる", base2("いらっしゃいます"))
        assertEquals("おっしゃる", base2("おっしゃいました"))
        assertEquals("ござる", base2("ございます"))
        assertEquals("くださる", base2("ください"))
        assertEquals("食べる", base2("食べちゃった"))
        assertEquals("書く", base2("書いとく"))
        assertEquals("読む", base2("読んどいた"))
        assertEquals("食べる", base2("食べてみる"))
        assertEquals("食べる", base2("食べなきゃ"))
        assertEquals("待つ", base2("待たされる"))
        assertEquals("食べる", base2("食べさせられませんでした"))
        assertEquals("知る", base2("知らず"))
        assertEquals("止まる", base2("止まらず"))
        assertEquals("発表", base2("発表し"))
        assertEquals("静か", base2("静かだった"))
        assertEquals("有名", base2("有名じゃない"))
        assertEquals("食べる", base2("食べろ"))
        assertEquals("書く", base2("書け"))
        assertEquals("書く", base2("書きなさい"))
        // A stem rule never follows another rule: 書いて isn't taken for a stem of something.
        assertTrue(Deinflect.candidates("書いて").none { it.reasons.size > 1 && "stem" in it.reasons })
        // Usually written in kana: lower when tapped in kanji, not when tapped in kana.
        assertTrue(Deinflect.usuallyKanaPenalty("遣った", listOf("uk")) > 0)
        assertEquals(0, Deinflect.usuallyKanaPenalty("やった", listOf("uk")))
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

    @Test
    fun `pitch accent patterns (2_65)`() {
        assertEquals(listOf("きょ", "う"), Pitch.morae("きょう"))
        assertEquals(listOf("が", "っ", "こ", "う"), Pitch.morae("がっこう"))
        // 箸 1, 橋 2, 端 0: told apart by the word and its particle.
        val hashi1 = Pitch.pattern("はし", 1)!!
        assertEquals(listOf(true, false), hashi1.high); assertEquals(false, hashi1.particleHigh); assertEquals("atamadaka", hashi1.name)
        val hashi2 = Pitch.pattern("はし", 2)!!
        assertEquals(listOf(false, true), hashi2.high); assertEquals(false, hashi2.particleHigh); assertEquals("odaka", hashi2.name)
        val hashi0 = Pitch.pattern("はし", 0)!!
        assertEquals(listOf(false, true), hashi0.high); assertEquals(true, hashi0.particleHigh); assertEquals("heiban", hashi0.name)
        assertEquals(listOf(false, true, false), Pitch.pattern("たべる", 2)!!.high)
        assertEquals("nakadaka", Pitch.pattern("たべる", 2)!!.name)
        assertEquals(null, Pitch.pattern("はし", 3))
        // Kanjium's field with parts of speech.
        assertEquals(listOf("adverb" to 1, "na-adjective" to 0), Pitch.patterns("ちょっと", "(副)1,(形動)0").map { it.pos to it.drop })
        assertEquals(listOf(0, 2), Pitch.parse("0,2").map { it.second })
    }
}
