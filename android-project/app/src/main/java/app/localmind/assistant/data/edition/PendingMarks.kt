package app.localmind.assistant.data.edition

import android.util.Log
import app.localmind.assistant.domain.edition.Brief
import app.localmind.assistant.domain.edition.DeskNote
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * (1.96) What you read, and the desk's notes, in a paper that hasn't reached this device yet
 * (devices in step can bring the marks before the press's file brings the paper). Kept in
 * editions/pending.json until the paper comes, at most 30 days; then put in place.
 * Not thread-safe: [EditionStore] calls it under its own lock.
 */
internal class PendingMarks(private val file: File) {

    @Serializable
    private data class Waiting(
        val at: Long,
        val reads: Map<String, Long> = emptyMap(),
        val desk: List<DeskNote> = emptyList(),
        /** (2.61) Summaries the press wrote for the paper. */
        val briefs: List<Brief> = emptyList()
    )

    @Serializable
    private data class Doc(val papers: Map<String, Waiting> = emptyMap())

    /** What a paper had waiting: read marks (story key to when), desk notes and (2.61) the press's summaries. */
    class Marks(val reads: Map<String, Long>, val desk: List<DeskNote>, val briefs: List<Brief> = emptyList())

    private val json = Json { ignoreUnknownKeys = true }
    private var doc: Doc = runCatching { json.decodeFromString(Doc.serializer(), file.readText()) }
        .onFailure { if (file.exists()) Log.w(TAG, "Couldn't read the waiting marks", it) }
        .getOrDefault(Doc())
    private var dirty = false

    /** Takes what [paperId] had waiting, if anything. */
    fun take(paperId: String): Marks? {
        val w = doc.papers[paperId] ?: return null
        doc = doc.copy(papers = doc.papers - paperId)
        dirty = true
        save()
        return Marks(w.reads, w.desk, w.briefs)
    }

    fun put(paperId: String, add: Map<String, Long>, take: Set<String>, notes: List<DeskNote>, drop: Set<String>) {
        val now = System.currentTimeMillis()
        val w = doc.papers[paperId] ?: Waiting(now)
        val next = w.copy(
            reads = ((w.reads - take) + add).entries.take(MAX_KEYS).associate { it.key to it.value },
            desk = (w.desk.filterNot { d -> d.personaId in drop || notes.any { it.personaId == d.personaId } } + notes).take(MAX_DESK)
        )
        val papers = (doc.papers + (paperId to next)).filterValues { now - it.at < KEEP_MS }
        doc = Doc(papers.entries.sortedByDescending { it.value.at }.take(MAX_PAPERS).associate { it.key to it.value })
        dirty = true
    }

    /** (2.61) The press's summaries for a paper not here yet; the newest for each story is kept. */
    fun putBriefs(paperId: String, briefs: List<Brief>) {
        val now = System.currentTimeMillis()
        val w = doc.papers[paperId] ?: Waiting(now)
        val merged = (w.briefs + briefs).groupBy { it.key }.values.map { same -> same.maxBy { it.at } }.take(MAX_BRIEFS)
        val papers = (doc.papers + (paperId to w.copy(briefs = merged))).filterValues { now - it.at < KEEP_MS }
        doc = Doc(papers.entries.sortedByDescending { it.value.at }.take(MAX_PAPERS).associate { it.key to it.value })
        dirty = true
    }

    fun reads(): List<Triple<String, String, Long>> = doc.papers.flatMap { (id, w) -> w.reads.map { (k, at) -> Triple(id, k, at) } }

    fun desk(): List<Pair<String, DeskNote>> = doc.papers.flatMap { (id, w) -> w.desk.map { id to it } }

    fun save() {
        if (!dirty) return
        runCatching {
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(json.encodeToString(Doc.serializer(), doc))
            if (!tmp.renameTo(file)) {
                file.delete()
                tmp.renameTo(file)
            }
            dirty = false
        }.onFailure { Log.w(TAG, "Couldn't keep the waiting marks", it) }
    }

    private companion object {
        const val TAG = "PendingMarks"
        const val KEEP_MS = 30L * 24 * 60 * 60 * 1000
        const val MAX_PAPERS = 60
        const val MAX_KEYS = 200
        const val MAX_DESK = 8
        const val MAX_BRIEFS = 40
    }
}
