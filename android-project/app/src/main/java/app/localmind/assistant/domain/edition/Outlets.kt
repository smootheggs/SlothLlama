package app.localmind.assistant.domain.edition

import kotlinx.serialization.Serializable

/*
 * (2.6) The outlet table: what the Express knows about each outlet, as the paper names it. Where
 * it's from and its language (so a story can say how many countries carried it), and how its
 * stories are read: in full when the page is free (the default; a paywall is never got round), or
 * kept as headlines. A short list of well-known outlets comes built in, with country and language
 * only; anything you say about an outlet is kept over it, and the built-in note is never a rating.
 * What a tap opens and whether an outlet is left out stay where they were (tapPage, muteOutlets),
 * so older settings mean the same.
 */

@Serializable
data class OutletNote(
    val name: String,
    val country: String = "",
    /** A language code ("en", "de", "zh") or a name, as you typed it. */
    val lang: String = "",
    /** [Outlets.FREE]: read in full when the page is free; [Outlets.HEADLINE]: kept as a headline. */
    val read: String = Outlets.FREE,
    val note: String = "",
    /**
     * (2.14) Its leaning as you've set it (Spectrum.LEFT … RIGHT, or Spectrum.NONE for not rated);
     * empty: as the ratings list says.
     */
    val lean: String = ""
)

object Outlets {
    const val FREE = "free"
    const val HEADLINE = "headline"
    const val MAX_TABLE = 300
    /** Headline-only outlets sent with the plan (SlothLobster 1.25 takes 60). */
    private const val MAX_HEADLINE_ONLY = 60

    /** An outlet's name as it's matched: lower case, without accents or extra spaces. */
    fun key(name: String): String = Packs.fold(name).take(60)

    /** A note within bounds; null without a name. */
    fun clean(n: OutletNote): OutletNote? {
        val name = Packs.plain(n.name)
        if (name.isBlank()) return null
        return OutletNote(
            name, Packs.plain(n.country, 40), Packs.plain(n.lang, 20), if (n.read == HEADLINE) HEADLINE else FREE, Packs.plain(n.note, 120),
            n.lean.takeIf { it in Spectrum.LEANS || it == Spectrum.NONE }.orEmpty()
        )
    }

    /** Every outlet the Express knows: yours, then the built-in ones you haven't changed; by name. */
    fun table(setup: EditionSetup): List<OutletNote> {
        val mine = setup.outlets.associateBy { key(it.name) }
        return (mine.values + SEED.filter { key(it.name) !in mine }).sortedBy { key(it.name) }
    }

    /** What's known about [name]: your note, else the built-in one. */
    fun of(setup: EditionSetup, name: String): OutletNote? {
        val k = key(name)
        if (k.isEmpty()) return null
        return setup.outlets.firstOrNull { key(it.name) == k } ?: SEED.firstOrNull { key(it.name) == k }
    }

    fun isBuiltIn(name: String): Boolean = SEED.any { key(it.name) == key(name) }

    /** Outlets whose stories stay headlines, as sent to the Lobster. */
    fun headlineOnly(setup: EditionSetup): List<String> =
        setup.outlets.filter { it.read == HEADLINE }.map { it.name }.distinctBy(::key).take(MAX_HEADLINE_ONLY)

    fun muted(setup: EditionSetup, name: String): Boolean = setup.plan.muteOutlets.any { key(it) == key(name) }

    /** Whether a tap on its story reads the clean copy (when there is one) rather than opening the page. */
    fun tapsClean(setup: EditionSetup, name: String): Boolean = name.trim().lowercase().take(60) !in setup.tapPage

    /**
     * The outlet as you set it: its note (kept only when it says more than the built-in one), what a
     * tap opens, and whether it's left out of every section.
     */
    fun save(setup: EditionSetup, note: OutletNote, tapClean: Boolean, muted: Boolean): EditionSetup {
        val n = clean(note) ?: return setup
        val k = key(n.name)
        val base = SEED.firstOrNull { key(it.name) == k } ?: OutletNote(n.name)
        val says = n.copy(name = base.name) != base
        val outlets = setup.outlets.filterNot { key(it.name) == k } + if (says) listOf(n) else emptyList()
        val mute = setup.plan.muteOutlets.filterNot { key(it) == k } + if (muted) listOf(n.name) else emptyList()
        val next = setup.copy(outlets = outlets.takeLast(MAX_TABLE), plan = setup.plan.copy(muteOutlets = mute.takeLast(60)))
        return Editions.withTap(next, n.name, tapClean)
    }

    /** The outlets in a paper (its stories' and those that also carried them), by name. */
    fun seen(e: EditionOut?): List<String> {
        if (e == null) return emptyList()
        return Editions.news(e).flatMap { listOf(it.outlet) + it.also }
            .map { Packs.plain(it) }.filter { it.isNotBlank() }.distinctBy(::key).sortedBy(::key)
    }

    /** The line under an outlet: "United Kingdom · en · headline only". */
    fun line(n: OutletNote?): String = listOfNotNull(
        n?.country?.takeIf { it.isNotBlank() },
        n?.lang?.takeIf { it.isNotBlank() },
        if (n?.read == HEADLINE) "headline only" else null
    ).joinToString(" · ").ifBlank { "Nothing noted yet" }

    /** Well-known outlets: country and language only. Yours go over these. */
    val SEED: List<OutletNote> = listOf(
        OutletNote("Reuters", "United Kingdom", "en"),
        OutletNote("Associated Press", "United States", "en"),
        OutletNote("AP News", "United States", "en"),
        OutletNote("AFP", "France", "en"),
        OutletNote("BBC", "United Kingdom", "en"),
        OutletNote("BBC News", "United Kingdom", "en"),
        OutletNote("BBC Mundo", "United Kingdom", "es"),
        OutletNote("The Guardian", "United Kingdom", "en"),
        OutletNote("Financial Times", "United Kingdom", "en"),
        OutletNote("The Economist", "United Kingdom", "en"),
        OutletNote("The Times", "United Kingdom", "en"),
        OutletNote("The Telegraph", "United Kingdom", "en"),
        OutletNote("Sky News", "United Kingdom", "en"),
        OutletNote("The Independent", "United Kingdom", "en"),
        OutletNote("The New York Times", "United States", "en"),
        OutletNote("The Washington Post", "United States", "en"),
        OutletNote("The Wall Street Journal", "United States", "en"),
        OutletNote("Bloomberg", "United States", "en"),
        OutletNote("CNBC", "United States", "en"),
        OutletNote("CNN", "United States", "en"),
        OutletNote("NPR", "United States", "en"),
        OutletNote("Fox News", "United States", "en"),
        OutletNote("Politico", "United States", "en"),
        OutletNote("Axios", "United States", "en"),
        OutletNote("The Hill", "United States", "en"),
        OutletNote("ABC News", "United States", "en"),
        OutletNote("CBS News", "United States", "en"),
        OutletNote("NBC News", "United States", "en"),
        OutletNote("MarketWatch", "United States", "en"),
        OutletNote("Barron's", "United States", "en"),
        OutletNote("TechCrunch", "United States", "en"),
        OutletNote("The Verge", "United States", "en"),
        OutletNote("Ars Technica", "United States", "en"),
        OutletNote("CoinDesk", "United States", "en"),
        OutletNote("Al Jazeera", "Qatar", "en"),
        OutletNote("Al Jazeera English", "Qatar", "en"),
        OutletNote("Deutsche Welle", "Germany", "en"),
        OutletNote("DW", "Germany", "en"),
        OutletNote("tagesschau.de", "Germany", "de"),
        OutletNote("Der Spiegel", "Germany", "de"),
        OutletNote("DER SPIEGEL", "Germany", "de"),
        OutletNote("Handelsblatt", "Germany", "de"),
        OutletNote("Süddeutsche Zeitung", "Germany", "de"),
        OutletNote("Frankfurter Allgemeine", "Germany", "de"),
        OutletNote("ZEIT ONLINE", "Germany", "de"),
        OutletNote("France 24", "France", "en"),
        OutletNote("Le Monde", "France", "fr"),
        OutletNote("Le Figaro", "France", "fr"),
        OutletNote("Libération", "France", "fr"),
        OutletNote("RFI", "France", "fr"),
        OutletNote("El País", "Spain", "es"),
        OutletNote("El Mundo", "Spain", "es"),
        OutletNote("ANSA", "Italy", "it"),
        OutletNote("Corriere della Sera", "Italy", "it"),
        OutletNote("Nikkei Asia", "Japan", "en"),
        OutletNote("NHK", "Japan", "ja"),
        OutletNote("The Japan Times", "Japan", "en"),
        OutletNote("Kyodo News", "Japan", "en"),
        OutletNote("South China Morning Post", "Hong Kong", "en"),
        OutletNote("Hong Kong Free Press", "Hong Kong", "en"),
        OutletNote("HKFP", "Hong Kong", "en"),
        OutletNote("RTHK", "Hong Kong", "en"),
        OutletNote("The Standard", "Hong Kong", "en"),
        OutletNote("Caixin Global", "China", "en"),
        OutletNote("Xinhua", "China", "en"),
        OutletNote("Global Times", "China", "en"),
        OutletNote("Yonhap", "South Korea", "en"),
        OutletNote("The Straits Times", "Singapore", "en"),
        OutletNote("CNA", "Singapore", "en"),
        OutletNote("The Sydney Morning Herald", "Australia", "en"),
        OutletNote("The Times of India", "India", "en"),
        OutletNote("The Hindu", "India", "en"),
        OutletNote("Kitco", "Canada", "en"),
        OutletNote("The Globe and Mail", "Canada", "en")
    )
}
