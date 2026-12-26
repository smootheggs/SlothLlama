package app.localmind.assistant

import app.localmind.assistant.domain.edition.BriefSource
import app.localmind.assistant.domain.edition.Briefs
import app.localmind.assistant.domain.edition.EdStory
import app.localmind.assistant.domain.edition.Grouping
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2.12: golden sets for joining stories across languages and for checking a summary's lines. Each
 * case is written down with what it must give; a change to the rules that breaks one shows here.
 * The meaning model can't run in a test, so joining is checked on its other half: the names two
 * headlines share, and what a similarity near the line does with them.
 */
class ExpressGoldenUnitTests {

    /** Two headlines, and whether they share a name that counts. */
    private val names = listOf(
        Triple("ECB holds rates at 2%, Lagarde points to wage data", "EZB lässt Zinsen unverändert – Lagarde verweist auf Löhne", true),
        Triple("Venezuela's opposition calls for a recount", "La oposición de Venezuela pide un recuento", true),
        Triple("Hong Kong budget: Chan raises stamp duty", "香港财政预算案：陈茂波上调印花税", false),
        Triple("Apple unveils a cheaper iPhone", "Apple shares fall as China sales slow", false),
        Triple("Fed holds rates as inflation cools", "Gold rises as the Fed holds", true),
        Triple("Storm Darragh brings floods to Wales", "Wales floods: Storm Darragh leaves thousands without power", true),
        Triple("Nvidia beats forecasts again", "Microsoft beats forecasts on cloud growth", false),
        Triple("Germany's coalition agrees a 2027 budget", "Koalition einigt sich auf Haushalt 2027", true),
        Triple("Monday: markets wait for jobs data", "Monday's jobs data moves markets", false),
    )

    @Test
    fun `the golden set for shared names`() {
        val wrong = names.filter { (a, b, want) -> Grouping.shared(a, b).isNotEmpty() != want }
            .map { (a, b, want) -> "$a | $b: wanted ${if (want) "a name" else "none"}, got ${Grouping.shared(a, b)}" }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    @Test
    fun `near the line a name is needed, well above it meaning alone will do`() {
        val t = Grouping.threshold(Grouping.USUAL)
        fun st(title: String) = EdStory(title, "https://x.example/" + title.hashCode(), "Outlet")
        val ecb = st("ECB holds rates at 2%, Lagarde points to wage data")
        val de = st("EZB lässt Zinsen unverändert – Lagarde verweist auf Löhne")
        val zh = st("欧洲央行维持利率不变")
        val nvidia = st("Nvidia beats forecasts again")
        val msft = st("Microsoft beats forecasts on cloud growth")
        // Near the line: joined by the name they share.
        assertTrue(Grouping.why(t + 0.01f, ecb, de, t)!!.endsWith("lagarde"))
        // Near the line without one: two stories on one topic stay apart.
        assertTrue(Grouping.why(t + 0.01f, nvidia, msft, t) == null)
        // Another script shares no name: it joins on meaning alone, well above the line.
        assertTrue(Grouping.why(t + 0.02f, ecb, zh, t) == null)
        assertTrue(Grouping.why(t + Grouping.MARGIN + 0.01f, ecb, zh, t) != null)
        // Below the line: never.
        assertTrue(Grouping.why(t - 0.01f, ecb, de, t) == null)
    }

    private fun src(n: Int, outlet: String, lang: String, title: String, text: String) =
        BriefSource(n, "k$n", outlet, "", lang, title, text)

    private val reuters = src(
        1, "Reuters", "en", "ECB holds rates at 2%, ties a March cut to wage data",
        "The European Central Bank left its deposit rate at 2.0% on Thursday, its third hold in a row. " +
            "President Christine Lagarde said the bank would look closely at wage figures due in February before deciding on a cut in March."
    )
    private val handelsblatt = src(
        2, "Handelsblatt", "de", "EZB lässt Zinsen unverändert",
        "Die Europäische Zentralbank belässt den Einlagensatz bei 2,0 Prozent. Lagarde verweist auf die Lohndaten im Februar."
    )

    private val metals = src(3, "Kitco", "en", "Gold up, silver down", "Gold rose 2.1% while silver fell 3.4% on Tuesday.")
    private val bank = src(
        4, "Bloomberg", "en", "Central bank holds",
        "The central bank ruled out a 25 basis point cut on Wednesday. " +
            "Opposition lawmakers allege the minister diverted 12 million dollars from the fund."
    )

    // (2.64) Anaphora across sentences, as metals wraps write.
    private val wrap = src(5, "Reuters", "en", "Gold climbs", "Gold climbed in London trading on Friday. It settled at 2,650 dollars, up 1.4%.")
    private val mixed = src(6, "Kitco", "en", "Metals split", "Gold rose 1.2% while silver fell 2.5% on Friday. It then settled at 2,650 dollars.")

    /** A line, the source it cites, and whether the check must keep it. */
    private val lines = listOf(
        Triple("The ECB left its deposit rate at 2.0% on Thursday.", reuters, true),
        Triple("It was the bank's third hold in a row.", reuters, true),
        Triple("Lagarde said wage figures due in February will decide a March cut.", reuters, true),
        Triple("The ECB cut its deposit rate to 1.75% on Thursday.", reuters, false),
        // A number written as a word counts: the source says the third.
        Triple("The bank left rates at 2.0% for a fourth time in a row.", reuters, false),
        Triple("Once again the bank left its deposit rate at 2.0%.", reuters, true),
        Triple("Unemployment in the euro area rose to a record.", reuters, false),
        Triple("Lagarde pointed to wage data due in February.", handelsblatt, true),
        Triple("Schnabel said the bank could raise rates in 2027.", handelsblatt, false),
        // No name to check across languages: dropped rather than taken on trust.
        Triple("The deposit rate stays at 2.0%.", handelsblatt, false),
        Triple("The deposit rate stays at 2.5%.", handelsblatt, false),
        // (2.60) Held to the sentence: a figure beside the wrong name, a dropped denial or hedge, a misquote.
        Triple("Gold fell 3.4% on Tuesday.", metals, false),
        Triple("Silver fell 3.4% on Tuesday.", metals, true),
        Triple("Gold rose 2.1% on Tuesday.", metals, true),
        Triple("The central bank will cut rates by 25 basis points.", bank, false),
        Triple("The central bank ruled out a cut of 25 basis points.", bank, true),
        Triple("The minister diverted 12 million dollars from the fund.", bank, false),
        Triple("Lawmakers allege the minister diverted 12 million dollars.", bank, true),
        Triple("Lagarde said the bank \"would cut in March whatever the data\".", reuters, false),
        Triple("Lagarde said the bank \"would look closely at wage figures\".", reuters, true),
        Triple("Gold settled at 2,650 dollars on Friday, up 1.4%.", wrap, true),
        Triple("Gold settled at 2,700 dollars on Friday.", wrap, false),
        // After a contrast of two metals, "It" could be either: not bound.
        Triple("Gold settled at 2,650 dollars on Friday.", mixed, false),
    )


    @Test
    fun `the golden set for the check`() {
        val wrong = lines.filter { (line, s, want) -> Briefs.supports(line, s) != want }
            .map { (line, s, want) -> "${s.outlet}: \"$line\" wanted ${if (want) "kept" else "dropped"}" }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }
}
