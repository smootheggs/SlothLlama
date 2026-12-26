package app.localmind.assistant

import app.localmind.assistant.domain.code.CodeHints
import app.localmind.assistant.domain.code.CodeHints.Rung
import app.localmind.assistant.domain.code.CodeLessons
import app.localmind.assistant.domain.code.CodeLessons.Placed
import app.localmind.assistant.domain.code.CodeResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 2.71: lessons (the real LESSONS.json), grading, and the hint ladder's rules. */
class CodeLessonUnitTests {
    private val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "learn-code/python/LESSONS.json").isFile }
    private val concepts = listOf("functions", "strings", "lists", "dicts", "errors", "classes", "state", "refactoring", "programs")
    private val lessons = CodeLessons.parse(File(root, "learn-code/python/LESSONS.json").readText(), "python", concepts)

    @Test
    fun `the committed lessons parse, one per concept`() {
        assertEquals(concepts, lessons.lessons.map { it.concept })
        assertEquals(lessons.cards.size, lessons.cards.map { it.id }.toSet().size)
        assertEquals("py-fn-p1", lessons.of("functions")!!.predictionCard(0).id)
        assertTrue(runCatching { CodeLessons.parse(File(root, "learn-code/python/LESSONS.json").readText(), "python", concepts.drop(1)) }.isFailure)
    }

    @Test
    fun `a prediction is right give or take trailing spaces`() {
        assertTrue(CodeLessons.predictRight("HI \nNone\n\n", "HI\nNone"))
        assertTrue(CodeLessons.predictRight("HI\r\nNone", "HI\nNone"))
        assertFalse(CodeLessons.predictRight("hi\nNone", "HI\nNone"))
        assertFalse(CodeLessons.predictRight("HI", "HI\nNone"))
    }

    private val grade = lessons.of("functions")!!.parsons
    private fun right(p: CodeLessons.Parsons, order: List<Int>) = order.map { Placed(it, p.lines[it].indent) }

    @Test
    fun `lines in order are graded against every accepted order`() {
        assertTrue(CodeLessons.grade(grade, right(grade, grade.orders.first())).right)
        // Running totals: either set-up line can come first.
        val totals = lessons.of("lists")!!.parsons
        assertEquals(2, totals.orders.size)
        totals.orders.forEach { assertTrue(CodeLessons.grade(totals, right(totals, it)).right) }
        // Two lines swapped: those rows are marked.
        val swapped = grade.orders.first().toMutableList().also { val t = it[1]; it[1] = it[3]; it[3] = t }
        val v = CodeLessons.grade(grade, right(grade, swapped))
        assertFalse(v.right)
        assertTrue(1 in v.wrong && 3 in v.wrong)
    }

    @Test
    fun `indentation counts and a distractor is named`() {
        val placed = right(grade, grade.orders.first()).toMutableList()
        placed[2] = placed[2].copy(indent = 1)
        val v = CodeLessons.grade(grade, placed)
        assertFalse(v.right)
        assertEquals(setOf(2), v.wrong)
        val withDistractor = placed.toMutableList().also { it[1] = Placed(grade.lines.size, 1) }
        assertTrue(CodeLessons.grade(grade, withDistractor).message.contains("doesn't belong"))
        assertTrue(CodeLessons.grade(grade, placed.take(2)).message.startsWith("4 more lines"))
    }

    @Test
    fun `the pool is mixed and the next indent follows a colon`() {
        val pool = CodeLessons.pool(grade, "functions")
        assertEquals((0 until grade.lines.size + grade.distractors.size).toSet(), pool.toSet())
        assertNotEquals((0 until grade.lines.size).toList(), pool.take(grade.lines.size))
        assertEquals(pool, CodeLessons.pool(grade, "functions"))
        assertEquals(0, CodeLessons.indentAfter(grade, emptyList()))
        assertEquals(1, CodeLessons.indentAfter(grade, listOf(Placed(0, 0))))
    }

    private val exemplar = "def leap_year(year):\n    return year % 4 == 0 and (year % 100 != 0 or year % 400 == 0)\n"
    private val stub = "def leap_year(year):\n    pass\n"

    @Test
    fun `the ladder refuses code too early and the answer outright`() {
        assertNotNull(CodeHints.accept(Rung.NUDGE, "What makes 2000 different from 2100?", exemplar, stub, stub))
        assertNull(CodeHints.accept(Rung.NUDGE, "Try this:\n```python\nreturn year % 400 == 0\n```", exemplar, stub, stub))
        assertNull(CodeHints.accept(Rung.IDEA, "return year % 4 == 0", exemplar, stub, stub))
        assertNull(CodeHints.accept(Rung.STEPS, "Write: return year % 4 == 0 and (year % 100 != 0 or year % 400 == 0)", exemplar, stub, stub))
        val line = CodeHints.accept(Rung.LINE, "```python\nif year % 400 == 0:\n    return True\n```\nDividing by 400 puts the leap year back.", exemplar, stub, stub)
        assertNotNull(line)
        assertNull(CodeHints.accept(Rung.LINE, "```python\na\nb\nc\nd\n```", exemplar, stub, stub))
        assertEquals("What does 400 do?", CodeHints.accept(Rung.NUDGE, "<think>the answer is 400</think>What does 400 do?", exemplar, stub, stub))
        assertNull(CodeHints.accept(Rung.NUDGE, "<think>x</think>", exemplar, stub, stub))
    }

    @Test
    fun `a general hint names the failing test`() {
        val r = CodeResult.Result("python", "leap", "a".repeat(64), "", CodeResult.Status.FAILED,
            listOf(CodeResult.Test("test_year_2000", CodeResult.TestStatus.FAIL, "AssertionError: False is not true")), "", emptyList(), "")
        assertTrue(CodeHints.general(Rung.NUDGE, r, null).contains("year 2000"))
        assertTrue(CodeHints.general(Rung.IDEA, r, "Functions return values.").contains("Functions return values."))
        assertTrue(CodeHints.general(Rung.NUDGE, null, null).startsWith("Test it"))
        assertEquals(3, CodeHints.data("t", "c", r).size)
    }
}
