package app.localmind.assistant

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import app.localmind.assistant.ui.books.PaperPages
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.rendering.PDFRenderer
import java.io.File

/** (3.1) A paper for the tests: made, and drawn, by PDFBox, as Android's own renderer isn't there on the JVM. */
internal class PaperSample(context: Context, uri: Uri) : PaperPages {
    private val doc = PDDocument.load(File(uri.path!!))
    override val count = doc.numberOfPages
    override val ratios = doc.pages.map { if (it.rotation % 180 != 0) it.cropBox.height / it.cropBox.width else it.cropBox.width / it.cropBox.height }
    override suspend fun page(index: Int, widthPx: Int): Bitmap? = synchronized(this) { PDFRenderer(doc).renderImage(index, widthPx / doc.getPage(index).run { if (rotation % 180 != 0) cropBox.height else cropBox.width }) }
    override fun close() = synchronized(this) { doc.close() }

    companion object {
        val GIBBS = listOf(
            listOf("On the equilibrium of substances", "", "The criterion of equilibrium for a system at constant", "temperature and pressure is that its free energy is the", "least it can be. Any change that would lower it happens", "by itself, and stops where no change can.", "", "It follows that two phases in contact share the same", "potential for every substance that can pass between them."),
            listOf("2. Of surfaces", "", "A surface has an energy of its own, in proportion to its", "area, and a drop is round because a sphere has the least.")
        )

        fun make(context: Context, to: File, pages: List<List<String>> = GIBBS, turn: Int = 0, crop: PDRectangle? = null): File {
            PDFBoxResourceLoader.init(context)
            PDDocument().use { d ->
                pages.forEach { lines ->
                    val page = PDPage(PDRectangle.LETTER); page.rotation = turn; crop?.let { page.cropBox = it }; d.addPage(page)
                    PDPageContentStream(d, page).use { c ->
                        c.beginText(); c.setLeading(22f)
                        // A page kept on its side: its words are written to stand upright once it's turned.
                        if (turn == 90) c.setTextMatrix(com.tom_roush.pdfbox.util.Matrix(0f, 1f, -1f, 0f, 140f, 72f)) else c.newLineAtOffset(72f, 690f)
                        lines.forEachIndexed { i, l -> c.setFont(if (i == 0) PDType1Font.HELVETICA_BOLD else PDType1Font.HELVETICA, if (i == 0) 20f else 15f); c.showText(l); c.newLine() }
                        c.endText()
                    }
                }
                d.save(to)
            }
            return to
        }
    }
}
