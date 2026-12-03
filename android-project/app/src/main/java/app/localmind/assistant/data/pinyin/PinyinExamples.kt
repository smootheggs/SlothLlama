package app.localmind.assistant.data.pinyin

import app.localmind.assistant.data.core.CoreWordsRepository
import app.localmind.assistant.data.dictionary.ChineseDictionary
import app.localmind.assistant.domain.core.CoreLanguage
import app.localmind.assistant.domain.pinyin.PinyinTable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * (1.77) The Pinyin table's example characters, worked out once from the offline dictionary and
 * Core words (for each character's everyday reading), then kept for the rest of the session.
 */
@Singleton
class PinyinExamples @Inject constructor(
    private val dictionary: ChineseDictionary,
    private val core: CoreWordsRepository
) {
    private val lock = Mutex()
    private var cached: Map<String, PinyinTable.Example>? = null

    /** False in a build without the dictionary: the table still shows, without characters or sound. */
    val isAvailable: Boolean get() = dictionary.isAvailable

    suspend fun load(): Map<String, PinyinTable.Example> = lock.withLock {
        cached ?: compute().also { if (it.isNotEmpty()) cached = it }
    }

    private suspend fun compute(): Map<String, PinyinTable.Example> {
        val readings = dictionary.characterReadings().map {
            PinyinTable.CharReading(it.simplified, it.traditional, it.pinyin, it.definitions)
        }
        if (readings.isEmpty()) return emptyMap()
        val usual = try {
            core.load(CoreLanguage.MANDARIN).words
                .filter { it.word.length == 1 }
                .mapNotNull { w -> w.pinyinNumbered?.let(PinyinTable::keyOf)?.let { w.word to it } }
                .toMap()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyMap()
        }
        return withContext(Dispatchers.Default) { PinyinTable.examples(readings, usual) }
    }
}
