package app.slothlobster

import app.slothlobster.mailbox.Mailbox
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.16 and 1.18: the only files the Lobster carries for SlothLlama's devices in step. */
class SyncNameTests {
    @Test
    fun `a snapshot and the press's papers, nothing else`() {
        assertTrue(Mailbox.isSyncName("0123456789abcdef.sync"))
        assertTrue(Mailbox.isSyncName("0123456789abcdef.press.sync"))
        // (1.34) Handwritten notes' pages.
        assertTrue(Mailbox.isSyncName("0123456789abcdef.ink.sync"))
        assertFalse(Mailbox.isSyncName("0123456789abcdef.ink.press.sync"))
        assertFalse(Mailbox.isSyncName("0123456789abcdef.other.sync"))
        assertFalse(Mailbox.isSyncName("../0123456789abcdef.sync"))
        assertFalse(Mailbox.isSyncName("0123456789ABCDEF.sync"))
        assertEquals("0123456789abcdef", Mailbox.deviceOf("0123456789abcdef.press.sync"))
    }
}
