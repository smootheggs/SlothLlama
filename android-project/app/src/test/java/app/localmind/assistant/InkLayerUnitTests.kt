package app.localmind.assistant

import app.localmind.assistant.domain.ink.InkCodec
import app.localmind.assistant.domain.ink.InkColour
import app.localmind.assistant.domain.ink.InkDoc
import app.localmind.assistant.domain.ink.InkLayer
import app.localmind.assistant.domain.ink.InkPage
import app.localmind.assistant.domain.ink.InkPoint
import app.localmind.assistant.domain.ink.InkRules
import app.localmind.assistant.domain.ink.InkStroke
import app.localmind.assistant.domain.ink.InkTool
import app.localmind.assistant.domain.ink.Paper
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** (2.72) Layers: what each one does to a page, and the file that keeps them. */
class InkLayerUnitTests {
    private fun stroke(x: Float, layer: String = InkRules.BASE_LAYER) =
        InkStroke(InkTool.PEN, InkColour.INK, 2.6f, (0..4).map { InkPoint(x + it, 10f + it, it * 8, 0.5f) }, layer)

    private fun doc(page: InkPage) = InkDoc("doc-1", listOf(page), Paper.WHITE, createdAt = 1, updatedAt = 2)

    private val two = InkPage(
        "p1", listOf(stroke(1f), stroke(2f, "top"), stroke(3f)),
        layers = listOf(InkRules.baseLayer(), InkLayer("top", "Colour", opacity = 0.5f))
    )

    @Test
    fun `a note without layers is still written as version 1, as before`() {
        val plain = doc(InkPage("p1", listOf(stroke(1f))))
        assertFalse(InkRules.usesLayers(plain))
        val bytes = InkCodec.encode(plain)
        assertEquals(1, InkCodec.versionOf(bytes))
        assertEquals(plain, InkCodec.decode(bytes))
    }

    @Test
    fun `layers and each stroke's own colour and opacity come back from the file`() {
        val d = doc(two.copy(strokes = two.strokes + stroke(9f, "top").copy(opacity = 0.4f, argb = 0x802F5DB3.toInt())))
        assertTrue(InkRules.usesLayers(d))
        val bytes = InkCodec.encode(d)
        assertEquals(2, InkCodec.versionOf(bytes))
        val back = InkCodec.decode(bytes)!!
        assertEquals(d.pages[0].layers, back.pages[0].layers)
        val last = back.pages[0].strokes.last()
        assertEquals("top", last.layer)
        assertEquals(0.4f, last.opacity, 1f / 255)
        assertEquals(0x802F5DB3.toInt(), last.argb)
        assertEquals(d.pages[0].strokes.map { it.layer }, back.pages[0].strokes.map { it.layer })
    }

    @Test
    fun `a file whose layers make no sense is refused`() {
        val good = InkCodec.encode(doc(two))
        // Two layers with one id.
        val dupe = String(good, Charsets.ISO_8859_1).replace("\"id\":\"top\"", "\"id\":\"ink\"").toByteArray(Charsets.ISO_8859_1)
        assertNull(InkCodec.decode(dupe))
        assertNull(InkCodec.versionOf("nope".toByteArray()))
        assertEquals(9, InkCodec.versionOf(good.copyOf().also { it[4] = 9 }))
        assertNull(InkCodec.decode(good.copyOf().also { it[4] = 9 }))
    }

    @Test
    fun `drawing order is by layer, and hidden or locked layers are out of reach`() {
        val order = InkRules.layered(two)
        assertEquals(listOf("ink", "top"), order.map { it.first.id })
        assertEquals(listOf(0, 2), order[0].second)
        assertEquals(listOf(1), order[1].second)
        val hidden = InkRules.changeLayer(two, "top") { it.copy(visible = false) }
        assertEquals(listOf("ink"), InkRules.layered(hidden).map { it.first.id })
        assertEquals(setOf(0, 2), InkRules.editable(hidden))
        val locked = InkRules.changeLayer(two, "ink") { it.copy(locked = true) }
        assertEquals(setOf(1), InkRules.editable(locked))
        assertFalse(InkRules.canDrawOn(locked, "ink"))
        assertEquals("top", InkRules.startLayer(locked))
        // A stroke naming a layer the page lacks is on the bottom one.
        val stray = two.copy(strokes = two.strokes + stroke(5f, "gone"))
        assertEquals(listOf(0, 2, 3), InkRules.layered(stray)[0].second)
    }

    @Test
    fun `layers are added, moved, duplicated, merged and removed`() {
        val added = InkRules.addLayer(two, "mid", above = "ink")
        assertEquals(listOf("ink", "mid", "top"), added.layers.map { it.id })
        assertEquals("Layer 3", added.layers[1].name)
        val moved = InkRules.moveLayer(added, "mid", by = 1)
        assertEquals(listOf("ink", "top", "mid"), moved.layers.map { it.id })
        assertEquals(moved, InkRules.moveLayer(moved, "mid", by = 1))
        val dup = InkRules.duplicateLayer(two, "top", "top2")
        assertEquals(listOf("ink", "top", "top2"), dup.layers.map { it.id })
        assertEquals("Colour copy", dup.layers[2].name)
        assertEquals(1, dup.strokes.count { it.layer == "top2" })
        val merged = InkRules.mergeDown(two, "top")
        assertEquals(listOf("ink"), merged.layers.map { it.id })
        assertTrue(merged.strokes.all { it.layer == "ink" })
        assertEquals(0.5f, merged.strokes.last().opacity, 0.001f)
        assertEquals(two, InkRules.mergeDown(two, "ink"))
        val removed = InkRules.removeLayer(two, "top")
        assertEquals(2, removed.strokes.size)
        assertEquals(1, removed.layers.size)
        // The last layer stays; its strokes go.
        val last = InkRules.removeLayer(removed, "ink")
        assertEquals(1, last.layers.size)
        assertTrue(last.strokes.isEmpty())
    }

    @Test
    fun `there are at most twelve layers, and names and opacity are kept sensible`() {
        var p = InkPage("p1")
        repeat(20) { p = InkRules.addLayer(p, "l$it", above = null) }
        assertEquals(InkRules.MAX_LAYERS, p.layers.size)
        val named = InkRules.changeLayer(p, "l0") { it.copy(name = "   " , opacity = 3f) }
        assertEquals("Layer", named.layers.first { it.id == "l0" }.name)
        assertEquals(1f, named.layers.first { it.id == "l0" }.opacity)
        assertNotNull(InkCodec.decode(InkCodec.encode(doc(p))))
    }
}
