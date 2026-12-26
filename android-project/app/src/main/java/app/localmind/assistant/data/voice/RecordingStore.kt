package app.localmind.assistant.data.voice

import android.content.Context
import app.localmind.assistant.domain.voice.Recordings
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * (2.44) A long recording while it's under way, in the app's own files (never shared, not in
 * backups): what it is, the pieces written down so far (one line each, written as each is done),
 * and the pieces of sound not written down yet. A piece's sound is deleted as soon as its words
 * are kept, and the whole folder once the recording is a note. What's left after the app was
 * closed mid-way is a recording that can still be finished.
 */
@Singleton
class RecordingStore @Inject constructor(@ApplicationContext context: Context) {
    private val root = File(context.filesDir, "recordings").apply { mkdirs() }

    private fun dir(id: String): File? = id.takeIf { ID.matches(it) }?.let { File(root, it) }

    fun begin(language: String): Recordings.Meta {
        val meta = Recordings.Meta(UUID.randomUUID().toString(), System.currentTimeMillis(), language)
        val d = dir(meta.id)!!.apply { mkdirs() }
        File(d, META).writeText(Recordings.encodeMeta(meta))
        return meta
    }

    fun end(id: String) {
        val d = dir(id) ?: return
        val meta = meta(id) ?: return
        File(d, META).writeText(Recordings.encodeMeta(meta.copy(endedAt = System.currentTimeMillis())))
    }

    fun meta(id: String): Recordings.Meta? = dir(id)?.let { File(it, META) }?.takeIf { it.isFile }
        ?.let { runCatching { Recordings.decodeMeta(it.readText()) }.getOrNull() }?.takeIf { it.id == id }

    /** Keeps a piece of sound until it's written down: 16-bit samples, named by its start. */
    fun hold(id: String, startMs: Long, samples: FloatArray): File? {
        val d = dir(id) ?: return null
        val f = File(d, "%012d.pcm".format(startMs))
        val buf = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (v in samples) buf.putShort((v.coerceIn(-1f, 1f) * 32767f).toInt().toShort())
        FileOutputStream(f).use { out -> out.write(buf.array()); out.fd.sync() }
        return f
    }

    /** The pieces of sound still to write down, oldest first: (start in ms, file). */
    fun held(id: String): List<Pair<Long, File>> = dir(id)?.listFiles { f -> f.name.endsWith(".pcm") }.orEmpty()
        .mapNotNull { f -> f.name.removeSuffix(".pcm").toLongOrNull()?.let { it to f } }
        .sortedBy { it.first }

    /** A held piece's sound, back as samples (at most one piece's worth). */
    fun samples(f: File, rate: Int): FloatArray? {
        if (!f.isFile || f.length() > (Recordings.MAX_PIECE_SECONDS + 10L) * rate * 2) return null
        val bytes = f.readBytes()
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        return FloatArray(bytes.size / 2) { buf.getShort() / 32768f }
    }

    /** Keeps a piece's words (a line, synced) and lets its sound go. */
    fun written(id: String, piece: Recordings.Piece, sound: File?) {
        val d = dir(id) ?: return
        FileOutputStream(File(d, PIECES), true).use { out ->
            out.write((Recordings.encode(piece) + "\n").toByteArray(Charsets.UTF_8))
            out.fd.sync()
        }
        sound?.delete()
    }

    fun pieces(id: String): List<Recordings.Piece> = dir(id)?.let { File(it, PIECES) }?.takeIf { it.isFile }
        ?.readLines(Charsets.UTF_8)?.mapNotNull(Recordings::decode).orEmpty()

    /** Recordings left from before (the app was closed while one was under way). */
    fun unfinished(except: String?): List<Recordings.Meta> = root.listFiles { f -> f.isDirectory }.orEmpty()
        .mapNotNull { meta(it.name) }.filter { it.id != except }.sortedBy { it.startedAt }

    fun remove(id: String) {
        dir(id)?.deleteRecursively()
    }

    private companion object {
        val ID = Regex("^[0-9a-f-]{36}$")
        const val META = "meta.json"
        const val PIECES = "pieces.jsonl"
    }
}
