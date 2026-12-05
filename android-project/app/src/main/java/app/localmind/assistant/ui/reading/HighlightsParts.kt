package app.localmind.assistant.ui.reading

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.domain.persona.BuiltInPersonas
import app.localmind.assistant.domain.reading.Highlight
import app.localmind.assistant.ui.ask.AskSubject
import app.localmind.assistant.ui.ask.AskText
import app.localmind.assistant.ui.ask.LocalAsk
import app.localmind.assistant.ui.ask.QuickAsk
import app.localmind.assistant.domain.reading.Highlights
import app.localmind.assistant.ui.common.AppMessages
import app.localmind.assistant.ui.theme.SlothFonts
import app.localmind.assistant.ui.theme.SlothPalette as P

/**
 * "From your reading" in the morning paper (1.66): the highlights due today, at most three, each
 * with Remembered (it comes back later), Again soon (tomorrow), Make a card (Chinese passages)
 * and Ask the Librarian. Nothing shows when none are due.
 */
@Composable
fun FromYourReading(modifier: Modifier = Modifier) {
    val vm: HighlightsViewModel = hiltViewModel()
    val ask = LocalAsk.current
    val due by vm.due.collectAsStateWithLifecycle()
    Messages(vm)
    if (due.isEmpty()) return
    val today = vm.today()
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(P.Card).padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text(
            "FROM YOUR READING · ${due.size} TODAY", color = P.Muted, fontSize = 11.sp,
            fontWeight = FontWeight.Medium, letterSpacing = 1.2.sp
        )
        due.forEachIndexed { i, h ->
            if (i > 0) HorizontalDivider(color = P.Border)
            Passage(h, Highlights.seen(h, today)) {
                Chip("Remembered") { vm.remembered(h) }
                Chip("Again soon") { vm.again(h) }
                if (Highlights.isChinese(h.text)) Chip("Make a card") { vm.makeCard(h) }
                Chip("Ask") { ask.open(askAbout(h)) }
            }
        }
        Text(
            "Spaced like flashcards: what you remember comes back less often. All of them are in Library › Highlights.",
            color = P.Faint, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 8.dp)
        )
    }
}

/** Library › Highlights: every passage kept, newest first, with when it comes back. */
@Composable
fun HighlightsList(modifier: Modifier = Modifier) {
    val vm: HighlightsViewModel = hiltViewModel()
    val ask = LocalAsk.current
    val all by vm.all.collectAsStateWithLifecycle()
    Messages(vm)
    val today = vm.today()
    if (all.isEmpty()) {
        Box(modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.TopCenter) {
            Text(
                "No highlights yet. In the Reader, press and hold a passage and choose Highlight: it comes back in the " +
                    "morning paper three days later, then less often each time you remember it.",
                color = P.Muted, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.widthIn(max = 560.dp)
            )
        }
        return
    }
    LazyColumn(modifier.fillMaxSize().padding(horizontal = 24.dp)) {
        item {
            Text("${all.size} highlight${if (all.size == 1) "" else "s"}", color = P.Faint, fontSize = 12.sp, modifier = Modifier.padding(vertical = 10.dp))
        }
        items(all, key = { it.id }) { h ->
            Passage(h, Highlights.next(h, today)) {
                Chip("Ask") { ask.open(askAbout(h)) }
                if (Highlights.isChinese(h.text)) Chip("Make a card") { vm.makeCard(h) }
                Chip("Remove", quiet = true) { vm.remove(h) }
            }
            HorizontalDivider(color = P.Border)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
/** (2.1) Ask about a highlight: answered beside it, by the Librarian unless you pick someone else. */
private fun askAbout(h: Highlight) = AskSubject(
    place = "highlight", about = "the passage", suggested = BuiltInPersonas.LIBRARIAN.id, hint = "Ask about the passage…",
    quick = listOf(QuickAsk("Why it matters", "What does this passage say, and why might it matter? Connect it to the book if you can.")),
    here = AskText("highlight:${h.id}", "A passage from ${h.title}".take(120)) { h.text }
)

@Composable
private fun Passage(h: Highlight, line: String, actions: @Composable () -> Unit) {
    val chinese = Highlights.isChinese(h.text)
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "“${h.text}”", color = P.Text, fontSize = 15.sp, lineHeight = 23.sp,
            fontFamily = SlothFonts.Serif, fontStyle = if (chinese) FontStyle.Normal else FontStyle.Italic
        )
        Text(listOf(h.title, h.where, line).filter { it.isNotBlank() }.joinToString(" · "), color = P.Faint, fontSize = 12.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { actions() }
    }
}

@Composable
private fun Chip(text: String, quiet: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Text(
        text, color = if (quiet) P.Muted else P.Text, fontSize = 13.sp,
        modifier = Modifier.clip(shape).border(1.dp, P.Control, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 36.dp).padding(horizontal = 12.dp, vertical = 8.dp)
    )
}

@Composable
private fun Messages(vm: HighlightsViewModel) {
    val message by vm.message.collectAsStateWithLifecycle()
    LaunchedEffect(message) {
        message?.let {
            AppMessages.show(it)
            vm.clearMessage()
        }
    }
}
