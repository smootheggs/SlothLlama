package app.localmind.assistant.ui.chat.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.localmind.assistant.domain.attachments.LibraryPassage
import app.localmind.assistant.domain.library.CitedLines
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.theme.SlothPalette as P

/**
 * (2.62) Under a reply that cites the library: how many of its cited lines were found in the
 * pages they cite, and, for each that wasn't, the nearest sentence of that page and what of the
 * line isn't in it. A plain word-and-figure match, and it says so: it can show a line isn't in
 * its page, never that a line reads its page right.
 */
@Composable
fun CitedNote(checked: List<CitedLines.Checked>, passages: List<LibraryPassage>, messageId: String) {
    val cited = checked.filter { it.holds != null }
    if (cited.isEmpty()) return
    val marked = cited.filter { it.holds == false }
    val held = cited.size - marked.size
    // (2.64) The warning first, and the check's scope in its own words: text and figures matched,
    // not meaning confirmed.
    Text(
        if (marked.isEmpty()) "All ${cited.size} cited line${if (cited.size == 1) "" else "s"} match the cited text and figures"
        else "${marked.size} line${if (marked.size == 1) "" else "s"} not found in ${if (marked.size == 1) "its" else "their"} cited page · $held of ${cited.size} match the cited text and figures",
        style = SlothType.Small, color = if (marked.isEmpty()) P.Faint else P.Warning, modifier = Modifier.padding(top = 4.dp)
    )
    if (marked.isEmpty()) return
    Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        marked.take(MAX_CARDS).forEachIndexed { i, c ->
            val n = c.cites.firstOrNull { it in 1..passages.size }
            val p = n?.let { passages[it - 1] }
            var open by rememberSaveable("$messageId-cite-$i") { mutableStateOf(false) }
            Column(
                Modifier.fillMaxWidth().clip(SlothShapes.Card).background(P.Elevated).border(1.dp, P.Border, SlothShapes.Card)
                    .clickable(role = Role.Button, onClickLabel = if (open) "Hide the cited passage" else "Compare the unverified line with its cited passage") { open = !open }
                    .heightIn(min = 48.dp).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    if (p == null) "Cites a page that wasn't sent" else "Not found in [$n] · ${p.title}${if (p.where.isNotBlank()) " — ${p.where}" else ""}",
                    style = SlothType.Small, color = P.Muted
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // A cue that isn't colour or underline alone: a bar and a badge.
                    Column(Modifier.width(3.dp).heightIn(min = 20.dp).background(P.Warning)) {}
                    Text(c.text, style = SlothType.Body, color = P.Text, modifier = Modifier.weight(1f).semantics { contentDescription = "Unverified line: ${c.text}" })
                    Text("?", style = SlothType.Label, color = P.Warning)
                }
                if (p != null) {
                    val missing = CitedLines.missing(c.text, p.text)
                    if (missing.isNotEmpty()) Text("Not in that page: " + missing.joinToString(", ") { "“$it”" }, style = SlothType.Small, color = P.Warning)
                    Row {
                        Column(Modifier.width(2.dp).heightIn(min = 16.dp).background(P.BorderStrong)) {}
                        Text(
                            if (open) p.text.take(MAX_PAGE) else CitedLines.nearest(c.text, p.text),
                            style = SlothType.Small, color = P.Muted, modifier = Modifier.padding(start = 10.dp)
                        )
                    }
                    Text(if (open) "Hide the page" else "Show the whole passage", style = SlothType.Small, color = P.Accent)
                }
            }
        }
        if (marked.size > MAX_CARDS) Text("${marked.size - MAX_CARDS} more marked", style = SlothType.Small, color = P.Faint)
        Text("Checked by matching words and figures, not by reading for sense.", style = SlothType.Small, color = P.Faint)
    }
}

private const val MAX_CARDS = 4
private const val MAX_PAGE = 1_600
