package app.localmind.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** (2.95) The name a paper's copy with your notes is saved and sent under. */
class PaperCopyRulesUnitTests {
    private fun name(t: String) = app.localmind.assistant.domain.books.PaperCopyRules.fileName(t)

    @Test fun namesAreSafeFileNames() {
        assertEquals("Gibbs, free energy (1873) (with my notes).pdf", name("Gibbs, free energy (1873)"))
        assertEquals("a b c (with my notes).pdf", name("a/b\\c"))
        assertEquals("Paper (with my notes).pdf", name("../.."))
        assertEquals("Paper (with my notes).pdf", name("   "))
        assertEquals("x y (with my notes).pdf", name("x\u0000\u202Ey"))
        assertTrue(name("é".repeat(500)).length <= 80 + " (with my notes).pdf".length)
        for (t in listOf("../../etc", "a:b?c*d", ".hidden", "x\ny")) {
            val n = name(t)
            assertTrue(n, '/' !in n && '\\' !in n && !n.startsWith(".") && '\n' !in n)
        }
    }
}
