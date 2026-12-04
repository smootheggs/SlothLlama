package app.localmind.assistant

import app.localmind.assistant.domain.tutor.MistakeRules
import app.localmind.assistant.domain.tutor.Scenarios
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** (1.91) The tutor loop: corrections read from replies, repeats told apart. */
class TutorUnitTests {

    private fun m(reply: String, said: String, id: String = "1", at: Long = 1) = MistakeRules.extract(reply, said, "zh", at, id)

    @Test
    fun readsTheCorrectionLineInTheWaysTutorsWriteIt() {
        val reply = "很好！你昨天去哪儿了？\nEN: Great! Where did you go yesterday?\n✏️ 我昨天去了商店。(You need 了 for a finished action.)\n你买了什么？"
        val a = m(reply, "我昨天去商店")!!
        assertEquals("我昨天去了商店。", a.corrected)
        assertEquals("You need 了 for a finished action.", a.why)
        assertEquals("了", a.fix)

        val b = m("✏️ Correction: 我是学生 — 是 links two nouns", "我学生")!!
        assertEquals("我是学生", b.corrected)
        assertEquals("是 links two nouns", b.why)
        assertEquals("是", b.fix)

        val c = m("✏️ **我很高兴。** Don't use 是 before adjectives.", "我是很高兴。")!!
        assertEquals("我很高兴。", c.corrected)
        assertEquals("是", c.fix)
    }

    @Test
    fun noCorrectionNoMistake() {
        assertNull(m("很好！\nEN: Very good!", "我很好"))
        assertNull(m("✏️", "我很好"))
        // A "correction" that changes nothing isn't a mistake.
        assertNull(m("✏️ 我很好。 Perfect!", "我很好"))
    }

    @Test
    fun theSameFixTwiceIsAHabit() {
        var log = listOf(m("✏️ 我吃了饭。(了: done)", "我吃饭", "1", 1)!!)
        log = MistakeRules.add(log, m("✏️ 他走了。(了: done)", "他走", "2", 2)!!)
        log = MistakeRules.add(log, m("✏️ 我是学生 — 是 links nouns", "我学生", "3", 3)!!)
        // The same correction of the same words again is not a new one.
        log = MistakeRules.add(log, m("✏️ 我吃了饭。(again)", "我吃饭", "4", 4)!!)
        assertEquals(3, log.size)
        val habits = MistakeRules.habits(log)
        assertEquals("了", habits.first().fix)
        assertEquals(2, habits.first().times)
        assertEquals(listOf("了"), MistakeRules.worthACard(log).map { it.fix })
        val carded = log.map { if (it.id == "1") it.copy(carded = true) else it }
        assertTrue(MistakeRules.worthACard(carded).isEmpty())
    }

    @Test
    fun theChangedPart() {
        assertEquals("了", MistakeRules.changed("我吃饭", "我吃了饭"))
        assertEquals("les", MistakeRules.changed("je mange des pommes", "je mange les pommes").let { MistakeRules.fold(it) }.take(3))
        // Something dropped: the dropped part is the fix.
        assertEquals("是", MistakeRules.changed("我是很高兴", "我很高兴"))
    }

    @Test
    fun scenesStartAsAMessageYouCanRead() {
        val l = Scenarios.language("yue")
        assertEquals("persona-cantonese-partner", l.personaId)
        val text = Scenarios.opening(Scenarios.ALL.first { it.id == "landlord" }, l)
        assertTrue(text.contains("Cantonese") && text.contains("Hong Kong") && text.contains("the landlord"))
        assertTrue(text.contains("\"${Scenarios.FINISH}\""))
        // The feedback card's fixes aren't ✏️ lines, so "Finish" never lands in the mistake log.
        assertNull(MistakeRules.extract("Fix: 我哋聽日嚟", Scenarios.FINISH, "yue", 1, "x"))
        // Every tutor named exists among the languages, and ids are unique.
        assertEquals(Scenarios.ALL.size, Scenarios.ALL.map { it.id }.toSet().size)
        assertEquals("zh", Scenarios.language("xx").code)
    }
}
