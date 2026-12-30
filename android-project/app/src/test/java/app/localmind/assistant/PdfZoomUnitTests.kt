package app.localmind.assistant

import app.localmind.assistant.domain.books.PdfZoom
import org.junit.Assert.assertEquals
import org.junit.Test

class PdfZoomUnitTests {
    @Test fun aPinchStaysBetweenFittedAndFourTimes() {
        assertEquals(2f, PdfZoom.pinched(1f, 2f), 0.001f)
        assertEquals(4f, PdfZoom.pinched(3f, 2f), 0.001f)
        assertEquals(1f, PdfZoom.pinched(1.2f, 0.5f), 0.001f)
        assertEquals(1.5f, PdfZoom.pinched(1.5f, Float.NaN), 0.001f)
    }

    @Test fun aDoubleTapGoesInAndBack() {
        assertEquals(2f, PdfZoom.tapped(1f), 0.001f)
        assertEquals(1f, PdfZoom.tapped(2.7f), 0.001f)
    }

    @Test fun pagesAreDrawnInHalfStepsAndNeverTooWide() {
        assertEquals(800, PdfZoom.renderPx(800, 1f))
        assertEquals(1200, PdfZoom.renderPx(800, 1.2f))
        assertEquals(1200, PdfZoom.renderPx(800, 1.5f))
        assertEquals(1600, PdfZoom.renderPx(800, 1.9f))
        assertEquals(2400, PdfZoom.renderPx(1000, 4f))
    }
}
