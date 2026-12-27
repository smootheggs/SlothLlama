package app.localmind.assistant

import app.localmind.assistant.domain.ink.GuideKind
import app.localmind.assistant.domain.ink.GuideSpacing
import app.localmind.assistant.domain.ink.Guides
import app.localmind.assistant.domain.ink.InkCodec
import app.localmind.assistant.domain.ink.InkColour
import app.localmind.assistant.domain.ink.InkDoc
import app.localmind.assistant.domain.ink.InkGeometry
import app.localmind.assistant.domain.ink.InkGuides
import app.localmind.assistant.domain.ink.InkLayer
import app.localmind.assistant.domain.ink.InkPage
import app.localmind.assistant.domain.ink.InkPhoto
import app.localmind.assistant.domain.ink.InkPoint
import app.localmind.assistant.domain.ink.InkRules
import app.localmind.assistant.domain.ink.InkStroke
import app.localmind.assistant.domain.ink.InkSvg
import app.localmind.assistant.domain.ink.InkTemplate
import app.localmind.assistant.domain.ink.InkTemplates
import app.localmind.assistant.domain.ink.InkTool
import app.localmind.assistant.domain.ink.InkTools
import app.localmind.assistant.domain.ink.PageSize
import app.localmind.assistant.domain.ink.PressureFeel
import app.localmind.assistant.domain.ink.ShapeKind
import app.localmind.assistant.domain.ink.TemplateMark
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.76: page sizes, guides, pressure, filled shapes and photo layers, and version 3 of the file. */
class InkDrawingUnitTests {
    private fun line(vararg xy: Float, filled: Boolean = false, layer: String = InkRules.BASE_LAYER) = InkStroke(
        InkTool.SHAPES, InkColour.BLUE, 3f, xy.toList().chunked(2).mapIndexed { i, (x, y) -> InkPoint(x, y, i * 10) }, layer = layer, filled = filled
    )

    private fun box(filled: Boolean) = line(100f, 100f, 300f, 100f, 300f, 300f, 100f, 300f, 100f, 100f, filled = filled)

    private fun jpeg(n: Int = 64) = ByteArray(n) { if (it == 0 || it == 2) 0xFF.toByte() else if (it == 1) 0xD8.toByte() else it.toByte() }

    private fun doc(vararg pages: InkPage, photos: List<InkPhoto> = emptyList()) = InkDoc("d1", pages.toList(), createdAt = 1, updatedAt = 2, photos = photos)

    @Test
    fun `a note without the new things is written as before, version 1 or 2`() {
        val plain = doc(InkPage("p1", listOf(line(1f, 2f, 3f, 4f))))
        assertEquals(1, InkCodec.versionOf(InkCodec.encode(plain)))
        val layered = doc(InkPage("p1", listOf(line(1f, 2f, 3f, 4f)), layers = listOf(InkRules.baseLayer(), InkLayer("L2", "Two"))))
        assertEquals(2, InkCodec.versionOf(InkCodec.encode(layered)))
    }

    @Test
    fun `version 3 keeps the page size, filled shapes and photos`() {
        val photo = InkPhoto("ph1", 800, 600, jpeg())
        val page = InkPage(
            "p1", listOf(box(filled = true)), size = PageSize.A4_SIDEWAYS,
            layers = listOf(InkLayer("pl", "Photo", locked = true, opacity = 0.5f, photo = "ph1"), InkRules.baseLayer())
        )
        val d = doc(page, InkPage("p2", size = PageSize.LONG), photos = listOf(photo))
        val bytes = InkCodec.encode(d)
        assertEquals(3, InkCodec.versionOf(bytes))
        val back = InkCodec.decode(bytes)!!
        assertEquals(PageSize.A4_SIDEWAYS, back.pages[0].size)
        assertEquals(PageSize.LONG, back.pages[1].size)
        assertTrue(back.pages[0].strokes[0].filled)
        assertEquals("ph1", back.pages[0].layers[0].photo)
        assertEquals(1, back.photos.size)
        assertArrayEquals(photo.jpeg, back.photos[0].jpeg)
        assertEquals(800, back.photos[0].width)
        // Written again, it's the same file.
        assertArrayEquals(bytes, InkCodec.encode(back))
    }

    @Test
    fun `photos are checked as they're read, and unused ones aren't written`() {
        val unused = InkPhoto("gone", 10, 10, jpeg())
        val used = InkPhoto("kept", 10, 10, jpeg())
        val page = InkPage("p1", layers = listOf(InkLayer("pl", "Photo", photo = "kept"), InkRules.baseLayer()))
        val back = InkCodec.decode(InkCodec.encode(doc(page, photos = listOf(unused, used))))!!
        assertEquals(listOf("kept"), back.photos.map { it.id })
        // Not a JPEG by its first bytes: the whole file is refused.
        val png = InkPhoto("kept", 10, 10, byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 1, 2))
        assertNull(InkCodec.decode(InkCodec.encode(doc(page, photos = listOf(png)))))
        // Too big a picture is refused too.
        val huge = InkPhoto("kept", InkRules.MAX_PHOTO_SIDE + 1, 10, jpeg())
        assertNull(InkCodec.decode(InkCodec.encode(doc(page, photos = listOf(huge)))))
        // A trace sheet stays A4 whatever the file says.
        assertEquals(PageSize.A4, InkRules.resize(InkPage("t", trace = app.localmind.assistant.domain.ink.TraceSheet(emptyList(), "mi", 2, "none")), PageSize.SQUARE).size)
    }

    @Test
    fun `a long page grows with its writing, and sizes change only while a page is empty`() {
        val empty = InkPage("p", size = PageSize.LONG)
        assertEquals(1414f, InkRules.height(empty))
        val written = empty.copy(strokes = listOf(line(10f, 10f, 10f, 1500f)))
        assertEquals(2000f, InkRules.height(written))
        val far = empty.copy(strokes = listOf(line(10f, 10f, 10f, 2900f)))
        assertEquals(InkRules.LONG_MAX, InkRules.height(far))
        assertEquals(1414f, InkRules.width(InkPage("s", size = PageSize.A4_SIDEWAYS)))
        assertEquals(PageSize.SQUARE, InkRules.resize(InkPage("e"), PageSize.SQUARE).size)
        assertEquals(PageSize.A4, InkRules.resize(written.copy(size = PageSize.A4), PageSize.SQUARE).size)
        // A new page takes the size asked for, or the page's before it.
        val d = doc(InkPage("a", size = PageSize.SQUARE))
        assertEquals(PageSize.SQUARE, InkRules.addPage(d, 0, "b", 5).pages[1].size)
        assertEquals(PageSize.LONG, InkRules.addPage(d, 0, "b", 5, PageSize.LONG).pages[1].size)
    }

    @Test
    fun `a photo goes in as a locked layer at the bottom, within the note's room`() {
        val d = doc(InkPage("p1", listOf(line(1f, 1f, 2f, 2f))))
        val photo = InkPhoto("ph", 400, 200, jpeg())
        val next = InkRules.addPhoto(d, 0, photo, "pl", 9)
        val layer = next.pages[0].layers.first()
        assertEquals("ph", layer.photo)
        assertTrue(layer.locked)
        assertEquals(1, next.photos.size)
        assertFalse(doc(InkPage("e", layers = listOf(layer, InkRules.baseLayer())), photos = listOf(photo)).isBlank)
        // Fitted, kept in shape, centred.
        assertArrayEquals(floatArrayOf(0f, 457f, 1000f, 957f), InkRules.photoBox(photo, 1000f, 1414f), 0.5f)
        // A photo layer isn't merged into the one below.
        val withAbove = next.pages[0].copy(layers = next.pages[0].layers.reversed())
        assertEquals(withAbove, InkRules.mergeDown(withAbove, "pl"))
        // No room: too big, or too many.
        val big = InkPhoto("big", 10, 10, ByteArray(InkRules.MAX_PHOTO_BYTES + 1))
        assertEquals(d, InkRules.addPhoto(d, 0, big, "pl2", 9))
        assertEquals(next, InkRules.addPhoto(next, 0, InkPhoto("ph", 1, 1, jpeg()), "pl3", 9))
    }

    @Test
    fun `filled shapes are touched inside, and a cut one loses its fill`() {
        val filled = box(filled = true)
        assertTrue(InkGeometry.touches(filled, 200f, 200f, 4f))
        assertFalse(InkGeometry.touches(box(filled = false), 200f, 200f, 4f))
        assertEquals(listOf(filled.copy(filled = false)), InkTools.erasePart(filled, 200f, 200f, 4f))
        assertTrue(InkTools.erasePart(filled, 200f, 100f, 6f).all { !it.filled })
    }

    @Test
    fun `guides snap ends to the nearest point and are never more than they should be`() {
        val g = Guides(GuideKind.GRID, GuideSpacing.M, snap = true)
        assertArrayEquals(floatArrayOf(100f, 50f, 250f, 300f), InkGuides.snapEnds(g, 112f, 37f, 260f, 290f), 0.01f)
        assertArrayEquals(floatArrayOf(112f, 37f, 260f, 290f), InkGuides.snapEnds(g.copy(snap = false), 112f, 37f, 260f, 290f), 0.01f)
        assertArrayEquals(floatArrayOf(112f, 37f, 260f, 290f), InkGuides.snapEnds(Guides(), 112f, 37f, 260f, 290f), 0.01f)
        assertEquals(19, InkGuides.lines(1000f, GuideSpacing.M).size)
        assertEquals(400, InkGuides.lines(1_000_000f, GuideSpacing.S).size)
    }

    @Test
    fun `pressure feel bends the curve but keeps its ends and no-pressure`() {
        assertEquals(0.5f, PressureFeel.NORMAL.apply(0.5f), 0f)
        assertTrue(PressureFeel.LIGHT.apply(0.3f) > 0.3f)
        assertTrue(PressureFeel.FIRM.apply(0.3f) < 0.3f)
        for (f in PressureFeel.entries) {
            assertEquals(1f, f.apply(1f), 1e-6f)
            assertEquals(0f, f.apply(0f), 1e-6f)
            assertEquals(InkRules.NONE, f.apply(InkRules.NONE), 0f)
        }
    }

    @Test
    fun `printed lines fit every page size`() {
        for (size in PageSize.entries) for (t in InkTemplate.entries) {
            for (m in InkTemplates.marks(t, size.w, size.h)) {
                val (x, y) = when (m) {
                    is TemplateMark.Line -> maxOf(m.x0, m.x1) to maxOf(m.y0, m.y1)
                    is TemplateMark.Rect -> m.right to m.bottom
                    is TemplateMark.Dot -> m.x to m.y
                    is TemplateMark.Label -> m.x to m.y
                }
                assertTrue("$t on $size: $m", x <= size.w + 0.01f && y <= size.h + 0.01f)
            }
        }
        // A4 upright is as before.
        assertEquals(InkTemplates.marks(InkTemplate.LINED), InkTemplates.marks(InkTemplate.LINED, 1000f, 1414f))
    }

    @Test
    fun `SVG has the page's own size, the photo and the fill`() {
        val photo = InkPhoto("ph", 10, 10, jpeg())
        val page = InkPage("p1", listOf(box(filled = true)), size = PageSize.SQUARE, layers = listOf(InkLayer("pl", "Photo", photo = "ph"), InkRules.baseLayer()))
        val svg = InkSvg.page(doc(page, photos = listOf(photo)), 0)!!
        assertTrue(svg.contains("viewBox=\"0 0 1000 1000\""))
        assertTrue(svg.contains("href=\"data:image/jpeg;base64,"))
        assertTrue(svg.contains("<polygon"))
        assertNotNull(ShapeKind.RECT)
    }
}
