package app.localmind.assistant

import app.localmind.assistant.domain.code.CodePack
import app.localmind.assistant.domain.code.CodeResult
import app.localmind.assistant.domain.code.CodeText
import app.localmind.assistant.domain.code.CodeText.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.70: Learn › Code's pack, results, highlighting and editing. */
class CodeUnitTests {
    private val stub = "def leap_year(year):\n    pass\n".toByteArray()

    private fun pack(extra: String = "") = """{"format":"slothcode-pack","v":1,"track":"python",
        "source":{"repo":"https://github.com/exercism/python","commit":"01871d023532e390f3daf43b215ada2789c4e72c"},
        "concepts":[{"id":"functions","title":"Functions","exercises":["leap"]}],
        "exercises":[{"slug":"leap","concept":"functions","order":0,"module":"leap","kind":"practice","blurb":"Leap years.",
          "files":{"solution":"leap.py","test":"leap_test.py","example":"example.py","docs":["instructions.md"]},
          "sha256":{"leap.py":"${CodePack.sha256(stub)}","leap_test.py":"${"a".repeat(64)}","example.py":"${"b".repeat(64)}","instructions.md":"${"c".repeat(64)}"$extra}}]}"""

    @Test
    fun `a pack is read and checked`() {
        val p = CodePack.parse(pack(), "python")
        val e = p.exercise("leap")!!
        assertEquals("leap.py", e.files.solution)
        assertFalse(e.isRefactor)
        assertTrue(CodePack.checked(e, "leap.py", stub).isNotEmpty())
        assertTrue(runCatching { CodePack.checked(e, "leap.py", "x".toByteArray()) }.isFailure)
        assertTrue(runCatching { CodePack.parse(pack(), "rust") }.isFailure)
        val traversal = pack().replace("\"leap_test.py\",\"example", "\"../leap_test.py\",\"example")
        assertTrue(runCatching { CodePack.parse(traversal, "python") }.isFailure)
    }

    @Test
    fun `the command carries the file's hash`() {
        val cmd = CodePack.command("python", "leap", stub)
        assertEquals("slothcode test python leap --sha256 ${CodePack.sha256(stub)}", cmd)
        assertTrue(runCatching { CodePack.command("python", "leap; rm -rf ~", stub) }.isFailure)
    }

    private fun result(slug: String = "leap", status: String = "failed", sha: String = "d".repeat(64)) = """{"format":"slothcode-result","v":1,
        "track":"python","slug":"$slug","sha256":"$sha","at":"2026-12-26T22:10:00Z","status":"$status",
        "counts":{"pass":1,"fail":1,"error":0,"skip":0},
        "tests":[{"name":"test_2015","status":"pass","message":""},{"name":"test_2000","status":"fail","message":"False != True\u202E\u0007"},{"name":"x","status":"odd","message":""}],
        "output":"","warnings":["imports socket: …"],"python":"3.13.13","solution":"def leap_year…"}""".toByteArray()

    @Test
    fun `results are read as data, for the exercise asked about only`() {
        val r = CodeResult.parse(result(), "python", "leap")!!
        assertEquals(CodeResult.Status.FAILED, r.status)
        assertEquals(2, r.total)
        assertEquals(1, r.passed)
        assertEquals("False != True", r.tests[1].message)
        assertEquals(1, r.warnings.size)
        assertNull(CodeResult.parse(result(slug = "bob"), "python", "leap"))
        assertNull(CodeResult.parse(result(status = "hacked"), "python", "leap"))
        assertNull(CodeResult.parse(result(sha = "zz"), "python", "leap"))
        assertNull(CodeResult.parse("not json".toByteArray(), "python", "leap"))
        assertNull(CodeResult.parse(ByteArray(CodeResult.MAX_BYTES + 1), "python", "leap"))
    }

    private fun kinds(text: String) = CodeText.python(text).map { text.substring(it.start, it.end) to it.kind }

    @Test
    fun `python is coloured by token`() {
        val k = kinds("@cache\ndef leap_year(year):\n    # a comment\n    return f\"{year}\" and 'x' or 4.5 is None\n")
        assertTrue(("@cache" to Kind.DECORATOR) in k)
        assertTrue(("def" to Kind.KEYWORD) in k)
        assertTrue(("leap_year" to Kind.NAME) in k)
        assertTrue(("# a comment" to Kind.COMMENT) in k)
        assertTrue(("f\"{year}\"" to Kind.STRING) in k)
        assertTrue(("'x'" to Kind.STRING) in k)
        assertTrue(("4.5" to Kind.NUMBER) in k)
        assertTrue(("None" to Kind.KEYWORD) in k)
        // A triple-quoted string runs over lines; a word that starts with f isn't a prefix.
        val doc = kinds("\"\"\"Line one\nline two\"\"\"\nfor x in y: pass")
        assertEquals("\"\"\"Line one\nline two\"\"\"" to Kind.STRING, doc.first())
        assertTrue(("for" to Kind.KEYWORD) in doc)
        // An unclosed string ends at the line, so the rest still colours.
        assertTrue(("return" to Kind.KEYWORD) in kinds("x = 'oops\nreturn 1"))
    }

    @Test
    fun `enter indents like the line, deeper after a colon, shallower after return`() {
        val a = CodeText.newline(CodeText.Edit("def f(x):", 9))
        assertEquals("def f(x):\n    ", a.text)
        val b = CodeText.newline(CodeText.Edit("    if x:  # yes", 16))
        assertEquals("    if x:  # yes\n        ", b.text)
        val c = CodeText.newline(CodeText.Edit("        return x", 16))
        assertEquals("        return x\n    ", c.text)
        assertEquals(c.text.length, c.start)
    }

    @Test
    fun `tab indents the cursor or the lines, and pairs wrap the selection`() {
        assertEquals("    x", CodeText.indent(CodeText.Edit("x", 0)).text)
        val lines = CodeText.indent(CodeText.Edit("a\nb\nc", 0, 3))
        assertEquals("    a\n    b\nc", lines.text)
        assertEquals("a\nb\nc", CodeText.indent(lines, out = true).text)
        val p = CodeText.pair(CodeText.Edit("print x", 6, 7), "(", ")")
        assertEquals("print (x)", p.text)
        assertEquals(7 to 8, p.start to p.end)
        assertEquals(1, CodeText.pair(CodeText.Edit("", 0), "\"", "\"").start)
    }

    @Test
    fun `typing joins into one undo step, other edits are their own`() {
        var t = 0L
        val h = CodeText.History { t }
        val e0 = CodeText.Edit("", 0)
        h.record(e0, typing = true); t += 100
        h.record(CodeText.Edit("a", 1), typing = true); t += 100
        h.record(CodeText.Edit("ab", 2), typing = false)
        val back = h.undo(CodeText.Edit("ab    ", 6))!!
        assertEquals("ab", back.text)
        assertEquals("", h.undo(back)!!.text)
        assertFalse(h.canUndo)
        assertEquals("ab", h.redo(CodeText.Edit("", 0))!!.text)
    }
}
