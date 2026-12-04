package app.localmind.assistant.ui.practice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.localmind.assistant.data.study.FlashcardRepository
import app.localmind.assistant.data.study.StudyLanguage
import app.localmind.assistant.data.tutor.MistakeLog
import app.localmind.assistant.domain.tutor.Habit
import app.localmind.assistant.domain.tutor.Mistake
import app.localmind.assistant.domain.tutor.MistakeRules
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** (1.91) Learn → Practice: the mistake log, the habits worth a card, and (1.92) scenarios. */
@HiltViewModel
class PracticeViewModel @Inject constructor(
    private val log: MistakeLog,
    private val cards: FlashcardRepository
) : ViewModel() {
    val mistakes: StateFlow<List<Mistake>> = log.mistakes
    val worth: StateFlow<List<Habit>> = log.mistakes.map(MistakeRules::worthACard)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MistakeRules.worthACard(log.mistakes.value))

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    /** A flashcard from a habit: the corrected sentence, why, and what you wrote as the example. */
    fun card(habit: Habit) = card(habit.latest, habit.mistakes.map { it.id }.toSet())

    fun card(m: Mistake, ids: Set<String> = setOf(m.id)) {
        viewModelScope.launch {
            val added = cards.add(
                language = StudyLanguage.fromCode(m.language),
                term = m.corrected.take(200),
                pronunciation = "",
                meaning = m.why.ifBlank { "Fix: ${m.fix}" }.take(300),
                example = "You wrote: ${m.said}".take(400)
            )
            log.markCarded(ids)
            _message.value = if (added) "Added to flashcards" else "Already in your flashcards"
        }
    }

    fun delete(m: Mistake) = log.delete(m.id)

    fun clear() = log.clear()

    fun clearMessage() {
        _message.value = null
    }
}
