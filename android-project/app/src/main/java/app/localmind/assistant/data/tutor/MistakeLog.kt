package app.localmind.assistant.data.tutor

import android.content.Context
import android.util.AtomicFile
import app.localmind.assistant.domain.tutor.Mistake
import app.localmind.assistant.domain.tutor.MistakeRules
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * (1.91) The tutor loop's mistake log: each "✏️" correction a tutor makes, with what you wrote,
 * kept in a file in the app's private storage (no database change). Newest first, at most
 * [MistakeRules.MAX]. It never leaves the device, and a reply is only ever read, never acted on.
 */
@Singleton
class MistakeLog @Inject constructor(@ApplicationContext context: Context) {

    private val file = AtomicFile(File(File(context.filesDir, "tutor").apply { mkdirs() }, "mistakes.json"))
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val lock = Any()

    private val _mistakes = MutableStateFlow(read())
    val mistakes: StateFlow<List<Mistake>> = _mistakes.asStateFlow()

    /** Notes the correction in a tutor's [reply] to what you [said], if it has one. Blocking. */
    fun noteFrom(reply: String, said: String, language: String, personaId: String, conversationId: String) {
        if ("✏" !in reply) return
        val m = MistakeRules.extract(
            reply, said, language, System.currentTimeMillis(), UUID.randomUUID().toString(), personaId, conversationId
        ) ?: return
        change { MistakeRules.add(it, m) }
    }

    fun markCarded(ids: Set<String>) = change { list -> list.map { if (it.id in ids) it.copy(carded = true) else it } }

    fun delete(id: String) = change { list -> list.filterNot { it.id == id } }

    fun clear() = change { emptyList() }

    private fun change(edit: (List<Mistake>) -> List<Mistake>) = synchronized(lock) {
        val next = edit(_mistakes.value)
        if (next == _mistakes.value) return@synchronized
        val out = file.startWrite()
        try {
            out.write(json.encodeToString(LIST, next).toByteArray(Charsets.UTF_8))
            file.finishWrite(out)
            _mistakes.value = next
        } catch (e: Throwable) {
            file.failWrite(out)
        }
    }

    private fun read(): List<Mistake> = runCatching {
        json.decodeFromString(LIST, file.readFully().toString(Charsets.UTF_8))
    }.getOrDefault(emptyList())

    private companion object {
        val LIST = ListSerializer(Mistake.serializer())
    }
}
