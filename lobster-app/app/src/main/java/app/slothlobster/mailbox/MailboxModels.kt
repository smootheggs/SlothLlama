package app.slothlobster.mailbox

import kotlinx.serialization.Serializable

/*
 * The SlothLobster mailbox, version 1 (android-project/docs/LOBSTER_MAILBOX.md has the full
 * format). The same JSON bodies as SlothLlama's data/lobster/MailboxModels.kt: keep them in step.
 * Every file is AES-256-GCM encrypted with the key both apps share; these are the JSON bodies.
 */

/** A job SlothLlama gives the Lobster. */
@Serializable
data class LobsterOrder(
    val v: Int = 1,
    val id: String,
    /** research, fetch, watch, brief or ask (see [OrderKind]). */
    val kind: String,
    /** What to do, in the user's words (a question, a link, what to watch). */
    val text: String,
    /** quick, or deep (may run overnight). */
    val depth: String = "quick",
    /** Where the catch should go: library, notes or chat. */
    val deliver: String = "library",
    val createdAt: Long,
    /** Optional (1.1): the searches to run for a research order, planned by SlothLlama. */
    val queries: List<String> = emptyList()
)

@Serializable
data class LobsterSource(val title: String = "", val url: String = "")

/** Something the Lobster brings back. */
@Serializable
data class LobsterCatch(
    val v: Int = 1,
    val id: String,
    /** The order it answers (none for something the Lobster sends on its own, like a brief). */
    val orderId: String? = null,
    /** document, note, message or alert. */
    val kind: String = "document",
    val title: String,
    /** Markdown text: the brief, the article, the message. */
    val text: String = "",
    val sources: List<LobsterSource> = emptyList(),
    val createdAt: Long = 0,
    /** An attached file (a PDF or EPUB it fetched), base64, at most a few MB. */
    val fileName: String? = null,
    val fileBase64: String? = null,
    /** (1.20) For a paper from a Papers order: its catalogue card, so SlothBooks can file it properly. */
    val paper: PaperInfo? = null
)

/** (1.20) What a paper is, from OpenAlex or arXiv: SlothBooks fills the paper's card from it. */
@Serializable
data class PaperInfo(
    val title: String,
    val authors: List<String> = emptyList(),
    val year: Int? = null,
    /** The journal, or arXiv's journal reference ("" for a preprint without one). */
    val venue: String = "",
    /** Lower case, without "https://doi.org/". */
    val doi: String = "",
    /** The arXiv number, without a version ("2310.01234"). */
    val arxiv: String = "",
    /** Times cited, from OpenAlex; null from arXiv, which doesn't count them. */
    val cites: Int? = null,
    val abstract: String = "",
    /** The paper's own page (doi.org or arXiv's abstract page). */
    val link: String = "",
    /** "OpenAlex" or "arXiv". */
    val index: String = "",
    /** arXiv's subject, such as "econ.GN". */
    val category: String = "",
    /** More catches follow for the same order (a summary ends it), so the order isn't done yet. */
    val more: Boolean = false
)

/** The Lobster's heartbeat, rewritten every minute or so while it runs. */
@Serializable
data class LobsterStatus(
    val v: Int = 1,
    /** awake, busy, paused or asleep. */
    val state: String = "awake",
    val at: Long,
    val version: String = "",
    /** What it's doing now ("Researching: …"). */
    val working: String? = null,
    /** Orders waiting in its own queue. */
    val queue: Int = 0,
    /** (1.14) Today's edition when it hasn't come out: "Morning edition is late: … Trying again at 07:45". */
    val edition: String? = null,
    /** (1.15) A model being downloaded for SlothLlama, if any. */
    val fetch: FetchProgress? = null
)

/** (1.15) How far a model download has got. */
@Serializable
data class FetchProgress(val file: String, val done: Long, val total: Long, val note: String = "")

enum class OrderKind(val id: String, val label: String, val hint: String) {
    RESEARCH("research", "Research", "A question to look into, with sources"),
    FETCH("fetch", "Fetch", "A link to bring back for offline reading"),
    WATCH("watch", "Watch", "A page or topic to keep an eye on"),
    BRIEF("brief", "Brief", "A short daily round-up"),
    ASK("ask", "Ask", "Anything else"),
    /** Daily prices for SlothDesk: SlothLlama sends the series it needs; a "prices" catch comes back. */
    PRICES("prices", "Prices", "Daily prices for SlothDesk"),
    /** (1.7) Book covers for SlothBooks: SlothLlama sends titles and authors; "covers" catches come back. */
    COVERS("covers", "Covers", "Book covers for SlothBooks"),
    /** (1.8) The edition's settings from SlothLlama (JSON); an "edition-plan" note or the first edition comes back. */
    EDITION("edition", "Edition", "The morning edition's settings"),
    /** (1.17) One section of the edition to try now (JSON); an "edition-try" catch comes back. */
    EDITION_TRY("edition-try", "Try a section", "One of the edition's sections, made now to check it"),
    /** (1.25) A feed link to read now and describe, from the Express's sources page; a "feed-test" catch comes back. */
    FEED_TEST("feed-test", "Test a feed", "A feed read now, to see that it works"),
    /** (1.9) Results and fixtures for SlothLlama's Sports page; a "sports" catch comes back. */
    SPORTS("sports", "Sports", "Results and fixtures for Sports"),
    /** (1.10) The crowd's prices for SlothLlama's World page (Polymarket, Kalshi; read only); a "world" catch comes back. */
    WORLD("world", "World", "The crowd's prices for World"),
    /** (1.44) US Treasury yields and CFTC positioning for SlothDesk's Markets page; a "markets" catch comes back. */
    MARKETS("markets", "Markets", "Yields and positioning for SlothDesk"),
    /**
     * (1.15) A GGUF model from Hugging Face for SlothLlama: "owner/repo file.gguf [mmproj.gguf]"
     * (or JSON). Downloaded on Wi-Fi into the mailbox's models folder, checked against the
     * SHA-256 Hugging Face publishes; a "model" catch says it's ready.
     */
    MODEL("model", "Model", "A GGUF model from Hugging Face"),
    /**
     * (1.20) Free papers from OpenAlex and/or arXiv: "a topic · 10 papers · since 2021 · OpenAlex
     * and arXiv", a DOI, or an arXiv link. Each paper comes back as its own catch (the PDF and a
     * [PaperInfo]); a summary catch ends the order.
     */
    PAPERS("papers", "Papers", "Free research papers, from OpenAlex and arXiv");

    companion object {
        fun of(id: String) = entries.firstOrNull { it.id == id } ?: ASK
    }
}
