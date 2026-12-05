package app.slothlobster

import app.slothlobster.jobs.FoundPaper
import app.slothlobster.jobs.PaperAsk
import app.slothlobster.jobs.PaperIndex
import app.slothlobster.jobs.Papers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLDecoder

class PapersTests {

    // --- reading the order ---

    @Test
    fun aComposedOrderReadsBack() {
        val text = Papers.compose("monetary policy and inflation expectations", PaperIndex.BOTH, 10, 5, 2026)
        assertEquals("monetary policy and inflation expectations · 10 papers · since 2021 · OpenAlex and arXiv", text)
        val ask = Papers.parse(text)
        assertEquals("monetary policy and inflation expectations", ask.topic)
        assertEquals(PaperIndex.BOTH, ask.from)
        assertEquals(10, ask.count)
        assertEquals(2021, ask.sinceYear)
        assertNull(ask.untilYear)
        assertFalse(ask.single)
        // As SlothLlama 2.2 writes them (its PaperOrdersUnitTests hold the same words).
        val one = Papers.parse("Dilemma not Trilemma · 1 paper · OpenAlex")
        assertEquals("Dilemma not Trilemma", one.topic)
        assertEquals(1, one.count)
        assertEquals(PaperIndex.OPENALEX, one.from)
        assertEquals("\"rough volatility\"", Papers.parse("\"rough volatility\" · 5 papers · arXiv").topic)
        assertEquals("10.1257/aer.20131029", Papers.parse("10.1257/aer.20131029 · OpenAlex").doi)
    }

    @Test
    fun typedOrdersWork() {
        val a = Papers.parse("papers on game theory, top 5, 1990-2005, from OpenAlex")
        assertEquals("game theory", a.topic)
        assertEquals(5, a.count)
        assertEquals(1990, a.sinceYear)
        assertEquals(2005, a.untilYear)
        assertEquals(PaperIndex.OPENALEX, a.from)
        val b = Papers.parse("\"rough volatility\" · 5 papers · arXiv · newest first")
        assertEquals("\"rough volatility\"", b.topic)
        assertEquals(PaperIndex.ARXIV, b.from)
        assertTrue(b.newest)
        // Nothing said: ten papers, the Lobster picks the index.
        val c = Papers.parse("financial accelerator")
        assertEquals(PaperIndex.AUTO, c.from)
        assertEquals(Papers.DEFAULT_COUNT, c.count)
        assertEquals("financial accelerator", c.topic)
        // At most twenty.
        assertEquals(Papers.MAX_COUNT, Papers.parse("bonds · 200 papers").count)
        assertEquals(1, Papers.parse("this paper: Dilemma not Trilemma").count)
    }

    @Test
    fun aDoiOrArxivLinkIsOnePaper() {
        val doi = Papers.parse("10.1257/aer.20131029 · OpenAlex")
        assertEquals("10.1257/aer.20131029", doi.doi)
        assertTrue(doi.single)
        assertEquals(1, doi.count)
        assertEquals("", doi.topic)
        assertEquals("10.1111/jofi.12345", Papers.parse("https://doi.org/10.1111/JOFI.12345.").doi)
        assertEquals("2310.01234", Papers.parse("https://arxiv.org/abs/2310.01234v2").arxivId)
        assertEquals("2310.01234", Papers.parse("arxiv.org/pdf/2310.01234v1.pdf").arxivId)
        assertEquals("2310.01234", Papers.parse("arXiv:2310.01234").arxivId)
        assertEquals("2310.01234", Papers.parse("2310.01234").arxivId)
        assertEquals("2310.01234", Papers.parse("2310.01234v3 · arXiv").arxivId)
        // Not inside another link.
        assertNull(Papers.parse("https://example.com/report-2015.12345").arxivId)
        assertEquals("hep-th/9901001", Papers.parse("https://arxiv.org/abs/hep-th/9901001").arxivId)
        // An arXiv DOI is the arXiv paper.
        val ax = Papers.parse("10.48550/arXiv.2310.01234")
        assertEquals("2310.01234", ax.arxivId)
        assertNull(ax.doi)
        // Composing keeps only where to look.
        assertEquals("2310.01234 · arXiv", Papers.compose("2310.01234", PaperIndex.ARXIV, 10, 5, 2026))
    }

    @Test
    fun yearsAreNotArxivNumbers() {
        val a = Papers.parse("central bank independence since 2015")
        assertNull(a.arxivId)
        assertEquals(2015, a.sinceYear)
        assertEquals("central bank independence", a.topic)
    }

    // --- which index ---

    @Test
    fun thePlanFollowsTheKey() {
        val both = Papers.parse("bank runs · OpenAlex and arXiv")
        assertEquals(listOf(PaperIndex.OPENALEX, PaperIndex.ARXIV), Papers.plan(both, hasKey = true).use)
        val noKey = Papers.plan(both, hasKey = false)
        assertEquals(listOf(PaperIndex.ARXIV), noKey.use)
        assertNotNull(noKey.note)
        assertNotNull(Papers.plan(Papers.parse("bank runs · OpenAlex"), hasKey = false).problem)
        assertNotNull(Papers.plan(Papers.parse("10.1257/aer.20131029"), hasKey = false).problem)
        assertEquals(listOf(PaperIndex.ARXIV), Papers.plan(Papers.parse("2310.01234 · OpenAlex"), hasKey = true).use)
        assertEquals(listOf(PaperIndex.ARXIV), Papers.plan(Papers.parse("bank runs"), hasKey = false).use)
        assertEquals(listOf(PaperIndex.OPENALEX), Papers.plan(Papers.parse("bank runs"), hasKey = true).use)
        assertNotNull(Papers.plan(Papers.parse("· 10 papers ·"), hasKey = true).problem)
    }

    @Test
    fun theDescriptionSaysWhatItWillDo() {
        val d = Papers.describe(Papers.parse("monetary policy · 10 papers · since 2021 · OpenAlex and arXiv"), hasKey = true)
        assertEquals(
            "Will bring 10 free papers with these words in the title or abstract, since 2021: the most cited from OpenAlex, then the most relevant from arXiv.",
            d
        )
        assertTrue(Papers.describe(Papers.parse("2310.01234"), null).startsWith("An arXiv paper"))
        assertTrue(Papers.describe(Papers.parse("Dilemma not Trilemma · 1 paper · arXiv"), null).contains("best matches"))
    }

    // --- OpenAlex ---

    @Test
    fun theOpenAlexSearchAsksForFreeCopiesMostCitedFirst() {
        val url = URLDecoder.decode(Papers.openAlexUrl(Papers.parse("monetary policy · since 2021 · 1990-2000"), 30), "UTF-8")
        assertTrue(url, url.startsWith("https://api.openalex.org/works?search.title_and_abstract=monetary policy&"))
        assertTrue(url, "filter=is_oa:true,from_publication_date:1990-01-01,to_publication_date:2000-12-31" in url)
        assertTrue(url, "sort=cited_by_count:desc" in url)
        assertTrue(url, "per_page=30" in url)
        assertFalse("no key in the address", "api_key" in url)
        val one = URLDecoder.decode(Papers.openAlexUrl(Papers.parse("10.1257/aer.20131029"), 5), "UTF-8")
        assertTrue(one, "filter=doi:10.1257/aer.20131029" in one)
        assertFalse(one, "sort=" in one)
    }

    @Test
    fun openAlexWorksBecomePapers() {
        val body = """
        {"meta":{"count":2},"results":[
         {"id":"https://openalex.org/W2741809807","doi":"https://doi.org/10.1257/AER.20160042",
          "display_name":"Monetary Policy According to <i>HANK</i>","publication_year":2018,"cited_by_count":2310,
          "authorships":[{"author":{"display_name":"Greg Kaplan"}},{"author":{"display_name":"Benjamin Moll"}},{"author":{"display_name":"Giovanni L. Violante"}}],
          "best_oa_location":{"is_oa":true,"pdf_url":"https://example.org/hank.pdf","landing_page_url":"https://example.org/hank"},
          "locations":[{"is_oa":true,"pdf_url":"https://arxiv.org/pdf/1602.00001","landing_page_url":"https://arxiv.org/abs/1602.00001"},
                       {"is_oa":false,"pdf_url":"https://paywall.example.com/x.pdf"},
                       {"is_oa":true,"pdf_url":"ftp://old.example.org/x.pdf"}],
          "primary_location":{"source":{"display_name":"American Economic Review"}},
          "abstract_inverted_index":{"We":[0],"revisit":[1],"the":[2,5],"transmission":[3],"of":[4],"model.":[6]}},
         {"id":"https://openalex.org/W1","display_name":"","publication_year":2000}
        ]}
        """.trimIndent()
        val papers = Papers.parseOpenAlex(body)
        assertEquals(1, papers.size)
        val p = papers[0]
        assertEquals("Monetary Policy According to HANK", p.title)
        assertEquals(listOf("Greg Kaplan", "Benjamin Moll", "Giovanni L. Violante"), p.authors)
        assertEquals(2018, p.year)
        assertEquals(2310, p.cites)
        assertEquals("10.1257/aer.20160042", p.doi)
        assertEquals("1602.00001", p.arxivId)
        assertEquals("W2741809807", p.openAlexId)
        assertEquals("American Economic Review", p.venue)
        assertEquals("We revisit the transmission of the model.", p.abstract)
        // Only open copies' PDFs, best first; nothing that isn't a web link.
        assertEquals(listOf("https://example.org/hank.pdf", "https://arxiv.org/pdf/1602.00001"), p.pdfLinks)
        assertEquals("https://doi.org/10.1257/AER.20160042", p.landing)
        assertEquals("OpenAlex", p.index)
    }

    // --- arXiv ---

    @Test
    fun theArxivQueryKeepsPhrasesAndYears() {
        val url = Papers.arxivUrl(Papers.parse("\"rough volatility\" models of the market · since 2020 · newest first · arXiv"), 15)
        val q = URLDecoder.decode(url, "UTF-8")
        assertTrue(q, q.startsWith("https://export.arxiv.org/api/query?search_query=all:\"rough volatility\" AND all:models AND all:market AND submittedDate:[202001010000 TO 299912312359]"))
        assertTrue(q, "max_results=15" in q)
        assertTrue(q, "sortBy=submittedDate" in q)
        assertEquals("https://export.arxiv.org/api/query?id_list=2310.01234&max_results=1", Papers.arxivUrl(Papers.parse("2310.01234"), 10))
        assertEquals(listOf("all:bank", "all:runs"), Papers.arxivTerms("bank runs AND the"))
    }

    @Test
    fun arxivEntriesBecomePapers() {
        val xml = """<?xml version="1.0" encoding="UTF-8"?>
        <feed xmlns="http://www.w3.org/2005/Atom" xmlns:arxiv="http://arxiv.org/schemas/atom">
          <entry>
            <id>http://arxiv.org/abs/2310.01234v2</id>
            <published>2023-10-02T17:00:00Z</published>
            <title>Forward Guidance with
              Unanchored Expectations</title>
            <summary>  We study forward guidance
              when expectations drift. </summary>
            <author><name>Ana Lopez</name></author>
            <author><name>Wei Chen</name></author>
            <arxiv:doi>10.1000/XYZ.1</arxiv:doi>
            <arxiv:journal_ref>J. Monetary Econ. 140 (2024)</arxiv:journal_ref>
            <link href="http://arxiv.org/abs/2310.01234v2" rel="alternate" type="text/html"/>
            <link title="pdf" href="http://arxiv.org/pdf/2310.01234v2" rel="related" type="application/pdf"/>
            <arxiv:primary_category term="econ.GN" scheme="http://arxiv.org/schemas/atom"/>
          </entry>
        </feed>"""
        val papers = Papers.parseArxiv(xml)
        assertEquals(1, papers.size)
        val p = papers[0]
        assertEquals("Forward Guidance with Unanchored Expectations", p.title)
        assertEquals("2310.01234", p.arxivId)
        assertEquals(2023, p.year)
        assertEquals(listOf("Ana Lopez", "Wei Chen"), p.authors)
        assertEquals("We study forward guidance when expectations drift.", p.abstract)
        assertEquals("10.1000/xyz.1", p.doi)
        assertEquals("J. Monetary Econ. 140 (2024)", p.venue)
        assertEquals(listOf("https://arxiv.org/pdf/2310.01234v2"), p.pdfLinks)
        assertEquals("https://arxiv.org/abs/2310.01234", p.landing)
        assertEquals("econ.GN", p.category)
    }

    @Test(expected = IllegalArgumentException::class)
    fun anArxivErrorIsThrown() {
        Papers.parseArxiv(
            """<feed xmlns="http://www.w3.org/2005/Atom"><entry><id>http://arxiv.org/api/errors#incorrect_id_format</id>
            <title>Error</title><summary>incorrect id format for 1234</summary></entry></feed>"""
        )
    }

    // --- putting them together ---

    @Test
    fun mergingTakesTurnsWithoutDoubles() {
        val a1 = FoundPaper("Alpha Paper on Banking", doi = "10.1/a", index = "OpenAlex")
        val a2 = FoundPaper("Beta Paper on Banking", arxivId = "2301.00002", index = "OpenAlex")
        val b1 = FoundPaper("Gamma Preprint on Banking", arxivId = "2301.00003", index = "arXiv")
        val b2 = FoundPaper("Beta paper on banking!", arxivId = "2301.00002", index = "arXiv")
        val b3 = FoundPaper("Delta Preprint on Banking", arxivId = "2301.00004", index = "arXiv")
        val merged = Papers.merge(listOf(listOf(a1, a2), listOf(b1, b2, b3)))
        assertEquals(listOf(a1, b1, a2, b3), merged)
    }

    @Test
    fun onlyRealPdfsAreKept() {
        assertTrue(Papers.isPdf("%PDF-1.7\n...".toByteArray()))
        assertTrue(Papers.isPdf("\n  %PDF-1.4".toByteArray()))
        assertFalse(Papers.isPdf("<!DOCTYPE html><html>".toByteArray()))
        assertFalse(Papers.isPdf("%PD".toByteArray()))
        assertFalse(Papers.isPdf(ByteArray(0)))
    }

    @Test
    fun namesAreSafe() {
        val p = FoundPaper("Monetary Policy: According to HANK?/../", authors = listOf("Greg Kaplan", "Benjamin Moll"), year = 2018, index = "OpenAlex")
        assertEquals("2018 - Kaplan et al - Monetary Policy According to HANK.pdf", Papers.fileName(p))
        assertEquals("n.d. - Exito economico.pdf", Papers.fileName(FoundPaper("Éxito económico", index = "arXiv")))
        assertEquals("Kaplan, Moll and Violante", Papers.authorLine(listOf("Kaplan", "Moll", "Violante")))
        assertEquals("Coibion et al.", Papers.authorLine(listOf("Coibion", "Gorodnichenko", "Kumar", "Pedemonte")))
    }

    @Test
    fun theSummarySaysWhatCameAndWhatDidnt() {
        val ask = PaperAsk(topic = "bank runs")
        val got = FoundPaper("Bank Runs and Liquidity", year = 1983, cites = 9000, index = "OpenAlex")
        val miss = FoundPaper("Runs on Money Funds", year = 2015, landing = "https://doi.org/10.1/x", abstract = "Money funds run.", index = "OpenAlex")
        val s = Papers.summary(ask, listOf(got), listOf(miss to "only on the publisher's site"), skipped = 2, note = null)
        assertTrue(s, s.startsWith("1 paper went to Papers in SlothBooks. 1 had no free copy. 2 you already had were skipped."))
        assertTrue(s, "**Runs on Money Funds** (OpenAlex · 2015): only on the publisher's site. https://doi.org/10.1/x" in s)
        assertTrue(s, "Money funds run." in s)
    }

    @Test
    fun openAlexTroubleSaysWhatToDo() {
        assertTrue(Papers.openAlexTrouble("The site answered 401").contains("Settings → Papers"))
        assertTrue(Papers.openAlexTrouble("The site answered 429").contains("allowance"))
    }
}
