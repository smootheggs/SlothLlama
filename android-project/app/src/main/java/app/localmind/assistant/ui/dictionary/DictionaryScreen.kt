package app.localmind.assistant.ui.dictionary

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.data.dictionary.DictionaryEntry
import app.localmind.assistant.data.words.WordPage
import app.localmind.assistant.domain.persona.SpeechLanguage
import app.localmind.assistant.domain.words.WordFinder
import app.localmind.assistant.domain.words.WordLanguage
import app.localmind.assistant.ui.common.Room
import app.localmind.assistant.ui.common.SectionLabel
import app.localmind.assistant.ui.common.SlothChip
import app.localmind.assistant.ui.common.SlothTopBar
import app.localmind.assistant.ui.common.room
import app.localmind.assistant.ui.common.slidingRow
import app.localmind.assistant.ui.common.windowRoom
import app.localmind.assistant.ui.pinyin.SyllableSheet
import app.localmind.assistant.ui.practice.SpeakingPracticeSheet
import app.localmind.assistant.ui.speech.rememberTutorSpeaker
import app.localmind.assistant.ui.theme.SlothPalette as P
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.words.OwnWordContent
import app.localmind.assistant.ui.words.Synonyms
import app.localmind.assistant.ui.words.SynonymsCredit
import app.localmind.assistant.ui.words.WordActions
import app.localmind.assistant.ui.words.WordHit
import app.localmind.assistant.ui.words.WordsViewModel

/**
 * (3.0.6) The Dictionary, in all eight languages: one search, by the word, any form of it, or English. On a wide page
 * the results stay beside the word that's open; otherwise it takes the page, and Back returns to them.
 */
@Composable
fun DictionaryScreen(
    viewModel: WordsViewModel,
    onBack: () -> Unit,
    onReadPhoto: (() -> Unit)? = null,
    /** (1.77) The Pinyin table, from the top bar. */
    onPinyinTable: (() -> Unit)? = null
) {
    val pages by viewModel.pages.collectAsStateWithLifecycle()
    val page = pages.lastOrNull()
    val results by viewModel.results.collectAsStateWithLifecycle()
    // Kept here, so Back finds the results where you left them; a new search starts at its top.
    val list = key(results.query, results.language) { rememberLazyListState() }
    BoxWithConstraints(Modifier.fillMaxSize().background(P.Canvas)) {
        val space = room()
        val wide = space.wide
        BackHandler(enabled = pages.size > 1 || page != null && !wide) { viewModel.back() }
        Column(Modifier.fillMaxSize()) {
            SlothTopBar(
                title = if (wide || page == null) "Dictionary" else page.word, subtitle = if (wide || page == null) "Offline, in your eight languages" else page.language.label,
                onBack = { if (pages.size > 1 || page != null && !wide) viewModel.back() else { viewModel.closeAll(); onBack() } }
            ) {
                // (1.64) Look up the words in a photo: a menu, a sign, a page.
                if (onPinyinTable != null) IconButton(onClick = onPinyinTable) {
                    Icon(Icons.Outlined.GridView, contentDescription = "Pinyin table", tint = P.Text)
                }
                if (onReadPhoto != null) IconButton(onClick = onReadPhoto) {
                    Icon(Icons.Outlined.PhotoCamera, contentDescription = "Read a photo", tint = P.Text)
                }
            }
            if (wide) Row(Modifier.fillMaxSize()) {
                SearchColumn(viewModel, page, list, Modifier.width(if (space == Room.ULTRA) 440.dp else 360.dp).fillMaxHeight())
                VerticalDivider(color = P.Border)
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                    if (page != null) OpenWord(viewModel, page, Modifier.widthIn(max = 760.dp).fillMaxSize())
                    else Box(Modifier.padding(32.dp)) { Hint("Pick a word to see its meanings, synonyms and more.") }
                }
            }
            else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                val one = Modifier.widthIn(max = 760.dp).fillMaxSize()
                if (page != null) OpenWord(viewModel, page, one) else SearchColumn(viewModel, null, list, one)
            }
        }
    }
}

/** The languages, the search, and what it found. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchColumn(viewModel: WordsViewModel, open: WordPage?, list: LazyListState, modifier: Modifier) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val language by viewModel.language.collectAsStateWithLifecycle()
    val available by viewModel.available.collectAsStateWithLifecycle()
    val focus = remember { FocusRequester() }
    LaunchedEffect(available) { if (available == true && query.isEmpty() && open == null) runCatching { focus.requestFocus() } }
    Column(modifier.padding(horizontal = 16.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 52.dp).clip(SlothShapes.Card).background(P.Elevated).padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Outlined.Search, contentDescription = null, tint = P.Faint, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            BasicTextField(
                value = query, onValueChange = viewModel::onQuery, singleLine = true, enabled = available != false,
                textStyle = SlothType.Heading.copy(color = P.Text, fontWeight = FontWeight.Normal), cursorBrush = SolidColor(P.Accent),
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
                modifier = Modifier.weight(1f).focusRequester(focus).semantics { contentDescription = "Search the dictionary" },
                decorationBox = { inner ->
                    Box {
                        if (query.isEmpty()) Text(hintFor(language), color = P.Faint, style = SlothType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        inner()
                    }
                }
            )
            if (query.isNotEmpty()) IconButton(onClick = { viewModel.onQuery("") }) { Icon(Icons.Outlined.Close, contentDescription = "Clear", tint = P.Faint, modifier = Modifier.size(20.dp)) }
        }
        val chips: @Composable () -> Unit = {
            // The one chosen is in sight, on a phone where they slide.
            val chosen = remember { BringIntoViewRequester() }
            LaunchedEffect(language) { chosen.bringIntoView() }
            SlothChip("All", on = language == null) { viewModel.pick(null) }
            WordLanguage.entries.forEach { l -> SlothChip(l.label, on = language == l, if (language == l) Modifier.bringIntoViewRequester(chosen) else Modifier) { viewModel.pick(l) } }
        }
        // On a phone they'd take three lines from the results.
        if (windowRoom().phone) Row(Modifier.slidingRow().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) { chips() }
        else FlowRow(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) { chips() }
        when {
            available == false -> Hint("This build doesn't include the dictionaries. They're added when GitHub builds the app.")
            query.isBlank() -> Hint("Type a word, any form of it, or the English for it: “ging” finds gehen, “happy” finds glücklich. Chinese also by pinyin (nihao, ni3 hao3), Japanese by romaji (taberu).")
            results.query == query.trim() && results.done && results.hits.isEmpty() -> Hint("No matches for “${query.trim()}”" + (language?.let { " in ${it.label}." } ?: "."))
            else -> LazyColumn(state = list, contentPadding = PaddingValues(bottom = 32.dp)) {
                results.hits.forEachIndexed { i, hit ->
                    if (language == null && (i == 0 || results.hits[i - 1].language != hit.language)) item(key = "l:${hit.language}") { SectionLabel(hit.language.label, Modifier.padding(start = 8.dp, top = 12.dp, bottom = 2.dp)) }
                    item(key = "$i:${hit.language}:${hit.word}") { HitRow(hit, on = open != null && open.language == hit.language && open.word == hit.word.substringBefore(" / ")) { viewModel.open(hit) } }
                }
            }
        }
    }
}

private fun hintFor(l: WordLanguage?) = when (l) {
    null -> "A word, or the English for it"
    WordLanguage.ENGLISH -> "An English word"
    WordLanguage.MANDARIN -> "汉字, pinyin or English"
    WordLanguage.CANTONESE -> "漢字, pinyin or English"
    WordLanguage.JAPANESE -> "日本語, romaji or English"
    else -> "${l.label} or English"
}

@Composable
private fun HitRow(hit: WordHit, on: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(SlothShapes.Row).background(if (on) P.AccentSoft else P.Canvas)
            .clickable(role = Role.Button, onClick = onClick).semantics(mergeDescendants = true) { selected = on }.padding(horizontal = 8.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(hit.word, color = P.Text, style = SlothType.Heading.copy(fontWeight = FontWeight.Medium))
            if (hit.hint.isNotEmpty()) Text(hit.hint, color = P.Faint, style = SlothType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (hit.gloss.isNotEmpty()) Text(hit.gloss, color = P.Muted, style = SlothType.Small, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** The word that's open. Chinese and Japanese keep the pages they had, with their synonyms added. */
@Composable
private fun OpenWord(viewModel: WordsViewModel, page: WordPage, modifier: Modifier) {
    val style by viewModel.style.collectAsStateWithLifecycle()
    val speaker = rememberTutorSpeaker()
    var practise by remember { mutableStateOf<String?>(null) }
    var tones by remember { mutableStateOf<Pair<String, Int>?>(null) }
    val speech = page.language.speech
    val onSpeak: ((String) -> Unit)? = speech?.let { l -> { text: String -> speaker.speak(text, l) } }
    val actions = WordActions(
        onWord = { l, w -> viewModel.open(l, WordFinder.bare(w), onTop = true) }, onSpeak = onSpeak,
        onSave = if (speech == null) null else ({ e -> viewModel.save(page.language, e) })
    )
    val synonyms: @Composable () -> Unit = {
        if (page.groups.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Synonyms(page.language, page.groups, actions)
            SynonymsCredit(page.language)
        }
    }
    val pad = Modifier.padding(horizontal = 20.dp).padding(top = 16.dp, bottom = 32.dp)
    key(page) {
        when (page) {
            is WordPage.Own -> OwnWordContent(page, style.script, actions, modifier.verticalScroll(rememberScrollState()).then(pad))
            is WordPage.Chinese -> WordLookupContent(
                page.lookup, style.script, speech!!, onSpeak = { onSpeak?.invoke(it) }, onPractise = { practise = it }, onSave = { viewModel.save(page.language, it) },
                onSyllable = { s, t -> tones = s to t }, modifier = modifier.verticalScroll(rememberScrollState()).then(pad), extra = synonyms
            )
            is WordPage.Japanese -> Box(modifier) { JapaneseWordContent(page.found, onSpeak = { onSpeak?.invoke(it) }, onSave = viewModel::save, pad = pad, extra = synonyms) }
        }
    }
    tones?.let { (syllable, tone) -> SyllableSheet(syllable = syllable, tone = tone, onDismiss = { tones = null }) }
    practise?.let { target -> SpeakingPracticeSheet(target = target, language = speech!!, speaker = speaker, onDismiss = { practise = null }) }
}

@Composable
internal fun ResultRow(
    entry: DictionaryEntry,
    script: app.localmind.assistant.domain.persona.ChineseScript,
    language: SpeechLanguage,
    onClick: () -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(SlothShapes.Field)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(entry.headword(script, language), color = P.Text, lineHeight = 24.sp, fontSize = 22.sp)
            Spacer(Modifier.width(10.dp))
            Text(entry.reading(language), color = P.Accent, fontSize = 14.sp, modifier = Modifier.padding(bottom = 2.dp))
        }
        Text(
            entry.definitions.joinToString("; "),
            color = P.Muted, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun LanguageChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = SlothShapes.Card
    Text(
        label,
        color = if (selected) P.OnAccent else P.Muted,
        fontSize = 13.sp,
        modifier = Modifier
            .clip(shape)
            .then(if (selected) Modifier.background(P.Accent) else Modifier.border(1.dp, P.Control, shape))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp)
    )
}

@Composable
internal fun Hint(text: String) {
    Text(text, color = P.Faint, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 12.dp, start = 4.dp))
}
