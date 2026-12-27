package app.localmind.assistant.ui.edition

import app.localmind.assistant.ui.theme.SlothShapes
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Description
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import app.localmind.assistant.data.edition.WriterState
import app.localmind.assistant.domain.edition.Brief
import app.localmind.assistant.domain.edition.BriefLine
import app.localmind.assistant.domain.edition.Briefs
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.localmind.assistant.domain.edition.Coverage
import app.localmind.assistant.domain.edition.Coverages
import app.localmind.assistant.domain.edition.EdStory
import app.localmind.assistant.domain.edition.EditionSetup
import app.localmind.assistant.domain.edition.Editions
import app.localmind.assistant.domain.edition.Outlets
import app.localmind.assistant.ui.theme.SlothPalette as P
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.reader.readingMinutes

/*
 * (2.7) A story's own page: its headline, how widely it was carried (outlets, countries,
 * languages, as far as the outlet table knows them) and every outlet's article, each with its own
 * three actions: read it here (when its clean copy came with the paper), save it for later, open
 * its page. Opened from a story's coverage line. Upright, one column; sideways on a wide screen,
 * the story on the left and its sources on the right. What we know and the checked summary come
 * in the next part of the news portal.
 */

@Composable
internal fun StoryPage(
    story: EdStory,
    kicker: String?,
    setup: EditionSetup,
    shelved: Set<String>,
    now: Long,
    actions: StoryActions,
    onClose: () -> Unit,
    /** (2.9) Its summary written and checked on this tablet, when there is one. */
    brief: Brief? = null,
    made: Long = 0,
    writing: WriterState = WriterState.Waiting(),
    /** (2.10) The source open in the reader beside it, by key, marked in the list. */
    reading: String? = null,
    /** (2.10) Whether the whole story is on Later. */
    storySaved: Boolean = false,
    /** (2.14) How its outlets lean, whether it's mostly from one side, and whose ratings these are. */
    spread: app.localmind.assistant.domain.edition.Spread? = null,
    oneSided: String? = null,
    credit: String = ""
) {
    BackHandler(onBack = onClose)
    val coverage = Coverages.of(story, setup)
    val sources = Coverages.sources(story)
    // The source whose citation was tapped, with the line it was tapped on.
    var citing by remember(story.url) { mutableStateOf<Pair<Int, String>?>(null) }
    // (2.14) The source list narrowed to one side, from the spectrum's pills.
    var filter by remember(story.url) { mutableStateOf(LeanFilter.ALL) }
    val head: @Composable () -> Unit = {
        Head(story, kicker, coverage, now)
        spread?.let { SpectrumView(it, oneSided, credit, filter) { f -> filter = f } }
    }
    val leanOf: (EdStory) -> String? = { s -> spread?.leanOf?.get(app.localmind.assistant.domain.edition.Outlets.key(s.outlet)) }
    val known: @Composable () -> Unit = {
        Known(story, brief, coverage, setup, made, writing, sources) { n, line -> citing = n to line }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= WIDE_STORY
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.weight(0.42f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 16.dp, bottom = 48.dp)) {
                    Back(onClose, story, storySaved, actions)
                    head()
                    known()
                }
                Column(Modifier.weight(0.58f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(start = 8.dp, end = 24.dp, top = 56.dp, bottom = 48.dp)) {
                    Sources(sources, setup, shelved, now, actions, reading, filter, leanOf)
                }
            }
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 48.dp)) {
                Column(Modifier.widthIn(max = 720.dp)) {
                    Back(onClose, story, storySaved, actions)
                    head()
                    known()
                    Spacer16()
                    Sources(sources, setup, shelved, now, actions, reading, filter, leanOf)
                }
            }
        }
    }
    citing?.let { (n, line) ->
        sources.getOrNull(n - 1)?.let { src ->
            CitationSheet(n, line, src, setup, src.url.isNotBlank() && src.url in shelved, actions) { citing = null }
        }
    }
}

private val WIDE_STORY = 840.dp

/**
 * (2.9) What we know: the checked lines, each with its sources' numbers (tap one for the passage it
 * rests on), how accounts differ, the mark and what it means, and who wrote it. Before it's
 * written, when it will be.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Known(
    story: EdStory,
    brief: Brief?,
    coverage: Coverage,
    setup: EditionSetup,
    made: Long,
    writing: WriterState,
    sources: List<EdStory>,
    onCite: (Int, String) -> Unit
) {
    val numberOf = sources.mapIndexed { i, s -> Editions.storyKey(s) to i + 1 }.toMap()
    Column(Modifier.fillMaxWidth().padding(top = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("What we know", color = P.Muted, style = SlothType.Section)
        if (brief == null || brief.lines.isEmpty()) {
            val waiting = when {
                brief != null -> brief.none
                setup.summaries == Briefs.OFF -> "Summaries are off in the Express's settings."
                writing is WriterState.Writing && writing.key == Editions.storyKey(story) -> "Being written on this tablet, then checked against the sources…"
                writing is WriterState.Waiting && writing.why.isNotBlank() -> "Coming: written on this tablet ${writing.why}."
                writing is WriterState.Failed -> "Not written yet: ${writing.message}"
                else -> "Coming: written on this tablet when the tablet is charging, or the Express is open."
            }
            Text(waiting, color = P.Faint, style = SlothType.Small)
            return@Column
        }
        brief.lines.forEach { l -> KnownLine(l, numberOf, onCite) }
        if (brief.differ.isNotEmpty()) {
            Text("Where accounts differ", color = P.Muted, style = SlothType.Section, modifier = Modifier.padding(top = 6.dp))
            brief.differ.forEach { l -> KnownLine(l, numberOf, onCite) }
        }
        // (2.10) Background, dated events and what it means, each line checked the same way.
        listOf("Context" to brief.context, "Timeline" to brief.timeline, "Impact" to brief.impact).forEach { (title, lines) ->
            if (lines.isNotEmpty()) {
                Text(title, color = P.Muted, style = SlothType.Section, modifier = Modifier.padding(top = 6.dp))
                lines.forEach { l -> KnownLine(l, numberOf, onCite) }
            }
        }
        Briefs.mark(brief, story, coverage, setup.corroboratedAt, made)?.let { mark ->
            Column(
                Modifier.fillMaxWidth().clip(SlothShapes.Field).background(P.Card).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(Briefs.label(mark, coverage), color = if (mark == Briefs.CORROBORATED) P.Accent else P.Text, style = SlothType.Body, fontWeight = FontWeight.Medium)
                Text(Briefs.meaning(mark), color = P.Muted, style = SlothType.Small)
            }
        }
        Text(
            listOfNotNull(
                "Written on this tablet" + if (brief.by.isNotBlank()) " by ${brief.by.substringBeforeLast('.')}" else "",
                "every line checked against the sources it cites",
                if (brief.dropped > 0) "${brief.dropped} that didn't hold taken out" else null
            ).joinToString(" · "),
            color = P.Faint, style = SlothType.Small
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KnownLine(l: BriefLine, numberOf: Map<String, Int>, onCite: (Int, String) -> Unit) {
    val ns = l.cites.mapNotNull { numberOf[it] }.distinct().sorted()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(l.text, color = P.Text, style = SlothType.Body.copy(fontFamily = SERIF))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ns.forEach { n ->
                Box(
                    Modifier.size(width = 36.dp, height = 28.dp).clip(SlothShapes.Row).background(P.AccentSoft)
                        .clickable(role = Role.Button, onClickLabel = "Show what source $n says") { onCite(n, l.text) },
                    contentAlignment = Alignment.Center
                ) { Text("$n", color = P.Accent, style = SlothType.Small) }
            }
        }
    }
}

/** (2.9) What a source says for a line: its outlet, headline and the passage, and its three actions. */
@Composable
private fun CitationSheet(n: Int, line: String, s: EdStory, setup: EditionSetup, onShelf: Boolean, actions: StoryActions, onDismiss: () -> Unit) {
    val note = Outlets.of(setup, s.outlet)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = P.Card,
        title = {
            Text(
                "$n · " + listOfNotNull(s.outlet.ifBlank { null }, note?.country?.takeIf { it.isNotBlank() }).joinToString(" · "),
                color = P.Text, style = SlothType.Heading
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(s.title, color = P.Text, style = SlothType.Body.copy(fontFamily = SERIF))
                Text("The line:", color = P.Faint, style = SlothType.Small)
                Text(line, color = P.Muted, style = SlothType.Small)
                Text("What it says:", color = P.Faint, style = SlothType.Small)
                Text(
                    Briefs.passage(line, s), color = P.Text, style = SlothType.Body,
                    modifier = Modifier.clip(SlothShapes.Row).background(P.AccentSoft).padding(10.dp)
                )
                if (!Editions.hasClean(s)) Text("Only its headline and summary came with the paper.", color = P.Faint, style = SlothType.Small)
            }
        },
        confirmButton = {
            Row {
                // (2.10) Opened at the passage, marked; beside the story when the tablet is sideways.
                if (Editions.hasClean(s)) TextButton(onClick = {
                    onDismiss()
                    val at = actions.readAt
                    if (at != null) at(s, Briefs.findText(Briefs.passage(line, s))) else actions.readClean(s)
                }) { Text("Read it here", color = P.Accent) }
                if (s.url.isNotBlank() && !onShelf) TextButton(onClick = { actions.later(s) }) { Text("Save for later", color = P.Accent) }
                if (s.url.isNotBlank()) TextButton(onClick = { onDismiss(); actions.openPage(s) }) { Text("Open the page", color = P.Accent) }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close", color = P.Muted) } }
    )
}

@Composable
private fun Spacer16() = Box(Modifier.height(16.dp))

@Composable
private fun Back(onClose: () -> Unit, story: EdStory, saved: Boolean, actions: StoryActions) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onClose) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back to the paper", tint = P.Text)
        }
        Box(Modifier.weight(1f))
        // (2.10) The whole story on Later: its summary, sources and every article read clean, as one.
        actions.saveStory?.let { save ->
            IconButton(onClick = { save(story) }) {
                Icon(
                    if (saved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                    contentDescription = if (saved) "Save the whole story to Later again, updated" else "Save the whole story to Later",
                    tint = if (saved) P.Accent else P.Text
                )
            }
        }
    }
}

@Composable
private fun Head(story: EdStory, kicker: String?, coverage: Coverage, now: Long) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!kicker.isNullOrBlank()) Text(kicker, color = P.Accent, style = SlothType.Section)
        Text(story.title, color = P.Text, style = SlothType.Display.copy(fontFamily = SERIF, fontWeight = FontWeight.Normal))
        if (app.localmind.assistant.domain.edition.Summaries.worthShowing(story.title, story.summary)) Text(story.summary, color = P.Muted, style = SlothType.Body)
        Text(Editions.smallPrint(story, now, outlets = false), color = P.Faint, style = SlothType.Small)
        CoverageView(coverage, Coverages.sources(story))
    }
}

/** How widely it was carried: the line, a bar by country, and the countries named. */
@Composable
private fun CoverageView(c: Coverage, sources: List<EdStory>) {
    Column(
        Modifier.fillMaxWidth().padding(top = 8.dp).clip(SlothShapes.Field).background(P.Card).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(c.line.ifBlank { "Only one outlet told it" }, color = P.Text, style = SlothType.Heading)
        val known = c.countries.sumOf { it.second }
        if (known > 0) {
            Row(Modifier.fillMaxWidth().height(8.dp).clip(SlothShapes.Tag)) {
                val shown = c.countries.take(SHADES.size)
                shown.forEachIndexed { i, (_, n) ->
                    Box(Modifier.weight(n.toFloat()).fillMaxHeight().background(P.Accent.copy(alpha = SHADES[i])))
                }
                val rest = known - shown.sumOf { it.second } + c.unknown
                if (rest > 0) Box(Modifier.weight(rest.toFloat()).fillMaxHeight().background(P.Border))
            }
            Text(
                c.countries.take(SHADES.size).joinToString(" · ") { (country, n) -> "$country $n" } +
                    (if (c.countries.size > SHADES.size) " · ${c.countries.size - SHADES.size} more" else ""),
                color = P.Muted, style = SlothType.Small
            )
        }
        val joined = sources.count { it.joined.isNotBlank() }
        if (joined > 0) Text("$joined joined from other languages by meaning, on this tablet.", color = P.Faint, style = SlothType.Small)
        if (c.unknown > 0) {
            Text(
                "${c.unknown} not in your outlet table yet: their country isn't counted.",
                color = P.Faint, style = SlothType.Small
            )
        }
    }
}

private val SHADES = listOf(1f, 0.75f, 0.55f, 0.4f, 0.28f)

@Composable
private fun Sources(
    sources: List<EdStory>, setup: EditionSetup, shelved: Set<String>, now: Long, actions: StoryActions, reading: String?,
    filter: LeanFilter = LeanFilter.ALL, leanOf: (EdStory) -> String? = { null }
) {
    val readable = sources.count { Editions.hasClean(it) }
    Text(
        "Sources · ${sources.size}" + if (readable > 0) ", $readable read in full" else "",
        color = P.Muted, style = SlothType.Section, modifier = Modifier.padding(bottom = 4.dp)
    )
    // Numbered as in the summary; narrowed by the spectrum's pills (the numbers stay).
    var first = true
    sources.forEachIndexed { i, s ->
        if (!filter.keeps(leanOf(s))) return@forEachIndexed
        if (!first) HorizontalDivider(color = P.Border)
        first = false
        SourceRow(i + 1, s, setup, s.url.isNotBlank() && s.url in shelved, now, actions, reading == Editions.storyKey(s), leanOf(s))
    }
    if (first) Text("None of its outlets here.", color = P.Faint, style = SlothType.Small)
    Text(
        "Read it here opens the clean copy that came with the paper, offline. Save for later keeps it on Later; " +
            "a source without a clean copy is fetched by the Lobster when you save it.",
        color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 12.dp)
    )
}

@Composable
private fun SourceRow(n: Int, s: EdStory, setup: EditionSetup, onShelf: Boolean, now: Long, actions: StoryActions, open: Boolean = false, lean: String? = null) {
    val clean = Editions.hasClean(s)
    val note = Outlets.of(setup, s.outlet)
    val minutes = if (clean) readingMinutes(Editions.cleanText(s, asides = false)) else 0
    // (2.10) The one open in the reader beside the story is marked, so you know where you are.
    Row(
        Modifier.fillMaxWidth().clip(SlothShapes.Row).background(if (open) P.AccentSoft else Color.Transparent)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text("$n", color = if (open) P.Accent else P.Faint, style = SlothType.Small, modifier = Modifier.width(26.dp).padding(top = 2.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                listOfNotNull(
                    s.outlet.ifBlank { null }, note?.country?.takeIf { it.isNotBlank() },
                    lean?.let { app.localmind.assistant.domain.edition.Spectrum.label(it) }, Editions.ago(s.at, now).takeIf { s.at > 0 }
                )
                    .joinToString(" · "),
                color = P.Text, style = SlothType.Small, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(s.title, color = P.Text, style = SlothType.Body.copy(fontFamily = SERIF))
            Text(
                if (open) "Open beside the story" else Coverages.reading(s, minutes),
                color = if (clean) P.Accent else P.Faint, style = SlothType.Small, maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            // (2.8) Joined on the tablet by meaning, not by the Lobster's word test: said so, with why.
            if (s.joined.isNotBlank()) Text("joined by ${s.joined}", color = P.Faint, style = SlothType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(Modifier.padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            SourceAction(Icons.Outlined.Description, "Read ${s.outlet}'s article here", enabled = clean, on = false) { actions.readClean(s) }
            SourceAction(
                if (onShelf) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                if (onShelf) "${s.outlet}'s article is on your Later shelf" else "Save ${s.outlet}'s article for later",
                enabled = s.url.isNotBlank() && !onShelf, on = onShelf
            ) { actions.later(s) }
            SourceAction(Icons.AutoMirrored.Outlined.OpenInNew, "Open ${s.outlet}'s page", enabled = s.url.isNotBlank(), on = false) { actions.openPage(s) }
        }
    }
}

@Composable
private fun SourceAction(icon: ImageVector, label: String, enabled: Boolean, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(SlothShapes.Round)
            .clickable(role = Role.Button, enabled = enabled, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon, contentDescription = null, modifier = Modifier.size(20.dp),
            tint = when {
                on -> P.Accent
                enabled -> P.Muted
                else -> P.Faint.copy(alpha = 0.4f)
            }
        )
    }
}
