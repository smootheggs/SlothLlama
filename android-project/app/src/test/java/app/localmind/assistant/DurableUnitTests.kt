package app.localmind.assistant

import app.localmind.assistant.data.files.Durable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

/** 2.68: the app's own files are replaced whole, or not at all. */
class DurableUnitTests {
    @Test
    fun `a write replaces the file whole and leaves no temporary behind`() {
        val dir = Files.createTempDirectory("durable").toFile()
        val f = java.io.File(dir, "state.json")
        Durable.writeText(f, "{\"a\":1}")
        Durable.writeText(f, "{\"a\":2}")
        assertEquals("{\"a\":2}", f.readText())
        assertFalse(java.io.File(dir, "state.json.tmp").exists())
        dir.deleteRecursively()
    }

    @Test
    fun `a write that fails part way keeps the old file`() {
        val dir = Files.createTempDirectory("durable").toFile()
        val f = java.io.File(dir, "big.csv")
        Durable.writeText(f, "old")
        val failed = runCatching { Durable.writeStream(f) { out -> out.write("new, half".toByteArray()); error("stopped") } }
        assertTrue(failed.isFailure)
        assertEquals("old", f.readText())
        assertFalse(java.io.File(dir, "big.csv.tmp").exists())
        dir.deleteRecursively()
    }
}
