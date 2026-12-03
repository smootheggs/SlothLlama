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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.domain.persona.ChineseScript
import app.localmind.assistant.domain.persona.SpeechLanguage
import app.localmind.assistant.domain.pinyin.PinyinTable
import app.localmind.assistant.ui.common.SlothButton
import app.localmind.assistant.ui.common.SlothTabs
import app.localmind.assistant.ui.common.SlothTopBar
import app.localmind.assistant.ui.speech.rememberTutorSpeaker
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType
import kotlinx.coroutines.launch
import app.localmind.assistant.ui.theme.SlothPalette as P

/**
 * (1.77) Every Mandarin syllable by its initial, as on a classroom Pinyin chart. Tap one to hear
 * its four tones, each said with an everyday character from the offline dictionary.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PinyinTableScreen(viewModel: PinyinTableViewModel, onBack: () -> Unit) {
    val examples by viewModel.examplesByKey.collectAsStateWithLifecycle()
    val style by viewModel.style.collectAsStateWithLifecycle()
    val speaker = rememberTutorSpeaker()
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
        ToneSheet(
            syllable = syllable,
            examples = examples.orEmpty(),
            script = style.script,
            loading = examples == null,
            onSpeak = { speaker.speak(it, SpeechLanguage.MANDARIN) },
            onDismiss = { open = null }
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

/** The tones of [syllable]: each marked, named and said with a character; Hear all plays them in turn. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ToneSheet(
    syllable: String,
    examples: Map<String, PinyinTable.Example>,
    script: ChineseScript,
    loading: Boolean,
    onSpeak: (String) -> Unit,
    onDismiss: () -> Unit
) {
    fun shown(e: PinyinTable.Example) = if (script == ChineseScript.TRADITIONAL) e.traditional else e.simplified
    val tones = PinyinTable.TONES.mapNotNull { tone ->
        val example = examples[PinyinTable.key(syllable, tone)]
        // The neutral tone only where the dictionary has one (ma, de, le…).
        if (tone == 5 && example == null) null else tone to example
    }
    // (1.78) Only what the voice says in the tone shown: a character read alone takes its
    // everyday tone, so 啊 shown for á would be heard as a.
    val spoken = tones.mapNotNull { it.second?.takeIf { e -> e.speakable }?.let(::shown) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = P.Card
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(syllable, color = P.Text, style = SlothType.Display, modifier = Modifier.weight(1f))
                if (spoken.size > 1) SlothButton("Hear all", primary = true) { onSpeak(spoken.joinToString("。")) }
            }
            if (loading) Text("Finding characters…", color = P.Muted, style = SlothType.Small)
            tones.forEach { (tone, example) ->
                ToneRow(
                    marked = PinyinTable.marked(syllable, tone),
                    name = PinyinTable.toneName(tone),
                    character = example?.let(::shown),
                    other = example?.takeIf { script == ChineseScript.BOTH && it.traditional != it.simplified }?.traditional,
                    gloss = example?.gloss,
                    speakable = example?.speakable == true,
                    onSpeak = onSpeak
                )
            }
        }
    }
}

@Composable
private fun ToneRow(
    marked: String,
    name: String,
    character: String?,
    other: String?,
    gloss: String?,
    speakable: Boolean,
    onSpeak: (String) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(SlothShapes.Row)
            .then(
                if (character != null && speakable) Modifier.clickable(role = Role.Button, onClickLabel = "Hear it") { onSpeak(character) }
                    .semantics { contentDescription = "$marked, $name, $character" + (gloss?.let { ", $it" } ?: "") }
                else Modifier
            )
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(Modifier.widthIn(min = 96.dp)) {
            Text(marked, color = P.Text, style = SlothType.Title)
            Text(name, color = P.Muted, style = SlothType.Small, maxLines = 1)
        }
        if (character == null) {
            Text("No everyday character", color = P.Faint, style = SlothType.Small, modifier = Modifier.weight(1f))
        } else {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(character, color = P.Text, style = SlothType.Display)
                if (other != null) Text(other, color = P.Muted, style = SlothType.Title, modifier = Modifier.padding(bottom = 3.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(gloss.orEmpty(), color = P.Muted, style = SlothType.Small, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (!speakable) Text("Read alone, it's said in another tone", color = P.Faint, style = SlothType.Small, maxLines = 1)
            }
            if (speakable) Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = P.Accent, modifier = Modifier.size(22.dp))
        }
    }
}
