package app.localmind.assistant.data.library

import android.content.Context
import app.localmind.assistant.domain.wiki.WikiPaths
import java.io.File

/**
 * (1.98) SlothLlama's own Wikipedia folder, Android/media/<package>/Wikipedia on the tablet's
 * storage. Kiwix reopens a file by its path rather than reading through the handle Android gives
 * an app for a picked file, and Android refuses that for a file in Downloads; in an app's own
 * media folder it can always open it. The folder can be reached from Files and from Termux, and
 * survives updates; uninstalling SlothLlama deletes it with its files.
 */
object WikiFolder {
    private const val NAME = "Wikipedia"

    /** The folder, made if missing; null when the shared storage isn't there. */
    @Suppress("DEPRECATION") // Still the app's own folder that other apps can reach; see the class note.
    fun dir(context: Context): File? =
        context.externalMediaDirs.firstOrNull { it != null }?.let { File(it, NAME) }?.also { runCatching { it.mkdirs() } }

    /** How the folder is named to you, from the storage's top. */
    fun shown(context: Context): String = "Android/media/${context.packageName}/$NAME"

    /** A Termux command that moves every .zim file in Downloads into the folder. */
    fun termuxCommand(context: Context): String =
        "d=~/storage/shared/${shown(context)}; mkdir -p \"\$d\" && mv ~/storage/downloads/*.zim \"\$d/\""

    /** Whether [path] is in the folder on this device. */
    fun holds(context: Context, path: String): Boolean {
        val d = dir(context) ?: return false
        // Android may name the same file by its storage's own path.
        val shared = path.replaceFirst(Regex("^/data/media/(\\d+)/"), "/storage/emulated/$1/")
        val real = runCatching { File(shared).canonicalPath }.getOrNull() ?: return false
        return WikiPaths.inside(runCatching { d.canonicalPath }.getOrDefault(d.path), real)
    }

    /** The Kiwix files in [dir], by name. */
    fun zims(dir: File): List<File> =
        dir.listFiles().orEmpty().filter { it.isFile && it.name.endsWith(".zim", ignoreCase = true) }.sortedBy { it.name.lowercase() }

    /** Why a file picked from elsewhere can't be read, and what to do. */
    fun moveHint(context: Context): String =
        "Android won't let Kiwix open a file outside SlothLlama's own folder. Move it to ${shown(context)} " +
            "(Files or Termux can) and it's added on its own when you next open the Library."
}
