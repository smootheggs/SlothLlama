package app.localmind.assistant

import app.localmind.assistant.domain.write.Binder
import app.localmind.assistant.domain.write.Jots
import app.localmind.assistant.domain.write.Shape
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

/** 2.81: jots from the bubble and Notes into a Write project. */
class WritingJotsUnitTests {
    private var next = 0
    private fun ids() = "n${next++}"

    @Test
    fun `a jot reads as its quote, its words and where it came from`() {
        assertEquals(
            "> The city's signs\n> and the ferries\n\nA commons in practice.\n\nFrom: Community schools · https://example.org/a",
            Jots.text("A commons in practice. ", "The city's signs\n> and the ferries", "Community schools", "https://example.org/a")
        )
        assertEquals("Only words", Jots.text("Only words"))
        // Only an https address is kept.
        assertEquals("x\n\nFrom: A page", Jots.text("x", source = "A page", url = "javascript:alert(1)"))
        assertEquals("Jot · 26 Dec, 21:40", Jots.title(1_798_342_800_000, ZoneOffset.ofHours(-6)))
        assertTrue(Jots.outside("a quote", false, null))
        assertTrue(Jots.outside("", true, null))
        assertFalse(Jots.outside("", false, null))
    }

    @Test
    fun `a jot goes to the top of the project's Notes, new until it's opened`() {
        val p = Binder.create("p", "M", Shape.MANIFESTO, 1, ::ids)
        val withJot = Binder.jot(p, "j1", "Jot · now", 5, Jots.FROM_BUBBLE, outside = true)!!
        val notes = withJot.roots.first { it.id == Binder.NOTES }
        assertEquals("j1", notes.children.first().id)
        val jot = notes.children.first()
        assertTrue(jot.fresh && jot.outside && jot.isDocument)
        assertEquals(5L, jot.jotted)
        assertEquals(Jots.FROM_BUBBLE, jot.from)
        assertEquals(1, Binder.freshJots(withJot))
        val seen = Binder.seen(withJot, "j1")
        assertEquals(0, Binder.freshJots(seen))
        assertTrue(Binder.find(seen, "j1")!!.outside)
        // Kept in the file, and an odd "from" is cleaned away.
        val back = Binder.decode(Binder.encode(withJot).replace("\"from\":\"bubble\"", "\"from\":\"../x\""))!!
        assertEquals("", Binder.find(back, "j1")!!.from)
        assertTrue(Binder.find(back, "j1")!!.fresh)
        // Not into a full binder, nor with an id that could name another file.
        assertNull(Binder.jot(p, "../evil", "x", 5, Jots.FROM_NOTES, false))
        assertNull(Binder.jot(withJot, "j1", "again", 6, Jots.FROM_NOTES, false))
    }
}
