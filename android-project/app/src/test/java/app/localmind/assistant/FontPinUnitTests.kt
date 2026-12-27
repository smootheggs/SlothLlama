package app.localmind.assistant

import app.localmind.assistant.domain.write.Books
import app.localmind.assistant.domain.write.CompileSettings
import app.localmind.assistant.domain.write.WriteFont
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

/**
 * 2.80: every font the app bundles is the file that was checked in: its SHA-256 matches the one
 * pinned in docs/fonts/SHA256SUMS, nothing in res/font goes unpinned, and each family has its licence.
 */
class FontPinUnitTests {
    private fun dir(vararg candidates: String): File = candidates.map(::File).first { it.exists() }

    private val fonts = dir("src/main/res/font", "app/src/main/res/font")
    private val docs = dir("../docs/fonts", "docs/fonts")

    @Test
    fun `every bundled font matches its pinned hash, and none is unpinned`() {
        val pinned = File(docs, "SHA256SUMS").readLines().filter { it.isNotBlank() }.associate { line ->
            val (hash, name) = line.trim().split(Regex("\\s+"), limit = 2)
            name.removePrefix("*") to hash
        }
        val files = fonts.listFiles().orEmpty().filter { it.isFile }
        assertTrue(files.isNotEmpty())
        for (f in files) {
            val want = pinned[f.name] ?: throw AssertionError("${f.name} isn't pinned in docs/fonts/SHA256SUMS")
            val got = MessageDigest.getInstance("SHA-256").digest(f.readBytes()).joinToString("") { "%02x".format(it) }
            assertEquals(f.name, want, got)
        }
        assertEquals("pinned but missing", emptySet<String>(), pinned.keys - files.map { it.name }.toSet())
    }

    @Test
    fun `each bundled family has its licence beside it`() {
        val licences = docs.listFiles().orEmpty().map { it.name }.toSet()
        for (name in listOf("literata", "eb-garamond", "lora", "ia-writer-quattro", "atkinson-hyperlegible", "courier-prime", "noto-serif", "roboto", "roboto-mono")) {
            val f = File(docs, "OFL-$name.txt")
            assertTrue("OFL-$name.txt", "OFL-$name.txt" in licences && f.readText().contains("SIL Open Font License"))
        }
    }

    @Test
    fun `Compile can use Write's fonts by name, and nothing else`() {
        assertEquals("LITERATA", Books.clean(CompileSettings(font = "LITERATA")).font)
        assertEquals(CompileSettings.SERIF, Books.clean(CompileSettings(font = "../font")).font)
        assertEquals(WriteFont.NOTO_SERIF, WriteFont.of(null))
        assertEquals(WriteFont.COURIER, WriteFont.of("COURIER"))
        assertTrue(WriteFont.entries.count { it.bundled } == 6)
    }
}
