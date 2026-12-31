package app.localmind.assistant

import app.localmind.assistant.data.local.LocalMindDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * (2.96) The chats' database has no fallback: a version without its migration stops the app instead
 * of emptying it. So every step has to be there, and every version's tables on record.
 */
class DatabaseStepsUnitTests {

    @Test
    fun `there is a step from every version to the next`() {
        val steps = LocalMindDatabase.MIGRATIONS.map { it.startVersion to it.endVersion }
        assertEquals((1 until LocalMindDatabase.VERSION).map { it to it + 1 }, steps.sortedBy { it.first })
    }

    @Test
    fun `this version's tables are on record`() {
        val file = File("schemas/app.localmind.assistant.data.local.LocalMindDatabase/${LocalMindDatabase.VERSION}.json")
        assertTrue("${file.absolutePath} is missing: build once and add it to the change", file.isFile)
        assertTrue(file.readText().contains("\"version\": ${LocalMindDatabase.VERSION}"))
    }
}
