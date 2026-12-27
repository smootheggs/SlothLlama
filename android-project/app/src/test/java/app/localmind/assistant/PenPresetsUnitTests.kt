package app.localmind.assistant

import app.localmind.assistant.domain.ink.InkColour
import app.localmind.assistant.domain.ink.InkTool
import app.localmind.assistant.domain.ink.PenPreset
import app.localmind.assistant.domain.ink.PenPresets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** (2.83) The big tablet's pen presets, as kept. */
class PenPresetsUnitTests {
    private val red = PenPreset(InkTool.BRUSH, InkColour.RED, 0, 2f)

    @Test fun `round trip`() = assertEquals(PenPresets.DEFAULT, PenPresets.decode(PenPresets.encode(PenPresets.DEFAULT)))
    @Test fun `never saved gives the defaults, emptied gives none`() {
        assertEquals(PenPresets.DEFAULT, PenPresets.decode(null))
        assertTrue(PenPresets.decode("").isEmpty())
    }
    @Test fun `bad parts are dropped`() {
        val s = "PEN,INK,0,0.6;ERASER,INK,0,1;PEN,MAUVE,0,1;PEN,INK,0,99;PEN,INK,x,1;PEN,INK,0,NaN;oops"
        assertEquals(listOf(PenPreset(InkTool.PEN, InkColour.INK, 0, 0.6f)), PenPresets.decode(s))
    }
    @Test fun `a colour is kept opaque`() = assertEquals(0xFF123456.toInt(), PenPresets.decode("PEN,INK,${0x00123456},1").first().argb)
    @Test fun `too long is refused`() = assertTrue(PenPresets.decode("PEN,INK,0,1;".repeat(100)).isEmpty())
    @Test fun `adding keeps five, once each`() {
        var all = PenPresets.DEFAULT
        repeat(4) { all = PenPresets.add(all, red.copy(width = 1f + it)) }
        assertEquals(PenPresets.MAX, all.size)
        assertEquals(all.size, PenPresets.add(all, all.last()).size)
        assertEquals(red.copy(width = 4f), all.last())
    }
    @Test fun `remove by place`() = assertEquals(PenPresets.DEFAULT.drop(1), PenPresets.remove(PenPresets.DEFAULT, 0))
}
