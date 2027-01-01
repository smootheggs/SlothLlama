package app.localmind.assistant.data.files

import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream

/**
 * (2.68) How the app keeps its own files: written whole to a ".tmp" beside the target, flushed
 * to storage (fsync), then renamed over the target. A crash, a kill or a power cut at any point
 * leaves either the old file or the new one, never a half or an empty one: without the sync, a
 * rename can reach the disk before the data it names does.
 */
object Durable {
    fun writeText(target: File, text: String, what: String = target.name) =
        write(target, text.toByteArray(Charsets.UTF_8), what)

    fun write(target: File, bytes: ByteArray, what: String = target.name) =
        writeStream(target, what) { it.write(bytes) }

    /** For a big file written as a stream; [write] must not close the stream it's given. (2.97) Sealed when sealing is on. */
    fun writeStream(target: File, what: String = target.name, write: (OutputStream) -> Unit) = Sealed.writing(target) {
        val tmp = File(target.parentFile, target.name + ".tmp")
        // Also what refuses to write at all when the key can't be opened, before anything is touched.
        val sealing = Sealed.sealing()
        try {
            FileOutputStream(tmp).use { file ->
                val out = BufferedOutputStream(file)
                // (2.99) A locked item's file is locked as it's saved, open or not.
                if (Locks.holds(target)) out.write(Locks.seal(ByteArrayOutputStream().also(write).toByteArray()))
                else if (sealing) out.write(Sealed.forDisk(ByteArrayOutputStream().also(write).toByteArray()))
                else write(out)
                out.flush()
                file.fd.sync()
            }
        } catch (e: Throwable) {
            tmp.delete()
            throw e
        }
        if (!tmp.renameTo(target)) {
            // A rename replaces the target in one step on the app's own storage; this is only for
            // a file system where it can't, and there the old file has to go first.
            target.delete()
            check(tmp.renameTo(target)) { "Couldn't save $what" }
        }
    }
}
