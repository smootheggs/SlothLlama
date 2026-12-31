package app.localmind.assistant.data.books

import app.localmind.assistant.data.files.readAtMost
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps PDFs and EPUBs as ordinary files on the tablet, in Documents/SlothBooks/Papers and
 * Documents/SlothBooks/Books, where a file manager (or another reader app) finds them too. Written
 * through the system's media store: no storage permission, and nothing leaves the tablet.
 */
@Singleton
class PaperFiles @Inject constructor(@ApplicationContext private val context: Context) {

    /** Saves [bytes] as [name] in Documents/SlothBooks/[folder]; returns the file's address. Blocking. */
    fun save(name: String, bytes: ByteArray, folder: String): Uri {
        require(bytes.isNotEmpty()) { "The file is empty." }
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, safeName(name))
            put(MediaStore.MediaColumns.MIME_TYPE, mimeOf(name))
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOCUMENTS}/$ROOT/$folder")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)
            ?: error("Couldn't save $name in Documents/$ROOT.")
        try {
            resolver.openOutputStream(uri, "w")?.use { it.write(bytes) } ?: error("Couldn't write $name.")
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
        return uri
    }

    /** Copies a file you picked or shared into Documents/SlothBooks/[folder]. Blocking. */
    fun copyIn(from: Uri, folder: String): Pair<Uri, String> {
        val name = displayName(from)
        val size = runCatching {
            context.contentResolver.query(from, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c -> if (c.moveToFirst()) c.getLong(0) else -1L }
        }.getOrNull() ?: -1L
        check(size <= MAX_BYTES) { "$name is over ${MAX_BYTES / (1024 * 1024)} MB." }
        // (2.95.6) Read up to the limit and no further: the size asked for above can be unknown or wrong.
        val input = context.contentResolver.openInputStream(from) ?: error("Couldn't open $name.")
        val bytes = input.use { it.readAtMost(MAX_BYTES.toInt()) } ?: error("$name is over ${MAX_BYTES / (1024 * 1024)} MB.")
        return save(name, bytes, folder) to name
    }

    /** True when the file at [uri] can still be opened (it may have been deleted or moved). */
    fun exists(uri: String): Boolean = runCatching {
        context.contentResolver.openFileDescriptor(Uri.parse(uri), "r")?.use { true } ?: false
    }.getOrDefault(false)

    /**
     * (2.1) The PDFs and EPUBs at the top of a folder picked with the system's folder picker
     * (subfolders aren't looked in): the folder's name and the files' addresses, by name. Blocking.
     */
    fun listFolder(tree: Uri): Pair<String, List<Uri>> {
        val root = DocumentsContract.getTreeDocumentId(tree)
        val folderName = root.substringAfterLast(':').substringAfterLast('/').ifBlank { "Folder" }
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, root)
        val found = ArrayList<Pair<String, Uri>>()
        context.contentResolver.query(
            children,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE),
            null, null, null
        )?.use { c ->
            while (c.moveToNext() && found.size < MAX_IN_FOLDER) {
                val id = c.getString(0) ?: continue
                val name = c.getString(1).orEmpty()
                val mime = c.getString(2).orEmpty()
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                val lower = name.lowercase()
                if (mime == "application/pdf" || mime == "application/epub+zip" || lower.endsWith(".pdf") || lower.endsWith(".epub")) {
                    found += name to DocumentsContract.buildDocumentUriUsingTree(tree, id)
                }
            }
        }
        return folderName to found.sortedBy { it.first.lowercase() }.map { it.second }
    }

    fun displayName(uri: Uri): String = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "document"

    companion object {
        const val ROOT = "SlothBooks"
        const val PAPERS = "Papers"
        const val BOOKS = "Books"
        private const val MAX_BYTES = 200L * 1024 * 1024
        /** (2.1) Files taken from one folder. */
        private const val MAX_IN_FOLDER = 500

        fun mimeOf(name: String): String = when {
            name.endsWith(".epub", ignoreCase = true) -> "application/epub+zip"
            else -> "application/pdf"
        }

        /** Keeps letters, digits, spaces and . - _ ( ); never a path. */
        fun safeName(name: String): String {
            val base = name.substringAfterLast('/').substringAfterLast('\\')
                .replace(Regex("[^\\p{L}\\p{N} ._()\\-]"), "_").trim().trimStart('.')
            return base.ifBlank { "document.pdf" }.take(120)
        }

        /** "organizing-intelligence.pdf" → "organizing intelligence". */
        fun titleFrom(fileName: String): String =
            fileName.substringBeforeLast('.').replace(Regex("[_\\-]+"), " ").trim().ifBlank { fileName }
    }
}
