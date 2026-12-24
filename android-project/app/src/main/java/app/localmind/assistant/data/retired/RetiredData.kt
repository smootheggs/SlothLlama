package app.localmind.assistant.data.retired

import java.io.File

/**
 * (2.16) The data of places that left the app: Projects, the calls and Your record, World, and the
 * pasted briefings. They're deleted once, on the first start of 2.16, so nothing of them stays in
 * private storage or reaches a backup. Each path is fixed here and checked to sit inside the app's
 * own files; nothing outside them is touched.
 */
object RetiredData {

    /** Folders that held only a retired place's files, relative to the app's files folder. */
    val FOLDERS = listOf("projects", "forecasts", "world")

    /** Files a retired place kept inside a folder that stays (the editions folder keeps the papers). */
    val FILES = listOf("editions/briefings.json", "editions/briefings.unreadable.json", "editions/briefings.json.tmp")

    /** The mark left once the clearing is done, so it runs once. */
    const val DONE = "retired-2.16"

    /**
     * Deletes the retired folders and files under [filesDir], once. Returns how many files went, or
     * -1 when it had already run.
     */
    fun clear(filesDir: File): Int {
        val mark = File(filesDir, DONE)
        if (mark.exists()) return -1
        val root = filesDir.canonicalFile
        var gone = 0
        fun inside(f: File): Boolean = f.canonicalFile.toPath().startsWith(root.toPath()) && f.canonicalFile != root
        for (name in FOLDERS) {
            val dir = File(filesDir, name)
            if (!dir.exists() || !inside(dir)) continue
            // Bottom up, not following links out of the folder.
            dir.walkBottomUp().forEach { f ->
                if (inside(f) && (f.isFile || f.isDirectory)) {
                    if (f.isFile) gone++
                    f.delete()
                }
            }
        }
        for (path in FILES) {
            val f = File(filesDir, path)
            if (f.isFile && inside(f) && f.delete()) gone++
        }
        runCatching { mark.writeText("Projects, calls, World and briefings cleared: $gone files\n") }
        return gone
    }
}
