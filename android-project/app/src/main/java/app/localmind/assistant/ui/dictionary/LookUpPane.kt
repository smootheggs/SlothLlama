package app.localmind.assistant.ui.dictionary

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.domain.persona.SpeechLanguage
import app.localmind.assistant.ui.speech.rememberTutorSpeaker
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.theme.SlothPalette as P

/**
 * (1.84) The bubble's Look up tab: the Dictionary's search, and the word shown in place rather
 * than in a sheet over a small window. **Add to note** puts the word in the Note tab's box;
 * a Pinyin syllable opens the Tones tab.
 */
@Composable
fun LookUpPane(
    viewModel: DictionaryViewModel,
    onAddToNote: (String) -> Unit,
    onTones: (String, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val lookup by viewModel.lookup.collectAsStateWithLifecycle()
    val style by viewModel.style.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val speaker = rememberTutorSpeaker()
    val snackbar = remember { SnackbarHostState() }
    var cantonese by rememberSaveable { mutableStateOf(false) }
    val language = if (cantonese) SpeechLanguage.CANTONESE else SpeechLanguage.MANDARIN
    val focus = remember { FocusRequester() }

    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    Box(modifier.background(P.Canvas).imePadding()) {
        val word = lookup
        if (word != null) {
            BackHandler { viewModel.dismiss() }
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = viewModel::dismiss) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to the results", tint = P.Text)
                    }
                    Text(word.word, color = P.Muted, style = SlothType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                WordLookupContent(
                    lookup = word,
                    script = style.script,
                    language = language,
                    onSpeak = { speaker.speak(it, language) },
                    onPractise = null,
                    onSave = { viewModel.save(it, language) },
                    onSyllable = onTones,
                    onAddToNote = onAddToNote,
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)
                )
            }
        } else {
            LaunchedEffect(Unit) { if (viewModel.isAvailable) runCatching { focus.requestFocus() } }
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 48.dp).clip(SlothShapes.Round)
                        .background(P.Card).border(1.dp, P.Border, SlothShapes.Round).padding(start = 16.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.Search, contentDescription = null, tint = P.Faint, modifier = Modifier.size(18.dp))
                    BasicTextField(
                        value = query,
                        onValueChange = viewModel::onQueryChange,
                        singleLine = true,
                        enabled = viewModel.isAvailable,
                        textStyle = SlothType.Body.copy(color = P.Text),
                        cursorBrush = SolidColor(P.Accent),
                        modifier = Modifier.weight(1f).padding(horizontal = 10.dp).focusRequester(focus)
                            .semantics { contentDescription = "Look up a word" },
                        decorationBox = { inner ->
                            Box {
                                if (query.isEmpty()) Text("汉字, pinyin or English", color = P.Faint, style = SlothType.Body)
                                inner()
                            }
                        }
                    )
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.onQueryChange("") }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Clear", tint = P.Muted, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                Row(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LanguageChip("Mandarin", selected = !cantonese) { cantonese = false }
                    LanguageChip("Cantonese", selected = cantonese) { cantonese = true }
                }
                when {
                    !viewModel.isAvailable -> Hint("This build doesn't include the dictionary. It's added when GitHub builds the app.")
                    query.isBlank() -> Hint("Look up a word by its characters, by pinyin (\"nihao\", \"ni3 hao3\") or by English. Add to note puts it in your note.")
                    results.isEmpty() -> Hint("No matches for \"$query\".")
                    else -> LazyColumn(contentPadding = PaddingValues(bottom = 32.dp)) {
                        items(results, key = { "${it.traditional}|${it.simplified}|${it.pinyin}" }) { entry ->
                            ResultRow(entry, style.script, language) { viewModel.open(entry) }
                        }
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}
