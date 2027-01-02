package app.localmind.assistant.ui.suggest

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.localmind.assistant.domain.suggest.CardWriting
import app.localmind.assistant.ui.common.SlothButton
import app.localmind.assistant.ui.common.SlothField
import app.localmind.assistant.ui.common.SlothLink
import app.localmind.assistant.ui.common.SlothTopBar
import app.localmind.assistant.ui.theme.SlothPalette as P
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType

/** (3.1.1) The cards, to look at before any is made: leave some out, put one right, then add the rest. */
@Composable
internal fun DraftCards(d: DraftPage, vm: SuggestViewModel) {
    BackHandler { vm.close() }
    val words = d.language.isLanguage
    Column(Modifier.fillMaxSize().background(P.Canvas).imePadding()) {
        SlothTopBar("Cards from ${d.name}", vm::close, subtitle = "None is made until you add them")
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (d.writing) item(key = "writing") {
                Column(Modifier.widthIn(max = WIDEST).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Writing cards from your ${d.passages.size} passages. They show here as they're done.",
                        color = P.Muted, style = SlothType.Body, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                    LinearProgressIndicator(Modifier.fillMaxWidth(), color = P.Accent, trackColor = P.Control)
                }
            }
            itemsIndexed(d.rows, key = { i, _ -> i }) { i, r -> Draft(r, words, d.language.romanization, r.example.removePrefix("${d.name}, "), Modifier.widthIn(max = WIDEST)) { vm.change(i, it) } }
            d.error?.let { item(key = "error") {
                Column(Modifier.widthIn(max = WIDEST).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(it, color = P.Warning, style = SlothType.Body)
                    SlothButton("Try again", onClick = vm::again)
                }
            } }
        }
        HorizontalDivider(color = P.Border)
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
            if (d.writing) SlothButton("Stop here", onClick = vm::stop)
            SlothButton(when (d.kept) { 0 -> "Add cards"; 1 -> "Add 1 card"; else -> "Add ${d.kept} cards" }, primary = true, enabled = !d.writing && !d.adding && d.kept > 0, onClick = vm::add)
        }
    }
}

@Composable
private fun Draft(r: DraftRow, word: Boolean, romanization: String, from: String, modifier: Modifier, onChange: (DraftRow) -> Unit) {
    var editing by rememberSaveable { mutableStateOf(false) }
    Column(modifier.fillMaxWidth().clip(SlothShapes.Card).background(P.Card).border(1.dp, P.Border, SlothShapes.Card).padding(start = 16.dp, end = 10.dp, top = 6.dp, bottom = 14.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.weight(1f).clip(SlothShapes.Row).toggleable(r.keep, role = Role.Checkbox) { onChange(r.copy(keep = it)) }
                    .semantics { contentDescription = "Keep: ${r.front}" }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Tick(r.keep)
                Text(if (word) r.reading else from, color = P.Faint, style = SlothType.Small, maxLines = 1)
            }
            SlothLink(if (editing) "Done" else "Edit") { editing = !editing }
        }
        if (editing) {
            SlothField(r.front, { onChange(r.copy(front = it)) }, if (word) "Word" else "Question", lines = if (word) 1 else 2, max = CardWriting.MAX_QUESTION)
            if (word && romanization.isNotEmpty()) SlothField(r.reading, { onChange(r.copy(reading = it)) }, romanization, max = 120)
            // Put right by you, it's no longer in doubt.
            SlothField(r.back, { onChange(r.copy(back = it, check = false, keep = true)) }, if (word) "Meaning" else "Answer", lines = if (word) 1 else 2, max = CardWriting.MAX_ANSWER)
        } else {
            Text(r.front, color = if (r.keep) P.Text else P.Faint, style = if (word) SlothType.Title else SlothType.Heading)
            Text(r.back, color = if (r.keep) P.Muted else P.Faint, style = SlothType.Body, modifier = Modifier.padding(top = 4.dp, end = 6.dp))
            if (word && r.example.isNotBlank()) Text(r.example, color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 4.dp))
        }
        if (r.check) Text("This answer goes beyond what you marked, so it isn't ticked. Check it first.", color = P.Warning, style = SlothType.Small, modifier = Modifier.padding(top = 8.dp))
    }
}

private val WIDEST = 720.dp
