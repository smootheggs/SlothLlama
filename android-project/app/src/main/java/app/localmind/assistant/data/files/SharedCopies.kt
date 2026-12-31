package app.localmind.assistant.data.files

import java.io.File

/**
 * (2.97) Copies made for another app to open (a shared note, a PDF with your writing, a file the
 * Lobster brought) are plain, as that app has to read them. They used to stay in the cache until
 * Android wanted the room; now they go a day after they were made.
 */
object SharedCopies {
    private val FOLDERS = listOf("shared", "lobster")
    private const val DAY_MS = 24 * 60 * 60_000L

    fun clearOld(cacheDir: File, now: Long = System.currentTimeMillis()): Int =
        FOLDERS.flatMap { File(cacheDir, it).listFiles().orEmpty().toList() }
            .count { it.isFile && now - it.lastModified() > DAY_MS && it.delete() }
}
