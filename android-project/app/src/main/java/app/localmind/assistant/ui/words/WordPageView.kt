package app.localmind.assistant.ui.words

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.localmind.assistant.data.words.WordPage
import app.localmind.assistant.domain.persona.ChineseScript
import app.localmind.assistant.domain.words.WordEntry
import app.localmind.assistant.domain.words.WordGroup
import app.localmind.assistant.domain.words.WordLanguage
import app.localmind.assistant.domain.words.WordTranslation
import app.localmind.assistant.domain.words.WordTranslations
import app.localmind.assistant.ui.common.AppMessages
import app.localmind.assistant.ui.common.SectionLabel
import app.localmind.assistant.ui.common.SlothLink
import app.localmind.assistant.ui.theme.SlothPalette as P
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType

/** What can be done with a word that's shown. */
class WordActions(
    /** A word shown was tapped. */
    val onWord: (WordLanguage, String) -> Unit,
    /** Held, where a tap does something else. */
    val onHold: ((WordLanguage, String) -> Unit)? = null,
    val onSpeak: ((String) -> Unit)? = null,
    val onSave: ((WordEntry) -> Unit)? = null
)

/**
 * (3.0.6) A word of a .words dictionary, on its page: how it sounds, what it is, what it means, its synonyms and
 * opposites, and for an English word, the others' words for it.
 */
@Composable
fun OwnWordContent(page: WordPage.Own, script: ChineseScript, actions: WordActions, modifier: Modifier = Modifier) {
    val first = page.found.entries.first()
    val clipboard = LocalClipboardManager.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f).padding(top = 4.dp)) {
                Text(first.w, color = P.Text, style = SlothType.Display, modifier = Modifier.semantics { heading() })
                if (first.i.isNotEmpty()) Text("/${first.i}/", color = P.Accent, style = SlothType.Body)
            }
            actions.onSpeak?.let { IconButton(onClick = { it(first.w) }) { Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Listen", tint = P.Muted) } }
            actions.onSave?.let { IconButton(onClick = { it(first) }) { Icon(Icons.Outlined.StarOutline, contentDescription = "Save to flashcards", tint = P.Muted) } }
            IconButton(onClick = { clipboard.setText(AnnotatedString(first.w)); AppMessages.show("Copied") }) { Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy the word", tint = P.Muted) }
        }
        ComesFrom(page)
        Meanings(page.language, page.found.entries)
        Synonyms(page.language, page.groups, actions)
        Opposites(page, actions)
        if (page.language == WordLanguage.ENGLISH && page.translations.isNotEmpty()) InOtherLanguages(page.translations, script, actions)
        Text(SOURCES.getValue(page.language), color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 10.dp))
    }
}

/** "“ging” is a form of gehen", or the words a long German one is made of. */
@Composable
internal fun ComesFrom(page: WordPage.Own) {
    val f = page.found
    when {
        f.parts.isNotEmpty() -> Text("“${f.met}” isn't in the dictionary whole. It's made of ${f.parts.joinToString(" + ")}.", color = P.Muted, style = SlothType.Small)
        f.formOf.isNotEmpty() -> Text("“${f.met}” is a form of ${f.formOf.joinToString(" or ")}.", color = P.Muted, style = SlothType.Small)
    }
}

/** Each part of speech with its numbered meanings; a word of another name (casar after casa) says which it is. */
@Composable
internal fun Meanings(language: WordLanguage, entries: List<WordEntry>, compact: Boolean = false) {
    entries.forEachIndexed { n, e ->
        if (n > 0) HorizontalDivider(color = P.Border, modifier = Modifier.padding(vertical = 4.dp))
        val line = listOfNotNull(
            e.w.takeIf { it != entries.first().w }, "${language.label} ${e.kind}".trim(), e.n.takeIf { it.isNotEmpty() }?.let { "plural $it" },
            if (n == 0) howCommon(e.r) else null
        )
        Text(line.joinToString(" · "), color = P.Faint, style = SlothType.Small)
        var all by rememberSaveable(e.w, e.p) { mutableStateOf(false) }
        val shown = if (all || e.s.size <= FEW_SENSES + 1) e.s else e.s.take(FEW_SENSES)
        shown.forEachIndexed { i, s ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (e.s.size > 1) Text("${i + 1}", color = P.Faint, style = SlothType.Body, modifier = Modifier.widthIn(min = 14.dp))
                Column {
                    if (s.l.isNotEmpty()) Text(s.l, color = P.Faint, style = SlothType.Small)
                    Text(s.d, color = P.Text, style = SlothType.Body)
                    if (!compact) s.x.forEach { Text("“$it”", color = P.Muted, style = SlothType.Small.copy(fontStyle = FontStyle.Italic)) }
                }
            }
        }
        if (shown.size < e.s.size) SlothLink("${e.s.size - shown.size} more meanings") { all = true }
    }
}

private fun howCommon(rank: Int): String? = when (rank) {
    0 -> null
    in 1..2_000 -> "very common"
    in 2_001..10_000 -> "common"
    else -> "less common"
}

@Composable
internal fun Synonyms(language: WordLanguage, groups: List<WordGroup>, actions: WordActions, title: Boolean = true) {
    if (groups.isEmpty()) return
    if (title) SectionLabel("Synonyms", Modifier.padding(top = 10.dp))
    // A common word has many: 大きい is in twelve groups.
    var all by remember(groups) { mutableStateOf(false) }
    val shown = if (all || groups.size <= FEW_GROUPS + 1) groups else groups.take(FEW_GROUPS)
    shown.forEach { g -> WordChips(language, g.l, g.w, actions, close = g.z) }
    if (shown.size < groups.size) SlothLink("Synonyms for ${groups.size - shown.size} more meanings") { all = true }
    if (shown.any { it.z.isNotEmpty() }) Text("The fainter ones are close in meaning, not the same.", color = P.Faint, style = SlothType.Small)
}

@Composable
internal fun Opposites(page: WordPage.Own, actions: WordActions) {
    val opposites = page.found.entries.filter { it.w == page.found.head }.flatMap { e -> e.s.flatMap { it.a } }.distinct()
    if (opposites.isEmpty()) return
    SectionLabel("Opposites", Modifier.padding(top = 10.dp))
    WordChips(page.language, "", opposites, actions)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WordChips(language: WordLanguage, label: String, same: List<String>, actions: WordActions, close: List<String> = emptyList()) {
    val words = same + close
    var all by rememberSaveable(label, words.firstOrNull()) { mutableStateOf(false) }
    val shown = if (all || words.size <= FEW_WORDS + 1) words else words.take(FEW_WORDS)
    Column {
        if (label.isNotEmpty()) Text(label, color = P.Faint, style = SlothType.Small)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            shown.forEachIndexed { i, w -> WordChip(w, language, actions, close = i >= same.size) }
            if (shown.size < words.size) SlothLink("${words.size - shown.size} more") { all = true }
        }
    }
}

/** A word to tap: what the dictionary says about it, "(ugs.)", is fainter. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WordChip(word: String, language: WordLanguage, actions: WordActions, said: String = "", close: Boolean = false) {
    Box(
        Modifier.heightIn(min = 44.dp).clip(SlothShapes.Round).combinedClickable(
            role = Role.Button, onClick = { actions.onWord(language, word) },
            onLongClickLabel = actions.onHold?.let { "Look it up" }, onLongClick = actions.onHold?.let { { it(language, word) } }
        ).semantics { contentDescription = if (close) "$word, close in meaning" else if (said.isEmpty()) word else "$word, $said" },
        contentAlignment = Alignment.Center
    ) {
        val text = buildAnnotatedString {
            val aside = word.indexOf(" (")
            append(if (aside > 0) word.substring(0, aside) else word)
            if (aside > 0) withStyle(SpanStyle(color = P.Faint)) { append(word.substring(aside)) }
            if (said.isNotEmpty()) withStyle(SpanStyle(color = P.Faint)) { append("  $said") }
        }
        Text(text, color = if (close) P.Muted else P.Text, style = SlothType.Small, modifier = Modifier.border(1.dp, if (close) P.Border else P.Control, SlothShapes.Round).padding(horizontal = 12.dp, vertical = 7.dp))
    }
}

/** By language, each meaning on its line. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InOtherLanguages(all: Map<WordLanguage, List<WordTranslations>>, script: ChineseScript, actions: WordActions) {
    SectionLabel("In your other languages", Modifier.padding(top = 10.dp))
    all.forEach { (language, meanings) ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(language.label, color = P.Faint, style = SlothType.Small, modifier = Modifier.widthIn(min = 72.dp).padding(top = 8.dp))
            Column(Modifier.weight(1f)) {
                meanings.take(FEW_SENSES).forEach { m ->
                    FlowRow(verticalArrangement = Arrangement.Center, itemVerticalAlignment = Alignment.CenterVertically) {
                        if (m.l.isNotEmpty() && meanings.size > 1) Text(m.l + ":", color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(start = 6.dp, top = 8.dp, bottom = 8.dp))
                        m.w.forEach { w ->
                            val shown = shownAs(w, language, script)
                            Text(
                                buildAnnotatedString {
                                    append(shown)
                                    val about = listOf(w.g, w.r).filter { it.isNotEmpty() }.joinToString(", ")
                                    if (about.isNotEmpty()) withStyle(SpanStyle(color = P.Faint)) { append(" $about") }
                                },
                                color = P.Accent, style = SlothType.Body,
                                modifier = Modifier.clip(SlothShapes.Tag).clickable(role = Role.Button, onClickLabel = "Look up $shown") { actions.onWord(language, shown) }.padding(horizontal = 6.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun shownAs(w: WordTranslation, language: WordLanguage, script: ChineseScript) =
    if (w.t.isNotEmpty() && (script == ChineseScript.TRADITIONAL || language == WordLanguage.CANTONESE)) w.t else w.w

/** For the panel in Write: the English, then each meaning with the other languages' words to put in. */
@Composable
internal fun Translate(page: WordPage, script: ChineseScript, actions: WordActions) {
    if (page.english.isNotEmpty()) {
        Text("English", color = P.Faint, style = SlothType.Small)
        WordChips(WordLanguage.ENGLISH, "", page.english, actions)
    }
    if (page.translations.isEmpty()) {
        if (page.english.isEmpty()) Text("No translations for this word.", color = P.Muted, style = SlothType.Body)
        return
    }
    if (page.language != WordLanguage.ENGLISH) Text("Going through the English:", color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 6.dp))
    page.translations.forEach { (language, meanings) -> TranslateRow(language, meanings, script, actions) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TranslateRow(language: WordLanguage, meanings: List<WordTranslations>, script: ChineseScript, actions: WordActions) {
    SectionLabel(language.label, Modifier.padding(top = 6.dp))
    meanings.take(FEW_SENSES).forEach { m ->
        if (m.l.isNotEmpty() && meanings.size > 1) Text(m.l, color = P.Faint, style = SlothType.Small)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            m.w.forEach { w -> WordChip(shownAs(w, language, script), language, actions, said = listOf(w.g, w.r).filter { it.isNotEmpty() }.joinToString(", ")) }
        }
    }
}

private val SOURCES = mapOf(
    WordLanguage.ENGLISH to "Open English WordNet (CC BY 4.0) · translations: Wiktionary (CC BY-SA 3.0)",
    WordLanguage.SPANISH to "Wiktionary (CC BY-SA 3.0) · synonyms: OpenThesaurus (LGPL), MCR (CC BY 3.0)",
    WordLanguage.GERMAN to "Wiktionary (CC BY-SA) · synonyms: OpenThesaurus (LGPL)",
    WordLanguage.FRENCH to "Wiktionary (CC BY-SA 3.0) · synonyms: WOLF (CeCILL-C), myThes (LGPL)",
    WordLanguage.ITALIAN to "Wiktionary (CC BY-SA 3.0) · synonyms: MultiWordNet (CC BY 3.0), ItalWordNet (ODC-BY)",
    WordLanguage.JAPANESE to "Synonyms: Japanese WordNet, NICT", WordLanguage.MANDARIN to "Synonyms: Chinese Open WordNet", WordLanguage.CANTONESE to "Synonyms: Cantonese Wordnet (CC BY 4.0)"
)

/** Where a language's synonyms come from, under a page that credits its own dictionary. */
@Composable
internal fun SynonymsCredit(language: WordLanguage) = Text(SOURCES.getValue(language), color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 10.dp))

private const val FEW_SENSES = 6
private const val FEW_WORDS = 10
private const val FEW_GROUPS = 5
