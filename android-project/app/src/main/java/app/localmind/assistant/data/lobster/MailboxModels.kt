package app.localmind.assistant.data.lobster

import kotlinx.serialization.Serializable

/*
 * The SlothLobster mailbox, version 1 (docs/LOBSTER_MAILBOX.md has the full format).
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
    /** Optional (1.1): the searches to run for a research order. */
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
    /** (2.2, SlothLobster 1.20) A paper from a Papers order: its card, so SlothBooks files it properly. */
    val paper: PaperInfo? = null
)

/** (2.2) What a paper is, from OpenAlex or arXiv, as the Lobster sends it with the PDF. */
@Serializable
data class PaperInfo(
    val title: String,
    val authors: List<String> = emptyList(),
    val year: Int? = null,
    /** The journal, or arXiv's journal reference. */
    val venue: String = "",
    val doi: String = "",
    val arxiv: String = "",
    /** Times cited, from OpenAlex (arXiv doesn't count them). */
    val cites: Int? = null,
    val abstract: String = "",
    /** The paper's own page (doi.org or arXiv's abstract page). */
    val link: String = "",
    /** "OpenAlex" or "arXiv". */
    val index: String = "",
    /** arXiv's subject, such as "econ.GN". */
    val category: String = "",
    /** More catches follow for the same order (its summary ends it). */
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
    /** (1.54.2, from SlothLobster 1.14) Today's edition when it hasn't come out, and why. Shown as plain text, capped. */
    val edition: String? = null,
    /** (Lobster 1.15) A model being downloaded, if any. */
    val fetch: FetchProgress? = null
)

/** How far the Lobster's model download has got (bytes). */
@Serializable
data class FetchProgress(val file: String, val done: Long, val total: Long, val note: String = "")

/** (1.67) model.json in a "model" catch: the files the Lobster brought, as Hugging Face publishes them. */
@Serializable
data class ModelReady(val repo: String, val files: List<ModelReadyFile>)

@Serializable
data class ModelReadyFile(val name: String, val path: String, val size: Long, val sha256: String, val role: String)

/** (2.62) model-update.json in a "model-update" catch: models you brought with a newer file on Hugging Face. */
@Serializable
data class ModelUpdateNotice(val checked: Long = 0, val updates: List<ModelUpdateItem> = emptyList())

/** [kind] "CHANGED" (the same file, uploaded again) or "NEW" (a file the repository didn't have); [yours] the file you have. */
@Serializable
data class ModelUpdateItem(
    val repo: String, val path: String, val kind: String, val size: Long, val sha256: String? = null, val yours: String = "",
    /** (2.64, Lobster 1.42) The commit it's in, its author, date and title, for the card. */
    val commit: String = "", val by: String = "", val at: String = "", val title: String = ""
)

/** model-list.json in a "model-list" catch: a repository's .gguf files to choose from. */
@Serializable
data class ModelListing(val repo: String, val files: List<ModelListedFile>)

@Serializable
data class ModelListedFile(val path: String, val size: Long, val vision: Boolean)

enum class OrderKind(val id: String, val label: String, val hint: String) {
    RESEARCH("research", "Research", "A question to look into, with sources"),
    FETCH("fetch", "Fetch", "A link to bring back for offline reading"),
    WATCH("watch", "Watch", "A page or topic to keep an eye on"),
    BRIEF("brief", "Brief", "A short daily round-up"),
    ASK("ask", "Ask", "Anything else"),
    /** (1.4) Daily prices for SlothDesk; sent from the Desk, not the order box. */
    PRICES("prices", "Prices", "Daily prices for SlothDesk"),
    /** (1.31) Book covers for SlothBooks; sent from SlothBooks, not the order box. Needs SlothLobster 1.7. */
    COVERS("covers", "Covers", "Book covers for SlothBooks"),
    /** (1.32) The edition's settings, as JSON; sent from the edition, not the order box. Needs SlothLobster 1.8. */
    EDITION("edition", "Edition", "The morning edition's settings"),
    /** (1.95) One section of the edition, made now to check it; sent from its settings. Needs SlothLobster 1.17. */
    EDITION_TRY("edition-try", "Try a section", "One section, made now to check it"),
    /** (2.6) A feed link read now and described, from the Express's sources page. Needs SlothLobster 1.25. */
    FEED_TEST("feed-test", "Test a feed", "A feed read now, to see that it works"),
    /** (1.39) Results and fixtures for Sports; sent from Sports, not the order box. Needs SlothLobster 1.9. */
    SPORTS("sports", "Sports", "Results and fixtures for Sports"),
    /** (1.42) The crowd's prices for World (Polymarket, Kalshi; read only); sent from World, not the order box. Needs SlothLobster 1.10. */
    WORLD("world", "World", "The crowd's prices for World"),
    /** (2.67) US Treasury yields and CFTC positioning for SlothDesk › Markets; sent from SlothDesk. Needs SlothLobster 1.44. */
    MARKETS("markets", "Markets", "Yields and positioning for SlothDesk"),
    /** (1.67) A GGUF model from Hugging Face: "owner/repo file.gguf [mmproj.gguf]"; Lobster 1.15 or later. */
    MODEL("model", "Model", "A GGUF model from Hugging Face"),
    /** (2.2) Free papers from OpenAlex and arXiv: a topic, a DOI or an arXiv link; SlothLobster 1.20 or later. */
    PAPERS("papers", "Papers", "Free research papers, from OpenAlex and arXiv");

    companion object {
        fun of(id: String) = entries.firstOrNull { it.id == id } ?: ASK

        /** The kinds you can pick in the Lobster page's order box (Ask now runs as Research, so it isn't offered). */
        val forOrderBox: List<OrderKind> get() = entries.filter { it != PRICES && it != ASK && it != COVERS && it != EDITION && it != EDITION_TRY && it != FEED_TEST && it != SPORTS && it != WORLD && it != MARKETS }
    }
}

/** An order SlothLlama has sent, kept on the tablet to show its progress. */
@Serializable
data class SentOrder(val order: LobsterOrder, val fileName: String)
