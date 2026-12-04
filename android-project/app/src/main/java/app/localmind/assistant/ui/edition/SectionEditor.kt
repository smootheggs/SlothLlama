package app.localmind.assistant.ui.edition

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.TextFields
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.domain.edition.EditionSection
import app.localmind.assistant.domain.edition.EditionSetup
import app.localmind.assistant.domain.edition.Editions
import app.localmind.assistant.domain.edition.PlaceFacts
import app.localmind.assistant.domain.edition.Region
import app.localmind.assistant.domain.edition.SectionAbout
import app.localmind.assistant.domain.edition.StoryRules
import app.localmind.assistant.domain.edition.Sections
import app.localmind.assistant.domain.edition.TryOut
import app.localmind.assistant.ui.trading.Field
import app.localmind.assistant.ui.trading.FilledButton
import app.localmind.assistant.ui.trading.Pill
import app.localmind.assistant.ui.trading.QuietButton
import app.localmind.assistant.ui.theme.SlothPalette as P
import app.localmind.assistant.ui.theme.SlothType

/*
 * (1.95) Sections from anything: a new section starts from what it's about (a country or region
 * from the Atlas, words, or a starter), and the editor shows the words that came of it, what the
 * section searches and how it judges, with the rest folded under Fine-tune. Try it asks the
 * Lobster to make it now.
 */

/** What a search for a section's subject offers: a country, a region, or the words as typed. */
private sealed interface Pick {
    data class Place(val f: PlaceFacts) : Pick
    data class Area(val r: Region) : Pick
    data class Words(val words: List<String>) : Pick
}

/** A search box for what a section is about, and what it finds. */
@Composable
private fun AboutSearch(vm: EditionViewModel, hint: String, onPick: (Pick) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val book by vm.book.collectAsStateWithLifecycle()
    Field("What it's about", query, hint) { query = it.take(80) }
    val q = query.trim()
    if (q.length < 2) return
    val places = remember(q, book) { vm.places(q) }
    val regions = remember(q) { Sections.regionsFor(q) }
    Column(Modifier.padding(top = 6.dp)) {
        if (places.isNotEmpty() || regions.isNotEmpty()) Caption("From the Atlas")
        places.forEach { f ->
            PickRow(Icons.Outlined.Place, f.english, "country", listOfNotNull(f.capital, f.subregion.ifBlank { null }).joinToString(" · ")) { onPick(Pick.Place(f)); query = "" }
        }
        regions.forEach { r ->
            PickRow(Icons.Outlined.Public, r.label, "region", "${book?.places?.count(r.has) ?: 0} countries") { onPick(Pick.Area(r)); query = "" }
        }
        Caption("Or as words")
        val words = Sections.split(q)
        PickRow(Icons.Outlined.TextFields, words.joinToString(", ") { "“$it”" }, "words", "Headlines with these words, nothing added") { onPick(Pick.Words(words)); query = "" }
        if (book == null) Text("The Atlas is still opening…", color = P.Faint, style = SlothType.Small)
    }
}

@Composable
private fun PickRow(icon: ImageVector, title: String, kind: String, detail: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = P.Muted, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = P.Text, style = SlothType.Body, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (detail.isNotBlank()) Text(detail, color = P.Faint, style = SlothType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(kind, color = P.Faint, style = SlothType.Small)
    }
}

@Composable
internal fun Caption(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), color = P.Faint, style = SlothType.Label, modifier = modifier.padding(top = 14.dp, bottom = 4.dp))
}

/** A new section: what's it about, or a starter. Picking one opens the editor. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NewSectionPage(setup: EditionSetup, vm: EditionViewModel, onPicked: (EditionSection) -> Unit, onCancel: () -> Unit) {
    BackHandler(onBack = onCancel)
    var removing by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 48.dp)) {
        Column(Modifier.widthIn(max = 720.dp)) {
            EditorHead("New section", "A place, a region, words, or a starter", onBack = onCancel) {}
            AboutSearch(vm, "Venezuela, Latin America, F1…") { pick ->
                val s = when (pick) {
                    is Pick.Place -> vm.newPlace(pick.f)
                    is Pick.Area -> vm.newRegion(pick.r)
                    is Pick.Words -> vm.newWords(pick.words)
                }
                if (s != null) onPicked(s)
            }
            Text(
                "A country or region brings its names, its people, its capital and cities, in the language of the news you choose. Words are taken as you type them.",
                color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 6.dp)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Caption("Starters", Modifier.weight(1f))
                if (setup.starters.isNotEmpty()) QuietButton(if (removing) "Done" else "Remove some", muted = true) { removing = !removing }
            }
            Text("Saved settings, not part of the app: keep any section as a starter from its page.", color = P.Faint, style = SlothType.Small)
            FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                setup.starters.forEach { st ->
                    Pill(if (removing) "${st.name}  ×" else st.name, selected = removing, quiet = true, small = true) {
                        if (removing) vm.removeStarter(st.name) else onPicked(vm.newFromStarter(st))
                    }
                }
            }
            Text(
                "Or follow a story: long press it in the paper and choose Follow this story.",
                color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 18.dp)
            )
        }
    }
}

@Composable
private fun EditorHead(title: String, subtitle: String, onBack: () -> Unit, action: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back to the settings", tint = P.Text) }
        Column(Modifier.weight(1f)) {
            Text(title, color = P.Text, style = SlothType.Title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = P.Faint, style = SlothType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        action()
    }
}

/**
 * A section's page: its name, what it's about and the words that came of it, the news it searches,
 * how many and how fresh; Fine-tune for the rest; Try it to see what it would make now.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SectionEditor(
    draft: EditionSection,
    isNew: Boolean,
    vm: EditionViewModel,
    onChange: (EditionSection) -> Unit,
    onClose: () -> Unit
) {
    var addingAbout by remember { mutableStateOf(false) }
    var showWords by remember { mutableStateOf(false) }
    var fine by remember { mutableStateOf(false) }
    var allNews by remember { mutableStateOf(false) }
    val book by vm.book.collectAsStateWithLifecycle()
    val tries by vm.tries.collectAsStateWithLifecycle()
    val trying by vm.trying.collectAsStateWithLifecycle()
    val compiled = remember(draft, book) { vm.recompile(draft) }
    val notes = remember(draft, book) { vm.notes(draft) }
    fun save() {
        vm.saveSection(draft.copy(name = draft.name.trim().ifBlank { "News" }.take(40)))
        onClose()
    }
    BackHandler(onBack = onClose)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 48.dp)) {
        Column(Modifier.widthIn(max = 760.dp)) {
            EditorHead(draft.name.ifBlank { "New section" }, if (isNew) "New section · not added yet" else "Section · ${draft.count} stories", onBack = onClose) {
                FilledButton(if (isNew) "Add it" else "Done", onClick = ::save)
            }
            Field("Name", draft.name, "Venezuela") { onChange(draft.copy(name = it.take(40))) }

            Caption("About")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                draft.about.forEach { a ->
                    Pill("${a.label}  ×", selected = true, quiet = true, small = true) { onChange(draft.copy(about = draft.about - a)) }
                }
                Pill(if (addingAbout) "Close" else "+ place or words", selected = false, small = true) { addingAbout = !addingAbout }
            }
            if (addingAbout) {
                AboutSearch(vm, "a country, a region, or words") { pick ->
                    val about = when (pick) {
                        is Pick.Place -> SectionAbout(SectionAbout.PLACE, pick.f.a3, pick.f.english)
                        is Pick.Area -> SectionAbout(SectionAbout.REGION, pick.r.key, pick.r.label)
                        is Pick.Words -> SectionAbout(SectionAbout.WORDS, label = pick.words.joinToString(", ").take(80), words = pick.words)
                    }
                    onChange(draft.copy(about = (draft.about + about).distinctBy { it.kind + it.key + it.label }))
                    addingAbout = false
                }
            }
            if (compiled.match.isNotEmpty()) {
                val shown = compiled.match.take(12).joinToString(", ") + if (compiled.match.size > 12) " and ${compiled.match.size - 12} more" else ""
                Text(
                    "Stories whose headline${if (draft.inSummary) " or summary" else ""} has: $shown",
                    color = P.Muted, style = SlothType.Small, modifier = Modifier.padding(top = 10.dp)
                )
                QuietButton(if (showWords) "Hide the words" else "Change the words") { showWords = !showWords }
            } else if (draft.about.isEmpty()) {
                Text("No words: every story from its feeds comes in (the paper's mute words still apply).", color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 8.dp))
            }
            notes.forEach { n ->
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.Info, contentDescription = null, tint = P.Warning, modifier = Modifier.size(16.dp).padding(top = 2.dp))
                    Text(n, color = P.Warning, style = SlothType.Small)
                }
            }
            if (showWords) {
                Text("Tap a word to leave it out; tap a struck one to bring it back. A word ending in * takes its endings.", color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 6.dp))
                FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    compiled.match.forEach { w ->
                        Pill("$w  ×", selected = true, quiet = true, small = true) {
                            onChange(if (w in draft.added) draft.copy(added = draft.added - w) else draft.copy(removed = (draft.removed + w).distinct()))
                        }
                    }
                    draft.removed.forEach { w ->
                        Pill("+ $w", selected = false, small = true) { onChange(draft.copy(removed = draft.removed - w)) }
                    }
                }
                WordChips("Add words", "your own, beside the ones above", emptyList()) { add -> onChange(draft.copy(added = (draft.added + add).distinct().take(40))) }
            }

            if (draft.about.isNotEmpty() || draft.added.isNotEmpty()) {
                Caption("News in")
                val suggested = remember(draft.about, book) { suggestedNews(draft, book) }
                val options = (draft.news + suggested + if (allNews) Sections.EDITIONS.map { it.spec } else emptyList()).distinct()
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    options.forEach { spec ->
                        val on = spec in draft.news || (draft.news.isEmpty() && spec == Sections.ENGLISH_US)
                        Pill(Sections.editionLabel(spec), selected = on, quiet = true, small = true) {
                            val now = draft.news.ifEmpty { listOf(Sections.ENGLISH_US) }
                            val next = if (spec in now) now - spec else (now + spec).takeLast(3)
                            onChange(draft.copy(news = next))
                        }
                    }
                    Pill(if (allNews) "Fewer" else "More editions", selected = false, small = true) { allNews = !allNews }
                }
                Text("Its words come in English and each language you pick. Up to three editions.", color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 6.dp))
            }

            Caption("How many, how fresh")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Stories", color = P.Muted, style = SlothType.Body, modifier = Modifier.weight(1f))
                Stepper(draft.count, 1, 12) { onChange(draft.copy(count = it)) }
            }
            if (compiled.search.isNotEmpty()) {
                Choices("Fresh within", listOf(1 to "1 day", 2 to "2 days", 7 to "1 week"), draft.days) { onChange(draft.copy(days = it)) }
            }
            if (compiled.match.isNotEmpty()) {
                Choices("Look for the words in", listOf(false to "The headline", true to "Headline and summary"), draft.inSummary) { onChange(draft.copy(inSummary = it)) }
            }
            // (1.97) Where its stories go.
            Choices(
                "Its stories go to",
                listOf(StoryRules.TO_PAPER to "The paper", StoryRules.TO_BOTH to "Paper and Later", StoryRules.TO_LATER to "Later only"),
                draft.to.takeIf { it == StoryRules.TO_BOTH || it == StoryRules.TO_LATER } ?: StoryRules.TO_PAPER
            ) { onChange(draft.copy(to = it)) }
            if (draft.to == StoryRules.TO_BOTH || draft.to == StoryRules.TO_LATER) {
                Text(
                    "Stories read clean go on Later as the paper comes; the Lobster fetches others, ${StoryRules.MAX_FETCH} a paper at most. " +
                        "Done by the device that prints the paper; Later reaches the others with devices in step.",
                    color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 6.dp)
                )
            }

            Row(
                Modifier.fillMaxWidth().padding(top = 14.dp).heightIn(min = 52.dp).clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { fine = !fine },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Fine-tune", color = P.Text, style = SlothType.Body, fontWeight = FontWeight.Medium)
                    Text("Feeds you trust · narrow it · never · lift · words it needs · one outlet · outlets left out", color = P.Faint, style = SlothType.Small, maxLines = 2)
                }
                Text(if (fine) "Hide" else "Show", color = P.Accent, style = SlothType.Small)
            }
            HorizontalDivider(color = P.Border)
            if (fine) FineTune(draft, onChange)

            TryCard(draft, tries[draft.id], trying[draft.id], onTry = { vm.tryIt(draft) })

            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                QuietButton("Keep as a starter") { vm.saveStarter(draft) }
                if (!isNew) QuietButton("Remove the section", muted = true) { vm.removeSection(draft.id); onClose() }
            }
        }
    }
}

/** The editions to offer: a country's own and English; a region's; English for words. */
private fun suggestedNews(s: EditionSection, book: app.localmind.assistant.domain.edition.PlaceBook?): List<String> =
    s.about.flatMap { a ->
        when (a.kind) {
            SectionAbout.PLACE -> book?.byA3?.get(a.key)?.let { Sections.editionsFor(it.a2) }.orEmpty()
            SectionAbout.REGION -> Sections.region(a.key)?.suggest.orEmpty()
            else -> emptyList()
        }
    }.ifEmpty { listOf(Sections.ENGLISH_US) }.distinct()

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun <T> Choices(label: String, options: List<Pair<T, String>>, value: T, onPick: (T) -> Unit) {
    Column(Modifier.padding(top = 10.dp)) {
        Text(label, color = P.Muted, style = SlothType.Body)
        FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (v, l) -> Pill(l, selected = v == value, quiet = true, small = true) { onPick(v) } }
        }
    }
}

/** What Fine-tune holds: feeds, narrowing, never, lift, how many words, one outlet's share, outlets left out. */
@Composable
private fun FineTune(s: EditionSection, onChange: (EditionSection) -> Unit) {
    Column(Modifier.padding(top = 6.dp)) {
        Caption("Feeds and pages you trust")
        s.sources.forEach { src ->
            Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(Editions.sourceLabel(src), color = P.Text, style = SlothType.Body, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                QuietButton("Remove", muted = true) { onChange(s.copy(sources = s.sources - src)) }
            }
        }
        var link by remember { mutableStateOf("") }
        Row(verticalAlignment = Alignment.Bottom) {
            Box(Modifier.weight(1f)) { Field("Add a feed or page", link, "https://…/rss.xml") { link = it.take(500) } }
            QuietButton("Add") {
                val src = Editions.source(link)?.takeIf { it.startsWith("https://") || it == "top" }
                if (src != null) onChange(s.copy(sources = (s.sources + src).distinct().take(6)))
                link = ""
            }
        }
        Text("Their stories meet the section's words too, when it has some.", color = P.Faint, style = SlothType.Small)
        WordChips("Narrow it", "and one of these too", s.narrow) { onChange(s.copy(narrow = it)) }
        WordChips("Never", "left out wherever they appear; beats everything", s.never) { onChange(s.copy(never = it)) }
        WordChips("Lift", "these come first", s.lift) { onChange(s.copy(lift = it)) }
        Choices("Words a headline needs", listOf(1 to "One", 2 to "Two", 3 to "Three"), s.atLeast) { onChange(s.copy(atLeast = it)) }
        Choices("From one outlet", listOf(0 to "Any number", 2 to "At most 2", 1 to "At most 1"), s.perOutlet) { onChange(s.copy(perOutlet = it)) }
        WordChips("Outlets left out here", "as the paper names them", s.neverFrom) { onChange(s.copy(neverFrom = it)) }
    }
}

/** Try it: ask the Lobster to make the section now, and what it said. */
@Composable
private fun TryCard(s: EditionSection, answer: TryOut?, askedAt: Long?, onTry: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(top = 18.dp).clip(RoundedCornerShape(16.dp)).background(P.Card).border(1.dp, P.Border, RoundedCornerShape(16.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Outlined.Science, contentDescription = null, tint = P.Lobster, modifier = Modifier.size(20.dp))
            Column(Modifier.weight(1f)) {
                Text("Try it", color = P.Text, style = SlothType.Body, fontWeight = FontWeight.Medium)
                val line = when {
                    askedAt != null -> "Asked the Lobster: its answer shows here when it comes"
                    answer != null -> "The Lobster answered · ${answer.looked} looked at · ${answer.stories.size} kept" + if (answer.spare > 0) " · ${answer.spare} more would fit" else ""
                    else -> "The Lobster makes this section now and says what it would keep and leave out, and why. Nothing is remembered."
                }
                Text(line, color = P.Faint, style = SlothType.Small)
            }
            QuietButton(if (answer != null) "Again" else "Try it", onClick = onTry)
        }
        answer?.let { a ->
            a.stories.forEach { st -> TryRow(true, st.title, listOf(st.outlet, st.why).filter { it.isNotBlank() }.joinToString(" · ")) }
            a.left.take(12).forEach { l -> TryRow(false, l.title, listOf(l.outlet, l.why).filter { it.isNotBlank() }.joinToString(" · ")) }
            if (a.left.size > 12) Text("and ${a.left.size - 12} more left out", color = P.Faint, style = SlothType.Small)
            a.notes.forEach { Text(it, color = P.Warning, style = SlothType.Small) }
            Text("Made from what its sources have today, stories already in a paper included.", color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
private fun TryRow(kept: Boolean, title: String, why: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(
            if (kept) Icons.Outlined.Check else Icons.Outlined.Close,
            contentDescription = if (kept) "Kept" else "Left out",
            tint = if (kept) P.Accent else P.Faint, modifier = Modifier.size(18.dp).padding(top = 2.dp)
        )
        Column(Modifier.weight(1f)) {
            Text(title, color = if (kept) P.Text else P.Muted, fontFamily = SERIF, style = SlothType.Body)
            if (why.isNotBlank()) Text(why, color = if (kept) P.Accent else P.Faint, style = SlothType.Small)
        }
    }
}
