package app.localmind.assistant.ui.write

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.localmind.assistant.data.persona.ChineseStyleStore
import app.localmind.assistant.data.words.WordPage
import app.localmind.assistant.data.words.WordPages
import app.localmind.assistant.domain.persona.SpeechLanguage
import app.localmind.assistant.domain.words.WordAt
import app.localmind.assistant.domain.words.WordLanguage
import app.localmind.assistant.ui.common.MarkdownState
import app.localmind.assistant.ui.common.SlothField
import app.localmind.assistant.ui.common.SlothLink
import app.localmind.assistant.ui.common.SlothTabs
import app.localmind.assistant.ui.theme.SlothPalette as P
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.words.ComesFrom
import app.localmind.assistant.ui.words.Meanings
import app.localmind.assistant.ui.words.Opposites
import app.localmind.assistant.ui.words.Synonyms
import app.localmind.assistant.ui.words.Translate
import app.localmind.assistant.ui.words.WordActions
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the editor and the Words panel beside it share: whether it's open, the editor itself, and the word it's about. */
@Stable
class WordsBeside(open: Boolean, private val onOpen: (Boolean) -> Unit) {
    var open by mutableStateOf(open)
        private set
    var editor by mutableStateOf<MarkdownState?>(null)
    /** Where the word is in the text. */
    var word by mutableStateOf<IntRange?>(null)
    /** The panel's own field is the one being typed in. */
    var typing by mutableStateOf(false)
    /** Open, but find has its place, or the keyboard (a phone, or a small window). */
    var covered by mutableStateOf(false)
    /** Goes up each time what's over it is asked to go, so the panel can be seen. */
    var wanted by mutableIntStateOf(0)
        private set

    /** Its key: opens it, closes it, or when something is over it, puts that away. */
    fun press() { if (covered) wanted++ else toggle() }

    fun toggle() {
        open = !open
        onOpen(open)
        if (open) wanted++
        if (!open) { word = null; typing = false }
    }
}

@Composable
fun rememberWordsBeside(): WordsBeside {
    var kept by rememberSaveable { mutableStateOf(false) }
    return remember { WordsBeside(kept) { kept = it } }
}

/** What the panel shows. [asked]: the word looked up; [page]: null when it isn't in the dictionary. */
data class WordsUi(
    val asked: String = "", val language: WordLanguage? = null, val page: WordPage? = null,
    /** Typed in the panel's field, rather than found at the cursor. */
    val typed: String = "",
    /** Chosen by hand; null: told from the text. */
    val picked: WordLanguage? = null,
    /** The word this one was held in, to go back to. */
    val from: Pair<WordLanguage, String>? = null
)

@HiltViewModel
class WordsPanelViewModel @Inject constructor(private val pages: WordPages, styleStore: ChineseStyleStore) : ViewModel() {
    private val _ui = MutableStateFlow(WordsUi())
    val ui: StateFlow<WordsUi> = _ui.asStateFlow()
    val style = styleStore.style
    private var job: Job? = null

    /** The last language the text was told to be in: a page with three words in it says little. */
    private var last = WordLanguage.ENGLISH

    /** What the word at the cursor was put in place of: its list stays while the cursor stays in it. */
    private var put: Pair<IntRange, String>? = null

    /** Where the word at the cursor is in [text], looked up when it's a new one. */
    suspend fun follow(text: String, start: Int, end: Int): IntRange? {
        put?.let { (r, w) ->
            if (r.last < text.length && text.substring(r) == w && start >= r.first && end <= r.last + 1) return r
            put = null
        }
        val at = maxOf(start, end)
        val picked = _ui.value.picked
        val language = picked ?: WordAt.language(text, at)?.also { last = it } ?: last
        val range = (if (language.own || start != end) WordAt.range(text, start, end, language) else pages.rangeWithoutSpaces(text, at, language)) ?: return null
        val word = text.substring(range)
        if (_ui.value.typed.isEmpty() && (word != _ui.value.asked || _ui.value.from != null || _ui.value.language != language && picked != null)) show(language, word, others = picked == null && language.own)
        return range
    }

    private fun show(language: WordLanguage, word: String, others: Boolean, from: Pair<WordLanguage, String>? = null) {
        job?.cancel()
        job = viewModelScope.launch {
            // A word of another language on the page (a German one in English) is looked for there when its own doesn't have it.
            val tries = if (others) listOf(language) + WordLanguage.entries.filter { it.own && it != language } else listOf(language)
            val page = tries.firstNotNullOfOrNull { l -> runCatching { pages.page(l, word) }.getOrNull() }
            _ui.update { it.copy(asked = word, language = page?.language ?: language, page = page, from = from) }
        }
    }

    fun type(word: String) {
        _ui.update { it.copy(typed = word) }
        job?.cancel()
        val w = word.trim()
        if (w.isEmpty()) { _ui.update { it.copy(asked = "", page = null) }; return }
        val picked = _ui.value.picked
        val language = picked ?: if (w.any(WordAt::unspaced)) WordAt.language(w, w.length) ?: last else last.takeIf { it.own } ?: WordLanguage.ENGLISH
        show(language, w, others = picked == null && language.own)
    }

    fun look(language: WordLanguage, word: String, back: Boolean = false) {
        val u = _ui.value
        show(language, word.substringBefore(" ("), others = false, from = if (back) null else u.language?.let { it to u.asked })
    }

    fun pick(language: WordLanguage?) {
        put = null
        _ui.update { it.copy(picked = language, asked = "") }
        if (_ui.value.typed.isNotEmpty()) type(_ui.value.typed)
    }

    /** [word] in place of [range] in the editor, or at the cursor for a word typed in the panel; where it is now. */
    fun use(editor: MarkdownState, range: IntRange?, word: String): IntRange? {
        val text = editor.value.text
        val at = if (_ui.value.typed.isEmpty()) range?.takeIf { it.last < text.length } ?: return null else null
        val from = at?.first ?: editor.value.selection.min
        val to = at?.let { it.last + 1 } ?: editor.value.selection.max
        val new = WordAt.inPlaceOf(text.substring(from, to), word)
        editor.put(new, from, to)
        // The document may be as long as one can be: then nothing was put.
        if (editor.value.text.length != text.length - (to - from) + new.length || new.isEmpty()) return at
        val now = from until from + new.length
        if (at != null) put = now to new
        return now
    }

    fun closed() { job?.cancel(); put = null; _ui.update { WordsUi(picked = it.picked) } }
}

/**
 * (3.0.6) Words, beside the page in Write: the word at the cursor's synonyms, meaning, and translations. Tap one to put
 * it in the text (undo takes it back), hold it to look it up.
 */
@Composable
fun WordsPanel(words: WordsBeside, modifier: Modifier, vm: WordsPanelViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val style by vm.style.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(0) }
    val editor = words.editor
    val value = editor?.value
    DisposableEffect(Unit) { onDispose { words.typing = false } }
    LaunchedEffect(words.open) { if (!words.open) vm.closed() }
    LaunchedEffect(value?.text, value?.selection, ui.picked, ui.typed.isEmpty()) {
        if (value == null) { words.word = null; return@LaunchedEffect }
        // Not at each letter typed.
        delay(FOLLOW_MS)
        words.word = vm.follow(value.text, value.selection.min, value.selection.max).takeIf { ui.typed.isEmpty() }
    }
    val actions = WordActions(
        onWord = { _, w -> editor?.let { e -> words.word = vm.use(e, words.word, w) } },
        onHold = { l, w -> vm.look(l, w) }
    )
    Column(modifier.background(P.Canvas).verticalScroll(rememberScrollState()).padding(start = 14.dp, end = 14.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Words", style = SlothType.Heading, color = P.Text, modifier = Modifier.weight(1f).semantics { heading() })
            LanguagePick(ui, vm::pick)
            IconButton(onClick = { vm.closed(); words.toggle() }) { Icon(Icons.Outlined.Close, contentDescription = "Close Words", tint = P.Muted) }
        }
        SlothField(ui.typed, vm::type, "Look up any word", Modifier.onFocusChanged { words.typing = it.hasFocus }, max = 60)
        val page = ui.page
        when {
            ui.asked.isEmpty() -> Text("Put the cursor in a word, or select one.", color = P.Muted, style = SlothType.Body)
            page == null -> Text("“${ui.asked}” isn't in the ${ui.language?.label.orEmpty()} dictionary.", color = P.Muted, style = SlothType.Body)
            else -> {
                ui.from?.let { (l, w) -> SlothLink("‹ Back to $w") { vm.look(l, w, back = true) } }
                Text(page.word, color = P.Text, style = SlothType.Title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (page is WordPage.Own) ComesFrom(page)
                SlothTabs(listOf("Synonyms", "Meaning", "Translate"), tab) { tab = it }
                when (tab) {
                    0 -> {
                        if (page.groups.isEmpty()) Text("No synonyms for this word.", color = P.Muted, style = SlothType.Body)
                        Synonyms(page.language, page.groups, actions, title = false)
                        if (page is WordPage.Own) Opposites(page, actions)
                    }
                    1 -> Meaning(page)
                    else -> Translate(page, style.script, actions)
                }
                if (tab != 1) Text(if (ui.typed.isEmpty()) "Tap a word to put it in the text. Hold it to look it up." else "Tap a word to put it at the cursor. Hold it to look it up.", color = P.Faint, style = SlothType.Small)
            }
        }
    }
}

@Composable
private fun LanguagePick(ui: WordsUi, onPick: (WordLanguage?) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box {
        SlothLink((ui.picked ?: ui.language)?.label ?: "Language") { menu = true }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, modifier = Modifier.background(P.Elevated)) {
            DropdownMenuItem(text = { Text("By the text", color = if (ui.picked == null) P.Accent else P.Text) }, onClick = { menu = false; onPick(null) })
            WordLanguage.entries.forEach { l -> DropdownMenuItem(text = { Text(l.label, color = if (ui.picked == l) P.Accent else P.Text) }, onClick = { menu = false; onPick(l) }) }
        }
    }
}

@Composable
private fun Meaning(page: WordPage) {
    when (page) {
        is WordPage.Own -> Meanings(page.language, page.found.entries, compact = true)
        is WordPage.Chinese -> {
            page.lookup.cantoneseReading?.let { Text(it, color = P.Accent, style = SlothType.Body) }
            page.lookup.entries.forEach { e ->
                Text(e.reading(page.language.speech ?: SpeechLanguage.MANDARIN), color = P.Accent, style = SlothType.Body)
                e.definitions.forEachIndexed { i, d -> Text("${i + 1}  $d", color = P.Text, style = SlothType.Body) }
            }
        }
        is WordPage.Japanese -> page.found.lookup.hits.take(3).forEach { h ->
            Text(h.entry.kana.joinToString(" · "), color = P.Accent, style = SlothType.Body)
            h.entry.senses.forEachIndexed { i, s -> Text("${i + 1}  ${s.g.joinToString("; ")}", color = P.Text, style = SlothType.Body) }
        }
    }
}

private const val FOLLOW_MS = 200L
