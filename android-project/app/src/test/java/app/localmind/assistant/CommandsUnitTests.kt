package app.localmind.assistant

import app.localmind.assistant.domain.search.Commands
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** (2.83) The command palette's matching. */
class CommandsUnitTests {
    @Test fun `nothing for nothing`() = assertTrue(Commands.match("  ").isEmpty())
    @Test fun `a title that starts with the query comes first`() = assertEquals("go:ATLAS", Commands.match("atl").first().id)
    @Test fun `found by a word it does`() = assertEquals("go:WRITE", Commands.match("compile").first().id)
    @Test fun `safety finds the check`() = assertEquals("go:SAFETY", Commands.match("canary").first().id)
    @Test fun `accents and case aside`() = assertEquals("go:EDITION", Commands.match("Éxpress").first().id)
    @Test fun `today is the Today page`() = assertEquals("go:TODAY", Commands.match("today").first().id)
    @Test fun `every word must match`() = assertTrue(Commands.match("atlas zebra").isEmpty())
    @Test fun `drill finds personas and practice`() {
        val ids = Commands.match("drill").map { it.id }
        assertTrue("go:PERSONAS" in ids && "go:PRACTICE" in ids)
    }
    @Test fun `at most six`() = assertTrue(Commands.match("e").size <= Commands.MAX_SHOWN)
    @Test fun `no command sends anything`() = assertTrue(Commands.ALL.none { it.id.contains("send") })
    @Test fun `every page id is a real place`() {
        val pages = setOf("HOME", "CHAT", "PERSONAS", "FLASHCARDS", "DICTIONARY", "CORE", "PINYIN", "PRACTICE", "CODE", "MUSIC", "BOOKS",
            "WIKI", "EDITION", "ATLAS", "READER", "DESK", "SPORTS", "ECON", "NOTES", "WRITE", "CALC", "LOBSTER", "MODELS", "SAFETY", "DEVICES", "SETTINGS", "ASK", "TODAY", "SUGGEST")
        Commands.ALL.filter { it.id.startsWith("go:") }.forEach { assertTrue(it.id, it.id.removePrefix("go:") in pages) }
    }
}
