package app.localmind.assistant.ui.pinyin

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.domain.persona.ChineseScript
import app.localmind.assistant.domain.persona.SpeechLanguage
import app.localmind.assistant.domain.pinyin.PinyinTable
import app.localmind.assistant.ui.common.SlothButton
import app.localmind.assistant.ui.speech.rememberTutorSpeaker
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.theme.SlothPalette as P

/**
 * (1.79) One syllable's tones, wherever a syllable shows: the Pinyin table, and the Pinyin in a
 * word's lookup (in a chat, a bubble, the Dictionary, the Reader). Each tone is marked, named and,
 * where the voice says it as marked, played with an everyday character; Hear all plays those in
 * turn. [tone] is the one you came from, picked out. [onCharacter] opens a character's dictionary
 * entry (to read it or save it as a flashcard); left null where the sheet was opened from one.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyllableSheet(
    syllable: String,
    tone: Int? = null,
    onCharacter: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = P.Card
    ) {
        SyllableTones(
            syllable, tone, onCharacter,
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding()
        )
    }
}

/** (1.84) The sheet's tones, for places that show them in place (the bubble's Tones tab). */
@Composable
fun SyllableTones(
    syllable: String,
    tone: Int? = null,
    onCharacter: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    // One for the whole screen: the examples are worked out once and kept.
    val viewModel: PinyinTableViewModel = hiltViewModel()
    val examples by viewModel.examplesByKey.collectAsStateWithLifecycle()
    val style by viewModel.style.collectAsStateWithLifecycle()
    val speaker = rememberTutorSpeaker()
    val onSpeak: (String) -> Unit = { speaker.speak(it, SpeechLanguage.MANDARIN) }
    val script = style.script

    fun shown(e: PinyinTable.Example) = if (script == ChineseScript.TRADITIONAL) e.traditional else e.simplified
    val tones = PinyinTable.TONES.mapNotNull { t ->
        val example = examples?.get(PinyinTable.key(syllable, t))
        // The neutral tone only where the dictionary has one (ma, de, le…), or it's the one you came from.
        if (t == 5 && example == null && tone != 5) null else t to example
    }
    // (1.78) Only what the voice says in the tone shown: a character read alone takes its
    // everyday tone, so 啊 shown for á would be heard as a.
    val spoken = tones.mapNotNull { it.second?.takeIf { e -> e.speakable }?.let(::shown) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(syllable, color = P.Text, style = SlothType.Display, modifier = Modifier.weight(1f))
            if (spoken.size > 1) SlothButton("Hear all", primary = true) { onSpeak(spoken.joinToString("。")) }
        }
        when {
            !viewModel.hasDictionary -> Text("This build has no dictionary, so there are no characters to hear.", color = P.Muted, style = SlothType.Small)
            examples == null -> Text("Finding characters…", color = P.Muted, style = SlothType.Small)
        }
        tones.forEach { (t, example) ->
            ToneRow(
                marked = PinyinTable.marked(syllable, t),
                name = PinyinTable.toneName(t),
                character = example?.let(::shown),
                other = example?.takeIf { script == ChineseScript.BOTH && it.traditional != it.simplified }?.traditional,
                gloss = example?.gloss,
                speakable = example?.speakable == true,
                picked = t == tone,
                onSpeak = onSpeak,
                onCharacter = onCharacter
            )
        }
        if (onCharacter != null && spoken.isNotEmpty()) {
            Text("Tap a character for its dictionary entry.", color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 6.dp))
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
    picked: Boolean,
    onSpeak: (String) -> Unit,
    onCharacter: ((String) -> Unit)?
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(SlothShapes.Row)
            .background(if (picked) P.AccentSoft else Color.Transparent)
            .then(
                if (character != null && speakable) Modifier.clickable(role = Role.Button, onClickLabel = "Hear it") { onSpeak(character) }
                    .semantics { contentDescription = "$marked, $name, $character" + (gloss?.let { ", $it" } ?: "") }
                else Modifier
            )
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(Modifier.widthIn(min = 96.dp)) {
            Text(marked, color = if (picked) P.Accent else P.Text, style = SlothType.Title)
            Text(name, color = P.Muted, style = SlothType.Small, maxLines = 1)
        }
        if (character == null) {
            Text("No everyday character", color = P.Faint, style = SlothType.Small, modifier = Modifier.weight(1f))
        } else {
            Row(
                Modifier
                    .clip(SlothShapes.Row)
                    .then(
                        if (onCharacter != null) Modifier.clickable(role = Role.Button, onClickLabel = "Look up $character") { onCharacter(character) }
                        else Modifier
                    )
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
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
