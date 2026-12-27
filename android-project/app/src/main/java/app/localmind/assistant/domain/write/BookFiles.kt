package app.localmind.assistant.domain.write

import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * (2.78) A book as a Word file (.docx, Office Open XML) and as an EPUB 3: both zip files of XML
 * the app writes itself, every piece of text escaped ([Xml.text]). Headings, quotes, lists,
 * bold, italic and code carry over; a page break is a page break in Word and a new chapter in
 * the EPUB. Nothing is fetched and nothing outside the book goes in.
 */
object Docx {
    const val MIME = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"

    /** Page size and margins in twentieths of a point. */
    private fun page(p: String): Triple<Int, Int, Int> = when (p) {
        "A4" -> Triple(11906, 16838, 1417)
        "LETTER" -> Triple(12240, 15840, 1440)
        else -> Triple(8391, 11906, 1020)
    }

    fun write(book: Book, now: Long): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            z.put("[Content_Types].xml", CONTENT_TYPES)
            z.put("_rels/.rels", RELS)
            z.put("word/_rels/document.xml.rels", DOC_RELS)
            z.put("word/styles.xml", styles(book.serif, book.face))
            z.put("word/document.xml", document(book))
            z.put("docProps/core.xml", core(book, now))
        }
        return out.toByteArray()
    }

    private fun ZipOutputStream.put(name: String, text: String) {
        putNextEntry(ZipEntry(name))
        write(text.toByteArray(Charsets.UTF_8))
        closeEntry()
    }

    private fun runs(runs: List<Run>): String = buildString {
        for (r in runs) {
            append("<w:r>")
            if (r.bold || r.italic || r.code) {
                append("<w:rPr>")
                if (r.code) append("<w:rFonts w:ascii=\"Consolas\" w:hAnsi=\"Consolas\"/>")
                if (r.bold) append("<w:b/>")
                if (r.italic) append("<w:i/>")
                append("</w:rPr>")
            }
            append("<w:t xml:space=\"preserve\">").append(Xml.text(r.text)).append("</w:t></w:r>")
        }
    }

    private fun para(style: String?, runs: List<Run>, extra: String = ""): String =
        "<w:p>" + (if (style != null || extra.isNotEmpty()) "<w:pPr>" + (style?.let { "<w:pStyle w:val=\"$it\"/>" } ?: "") + extra + "</w:pPr>" else "") + runs(runs) + "</w:p>"

    private fun document(book: Book): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
        append("<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>")
        if (book.titlePage) {
            append(para("Title", listOf(Run(book.title))))
            if (book.author.isNotBlank()) append(para("Subtitle", listOf(Run(book.author))))
            if (book.blocks.isNotEmpty()) append(PAGE_BREAK)
        }
        for (b in book.blocks) when (b) {
            is Block.Heading -> append(para("Heading${b.level.coerceIn(1, 6)}", b.runs))
            is Block.Para -> append(para(null, b.runs))
            is Block.Quote -> append(para("Quote", b.runs))
            is Block.Item -> append(para(null, listOf(Run(b.mark + "\t")) + b.runs, "<w:ind w:left=\"${360 + b.depth * 360}\" w:hanging=\"360\"/>"))
            Block.Separator -> append(para(null, listOf(Run("✻")), "<w:jc w:val=\"center\"/>"))
            Block.PageBreak -> append(PAGE_BREAK)
        }
        val (w, h, m) = page(book.page)
        append("<w:sectPr><w:pgSz w:w=\"$w\" w:h=\"$h\"/><w:pgMar w:top=\"$m\" w:right=\"$m\" w:bottom=\"$m\" w:left=\"$m\" w:header=\"708\" w:footer=\"708\" w:gutter=\"0\"/></w:sectPr>")
        append("</w:body></w:document>")
    }

    private const val PAGE_BREAK = "<w:p><w:r><w:br w:type=\"page\"/></w:r></w:p>"

    private fun styles(serif: Boolean, face: WriteFont?): String {
        // (2.80) Write's font by name: Word shows it where it's installed, else its own stand-in.
        val font = Xml.text(face?.family ?: if (serif) "Georgia" else "Calibri")
        fun heading(n: Int, size: Int) =
            "<w:style w:type=\"paragraph\" w:styleId=\"Heading$n\"><w:name w:val=\"heading $n\"/><w:basedOn w:val=\"Normal\"/><w:next w:val=\"Normal\"/>" +
                "<w:pPr><w:keepNext/><w:spacing w:before=\"360\" w:after=\"120\"/><w:outlineLvl w:val=\"${n - 1}\"/></w:pPr><w:rPr><w:b/><w:sz w:val=\"$size\"/></w:rPr></w:style>"
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<w:styles xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\">" +
            "<w:docDefaults><w:rPrDefault><w:rPr><w:rFonts w:ascii=\"$font\" w:hAnsi=\"$font\" w:eastAsia=\"$font\" w:cs=\"$font\"/><w:sz w:val=\"23\"/></w:rPr></w:rPrDefault>" +
            "<w:pPrDefault><w:pPr><w:spacing w:after=\"160\" w:line=\"300\" w:lineRule=\"auto\"/></w:pPr></w:pPrDefault></w:docDefaults>" +
            "<w:style w:type=\"paragraph\" w:default=\"1\" w:styleId=\"Normal\"><w:name w:val=\"Normal\"/></w:style>" +
            "<w:style w:type=\"paragraph\" w:styleId=\"Title\"><w:name w:val=\"Title\"/><w:basedOn w:val=\"Normal\"/><w:pPr><w:spacing w:before=\"2400\" w:after=\"240\"/><w:jc w:val=\"center\"/></w:pPr><w:rPr><w:sz w:val=\"52\"/></w:rPr></w:style>" +
            "<w:style w:type=\"paragraph\" w:styleId=\"Subtitle\"><w:name w:val=\"Subtitle\"/><w:basedOn w:val=\"Normal\"/><w:pPr><w:jc w:val=\"center\"/></w:pPr><w:rPr><w:i/><w:sz w:val=\"28\"/></w:rPr></w:style>" +
            heading(1, 36) + heading(2, 30) + heading(3, 26) + heading(4, 24) + heading(5, 23) + heading(6, 23) +
            "<w:style w:type=\"paragraph\" w:styleId=\"Quote\"><w:name w:val=\"Quote\"/><w:basedOn w:val=\"Normal\"/><w:pPr><w:ind w:left=\"720\" w:right=\"720\"/></w:pPr><w:rPr><w:i/></w:rPr></w:style>" +
            "</w:styles>"
    }

    private fun core(book: Book, now: Long): String {
        val time = DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(now).truncatedTo(java.time.temporal.ChronoUnit.SECONDS))
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<cp:coreProperties xmlns:cp=\"http://schemas.openxmlformats.org/package/2006/metadata/core-properties\" xmlns:dc=\"http://purl.org/dc/elements/1.1/\" " +
            "xmlns:dcterms=\"http://purl.org/dc/terms/\" xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\">" +
            "<dc:title>${Xml.text(book.title)}</dc:title>" + (if (book.author.isNotBlank()) "<dc:creator>${Xml.text(book.author)}</dc:creator>" else "") +
            "<dcterms:created xsi:type=\"dcterms:W3CDTF\">$time</dcterms:created><dcterms:modified xsi:type=\"dcterms:W3CDTF\">$time</dcterms:modified>" +
            "</cp:coreProperties>"
    }

    private const val CONTENT_TYPES = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
        "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
        "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
        "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
        "<Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/>" +
        "<Override PartName=\"/word/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml\"/>" +
        "<Override PartName=\"/docProps/core.xml\" ContentType=\"application/vnd.openxmlformats-package.core-properties+xml\"/>" +
        "</Types>"

    private const val RELS = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
        "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
        "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/>" +
        "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/package/2006/relationships/metadata/core-properties\" Target=\"docProps/core.xml\"/>" +
        "</Relationships>"

    private const val DOC_RELS = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
        "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
        "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>" +
        "</Relationships>"
}

object Epub {
    const val MIME = "application/epub+zip"

    /** A chapter: its blocks, and its first heading's words (for the contents). */
    private class Chapter(val blocks: List<Block>, val title: String)

    fun write(book: Book, id: String, now: Long, language: String = "en"): ByteArray {
        val chapters = chapters(book)
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            // The mimetype first, stored as it is: how a reader knows what the file is.
            val mime = MIME.toByteArray(Charsets.US_ASCII)
            z.putNextEntry(ZipEntry("mimetype").apply {
                method = ZipEntry.STORED
                size = mime.size.toLong()
                compressedSize = mime.size.toLong()
                crc = CRC32().apply { update(mime) }.value
            })
            z.write(mime)
            z.closeEntry()
            z.put("META-INF/container.xml", CONTAINER)
            z.put("OEBPS/style.css", css(book.serif, book.face))
            z.put("OEBPS/content.opf", opf(book, id, now, language, chapters.size))
            z.put("OEBPS/nav.xhtml", nav(book, chapters, language))
            if (book.titlePage) z.put("OEBPS/title.xhtml", page(book.title, language, titleBody(book)))
            chapters.forEachIndexed { i, c -> z.put("OEBPS/c${i + 1}.xhtml", page(c.title.ifEmpty { book.title }, language, body(c.blocks))) }
        }
        return out.toByteArray()
    }

    private fun ZipOutputStream.put(name: String, text: String) {
        putNextEntry(ZipEntry(name))
        write(text.toByteArray(Charsets.UTF_8))
        closeEntry()
    }

    private fun chapters(book: Book): List<Chapter> {
        val parts = ArrayList<MutableList<Block>>()
        var cur = ArrayList<Block>()
        for (b in book.blocks) {
            if (b == Block.PageBreak) {
                if (cur.isNotEmpty()) parts += cur
                cur = ArrayList()
            } else cur += b
        }
        if (cur.isNotEmpty() || parts.isEmpty()) parts += cur
        return parts.map { blocks ->
            val first = blocks.firstOrNull { it is Block.Heading } as? Block.Heading
            Chapter(blocks, first?.runs?.joinToString("") { it.text }.orEmpty())
        }
    }

    private fun inline(runs: List<Run>): String = buildString {
        for (r in runs) {
            var t = Xml.text(r.text)
            if (r.code) t = "<code>$t</code>"
            if (r.italic) t = "<em>$t</em>"
            if (r.bold) t = "<strong>$t</strong>"
            append(t)
        }
    }

    private fun body(blocks: List<Block>): String = buildString {
        for (b in blocks) when (b) {
            is Block.Heading -> append("<h${b.level}>").append(inline(b.runs)).append("</h${b.level}>\n")
            is Block.Para -> append("<p>").append(inline(b.runs)).append("</p>\n")
            is Block.Quote -> append("<blockquote><p>").append(inline(b.runs)).append("</p></blockquote>\n")
            is Block.Item -> append("<p class=\"item d${b.depth}\"><span class=\"mark\">").append(Xml.text(b.mark)).append("</span> ").append(inline(b.runs)).append("</p>\n")
            Block.Separator -> append("<p class=\"sep\">✻</p>\n")
            Block.PageBreak -> Unit
        }
    }

    private fun titleBody(book: Book) = "<section class=\"title\"><h1 class=\"book\">${Xml.text(book.title)}</h1>" +
        (if (book.author.isNotBlank()) "<p class=\"by\">${Xml.text(book.author)}</p>" else "") + "</section>"

    private fun page(title: String, language: String, body: String) =
        "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<!DOCTYPE html>\n" +
            "<html xmlns=\"http://www.w3.org/1999/xhtml\" xmlns:epub=\"http://www.idpf.org/2007/ops\" xml:lang=\"${Xml.text(language)}\" lang=\"${Xml.text(language)}\">" +
            "<head><meta charset=\"utf-8\"/><title>${Xml.text(title)}</title><link rel=\"stylesheet\" type=\"text/css\" href=\"style.css\"/></head><body>\n$body</body></html>\n"

    private fun nav(book: Book, chapters: List<Chapter>, language: String): String {
        val items = buildString {
            if (book.titlePage) append("<li><a href=\"title.xhtml\">${Xml.text(book.title)}</a></li>")
            chapters.forEachIndexed { i, c -> append("<li><a href=\"c${i + 1}.xhtml\">${Xml.text(c.title.ifEmpty { "Part ${i + 1}" })}</a></li>") }
        }
        return page("Contents", language, "<nav epub:type=\"toc\" id=\"toc\"><h1>Contents</h1><ol>$items</ol></nav>")
    }

    private fun opf(book: Book, id: String, now: Long, language: String, count: Int): String {
        val time = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC).format(Instant.ofEpochMilli(now))
        val manifest = buildString {
            append("<item id=\"nav\" href=\"nav.xhtml\" media-type=\"application/xhtml+xml\" properties=\"nav\"/>")
            append("<item id=\"css\" href=\"style.css\" media-type=\"text/css\"/>")
            if (book.titlePage) append("<item id=\"title\" href=\"title.xhtml\" media-type=\"application/xhtml+xml\"/>")
            for (i in 1..count) append("<item id=\"c$i\" href=\"c$i.xhtml\" media-type=\"application/xhtml+xml\"/>")
        }
        val spine = buildString {
            if (book.titlePage) append("<itemref idref=\"title\"/>")
            for (i in 1..count) append("<itemref idref=\"c$i\"/>")
        }
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
            "<package xmlns=\"http://www.idpf.org/2007/opf\" version=\"3.0\" unique-identifier=\"uid\">" +
            "<metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\">" +
            "<dc:identifier id=\"uid\">urn:slothwrite:${Xml.text(id)}</dc:identifier><dc:title>${Xml.text(book.title)}</dc:title>" +
            "<dc:language>${Xml.text(language)}</dc:language>" + (if (book.author.isNotBlank()) "<dc:creator>${Xml.text(book.author)}</dc:creator>" else "") +
            "<meta property=\"dcterms:modified\">$time</meta></metadata>" +
            "<manifest>$manifest</manifest><spine>$spine</spine></package>"
    }

    private fun css(serif: Boolean, face: WriteFont?) = """
        body { font-family: ${face?.let { "\"${it.family}\", ${it.fallback}" } ?: if (serif) "Georgia, serif" else "sans-serif"}; line-height: 1.5; margin: 0 5%; }
        h1, h2, h3, h4, h5, h6 { line-height: 1.2; page-break-after: avoid; }
        blockquote { margin: 1em 2em; font-style: italic; }
        p.item { margin: 0.2em 0 0.2em 1.5em; text-indent: -1.2em; }
        p.d1 { margin-left: 3em; } p.d2 { margin-left: 4.5em; } p.d3 { margin-left: 6em; }
        p.sep { text-align: center; margin: 1.5em 0; }
        code { font-family: monospace; }
        section.title { text-align: center; margin-top: 30%; }
        h1.book { font-size: 2em; } p.by { font-style: italic; }
    """.trimIndent()

    private const val CONTAINER = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
        "<container version=\"1.0\" xmlns=\"urn:oasis:names:tc:opendocument:xmlns:container\">" +
        "<rootfiles><rootfile full-path=\"OEBPS/content.opf\" media-type=\"application/oebps-package+xml\"/></rootfiles></container>"
}
