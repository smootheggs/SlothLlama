package app.localmind.assistant

import app.localmind.assistant.domain.write.Binder
import app.localmind.assistant.domain.write.Block
import app.localmind.assistant.domain.write.Books
import app.localmind.assistant.domain.write.CompileSettings
import app.localmind.assistant.domain.write.Docx
import app.localmind.assistant.domain.write.Epub
import app.localmind.assistant.domain.write.Run
import app.localmind.assistant.domain.write.Shape
import app.localmind.assistant.domain.write.Xml
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

/** 2.78: Compile: the book a project makes, and the Word and EPUB files written from it. */
class WritingCompileUnitTests {
    private var next = 0
    private fun ids() = "n${next++}"

    private fun unzip(bytes: ByteArray): List<Pair<ZipEntry, String>> {
        val out = ArrayList<Pair<ZipEntry, String>>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                out += e to z.readBytes().toString(Charsets.UTF_8)
            }
        }
        return out
    }

    /** Parsed as XML, with doctypes and outside entities refused (as any reader should). */
    private fun parses(xml: String) {
        val f = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", false)
            setFeature("http://xml.org/sax/features/external-general-entities", false)
            setFeature("http://xml.org/sax/features/external-parameter-entities", false)
        }
        f.newDocumentBuilder().parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))
    }

    @Test
    fun `a document's lines become blocks, with their marks gone and their emphasis kept`() {
        val b = Books.blocksOf("# A heading\nSome **bold** and *slant* and `code`.\n> A quote\n- one\n  - two\n3. third\n\n", shift = 0)
        assertEquals(Block.Heading(1, listOf(Run("A heading"))), b[0])
        assertEquals(
            Block.Para(listOf(Run("Some "), Run("bold", bold = true), Run(" and "), Run("slant", italic = true), Run(" and "), Run("code", code = true), Run("."))),
            b[1]
        )
        assertEquals(Block.Quote(listOf(Run("A quote"))), b[2])
        assertEquals(Block.Item("•", 0, listOf(Run("one"))), b[3])
        assertEquals(Block.Item("•", 1, listOf(Run("two"))), b[4])
        assertEquals(Block.Item("3.", 0, listOf(Run("third"))), b[5])
        assertEquals(6, b.size)
        // Headings sit below the binder's titles.
        assertEquals(3, (Books.blocksOf("## Deeper", shift = 1)[0] as Block.Heading).level)
    }

    @Test
    fun `the Draft compiles in order, folders on new pages, documents apart`() {
        val p = Binder.create("p", "The Commons Manifesto", Shape.MANIFESTO, 1, ::ids)
        val text = Binder.documents(p.draft).associateWith { "Text of $it." }
        val book = Books.fromDraft(p, CompileSettings(author = "  A. Writer  "), { text[it].orEmpty() })
        assertEquals("The Commons Manifesto", book.title)
        assertEquals("A. Writer", book.author)
        val kinds = book.blocks.map { it::class.simpleName }
        // Preamble, then Principles on a new page, its document, then Demands on a new page…
        assertEquals("Heading", kinds[0])
        assertTrue(Block.PageBreak in book.blocks)
        assertFalse(book.blocks.first() == Block.PageBreak || book.blocks.last() == Block.PageBreak)
        assertEquals(book.blocks.count { it == Block.PageBreak }, 2)
        // Notes stay out.
        val withNote = Binder.add(p, Binder.NOTES, "doc", "nn", "Secret", 2)!!
        assertFalse(Books.fromDraft(withNote, CompileSettings(), { if (it == "nn") "SECRET" else "x" }).blocks.any { it.toString().contains("SECRET") })
        // Settings are kept sensible: an unknown page or font falls back.
        assertEquals("A5", Books.clean(CompileSettings(page = "../../etc")).page)
        assertEquals(CompileSettings.SERIF, Books.clean(CompileSettings(font = "comic")).font)
    }

    @Test
    fun `XML text is escaped and stripped of what XML can't hold`() {
        assertEquals("a &lt;b&gt; &amp; &quot;c&quot; &apos;d&apos;", Xml.text("a <b> & \"c\" 'd'"))
        assertEquals("ab", Xml.text("a\u0000\u0007b"))
        assertEquals("x", Xml.text("x\uD800"))
        assertEquals("😀", Xml.text("😀"))
    }

    private val hostile = "</w:t><script>&amp;\u0001 ]]> \uD83D"

    @Test
    fun `a Word file is a zip of well-formed XML with the book in it`() {
        val p = Binder.create("p", "Title $hostile", Shape.BLANK, 1, ::ids)
        val doc = p.draft.children.first().id
        val book = Books.fromDraft(p, CompileSettings(author = "Me <me@x>", page = "A4"), { if (it == doc) "# Part\nHello **world** $hostile" else "" })
        val files = unzip(Docx.write(book, 1_700_000_000_000))
        val names = files.map { it.first.name }
        assertTrue(names.containsAll(listOf("[Content_Types].xml", "_rels/.rels", "word/document.xml", "word/styles.xml", "docProps/core.xml")))
        files.forEach { (e, text) -> runCatching { parses(text) }.onFailure { throw AssertionError("${e.name}: ${it.message}") } }
        val document = files.first { it.first.name == "word/document.xml" }.second
        assertTrue(document.contains("Hello "))
        assertTrue(document.contains("<w:b/>"))
        assertTrue(document.contains("w:w=\"11906\""))
        assertFalse(document.contains("<script>"))
        assertTrue(files.first { it.first.name == "docProps/core.xml" }.second.contains("Me &lt;me@x&gt;"))
    }

    @Test
    fun `an EPUB starts with its mimetype, stored, and every page is well-formed`() {
        val p = Binder.create("p", "Book $hostile", Shape.NONFICTION, 1, ::ids)
        val book = Books.fromDraft(p, CompileSettings(author = "Me"), { "A line with *slant* $hostile" })
        val files = unzip(Epub.write(book, "p", 1_700_000_000_000))
        val first = files.first()
        assertEquals("mimetype", first.first.name)
        assertEquals(ZipEntry.STORED, first.first.method)
        assertEquals("application/epub+zip", first.second)
        val names = files.map { it.first.name }
        assertTrue(names.containsAll(listOf("META-INF/container.xml", "OEBPS/content.opf", "OEBPS/nav.xhtml", "OEBPS/title.xhtml")))
        // Two top-level folders: two chapters.
        assertEquals(2, names.count { it.matches(Regex("OEBPS/c\\d+\\.xhtml")) })
        files.drop(1).filter { it.first.name.endsWith("ml") || it.first.name.endsWith(".opf") }.forEach { (e, text) ->
            runCatching { parses(text) }.onFailure { throw AssertionError("${e.name}: ${it.message}") }
        }
        assertTrue(files.first { it.first.name == "OEBPS/c1.xhtml" }.second.contains("<em>slant</em>"))
        assertFalse(files.any { it.second.contains("<script>") })
    }

    @Test
    fun `compile settings are kept in the project file, and an older file reads without them`() {
        var p = Binder.create("p", "T", Shape.BLANK, 1, ::ids)
        p = Binder.setCompile(p, CompileSettings(author = "Me", page = "LETTER", font = "sans", titlePage = false), 2)
        val back = Binder.decode(Binder.encode(p))!!
        assertEquals(p.compile, back.compile)
        val old = Binder.encode(p).replace(Regex(",\"compile\":\\{[^}]*\\}"), "")
        assertEquals(CompileSettings(), Binder.decode(old)!!.compile)
    }
}
