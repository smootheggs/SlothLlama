package app.localmind.assistant

import app.localmind.assistant.data.retired.RetiredData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class RetiredDataUnitTests {

    @Test
    fun `the retired places' files go once, and nothing else is touched`() {
        val files = Files.createTempDirectory("retired").toFile()
        fun put(path: String) = java.io.File(files, path).apply { parentFile!!.mkdirs(); writeText("x") }
        put("projects/projects.json")
        put("forecasts/calls.json")
        put("forecasts/calls.unreadable.json")
        put("world/world.json")
        put("editions/briefings.json")
        val paper = put("editions/latest.json")
        val notes = put("notes/notes.json")

        assertEquals(5, RetiredData.clear(files))
        assertFalse(java.io.File(files, "projects").exists())
        assertFalse(java.io.File(files, "forecasts").exists())
        assertFalse(java.io.File(files, "world").exists())
        assertFalse(java.io.File(files, "editions/briefings.json").exists())
        assertTrue(paper.exists())
        assertTrue(notes.exists())
        assertTrue(java.io.File(files, "editions").isDirectory)

        // Once only: a file that turns up later (an old backup can't bring them back) is left.
        put("world/world.json")
        assertEquals(-1, RetiredData.clear(files))
        assertTrue(java.io.File(files, "world/world.json").exists())
        files.deleteRecursively()
    }

    @Test
    fun `an empty install just leaves its mark`() {
        val files = Files.createTempDirectory("retired-empty").toFile()
        assertEquals(0, RetiredData.clear(files))
        assertTrue(java.io.File(files, RetiredData.DONE).exists())
        files.deleteRecursively()
    }
}
