package app.localmind.assistant.domain.sync

import kotlinx.serialization.Serializable
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * (1.89) Devices in step. Each device publishes a snapshot of what it keeps in step (its notes,
 * and later its flashcards, books and reading list), sealed with a key only your paired devices
 * hold. The Lobster carries the sealed snapshots to and from your Google Drive; it can't read
 * them, and neither can Google. Every device merges the others' snapshots into its own:
 *
 *  - something new on another device is added;
 *  - something changed on one device only takes that change;
 *  - something changed on both since they last agreed: the later edit wins and (for notes) the
 *    other is kept as a copy, with an id both devices work out the same way, so it's made once;
 *  - something deleted on one device is deleted on the others, unless it was edited there after
 *    the delete, when the edit wins.
 *
 * What a peer had last time, and what the merge left, are remembered per peer ([PeerMemory]), so
 * a peer that hasn't caught up yet can't undo a newer change. A snapshot older than the last one
 * seen from that device (by its sequence number) is refused, so an old file put back can't roll
 * a device back. Plain Kotlin, so it's tested on the computer.
 */

/** One thing kept in step: its id, when it last changed, and its content as canonical JSON. */
@Serializable
data class SyncRec(val id: String, val at: Long, val body: String)

/** One kind's items, and what was deleted (id → when). */
@Serializable
data class SyncSet(val items: List<SyncRec> = emptyList(), val tombs: Map<String, Long> = emptyMap())

/** A device's sealed file, once opened. */
@Serializable
data class SyncSnapshot(
    val v: Int = SyncRules.VERSION,
    val device: String,
    val name: String = "",
    val app: String = "",
    val seq: Long,
    val at: Long,
    val kinds: Map<String, SyncSet> = emptyMap()
)

/** What this device remembers of one peer. Hashes are per kind, per id. */
@Serializable
data class PeerMemory(
    val seq: Long = 0,
    val seen: Long = 0,
    val name: String = "",
    val app: String = "",
    /** Each item as the peer had it last time. */
    val remote: Map<String, Map<String, String>> = emptyMap(),
    /** Each item as the merge with that peer left it here. */
    val result: Map<String, Map<String, String>> = emptyMap()
)

/** This device's own sync memory. */
@Serializable
data class SyncState(
    val seq: Long = 0,
    val peers: Map<String, PeerMemory> = emptyMap(),
    /** The ids in the last snapshot published, per kind: one gone since was deleted here. */
    val published: Map<String, Set<String>> = emptyMap(),
    /** Deletions made or learned here, per kind (id → when). */
    val tombs: Map<String, Map<String, Long>> = emptyMap()
)

/** One kind merged with one peer. [copies]: (new id, the losing version) for kinds that keep copies. */
data class KindMerge(
    val items: List<SyncRec>,
    val tombs: Map<String, Long>,
    val copies: List<Pair<String, SyncRec>>,
    val remoteHashes: Map<String, String>,
    val resultHashes: Map<String, String>
)

object SyncRules {
    const val VERSION = 1
    /** How long a deletion is remembered (and passed on) before it's forgotten. */
    const val TOMB_DAYS = 90L
    /** The most items of one kind a snapshot may carry, and the largest item. */
    const val MAX_ITEMS = 50_000
    const val MAX_BODY = 200_000
    private val DEVICE_ID = Regex("^[a-f0-9]{16}$")

    /** A new device id: 16 hex characters, random. */
    fun newDeviceId(random: SecureRandom = SecureRandom()): String =
        ByteArray(8).also(random::nextBytes).joinToString("") { "%02x".format(it) }

    fun isDeviceId(s: String): Boolean = DEVICE_ID.matches(s)

    /** A short fingerprint of an item's content. */
    fun hash(body: String): String {
        val d = MessageDigest.getInstance("SHA-256").digest(body.toByteArray(Charsets.UTF_8))
        return d.take(10).joinToString("") { "%02x".format(it) }
    }

    /**
     * Whether a peer's opened snapshot can be merged: the right version, a well-formed id that
     * isn't this device's, newer than the last one seen from it, and within the size limits.
     */
    fun accept(s: SyncSnapshot, self: String, memory: PeerMemory?): Boolean =
        s.v == VERSION && isDeviceId(s.device) && s.device != self &&
            s.seq > (memory?.seq ?: 0) &&
            s.kinds.values.all { set -> set.items.size <= MAX_ITEMS && set.items.all { it.body.length <= MAX_BODY && it.id.isNotBlank() && it.id.length <= 128 } }

    /**
     * This device's deletions as of [now]: every id published last time that's gone now is
     * deleted now (unless already noted); a deletion older than [TOMB_DAYS], or of an id that's
     * here again, is forgotten.
     */
    fun localTombs(published: Set<String>, current: Set<String>, tombs: Map<String, Long>, now: Long): Map<String, Long> {
        val keep = now - TOMB_DAYS * 24 * 60 * 60 * 1000
        val out = tombs.filter { (id, at) -> at >= keep && id !in current }.toMutableMap()
        for (id in published) if (id !in current && id !in out) out[id] = now
        return out
    }

    /**
     * Merges a peer's [remote] set of one kind into the [local] items and deletions. [lastRemote]
     * and [lastResult] are what [PeerMemory] holds for this kind (null the first time). With
     * [keepCopies], an item changed on both sides keeps the loser as a copy.
     */
    fun mergeKind(
        local: List<SyncRec>,
        localTombs: Map<String, Long>,
        remote: SyncSet,
        lastRemote: Map<String, String>?,
        lastResult: Map<String, String>?,
        keepCopies: Boolean
    ): KindMerge {
        val out = LinkedHashMap<String, SyncRec>()
        local.forEach { out[it.id] = it }
        val tombs = localTombs.toMutableMap()
        val copies = ArrayList<Pair<String, SyncRec>>()
        val theirs = remote.items.associateBy { it.id }
        val remoteHashes = theirs.mapValues { hash(it.value.body) }
        val first = lastRemote == null || lastResult == null

        for (id in theirs.keys + remote.tombs.keys) {
            val r = theirs[id]
            val l = out[id]
            val hl = l?.let { hash(it.body) }
            val localChanged = first || hl != lastResult?.get(id)
            if (r != null) {
                val hr = remoteHashes.getValue(id)
                val remoteChanged = first || hr != lastRemote?.get(id)
                val lt = tombs[id]
                when {
                    l != null && hl == hr -> Unit
                    l != null && !remoteChanged -> Unit
                    l != null && !localChanged -> out[id] = r
                    l != null -> {
                        val remoteWins = r.at > l.at || (r.at == l.at && hr > hl!!)
                        val winner = if (remoteWins) r else l
                        val loser = if (remoteWins) l else r
                        out[id] = winner
                        if (keepCopies) {
                            val copyId = copyId(id, hash(loser.body))
                            if (copyId !in out && copyId !in tombs) copies += copyId to loser
                        }
                    }
                    lt != null -> if (remoteChanged && r.at > lt) {
                        out[id] = r
                        tombs.remove(id)
                    }
                    else -> out[id] = r
                }
            } else {
                val rt = remote.tombs.getValue(id)
                if (l != null) {
                    val unchangedHere = !localChanged && lastResult?.get(id) != null
                    if (unchangedHere || rt >= l.at) {
                        out.remove(id)
                        tombs[id] = maxOf(rt, tombs[id] ?: 0)
                    }
                } else {
                    tombs[id] = maxOf(rt, tombs[id] ?: 0)
                }
            }
        }
        val items = out.values.toList()
        return KindMerge(items, tombs, copies, remoteHashes, items.associate { it.id to hash(it.body) })
    }

    /** The id of the copy kept when [id] was changed on two devices: the same on both. */
    fun copyId(id: String, loserHash: String): String = "${id.take(100)}-c${loserHash.take(8)}"

    // --- the pairing code ---

    /** Crockford's base32: no I, L, O or U, so it reads aloud and types cleanly. */
    private const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    const val SECRET_BYTES = 16
    /** The QR code's text: the scheme, then the code. */
    const val QR_PREFIX = "slothllama-pair:1:"

    fun newSecret(random: SecureRandom = SecureRandom()): ByteArray = ByteArray(SECRET_BYTES).also(random::nextBytes)

    /**
     * The secret as a code to type: 26 base32 characters and one check character, in groups of
     * four ("K7QM 2XPA …"). A typo is caught by the check, not taken as another key.
     */
    fun code(secret: ByteArray): String {
        require(secret.size == SECRET_BYTES)
        val chars = StringBuilder()
        var buffer = 0
        var bits = 0
        for (b in secret) {
            buffer = (buffer shl 8) or (b.toInt() and 0xff)
            bits += 8
            while (bits >= 5) {
                chars.append(ALPHABET[(buffer shr (bits - 5)) and 31])
                bits -= 5
            }
        }
        if (bits > 0) chars.append(ALPHABET[(buffer shl (5 - bits)) and 31])
        chars.append(ALPHABET[check(chars)])
        return chars.chunked(4).joinToString(" ")
    }

    /** The secret in a typed or scanned code, or null if it isn't one (or a character is wrong). */
    fun secretOf(text: String): ByteArray? {
        val raw = text.trim().removePrefix(QR_PREFIX).uppercase()
            .replace('O', '0').replace('I', '1').replace('L', '1')
            .filter { it != ' ' && it != '-' }
        if (raw.length != 27 || raw.any { it !in ALPHABET }) return null
        val body = raw.dropLast(1)
        if (ALPHABET[check(body)] != raw.last()) return null
        val out = ByteArray(SECRET_BYTES)
        var buffer = 0
        var bits = 0
        var n = 0
        for (c in body) {
            buffer = (buffer shl 5) or ALPHABET.indexOf(c)
            bits += 5
            if (bits >= 8) {
                if (n < SECRET_BYTES) out[n++] = (buffer shr (bits - 8)).toByte()
                bits -= 8
            }
        }
        return out.takeIf { n == SECRET_BYTES }
    }

    private fun check(chars: CharSequence): Int {
        var sum = 0
        chars.forEachIndexed { i, c -> sum = (sum + (i + 1) * ALPHABET.indexOf(c)) % 31 }
        return sum
    }
}
