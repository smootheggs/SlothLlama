package app.localmind.assistant.ui.edition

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)
    val coverage = Coverages.of(story, setup)
    val sources = Coverages.sources(story)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= WIDE_STORY
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.weight(0.42f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 16.dp, bottom = 48.dp)) {
                    Back(onClose)
                    Head(story, kicker, coverage, now)
                }
                Column(Modifier.weight(0.58f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(start = 8.dp, end = 24.dp, top = 56.dp, bottom = 48.dp)) {
                    Sources(sources, setup, shelved, now, actions)
                }
            }
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 48.dp)) {
                Column(Modifier.widthIn(max = 720.dp)) {
                    Back(onClose)
                    Head(story, kicker, coverage, now)
                    Spacer16()
                    Sources(sources, setup, shelved, now, actions)
                }
            }
        }
    }
}

private val WIDE_STORY = 840.dp

@Composable
private fun Spacer16() = Box(Modifier.height(16.dp))

@Composable
private fun Back(onClose: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onClose) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back to the paper", tint = P.Text)
        }
    }
}

@Composable
private fun Head(story: EdStory, kicker: String?, coverage: Coverage, now: Long) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!kicker.isNullOrBlank()) Text(kicker, color = P.Accent, style = SlothType.Section)
        Text(story.title, color = P.Text, style = SlothType.Display.copy(fontFamily = SERIF, fontWeight = FontWeight.Normal))
        if (story.summary.isNotBlank()) Text(story.summary, color = P.Muted, style = SlothType.Body)
        Text(Editions.smallPrint(story, now, outlets = false), color = P.Faint, style = SlothType.Small)
        CoverageView(coverage, Coverages.sources(story))
    }
}

/** How widely it was carried: the line, a bar by country, and the countries named. */
@Composable
private fun CoverageView(c: Coverage, sources: List<EdStory>) {
    Column(
        Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(12.dp)).background(P.Card).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(c.line.ifBlank { "Only one outlet told it" }, color = P.Text, style = SlothType.Heading)
        val known = c.countries.sumOf { it.second }
        if (known > 0) {
            Row(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))) {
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
private fun Sources(sources: List<EdStory>, setup: EditionSetup, shelved: Set<String>, now: Long, actions: StoryActions) {
    val readable = sources.count { Editions.hasClean(it) }
    Text(
        "Sources · ${sources.size}" + if (readable > 0) ", $readable read in full" else "",
        color = P.Muted, style = SlothType.Section, modifier = Modifier.padding(bottom = 4.dp)
    )
    sources.forEachIndexed { i, s ->
        if (i > 0) HorizontalDivider(color = P.Border)
        SourceRow(i + 1, s, setup, s.url.isNotBlank() && s.url in shelved, now, actions)
    }
    Text(
        "Read it here opens the clean copy that came with the paper, offline. Save for later keeps it on Later; " +
            "a source without a clean copy is fetched by the Lobster when you save it.",
        color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 12.dp)
    )
}

@Composable
private fun SourceRow(n: Int, s: EdStory, setup: EditionSetup, onShelf: Boolean, now: Long, actions: StoryActions) {
    val clean = Editions.hasClean(s)
    val note = Outlets.of(setup, s.outlet)
    val minutes = if (clean) readingMinutes(Editions.cleanText(s, asides = false)) else 0
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.Top) {
        Text("$n", color = P.Faint, style = SlothType.Small, modifier = Modifier.width(26.dp).padding(top = 2.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                listOfNotNull(s.outlet.ifBlank { null }, note?.country?.takeIf { it.isNotBlank() }, Editions.ago(s.at, now).takeIf { s.at > 0 })
                    .joinToString(" · "),
                color = P.Text, style = SlothType.Small, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(s.title, color = P.Text, style = SlothType.Body.copy(fontFamily = SERIF))
            Text(Coverages.reading(s, minutes), color = if (clean) P.Accent else P.Faint, style = SlothType.Small, maxLines = 2, overflow = TextOverflow.Ellipsis)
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
        Modifier.size(44.dp).clip(RoundedCornerShape(22.dp))
            .clickable(enabled = enabled, onClickLabel = label, onClick = onClick)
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
