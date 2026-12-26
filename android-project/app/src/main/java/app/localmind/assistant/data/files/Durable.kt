package app.localmind.assistant.data.files

import java.io.BufferedOutputStream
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

    /** For a big file written as a stream; [write] must not close the stream it's given. */
    fun writeStream(target: File, what: String = target.name, write: (OutputStream) -> Unit) {
        val tmp = File(target.parentFile, target.name + ".tmp")
        try {
            FileOutputStream(tmp).use { file ->
                val out = BufferedOutputStream(file)
                write(out)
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
