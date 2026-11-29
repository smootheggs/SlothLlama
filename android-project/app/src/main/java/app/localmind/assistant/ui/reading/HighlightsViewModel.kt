package app.localmind.assistant.ui.reading

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.localmind.assistant.data.ask.AskInbox
import app.localmind.assistant.data.ask.LaunchRequest
import app.localmind.assistant.data.attachments.AttachmentStore
import app.localmind.assistant.data.dictionary.ChineseDictionary
import app.localmind.assistant.data.reading.HighlightStore
import app.localmind.assistant.data.study.FlashcardRepository
import app.localmind.assistant.data.study.StudyLanguage
import app.localmind.assistant.domain.persona.SpeechLanguage
import app.localmind.assistant.domain.reading.Highlight
import app.localmind.assistant.domain.reading.Highlights
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/** Highlights that come back (1.66): today's few in the paper, and all of them in the Library. */
@HiltViewModel
class HighlightsViewModel @Inject constructor(
    private val store: HighlightStore,
    private val dictionary: ChineseDictionary,
    private val flashcards: FlashcardRepository,
    private val attachments: AttachmentStore,
    private val askInbox: AskInbox
) : ViewModel() {

    val all: StateFlow<List<Highlight>> = store.all

    /** Those due this morning (at most three), the longest-waiting first. */
    val due: StateFlow<List<Highlight>> = store.all.map { Highlights.due(it, today()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Highlights.due(store.all.value, today()))

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun today(): Long = LocalDate.now().toEpochDay()

    fun remembered(h: Highlight) = store.remembered(h.id)

    fun again(h: Highlight) = store.again(h.id)

    fun remove(h: Highlight) = store.remove(h.id)

    /** A Chinese passage as a card: the passage, its Pinyin, and where it's from. */
    fun makeCard(h: Highlight) {
        viewModelScope.launch {
            val term = h.text.take(80)
            val pinyin = runCatching { dictionary.romanize(term, SpeechLanguage.MANDARIN) }.getOrDefault("")
            val added = flashcards.add(StudyLanguage.from(SpeechLanguage.MANDARIN), term, pinyin, "From ${h.title}".take(120), "")
            _message.value = if (added) "Added to flashcards" else "Already in your flashcards"
        }
    }

    /** A new chat with the Librarian, the passage attached as a document and a question in the box. */
    fun askLibrarian(h: Highlight) {
        val document = attachments.textDocument("A passage from ${h.title}".take(120), h.text)
        askInbox.post(
            LaunchRequest.Shared(
                prompt = "What does this passage say, and why might it matter? Connect it to the book if you can.",
                document = document,
                personaId = "persona-librarian"
            )
        )
    }

    fun clearMessage() {
        _message.value = null
    }
}
