package app.localmind.assistant.data.tools

import android.content.Context
import android.util.Log
import app.localmind.assistant.data.dictionary.ChineseDictionary
import app.localmind.assistant.data.library.LibraryStore
import app.localmind.assistant.data.lobster.LobsterMailbox
import app.localmind.assistant.data.lobster.OrderKind
import app.localmind.assistant.data.settings.AssistantSettingsStore
import app.localmind.assistant.data.recall.KeptSearch
import app.localmind.assistant.domain.attachments.LibraryPassage
import app.localmind.assistant.domain.attachments.ToolResult
import app.localmind.assistant.domain.notes.Note
import app.localmind.assistant.domain.persona.Persona
import app.localmind.assistant.domain.recall.Recall
import app.localmind.assistant.domain.recall.RecallPlace
import app.localmind.assistant.domain.tools.ToolNames
import app.localmind.assistant.domain.tools.ToolRequest
import app.localmind.assistant.domain.tools.ToolRouter
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.time.ZonedDateTime
import java.util.Date
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Runs the offline tools a message asks for (see [ToolRouter]) before the model answers, and
 * hands back what they found: results for the message's `<tools>` block, and library passages
 * when it asked to look something up. Timers and alarms go to the tablet's clock app.
 */
@Singleton
class ToolRunner @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: AssistantSettingsStore,
    private val notes: NotesStore,
    private val calendar: CalendarReader,
    private val clock: ClockApp,
    private val dictionary: ChineseDictionary,
    private val library: LibraryStore,
    private val mailbox: LobsterMailbox,
    private val memory: app.localmind.assistant.data.memory.MemoryStore,
    private val kept: KeptSearch
) {
    class Outcome(val results: List<ToolResult>, val passages: List<LibraryPassage>) {
        val isEmpty: Boolean get() = results.isEmpty() && passages.isEmpty()
    }

    private val none = Outcome(emptyList(), emptyList())

    /** Tools are on, and on for this persona (tutors only when allowed). */
    fun enabledFor(persona: Persona): Boolean =
        settings.toolsOn.value && (persona.speech == null || settings.toolsForTutors.value)

    /** What [run] would do with [message], for the line above the message box. Nothing runs. */
    fun preview(message: String, persona: Persona, previous: String? = null): List<Pair<String, String>> {
        if (message.isBlank()) return emptyList()
        val routed = ToolRouter.route(message, ZonedDateTime.now(), previous)
        val requests = if (enabledFor(persona)) routed else routed.filter(::isDirect)
        return requests.map { r ->
            when {
                r is ToolRequest.Lobster && !mailbox.isReady -> ToolNames.LOBSTER to "The Lobster isn't set up yet"
                r is ToolRequest.Calendar && !settings.calendarOn.value -> ToolNames.CALENDAR to "Calendar reading is off (Settings → Assistant)"
                else -> ToolRouter.describe(r)
            }
        }
    }

    /** [previous]: what you said before [message] in this chat (2.96.1), and (3.0.2) which [chat] it is. */
    suspend fun run(message: String, persona: Persona, previous: String? = null, chat: String? = null): Outcome {
        val routed = ToolRouter.route(message, ZonedDateTime.now(), previous)
        // "Ask the lobster to …" and "remember that …" are direct orders, so they work even where
        // the tools are off.
        val requests = if (enabledFor(persona)) routed else routed.filter(::isDirect)
        if (requests.isEmpty()) return none
        val results = mutableListOf<ToolResult>()
        val passages = mutableListOf<LibraryPassage>()
        for (request in requests) {
            try {
                when (request) {
                    is ToolRequest.Computed -> results += request.result
                    is ToolRequest.Timer -> results += timer(request)
                    is ToolRequest.Alarm -> results += alarm(request)
                    is ToolRequest.AddNote -> {
                        notes.add(request.text)
                        results += ToolResult(ToolNames.NOTES, "Note saved", "Saved to the user's notes (Notes page): \"${request.text}\".")
                    }
                    ToolRequest.ListNotes -> results += listNotes()
                    is ToolRequest.SearchNotes -> {
                        // (3.0.2) With no note holding those very words, what you keep is searched, notes first.
                        if (notes.search(request.query).isNotEmpty()) results += searchNotes(request.query)
                        else look(ToolRequest.Kept(request.query, setOf(RecallPlace.NOTES), "notes"), chat, passages, results)
                    }
                    is ToolRequest.Calendar -> results += agenda(request)
                    is ToolRequest.Define -> define(request.words)?.let { results += it }
                    is ToolRequest.Library -> {
                        val found = library.search(request.query)
                        passages += found
                        // (3.0.2) Said, or the model may answer as if it had been there.
                        if (found.isEmpty()) results += ToolResult(
                            "library", "Nothing in your library about “${request.query.take(60)}”",
                            "The user's library was searched for \"${request.query}\" and has nothing about it. Say so; if you answer from what you know, say that too, and name no document."
                        )
                    }
                    is ToolRequest.Kept -> look(request, chat, passages, results)
                    is ToolRequest.Lobster -> results += lobster(request.text)
                    is ToolRequest.Remember -> results += remember(request.text)
                    is ToolRequest.Forget -> results += forget(request.text)
                    ToolRequest.ListMemories -> results += listMemories()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Log.w(TAG, "Tool failed: ${request::class.simpleName}", e)
            }
        }
        return Outcome(results, passages)
    }

    /** (3.0.2) Looks in what you keep, and says plainly when it isn't there, or is somewhere other than asked. */
    private suspend fun look(r: ToolRequest.Kept, chat: String?, passages: MutableList<LibraryPassage>, results: MutableList<ToolResult>) {
        val k = kept.find(r.query, r.places, chat)
        passages += Recall.passages(k.found)
        val private = KeptSearch.privately(k.privateProjects)
        when {
            k.found.isEmpty() -> results += ToolResult(
                ToolNames.KEPT, "Nothing in what you keep about “${r.query.take(60)}”" + if (k.privateProjects > 0) " (private projects aren't read)" else "",
                "The user's ${r.name} and everything else they keep here were searched for \"${r.query}\", and nothing was found.$private " +
                    "Say so plainly. Don't say what their writing says, and don't name a document: there isn't one."
            )
            k.elsewhere -> results += ToolResult(
                ToolNames.KEPT, "Not in your ${r.name}; found in ${KeptSearch.from(k.found)}",
                "Nothing was found in the user's ${r.name}; the passages come from elsewhere in what they keep (${KeptSearch.from(k.found)}).$private Say so."
            )
        }
    }

    private fun isDirect(r: ToolRequest): Boolean =
        r is ToolRequest.Lobster || r is ToolRequest.Remember || r is ToolRequest.Forget || r is ToolRequest.ListMemories ||
            // (1.59) "Check my working" is asked for in so many words, and only reads your own lines.
            (r is ToolRequest.Computed && r.result.tool == ToolNames.WORKING)

    private suspend fun remember(text: String): ToolResult {
        val saved = memory.add(text)
        val note = if (memory.enabled.value) "" else " Memory is switched off in Settings, so it won't be used until it's on again."
        return ToolResult(
            ToolNames.MEMORY, "Remembered",
            "Saved to the user's memory (Settings → Memory): \"${saved.text}\".$note Acknowledge it in a few words."
        )
    }

    private suspend fun forget(text: String): ToolResult {
        val gone = memory.forget(text)
        return if (gone != null) {
            ToolResult(ToolNames.MEMORY, "Forgotten", "Deleted from the user's memory: \"${gone.text}\". Confirm in a few words.")
        } else {
            ToolResult(
                ToolNames.MEMORY, "Nothing matched",
                "No saved memory matched \"$text\". Say so, and that Settings → Memory lists everything kept."
            )
        }
    }

    private suspend fun listMemories(): ToolResult {
        val all = memory.all()
        if (all.isEmpty()) {
            return ToolResult(
                ToolNames.MEMORY, "No memories yet",
                "Nothing is saved about the user yet. They can say \"remember that …\" or add facts in Settings → Memory."
            )
        }
        val list = all.take(40).joinToString("\n") { "- ${it.text}" }
        return ToolResult(
            ToolNames.MEMORY, "${all.size} memories",
            "Everything saved about the user (their own words), newest first:\n$list\nList them plainly; they can be edited in Settings → Memory."
        )
    }

    /** Puts the request in the Lobster's mailbox; its catch comes back on the Lobster page. */
    private suspend fun lobster(text: String): ToolResult {
        if (!mailbox.isReady) {
            return ToolResult(
                ToolNames.LOBSTER, "The Lobster isn't set up",
                "The user asked the SlothLobster to do something, but it isn't set up yet (Lobster page). Say so briefly."
            )
        }
        val lower = text.lowercase()
        val kind = when {
            Regex("https?://").containsMatchIn(text) -> OrderKind.FETCH
            Regex("\\b(watch|keep an eye|let me know when|tell me when|alert me|track)\\b").containsMatchIn(lower) -> OrderKind.WATCH
            Regex("\\b(brief|briefing|round-?up|every morning|daily)\\b").containsMatchIn(lower) -> OrderKind.BRIEF
            else -> OrderKind.RESEARCH
        }
        val deep = Regex("\\b(deep|in depth|in-depth|thorough|overnight|detailed)\\b").containsMatchIn(lower)
        try {
            mailbox.send(kind, text, deep = deep && kind == OrderKind.RESEARCH)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            return ToolResult(
                ToolNames.LOBSTER, "Couldn't reach the Lobster's mailbox",
                "The order couldn't be put in the SlothLobster's mailbox (${e.message ?: "folder not writable"}). Say so briefly."
            )
        }
        val what = kind.label.lowercase() + if (deep && kind == OrderKind.RESEARCH) " (deep, overnight)" else ""
        return ToolResult(
            ToolNames.LOBSTER, "Sent to the Lobster 🦞",
            "The request went to the SlothLobster's mailbox as a $what order; what it finds will appear on the " +
                "Lobster page. Tell the user it's on its way in one short sentence, and don't answer the request yourself."
        )
    }

    private fun timer(t: ToolRequest.Timer): ToolResult = clock.timer(t.seconds, t.message)

    private fun alarm(a: ToolRequest.Alarm): ToolResult = clock.alarm(a.hour, a.minute, a.message)

    private fun listNotes(): ToolResult {
        val all = notes.notes.value
        if (all.isEmpty()) return ToolResult(ToolNames.NOTES, "No notes yet", "The user has no notes yet. They can say \"take a note: …\".")
        val shown = all.take(MAX_NOTES)
        val more = if (all.size > shown.size) " (newest ${shown.size} of ${all.size})" else ""
        return ToolResult(
            ToolNames.NOTES,
            "${all.size} note${if (all.size == 1) "" else "s"}",
            "The user's notes$more, newest first:\n" + shown.joinToString("\n") { "• ${dated(it)}" },
            // (2.58) Read notes holding outside text make the chat hold it too.
            outside = shown.any { it.outside }
        )
    }

    private fun searchNotes(query: String): ToolResult {
        val found = notes.search(query).take(MAX_NOTES)
        return if (found.isEmpty()) ToolResult(ToolNames.NOTES, "No notes about \"$query\"", "None of the user's notes mention \"$query\".")
        else ToolResult(
            ToolNames.NOTES,
            "${found.size} note${if (found.size == 1) "" else "s"} about \"$query\"",
            "The user's notes about \"$query\":\n" + found.joinToString("\n") { "• ${dated(it)}" },
            outside = found.any { it.outside }
        )
    }

    private fun dated(n: Note): String =
        "${DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(n.createdAt))}: ${n.plain.take(400)}"

    private suspend fun agenda(c: ToolRequest.Calendar): ToolResult {
        if (!settings.calendarOn.value || !calendar.hasPermission) {
            return ToolResult(
                ToolNames.CALENDAR, "Calendar not connected",
                "The app can't read the user's calendar yet. Tell them to switch on Settings → Assistant → Read my calendar."
            )
        }
        val events = calendar.events(c.from, c.days)
        if (events.isEmpty()) return ToolResult(ToolNames.CALENDAR, "Nothing on ${c.label}", "The user's calendar has nothing for ${c.label}.")
        return ToolResult(
            ToolNames.CALENDAR,
            "${events.size} event${if (events.size == 1) "" else "s"} ${if (c.days == 1) "on" else "in"} ${c.label}",
            "The user's calendar for ${c.label}:\n" + events.joinToString("\n") { "• ${calendar.describe(it)}" }
        )
    }

    private suspend fun define(words: List<String>): ToolResult? = withContext(Dispatchers.IO) {
        val lines = words.mapNotNull { w ->
            val found = dictionary.lookup(w) ?: return@mapNotNull null
            val entries = found.entries.take(3).joinToString(" | ") { e ->
                val head = if (e.traditional == e.simplified) e.simplified else "${e.simplified} (${e.traditional})"
                "$head ${e.pinyin}${if (e.jyutping.isNotBlank()) " / ${e.jyutping}" else ""}: ${e.definitions.take(4).joinToString("; ")}"
            }
            when {
                entries.isNotEmpty() -> entries
                found.cantoneseReading != null -> "$w (Cantonese ${found.cantoneseReading}): " +
                    found.characters.joinToString("; ") { "${it.simplified} ${it.definitions.firstOrNull().orEmpty()}" }
                else -> null
            }
        }
        if (lines.isEmpty()) null
        else ToolResult(ToolNames.DICTIONARY, "Dictionary: ${words.joinToString(", ")}", "From CC-CEDICT:\n" + lines.joinToString("\n") { "• $it" })
    }


    private companion object {
        const val TAG = "ToolRunner"
        const val MAX_NOTES = 20
    }
}
