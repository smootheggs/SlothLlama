package app.localmind.assistant.ui.dictionary

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.localmind.assistant.data.dictionary.DictionaryEntry
import app.localmind.assistant.data.dictionary.Pinyin
import app.localmind.assistant.data.dictionary.WordLookup
import app.localmind.assistant.domain.persona.ChineseScript
import app.localmind.assistant.domain.persona.SpeechLanguage
import app.localmind.assistant.domain.pinyin.PinyinTable
import app.localmind.assistant.ui.pinyin.SyllableSheet
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.theme.SlothPalette as P

/**
 * A word from the dictionary: characters, Pinyin and Jyutping, meanings, and Listen / Practise /
 * Save. [language] decides which reading leads and which voice reads it. (1.79) Each Pinyin
 * syllable opens its tones (the shared [SyllableSheet]), wherever the word was looked up.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WordLookupSheet(
    lookup: WordLookup,
    script: ChineseScript,
    language: SpeechLanguage,
    onSpeak: (String) -> Unit,
    /** Null leaves the practise button out (where there's no practice sheet to open). */
    onPractise: ((String) -> Unit)?,
    onSave: (DictionaryEntry) -> Unit,
    onDismiss: () -> Unit
) {
    var tones by remember { mutableStateOf<Pair<String, Int>?>(null) }
    val openTones: (String, Int) -> Unit = { syllable, tone -> tones = syllable to tone }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = P.Card) {
        WordLookupContent(
            lookup, script, language, onSpeak, onPractise, onSave, onSyllable = openTones,
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding()
        )
    }
    // Opened from a word, so its characters don't open another lookup.
    tones?.let { (syllable, tone) -> SyllableSheet(syllable = syllable, tone = tone, onDismiss = { tones = null }) }
}

/**
 * (1.84) What the sheet shows, for places that show a word in place (the bubble's Look up):
 * Listen, Practise, and [onAddToNote] when there's a note to add it to; [onSyllable] opens a
 * syllable's tones.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun WordLookupContent(
    lookup: WordLookup,
    script: ChineseScript,
    language: SpeechLanguage,
    onSpeak: (String) -> Unit,
    onPractise: ((String) -> Unit)?,
    onSave: (DictionaryEntry) -> Unit,
    onSyllable: (String, Int) -> Unit,
    modifier: Modifier = Modifier,
    onAddToNote: ((String) -> Unit)? = null,
    /** (3.0.6) Under the meanings, before the source: the Dictionary's synonyms. */
    extra: @Composable () -> Unit = {}
) {
    var writing by androidx.compose.runtime.saveable.rememberSaveable(lookup.word) { androidx.compose.runtime.mutableStateOf(false) }
    Column(modifier) {
        val spoken = lookup.entries.firstOrNull()?.let { if (script == ChineseScript.TRADITIONAL) it.traditional else it.simplified }
            ?: lookup.word
        // (1.93) Wraps, so four actions fit a bubble.
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SheetAction(Icons.AutoMirrored.Filled.VolumeUp, "Listen") { onSpeak(spoken) }
            if (onPractise != null) SheetAction(Icons.Outlined.RecordVoiceOver, "Practise saying it") { onPractise(spoken) }
            if (onAddToNote != null) SheetAction(Icons.Outlined.EditNote, "Add to note") { onAddToNote(noteLine(lookup, script, language)) }
            // (1.93) How it's written, stroke by stroke.
            if (spoken.any { app.localmind.assistant.domain.strokes.Strokes.isHan(it.toString()) }) {
                SheetAction(Icons.Outlined.Gesture, if (writing) "Hide strokes" else "How to write it") { writing = !writing }
            }
        }
        Spacer(Modifier.height(12.dp))
        if (writing) {
            app.localmind.assistant.ui.strokes.StrokeOrder(spoken, Modifier.padding(bottom = 12.dp))
        }

        if (lookup.entries.isEmpty()) {
            // A Cantonese word CC-CEDICT doesn't have: its reading, then each character.
            Text(lookup.word, color = P.Text, lineHeight = 24.sp, fontSize = 36.sp, fontWeight = FontWeight.Medium)
            lookup.cantoneseReading?.let { Text("Jyutping  $it", color = P.Accent, fontSize = 16.sp) }
            Text("Cantonese word · meanings of each character:", color = P.Faint, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            lookup.characters.forEach { entry ->
                HorizontalDivider(color = P.Border, modifier = Modifier.padding(vertical = 12.dp))
                EntryBlock(entry, script, language, compact = true, onSave = onSave, onSyllable = onSyllable)
            }
        } else {
            lookup.entries.take(MAX_ENTRIES).forEachIndexed { i, entry ->
                if (i > 0) HorizontalDivider(color = P.Border, modifier = Modifier.padding(vertical = 14.dp))
                EntryBlock(entry, script, language, compact = i > 0, onSave = onSave, onSyllable = onSyllable)
            }
        }
        extra()
        Spacer(Modifier.height(16.dp))
        Text("CC-CEDICT · CC BY-SA 4.0", color = P.Faint, fontSize = 10.sp)
    }
}

/** "饱 bǎo — full; satiated": a word as a line in a note. */
internal fun noteLine(lookup: WordLookup, script: ChineseScript, language: SpeechLanguage): String {
    val entry = lookup.entries.firstOrNull() ?: return listOfNotNull(lookup.word, lookup.cantoneseReading).joinToString(" ")
    return "${entry.headword(script, language)} ${entry.reading(language)} — ${entry.definitions.take(2).joinToString("; ")}".trim()
}

@Composable
private fun EntryBlock(
    entry: DictionaryEntry,
    script: ChineseScript,
    language: SpeechLanguage,
    compact: Boolean,
    onSave: (DictionaryEntry) -> Unit,
    onSyllable: (String, Int) -> Unit
) {
    Row(verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            Text(
                entry.headword(script, language),
                color = P.Text, lineHeight = 24.sp, fontSize = if (compact) 26.sp else 36.sp, fontWeight = FontWeight.Medium
            )
            val jyutping = entry.jyutping.takeIf { it.isNotBlank() }
            if (language == SpeechLanguage.CANTONESE) {
                jyutping?.let { Text("Jyutping  $it", color = P.Accent, style = SlothType.Heading) }
                PinyinLine(entry.pinyin, lead = jyutping == null, onSyllable = onSyllable)
            } else {
                PinyinLine(entry.pinyin, lead = true, onSyllable = onSyllable)
                jyutping?.let { Text("Jyutping  $it", color = P.Muted, style = SlothType.Small) }
            }
        }
        SheetAction(Icons.Outlined.StarOutline, "Save to flashcards", showLabel = false) { onSave(entry) }
    }
    Spacer(Modifier.height(8.dp))
    entry.definitions.take(if (compact) 4 else 10).forEach { d ->
        Row(Modifier.padding(vertical = 2.dp)) {
            Text("•", color = P.Faint, fontSize = 15.sp, modifier = Modifier.width(14.dp))
            Text(d, color = P.Text, fontSize = 15.sp, lineHeight = 21.sp)
        }
    }
}

/** (1.79) "Pinyin  nǐ hǎo", each syllable in the table underlined: a tap opens its tones. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PinyinLine(numbered: String, lead: Boolean, onSyllable: (String, Int) -> Unit) {
    val color = if (lead) P.Accent else P.Muted
    val style = if (lead) SlothType.Heading else SlothType.Small
    FlowRow(verticalArrangement = Arrangement.Center, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("Pinyin ", color = color, style = style, modifier = Modifier.padding(vertical = 6.dp))
        PinyinTable.syllablesIn(numbered).forEach { (token, syllable) ->
            val shown = Pinyin.marked(token)
            if (syllable == null) {
                Text(shown, color = color, style = style, modifier = Modifier.padding(horizontal = 3.dp, vertical = 6.dp))
            } else {
                Text(
                    shown, color = color, style = style.copy(textDecoration = TextDecoration.Underline),
                    modifier = Modifier
                        .clip(SlothShapes.Tag)
                        .clickable(role = Role.Button, onClickLabel = "Hear the tones of $shown") { onSyllable(syllable.first, syllable.second) }
                        .padding(horizontal = 3.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun SheetAction(icon: ImageVector, label: String, showLabel: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier
            .clip(shape)
            .border(1.dp, P.BorderStrong, shape)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .padding(horizontal = if (showLabel) 14.dp else 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = if (showLabel) null else label, tint = P.Text, modifier = Modifier.size(18.dp))
        if (showLabel) {
            Spacer(Modifier.width(6.dp))
            Text(label, color = P.Text, fontSize = 14.sp)
        }
    }
}

private const val MAX_ENTRIES = 6
