package app.localmind.assistant.ui.dictionary

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.localmind.assistant.data.japanese.JaEntry
import app.localmind.assistant.data.japanese.JaHit
import app.localmind.assistant.data.japanese.JaKanji
import app.localmind.assistant.data.japanese.JaWord
import app.localmind.assistant.domain.japanese.JaWords
import app.localmind.assistant.ui.common.SectionLabel
import app.localmind.assistant.ui.common.SlothButton
import app.localmind.assistant.ui.strokes.StrokeOrder
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.theme.SlothPalette as P

/**
 * (2.62) A Japanese word from a tap: the entry, the form you tapped and what it comes from
 * ("食べました · polite"), its meanings by part of speech, its kanji, and How to write it in the
 * Japanese form. When the form could be more than one word (行った: 行く or 行う) the others are
 * listed, most usual first, and open on a tap. Side by side on a wide screen: the entry on the
 * left, the kanji and their strokes on the right.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JapaneseWordSheet(
    word: JaWord,
    onSpeak: (String) -> Unit,
    onSave: (JaEntry) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = P.Card, sheetMaxWidth = 960.dp) {
        JapaneseWordContent(word, onSpeak, onSave, Modifier.padding(horizontal = 24.dp).padding(bottom = 24.dp).navigationBarsPadding())
    }
}

/** (3.0.6) What the sheet shows, for the Dictionary's own page; [extra] goes under the meanings. */
@Composable
fun JapaneseWordContent(word: JaWord, onSpeak: (String) -> Unit, onSave: (JaEntry) -> Unit, pad: Modifier, extra: @Composable () -> Unit = {}) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth >= 720.dp
        var chosen by rememberSaveable(word.lookup.met) { mutableIntStateOf(0) }
        var writing by rememberSaveable(word.lookup.met) { mutableStateOf(false) }
        val hit = word.lookup.hits.getOrElse(chosen) { word.lookup.hits.first() }
        val kanji = word.kanji.filter { it.literal in hit.entry.headword }
        if (wide) {
            Row(pad, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                Column(Modifier.weight(1.1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Entry(word.lookup.met, hit, word.pitch[hit.entry.id])
                    extra()
                    Others(word.lookup.hits, chosen) { chosen = it }
                }
                Column(Modifier.weight(0.9f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    KanjiCards(kanji)
                    SectionLabel("How to write it · Japanese form")
                    StrokeOrder(hit.entry.headword, size = 180.dp, japanese = true)
                    Actions(hit.entry, writing = null, onWriting = {}, onSpeak = onSpeak, onSave = onSave)
                    Credit()
                }
            }
        } else {
            Column(pad.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Entry(word.lookup.met, hit, word.pitch[hit.entry.id])
                extra()
                KanjiCards(kanji)
                Actions(hit.entry, writing = writing, onWriting = { writing = !writing }, onSpeak = onSpeak, onSave = onSave)
                if (writing) StrokeOrder(hit.entry.headword, japanese = true)
                Others(word.lookup.hits, chosen) { chosen = it }
                Credit()
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Entry(met: String, hit: JaHit, pitch: String?) {
    val e = hit.entry
    val reading = e.kana.firstOrNull()
    Row(verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            Text(e.headword, style = SlothType.Display, color = P.Text, modifier = Modifier.semantics { heading() })
            if (reading != null && reading != e.headword) Text("$reading · ${JaWords.romaji(reading)}", style = SlothType.Body, color = P.Muted)
            else if (reading != null) Text(JaWords.romaji(reading), style = SlothType.Body, color = P.Muted)
        }
        if (e.common) Text("Common", style = SlothType.Small, color = P.Accent, modifier = Modifier.padding(top = 8.dp))
    }
    if (hit.reasons.isNotEmpty() || met != hit.term) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("You tapped", style = SlothType.Small, color = P.Faint)
            Text(met, style = SlothType.Body, color = P.Text)
            if (hit.reasons.isNotEmpty()) Text(JaWords.reasonsLine(hit.reasons), style = SlothType.Small, color = P.Muted)
        }
    }
    // (2.66) The pitch, from Kanjium, when it has this word with this reading.
    if (reading != null && pitch != null) {
        SectionLabel("Pitch", Modifier.padding(top = 6.dp))
        PitchLines(reading, pitch)
    }
    val others = e.kanji.drop(1).take(3) + e.kana.drop(1).take(2)
    if (others.isNotEmpty()) Text("Also written " + others.joinToString(", "), style = SlothType.Small, color = P.Faint)
    SectionLabel("Meanings", Modifier.padding(top = 6.dp))
    var lastPos = ""
    e.senses.forEachIndexed { i, s ->
        val pos = JaWords.posLine(s.p)
        if (pos.isNotEmpty() && pos != lastPos) Text(pos, style = SlothType.Small, color = P.Faint, modifier = Modifier.padding(top = if (i > 0) 4.dp else 0.dp))
        if (pos.isNotEmpty()) lastPos = pos
        Text("${i + 1}. " + s.g.joinToString("; "), style = SlothType.Body, color = P.Text)
        if (s.m.isNotEmpty()) Text(s.m.joinToString(", "), style = SlothType.Small, color = P.Faint)
    }
}

@Composable
private fun KanjiCards(kanji: List<JaKanji>) {
    if (kanji.isEmpty()) return
    SectionLabel("Kanji", Modifier.padding(top = 6.dp))
    kanji.forEach { k ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
            Box(
                Modifier.size(60.dp).clip(SlothShapes.Card).background(P.Elevated).border(1.dp, P.Border, SlothShapes.Card),
                contentAlignment = Alignment.Center
            ) { Text(k.literal, style = SlothType.Display, color = P.Text) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(k.meanings, style = SlothType.Body, color = P.Text)
                val readings = listOfNotNull(
                    k.on.takeIf { it.isNotEmpty() }?.joinToString(", ", prefix = "On "),
                    k.kun.takeIf { it.isNotEmpty() }?.joinToString(", ", prefix = "Kun ")
                )
                if (readings.isNotEmpty()) Text(readings.joinToString(" · "), style = SlothType.Small, color = P.Muted)
                val facts = listOfNotNull(
                    k.grade.takeIf { it in 1..6 }?.let { "Grade $it" } ?: k.grade.takeIf { it == 8 }?.let { "Secondary school" },
                    k.strokes.takeIf { it > 0 }?.let { "$it strokes" },
                    k.jlpt.takeIf { it > 0 }?.let { "old JLPT $it" }
                )
                if (facts.isNotEmpty()) Text(facts.joinToString(" · "), style = SlothType.Small, color = P.Faint)
            }
        }
    }
}

/** [writing] null: the strokes are always shown (the wide layout), so there's no toggle. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Actions(entry: JaEntry, writing: Boolean?, onWriting: () -> Unit, onSpeak: (String) -> Unit, onSave: (JaEntry) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
        SlothButton("Listen") { onSpeak(entry.kana.firstOrNull() ?: entry.headword) }
        if (writing != null) SlothButton(if (writing) "Hide strokes" else "How to write it", onClick = onWriting)
        SlothButton("Add to flashcards") { onSave(entry) }
    }
}

@Composable
private fun Others(hits: List<JaHit>, chosen: Int, onPick: (Int) -> Unit) {
    if (hits.size < 2) return
    SectionLabel("It may also be", Modifier.padding(top = 6.dp))
    hits.forEachIndexed { i, h ->
        if (i == chosen) return@forEachIndexed
        val e = h.entry
        val line = e.senses.firstOrNull()?.g?.take(2)?.joinToString("; ").orEmpty()
        Row(
            Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(SlothShapes.Row).background(P.Elevated).border(1.dp, P.Border, SlothShapes.Row)
                .clickable(role = Role.Button) { onPick(i) }
                .semantics { contentDescription = "${e.headword}, ${e.kana.firstOrNull().orEmpty()}: $line" }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(e.headword, style = SlothType.Body, color = P.Text)
            e.kana.firstOrNull()?.takeIf { it != e.headword }?.let { Text(it, style = SlothType.Small, color = P.Faint) }
            Text(line, style = SlothType.Small, color = P.Muted, modifier = Modifier.weight(1f), maxLines = 2)
            if (h.reasons.isNotEmpty()) Text(JaWords.reasonsLine(h.reasons), style = SlothType.Small, color = P.Faint)
        }
    }
}

@Composable
private fun Credit() {
    Text("JMdict and KANJIDIC2 (EDRDG, CC BY-SA 4.0) · pitch: Kanjium (CC BY-SA 4.0)", style = SlothType.Small, color = P.Faint, modifier = Modifier.padding(top = 10.dp))
}
