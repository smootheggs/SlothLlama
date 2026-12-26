package app.localmind.assistant.domain.models

/**
 * (1.67) The checks on a model order before it goes to the Lobster, and on the names it brings
 * back. The Lobster checks again on its side; both keep to a Hugging Face repository and plain
 * .gguf paths, so neither can be steered to another site or outside the mailbox's models folder.
 */
object ModelOrder {
    private val REPO = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,95}/[A-Za-z0-9][A-Za-z0-9._-]{0,95}$")
    private val GGUF_PATH = Regex("^[A-Za-z0-9._-]{1,160}(/[A-Za-z0-9._-]{1,160}){0,3}\\.gguf$", RegexOption.IGNORE_CASE)
    private val GGUF_NAME = Regex("^[A-Za-z0-9._-]{1,160}\\.gguf$", RegexOption.IGNORE_CASE)
    private val SHA256 = Regex("^[0-9a-f]{64}$")
    /** One part of a split model (-00001-of-00003.gguf) isn't a model on its own, so it isn't ordered. */
    private val SPLIT = Regex("-\\d{5}-of-\\d{5}\\.gguf$", RegexOption.IGNORE_CASE)

    /** "owner/name" from what was typed (a pasted huggingface.co link included), or null. */
    fun repo(typed: String): String? {
        val r = typed.trim().removePrefix("https://").removePrefix("huggingface.co/").substringBefore("/tree/").substringBefore("/blob/").trim('/')
        return r.takeIf { REPO.matches(it) && ".." !in it }
    }

    /** A file path inside the repository: empty is fine (it asks for the list). */
    fun path(typed: String): String? {
        val p = typed.trim()
        return p.takeIf { it.isEmpty() || (GGUF_PATH.matches(it) && !SPLIT.containsMatchIn(it) && it.split('/').none { part -> part == "." || part == ".." }) }
    }

    /** The order's text, "repo file vision", or null when any part doesn't pass. */
    fun text(repo: String, file: String, vision: String): String? {
        val r = repo(repo) ?: return null
        val f = path(file) ?: return null
        val v = path(vision) ?: return null
        if (f.isEmpty() && v.isNotEmpty()) return null
        return listOf(r, f, v).filter { it.isNotEmpty() }.joinToString(" ")
    }

    private val COMMIT = Regex("^[0-9a-f]{40}$")

    /**
     * (2.64) An order for one file at one commit (Lobster 1.42 reads "revision"): JSON, so nothing
     * in it is read as anything else. Null when any part doesn't pass, or there's no commit.
     */
    fun pinnedText(repo: String, file: String, commit: String): String? {
        val r = repo(repo) ?: return null
        val f = path(file)?.takeIf { it.isNotEmpty() } ?: return null
        if (!COMMIT.matches(commit)) return null
        return "{\"repo\":\"$r\",\"file\":\"$f\",\"revision\":\"$commit\"}"
    }

    /** A file name in the mailbox's models folder: one plain .gguf name, nothing more. */
    fun safeName(name: String): Boolean = GGUF_NAME.matches(name) && ".." !in name

    fun isSha256(s: String): Boolean = SHA256.matches(s)

    /** (2.8) The embedding model behind search by meaning and the Express's grouping, as the Lobster fetches it. */
    const val EMBED_REPO = "ggml-org/embeddinggemma-300M-GGUF"
    const val EMBED_FILE = "embeddinggemma-300M-Q8_0.gguf"

    /** (2.8) Whether a model file is an embedding model (it goes to search by meaning, not the chat models). */
    fun isEmbedding(name: String): Boolean = name.contains("embed", ignoreCase = true)
}
