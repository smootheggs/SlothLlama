package app.localmind.assistant.ui.trading

import app.localmind.assistant.data.files.yourPrefs
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.localmind.assistant.data.ask.AskInbox
import app.localmind.assistant.data.ask.LaunchRequest
import app.localmind.assistant.data.attachments.AttachmentStore
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateMapOf
import app.localmind.assistant.data.desk.DeskStore
import app.localmind.assistant.data.desk.PriceBundle
import app.localmind.assistant.data.trading.IdeaBook
import dagger.hilt.android.qualifiers.ApplicationContext
import app.localmind.assistant.domain.persona.BuiltInPersonas
import app.localmind.assistant.domain.trading.Idea
import app.localmind.assistant.domain.trading.IdeaCard
import app.localmind.assistant.domain.desk.RuleCard
import app.localmind.assistant.domain.trading.IdeaDraft
import app.localmind.assistant.domain.trading.IdeaStats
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

/** SlothDesk's Ideas and Calculators tabs: the idea book and the desk calculators. */
@HiltViewModel
class TradingViewModel @Inject constructor(
    @ApplicationContext context: Context,
    private val book: IdeaBook,
    private val askInbox: AskInbox,
    private val attachments: AttachmentStore,
    private val desk: DeskStore
) : ViewModel() {

    /** The calculators' last inputs, kept between visits (on this tablet only, not in backups). */
    val inputs = CalcInputs(context.yourPrefs("trading_inputs"))

    /** The latest numbers SlothDesk has that the calculators can start from. */
    val deskFacts: StateFlow<DeskFacts?> = desk.prices
        .map { b -> b?.let { DeskFacts.from(it) } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** The trade ideas (the path's ideas live on the Desk's front). */
    val ideas: StateFlow<List<Idea>> = book.ideas
        .map { list -> list.filter { !it.onPath } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val stats: StateFlow<IdeaStats> = ideas
        .map { IdeaStats.of(it, LocalDate.now()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, IdeaStats.of(emptyList(), LocalDate.now()))
    val draft: StateFlow<IdeaDraft?> = book.draft

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    init {
        viewModelScope.launch { book.load() }
        viewModelScope.launch { runCatching { desk.load() } }
    }

    fun newIdea() = book.setDraft(IdeaDraft(reviewOn = LocalDate.now().plusMonths(1).toString()))

    /** A new idea for the path (1.49): in your words, with a review in three months. [from] names a story that started it. */
    fun newPathIdea(from: String = "") =
        book.setDraft(IdeaDraft(kind = "rule", from = from.take(300), reviewOn = LocalDate.now().plusMonths(3).toString()))

    /**
     * A Trader reply's idea card, into the editor. Returns false when the reply has no card.
     * (2.58) [outside]: the reply's chat held outside text; the idea keeps that mark.
     */
    fun draftFrom(reply: String, outside: Boolean = false): Boolean {
        val d = IdeaCard.parse(reply) ?: return false
        book.setDraft(d.copy(reviewOn = LocalDate.now().plusMonths(1).toString(), outside = outside))
        return true
    }

    fun editDraft(d: IdeaDraft) = book.setDraft(d)

    /**
     * A Trader reply's rule card (1.49), kept on the idea that asked for a draft (or a new idea
     * named after it). Only the card's text is kept; the Desk reads and checks it. False when
     * the reply has no card. (2.95.10) [outside]: as in [draftFrom].
     */
    fun offerRuleCard(reply: String, outside: Boolean): Boolean {
        if (!RuleCard.has(reply)) return false
        viewModelScope.launch { book.offerRuleCard(reply.take(RuleCard.MAX_CHARS), RuleCard.parse(reply).name, outside) }
        return true
    }

    fun cancelDraft() = book.setDraft(null)

    fun saveDraft() {
        val d = draft.value ?: return
        if (!canSave(d)) return
        viewModelScope.launch {
            val idea = book.add(d)
            book.setDraft(null)
            if (idea.onPath) {
                book.setFocus(idea.id)
                _message.value = "Saved as you wrote it. Next: a rule to test it with."
            } else {
                _message.value = "Saved. The thesis and levels are fixed now; add notes as it plays out."
            }
        }
    }

    fun addNote(idea: Idea, text: String) {
        viewModelScope.launch { book.addNote(idea.id, text) }
    }

    fun setReviewOn(idea: Idea, date: String) {
        viewModelScope.launch { book.setReviewOn(idea.id, date) }
    }

    fun close(idea: Idea, outcome: String, reason: String, exit: String, whatHappened: String, lesson: String) {
        viewModelScope.launch {
            book.close(idea.id, outcome, reason, exit.trim().replace(",", "").toDoubleOrNull(), whatHappened, lesson)
            _message.value = "Reviewed"
        }
    }

    fun delete(idea: Idea) {
        viewModelScope.launch { book.delete(idea.id) }
    }

    /** The Trader takes the other side of an idea, before or after: (2.1) the words it's asked with. */
    fun ideaPrompt(idea: Idea): String = if (idea.isOpen) {
        "Challenge this idea as a senior trader would: is the thesis clear, is \"wrong if\" specific enough, " +
            "do the levels fit the horizon, what am I missing, and how would I pitch it to a client? Use only the numbers in it."
    } else {
        "Review this closed idea with me: was I right for the reason I gave, what should I have seen earlier, " +
            "and what's the one habit to keep or change? Use only the numbers in it."
    }

    /** (2.1) A chat about [idea] with [personaId], [prompt] sent (an empty one waits in the box). */
    fun askIdea(idea: Idea, personaId: String, prompt: String) = ask(prompt, "Idea: ${idea.instrument}", idea.asText(), personaId, own = !idea.outside)

    /** A calculator's inputs and results, to be explained (the sums are already done): the words it's asked with. */
    val numbersPrompt: String =
        "Explain these numbers the way you would to a client, and what a trader would watch in them. " +
            "They're already worked out: use them as they are and don't calculate new ones."

    /** (2.1) A chat about a calculator's numbers with [personaId]. */
    fun askNumbers(title: String, text: String, personaId: String, prompt: String) = ask(prompt, title, text, personaId)

    private fun ask(prompt: String, title: String, text: String, personaId: String = BuiltInPersonas.TRADER.id, own: Boolean = true) {
        askInbox.post(
            LaunchRequest.Shared(
                prompt = prompt, document = attachments.textDocument(title, text, own = own), personaId = personaId, send = prompt.isNotBlank()
            )
        )
    }

    fun clearMessage() {
        _message.value = null
    }

    companion object {
        /** A trade idea needs what it's on, why, and what would prove it wrong; an idea for the path, the idea itself. */
        fun canSave(d: IdeaDraft) =
            if (d.kind == "rule") d.thesis.isNotBlank() else d.instrument.isNotBlank() && d.thesis.isNotBlank() && d.wrongIf.isNotBlank()
    }
}

/** A latest value from SlothDesk's prices, with its date. */
data class DeskFact(val value: Double, val date: String)

/** What the calculators can borrow from SlothDesk: the 3-month T-bill and USD/JPY. */
data class DeskFacts(val usdRate: DeskFact?, val usdJpy: DeskFact?) {
    companion object {
        fun from(b: PriceBundle): DeskFacts {
            fun last(name: String, closes: Boolean): DeskFact? {
                val s = b.series[name] ?: return null
                val v = (if (closes) s.closes else s.values).lastOrNull() ?: return null
                val d = s.dates.lastOrNull() ?: return null
                return DeskFact(v, d)
            }
            return DeskFacts(usdRate = last("DTB3", closes = false), usdJpy = last("USDJPY", closes = true))
        }
    }
}

/**
 * The calculators' inputs as text, kept in a small settings file so the numbers are still there
 * next time. Reading one inside a composable follows its changes.
 */
class CalcInputs(private val prefs: SharedPreferences) {
    private val values = mutableStateMapOf<String, String>().apply {
        prefs.all.forEach { (k, v) -> (v as? String)?.let { put(k, it) } }
    }

    fun get(key: String, default: String = ""): String = values[key] ?: default

    fun set(key: String, value: String) {
        values[key] = value
        prefs.edit().putString(key, value).apply()
    }

    /** True once you've typed something for [key] (so a borrowed number doesn't overwrite it). */
    fun has(key: String): Boolean = key in values
}
