package app.localmind.assistant.ui.pinyin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.domain.persona.SpeechLanguage
import app.localmind.assistant.domain.pinyin.PinyinTable
import app.localmind.assistant.ui.common.AppMessages
import app.localmind.assistant.ui.common.SlothTabs
import app.localmind.assistant.ui.common.SlothTopBar
import app.localmind.assistant.ui.dictionary.DictionaryViewModel
import app.localmind.assistant.ui.dictionary.WordLookupSheet
import app.localmind.assistant.ui.speech.rememberTutorSpeaker
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType
import kotlinx.coroutines.launch
import app.localmind.assistant.ui.theme.SlothPalette as P

/**
 * (1.77) Every Mandarin syllable by its initial, as on a classroom Pinyin chart. Tap one to hear
 * its four tones, each said with an everyday character from the offline dictionary. (1.79) The
 * tones are the shared [SyllableSheet]; a character there opens its dictionary entry.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PinyinTableScreen(viewModel: PinyinTableViewModel, onBack: () -> Unit) {
    val examples by viewModel.examplesByKey.collectAsStateWithLifecycle()
    val style by viewModel.style.collectAsStateWithLifecycle()
    // (1.79) A character in the tones sheet opens its dictionary entry, to read it or save it.
    val dictionary: DictionaryViewModel = hiltViewModel()
    val lookup by dictionary.lookup.collectAsStateWithLifecycle()
    val dictionaryMessage by dictionary.message.collectAsStateWithLifecycle()
    val speaker = rememberTutorSpeaker()
    LaunchedEffect(dictionaryMessage) {
        dictionaryMessage?.let {
            AppMessages.show(it)
            dictionary.clearMessage()
        }
    }
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val rows = PinyinTable.ROWS
    val shown by remember { derivedStateOf { list.firstVisibleItemIndex.coerceIn(0, rows.lastIndex) } }

    Column(Modifier.fillMaxSize().background(P.Canvas)) {
        SlothTopBar(title = "Pinyin table", subtitle = "Tap a syllable to hear its tones", onBack = onBack)
        SlothTabs(
            items = rows.map { it.initial.ifEmpty { "a e o" } },
            chosen = shown,
            modifier = Modifier.padding(horizontal = 12.dp)
        ) { i -> scope.launch { list.animateScrollToItem(i) } }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                state = list,
                modifier = Modifier.widthIn(max = 900.dp).fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                itemsIndexed(rows, key = { _, row -> row.initial.ifEmpty { "none" } }) { _, row ->
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(row.initial.ifEmpty { "–" }, color = P.Accent, style = SlothType.Display)
                            Text(
                                PinyinTable.hint(row.initial), color = P.Muted, style = SlothType.Small,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.syllables.forEach { syllable ->
                                val heard = examples?.let { ex -> PinyinTable.TONES.any { PinyinTable.key(syllable, it) in ex } }
                                SyllableTile(syllable, quiet = heard == false && viewModel.hasDictionary) { open = syllable }
                            }
                        }
                    }
                }
                item(key = "source") {
                    Text(
                        if (viewModel.hasDictionary) "Characters from CC-CEDICT, the everyday reading first (Core words). Sound from your text-to-speech voice."
                        else "This build has no dictionary, so the table shows the tones without characters or sound.",
                        color = P.Faint, style = SlothType.Small
                    )
                }
            }
        }
    }

    open?.let { syllable ->
        SyllableSheet(syllable = syllable, onCharacter = { dictionary.lookUpAt(it, 0) }, onDismiss = { open = null })
    }
    lookup?.let { found ->
        WordLookupSheet(
            lookup = found,
            script = style.script,
            language = SpeechLanguage.MANDARIN,
            onSpeak = { speaker.speak(it, SpeechLanguage.MANDARIN) },
            onPractise = null,
            onSave = { dictionary.save(it, SpeechLanguage.MANDARIN) },
            onDismiss = dictionary::dismiss
        )
    }
}

/** One syllable to tap; [quiet] when the dictionary has no character for any of its tones. */
@Composable
private fun SyllableTile(syllable: String, quiet: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .widthIn(min = 64.dp)
            .heightIn(min = 48.dp)
            .clip(SlothShapes.Field)
            .border(1.dp, P.Control, SlothShapes.Field)
            .clickable(role = Role.Button, onClickLabel = "Hear its tones", onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(syllable, color = if (quiet) P.Faint else P.Text, style = SlothType.Heading, maxLines = 1)
    }
}
