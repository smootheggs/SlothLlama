package app.localmind.assistant.data.recall

import app.localmind.assistant.domain.recall.Recall
import app.localmind.assistant.domain.recall.RecallPlace
import app.localmind.assistant.domain.recall.RecallRef
import app.localmind.assistant.domain.recall.Recalled
import javax.inject.Inject
import javax.inject.Singleton

/** What a chat found in what you keep. */
class Kept(
    val found: List<Recalled>,
    /** Nothing was in the places asked about, so [found] comes from the rest. */
    val elsewhere: Boolean,
    /** Write projects marked private, which weren't read, when Write was looked in and had nothing. */
    val privateProjects: Int
)

/**
 * (3.0.2) A chat's way into [RecallIndex], so "according to my writings" in a chat finds what Ask my tablet would.
 * The model's own earlier replies are never handed back to it as something you keep, and your chats are
 * looked in only when it's them you ask about: a wrong answer, or the question itself, would be found as if you'd written it down.
 */
@Singleton
class KeptSearch @Inject constructor(private val recall: dagger.Lazy<RecallIndex>) {

    /** [query] in [places] and, with nothing there, in the rest. [chat]: the open chat, which is never its own source. */
    suspend fun find(query: String, places: Set<RecallPlace> = EVERYWHERE, chat: String? = null): Kept {
        val index = recall.get()
        val skip = { r: Recalled -> r.reply || (r.ref as? RecallRef.OfChat)?.id.let { it != null && it == chat } }
        val here = index.find(query, places, PASSAGES, TOKENS, skip)
        val rest = EVERYWHERE - places
        val found = here.ifEmpty { if (rest.isEmpty()) here else index.find(query, rest, PASSAGES, TOKENS, skip) }
        val private = if (RecallPlace.WRITE in places && found.none { it.place == RecallPlace.WRITE }) index.state.value.privateProjects else 0
        return Kept(found, elsewhere = here.isEmpty() && found.isNotEmpty(), privateProjects = private)
    }

    companion object {
        /** Everywhere but your chats. */
        val EVERYWHERE: Set<RecallPlace> = RecallPlace.entries.toSet() - RecallPlace.CHATS
        /** Less than Ask my tablet brings: a chat has its own messages to hold too. */
        const val PASSAGES = 4
        const val TOKENS = 1_200

        /** What the model is told of the projects it couldn't read, so it can say why; "" with none. */
        fun privately(n: Int): String = if (n == 0) "" else
            " ${if (n == 1) "One project in Write is" else "$n projects in Write are"} marked private, so ${if (n == 1) "it wasn't" else "they weren't"} read; " +
                "the user can change that in the project: ⋮, Export and settings, Private."

        /** "Notes, Write": the places [found] came from. */
        fun from(found: List<Recalled>): String = found.map { it.place.label }.distinct().joinToString(", ")

        /** The passages for an in-reply lookup, numbered, each cut to fit what one result may hold. */
        fun lines(found: List<Recalled>): String {
            val each = if (found.size == 1) 1_200 else 380
            return Recall.passages(found).mapIndexed { i, p -> "[${i + 1}] ${p.title}, ${p.where}: ${p.text.take(each)}" }.joinToString("\n")
        }
    }
}
