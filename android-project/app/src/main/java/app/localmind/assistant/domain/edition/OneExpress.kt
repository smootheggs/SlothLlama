package app.localmind.assistant.domain.edition

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.MessageDigest

/*
 * One Express on every device (1.96). One device's Lobster prints the paper (the press, chosen in
 * the Express's settings); the papers travel to your other devices in a sealed file of their own,
 * and the settings, what you've read and the desk's notes travel with devices in step, so every
 * device shows the same paper in the same state. These are the plain rules; DeviceSync does the
 * carrying and sealing.
 */

/** A paper as the press sends it: its id, when it was made, and the paper as the Lobster sent it. */
@Serializable
data class PressPaper(val id: String, val made: Long, val text: String)

/** The press's file: its newest papers, newest first. */
@Serializable
data class PressFile(
    val format: String = OneExpress.FORMAT,
    val v: Int = 1,
    val device: String,
    val papers: List<PressPaper> = emptyList()
)

object OneExpress {

    const val FORMAT = "slothexpress-press"
    /** The papers the press sends: at most this many, and within [MAX_PRESS_BYTES]. */
    const val MAX_PAPERS = 4
    const val MAX_PRESS_BYTES = 12 * 1024 * 1024
    /** One paper (pictures included) may be at most this big to travel. */
    const val MAX_PAPER_CHARS = 6 * 1024 * 1024

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }

    /** True when another device prints the paper, so this device's Lobster should stay quiet. */
    fun quiet(setup: EditionSetup, me: String): Boolean = setup.press.isNotBlank() && setup.press != me

    /** True when this device prints the paper for the others. */
    fun pressing(setup: EditionSetup, me: String): Boolean = setup.press.isNotBlank() && setup.press == me

    /**
     * The settings as they travel: everything but what belongs to this device alone (when they
     * were sent to its Lobster and taken, and which outlets a tap opens on their page).
     */
    fun shared(setup: EditionSetup): EditionSetup = setup.copy(sentAt = 0, acceptedAt = 0, tapPage = emptyList())

    /**
     * Settings from another device put in place, keeping what's this device's own. When they differ
     * from what this device's Lobster was last sent, they count as not sent yet (so they're sent).
     */
    fun applyShared(local: EditionSetup, remote: EditionSetup): EditionSetup {
        val differ = shared(local) != shared(remote)
        val sentAt = if (differ && local.sentAt > 0 && local.sentAt >= remote.changedAt) (remote.changedAt - 1).coerceAtLeast(1) else local.sentAt
        return remote.copy(sentAt = sentAt, acceptedAt = local.acceptedAt, tapPage = local.tapPage)
    }

    fun encodeSetup(s: EditionSetup): String = json.encodeToString(EditionSetup.serializer(), shared(s))

    fun parseSetup(text: String): EditionSetup? = runCatching { json.decodeFromString(EditionSetup.serializer(), text) }.getOrNull()

    // --- what you've read, by story, and the desk's notes ---

    private fun hex(s: String): String =
        MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).take(8).joinToString("") { "%02x".format(it) }

    /** A paper's id as it travels in a record's id: letters, digits and "-" only, at most 40. */
    fun paperRef(id: String): String = id.filter { it.isLetterOrDigit() || it == '-' }.take(40)

    /** A story read in a paper: one record each, so reading on two devices at once loses nothing. */
    fun readId(paperId: String, storyKey: String): String = "r:${paperRef(paperId)}:${hex(storyKey)}"

    fun deskId(paperId: String, personaId: String): String = "d:${paperRef(paperId)}:${hex(personaId)}"

    const val SETUP_ID = "setup"

    // --- the press's file ---

    /**
     * The papers to send, newest first: at most [MAX_PAPERS], each under [MAX_PAPER_CHARS], all
     * within [MAX_PRESS_BYTES]. [papers] are (id, made, text) as kept here, pictures put back in.
     */
    fun pressFile(device: String, papers: List<PressPaper>): PressFile {
        var left = MAX_PRESS_BYTES - 1024
        val picked = ArrayList<PressPaper>()
        for (p in papers.sortedByDescending { it.made }) {
            if (picked.size >= MAX_PAPERS) break
            if (p.text.length > MAX_PAPER_CHARS || p.text.length > left) continue
            picked += p
            left -= p.text.length
        }
        return PressFile(device = device, papers = picked)
    }

    /** The file's text, its format and version always written first: a reader takes them as given. */
    fun encodePress(f: PressFile): String = Editions.withFormat(FORMAT, json.encodeToJsonElement(PressFile.serializer(), f))

    /** Another device's press file, within bounds; null if it isn't one, or isn't [device]'s. */
    fun parsePress(text: String, device: String): PressFile? {
        val f = runCatching { json.decodeFromString(PressFile.serializer(), text) }.getOrNull() ?: return null
        if (f.format != FORMAT || f.v != 1 || f.device != device) return null
        return f.copy(papers = f.papers.take(MAX_PAPERS).filter { it.text.length <= MAX_PAPER_CHARS && paperRef(it.id) == it.id && it.id.isNotEmpty() })
    }

    /** A content stamp for the press's papers: the file is only written again when it changes. */
    fun stamp(papers: List<PressPaper>): String = hex(papers.joinToString("|") { it.id + ":" + it.text.length })
}
