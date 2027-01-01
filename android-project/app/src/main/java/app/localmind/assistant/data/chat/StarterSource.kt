package app.localmind.assistant.data.chat

import app.localmind.assistant.data.files.yourPrefs
import android.content.Context
import app.localmind.assistant.data.settings.AssistantSettingsStore
import app.localmind.assistant.data.study.FlashcardRepository
import app.localmind.assistant.data.study.StudyLanguage
import app.localmind.assistant.data.tools.CalendarReader
import app.localmind.assistant.data.tools.NotesStore
import app.localmind.assistant.data.tools.ToolRunner
import app.localmind.assistant.domain.chat.DayPart
import app.localmind.assistant.domain.chat.Starter
import app.localmind.assistant.domain.chat.StarterFacts
import app.localmind.assistant.domain.chat.StarterPools
import app.localmind.assistant.domain.chat.Starters
import app.localmind.assistant.domain.persona.Persona
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

/**
 * (2.29) A new chat's "Try asking", made fresh each time (see [Starters]): the assistant's pool,
 * leaving out what it showed last time, and, when Settings → Assistant → Suggest from my cards,
 * calendar and notes is on and the assistant can use those lookups, up to two ideas from them.
 * Everything is read on the tablet; only the last ideas shown are kept, per assistant.
 */
@Singleton
class StarterSource @Inject constructor(
    @ApplicationContext context: Context,
    private val settings: AssistantSettingsStore,
    private val tools: ToolRunner,
    private val flashcards: FlashcardRepository,
    private val calendar: CalendarReader,
    private val notes: NotesStore,
    // (2.82) Today's queue, as Flashcards counts it.
    private val study: app.localmind.assistant.data.study.StudyBook
) {
    private val prefs = context.yourPrefs(FILE)

    suspend fun forNewChat(persona: Persona): List<Starter> {
        // A persona of your own: its own ideas, or the general assistant's when it has none.
        val pool = StarterPools.forPersona(persona.id)
            ?: Starters.poolOf(persona.starterPrompts).ifEmpty { StarterPools.forPersona(GENERAL).orEmpty() }
        val part = DayPart.at(LocalTime.now().hour)
        val personal = try {
            if (personalAllowed(persona)) Starters.personal(facts(persona), part, general = persona.speech == null) else emptyList()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            emptyList()
        }
        val last = lastShown(persona.id)
        val mix = Starters.mix(pool, personal, part, last, Random(System.nanoTime()))
        remember(persona.id, mix.filter { it.from == null }.map { it.text })
        return mix
    }

    /** The setting is on, and the assistant can look these things up while it answers. */
    private fun personalAllowed(persona: Persona): Boolean =
        settings.personalStarters.value && settings.replyTools.value && tools.enabledFor(persona)

    private suspend fun facts(persona: Persona): StarterFacts {
        val now = System.currentTimeMillis()
        // A tutor's own language's cards; everyone else's, all of them.
        val language = persona.speech?.let { s -> StudyLanguage.entries.firstOrNull { it.speech == s } }
        val cards = flashcards.cards.first()
        study.load()
        val due = app.localmind.assistant.domain.study.Study
            .dueToday(cards, study.state.value, now, LocalDate.now().toString(), if (persona.speech != null) language?.code else null).items.size
        val canReadCalendar = persona.speech == null && settings.calendarOn.value && calendar.hasPermission
        val today = LocalDate.now()
        val left = if (canReadCalendar) calendar.events(today, 1, limit = 30).count { it.end > now } else null
        val tomorrow = if (canReadCalendar) calendar.events(today.plusDays(1), 1, limit = 30).size else null
        val note = if (persona.speech == null) {
            notes.notes.value
                .filter { now - it.updatedAt < RECENT_NOTE_MS && it.ink.isBlank() && it.plain.isNotBlank() }
                .maxByOrNull { it.updatedAt }?.plain
        } else null
        return StarterFacts(
            cardsDue = due,
            cardsLanguage = if (persona.speech != null && due > 0) language?.label else null,
            eventsLeftToday = left,
            eventsTomorrow = tomorrow,
            recentNote = note
        )
    }

    private fun lastShown(personaId: String): Set<String> =
        prefs.getString(key(personaId), null)?.split(SEP)?.filter { it.isNotBlank() }?.toSet().orEmpty()

    private fun remember(personaId: String, texts: List<String>) {
        prefs.edit().putString(key(personaId), texts.joinToString(SEP.toString()).take(MAX_KEPT_CHARS)).apply()
    }

    private fun key(personaId: String) = "last:" + personaId.take(80)

    private companion object {
        const val FILE = "starters"
        const val GENERAL = "persona-general-assistant"
        const val SEP = '\u001F'
        const val MAX_KEPT_CHARS = 2_000
        /** A note written or changed in the last three days can be an idea. */
        const val RECENT_NOTE_MS = 3L * 24 * 60 * 60 * 1000
    }
}
