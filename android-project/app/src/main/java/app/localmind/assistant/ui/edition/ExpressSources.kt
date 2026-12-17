package app.localmind.assistant.ui.edition

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.domain.edition.EditionSection
import app.localmind.assistant.domain.edition.EditionSetup
import app.localmind.assistant.domain.edition.Editions
import app.localmind.assistant.domain.edition.FeedTest
import app.localmind.assistant.domain.edition.Packs
import app.localmind.assistant.domain.edition.SourcePack
import app.localmind.assistant.ui.theme.SlothPalette as P
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.trading.Field
import app.localmind.assistant.ui.trading.FilledButton
import app.localmind.assistant.ui.trading.Pill
import app.localmind.assistant.ui.trading.QuietButton

/*
 * (2.6) Sources & packs: feeds for your sections, as many as you like, without a new build. Add one
 * (the Lobster can test it first), switch whole packs on and off, import a file (OPML, Kagi's
 * kite_feeds.json, or a pack the Express saved) and say which of your sections each of its
 * categories feeds, or save a pack as a file. The foot of the page says what the Lobster will read.
 */

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SourcesPage(setup: EditionSetup, vm: EditionViewModel, onBack: () -> Unit) {
    val importing by vm.importing.collectAsStateWithLifecycle()
    importing?.let { i ->
        ImportPage(i, setup.plan.sections, vm)
        return
    }
    BackHandler(onBack = onBack)
    val tests by vm.feedTests.collectAsStateWithLifecycle()
    val testing by vm.testing.collectAsStateWithLifecycle()
    val pool by vm.pool.collectAsStateWithLifecycle()
    val lobsterVersion by vm.lobsterVersion.collectAsStateWithLifecycle()
    val sections = setup.plan.sections.filter { it.id.isNotBlank() }
    var link by rememberSaveable { mutableStateOf("") }
    var section by rememberSaveable { mutableStateOf(sections.firstOrNull()?.id.orEmpty()) }
    var unfolded by rememberSaveable { mutableStateOf("") }
    var saving by rememberSaveable { mutableStateOf("") }
    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::openPack) }
    val saveFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null && saving.isNotBlank()) vm.savePack(saving, uri)
        saving = ""
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 48.dp)) {
        Column(Modifier.widthIn(max = 720.dp)) {
            EditorHead("Sources & packs", "Feeds for your sections, as many as you like", onBack = onBack) {}
            val reads = !lobsterVersion.isNullOrBlank() && Editions.lobsterAtLeast(lobsterVersion, 1, 25)
            if (!reads) {
                Text(
                    if (lobsterVersion.isNullOrBlank()) "Pack feeds go to the Lobster once it says which version it is (1.25 or newer reads them)."
                    else "This Lobster (${lobsterVersion.orEmpty()}) doesn't read pack feeds: update it to 1.25 in Obtainium. Your sections' own sources still work.",
                    color = P.Warning, style = SlothType.Small, modifier = Modifier.padding(top = 8.dp)
                )
            }

            Caption("Add a feed")
            Field("Feed or site link", link, "https://…/rss.xml") { link = it.take(500) }
            if (sections.isEmpty()) {
                Text("Make a section first: each feed feeds one.", color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 8.dp))
            } else {
                Text("For the section", color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    sections.forEach { s -> Pill(s.name, selected = s.id == section, quiet = true, small = true) { section = s.id } }
                }
            }
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                FilledButton("Add", enabled = link.isNotBlank() && sections.any { it.id == section }) {
                    vm.addFeed(link, tests[link.trim()]?.name.orEmpty(), section)
                    link = ""
                }
                QuietButton("Test it first") { vm.testFeed(link) }
            }
            val asked = link.trim()
            val url = Packs.feedUrl(asked)
            val test = tests[asked] ?: url?.let { tests[it] }
            when {
                test != null -> TestResult(test)
                asked.isNotEmpty() && (asked in testing || (url != null && url in testing)) ->
                    Text("Asked the Lobster to read it: the answer comes at its next check.", color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 8.dp))
            }

            Caption("Packs")
            if (setup.packs.isEmpty()) {
                Text("None yet. A feed you add goes to Your feeds; a file you import becomes a pack of its own.", color = P.Faint, style = SlothType.Small)
            }
            setup.packs.forEach { p ->
                PackRow(p, sections, expanded = unfolded == p.id, onExpand = { unfolded = if (unfolded == p.id) "" else p.id }, onOn = { vm.setPackOn(p.id, it) })
                if (unfolded == p.id) {
                    PackFeeds(p, sections, onRemoveFeed = { vm.removePackFeed(p.id, it) })
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        QuietButton("Save as a file") {
                            saving = p.id
                            saveFile.launch(fileName(p.name))
                        }
                        QuietButton("Remove the pack", muted = true) {
                            vm.removePack(p.id)
                            unfolded = ""
                        }
                    }
                }
            }
            Row(Modifier.padding(top = 6.dp)) {
                QuietButton("Import a pack") { openFile.launch(arrayOf("*/*")) }
            }
            Text(
                "A pack is a file of feeds: an OPML file from another news reader, Kagi News's kite_feeds.json, or one the Express saved. " +
                    "You choose which of your sections each of its categories feeds; only those feeds are kept.",
                color = P.Faint, style = SlothType.Small
            )

            Caption("What the Lobster reads")
            sections.forEach { s ->
                val n = pool.read[s.id] ?: 0
                val over = pool.over[s.id] ?: 0
                val own = s.sources.size + if (s.search.isNotEmpty()) 1 else 0
                Text(
                    s.name + ": " + listOfNotNull(
                        if (own > 0) "its own $own" else null,
                        if (n > 0) "$n from packs" else null,
                        if (over > 0) "$over more than the ${Packs.MAX_PER_SECTION} a section reads" else null
                    ).ifEmpty { listOf("nothing yet") }.joinToString(" · "),
                    color = if (over > 0) P.Warning else P.Muted, style = SlothType.Small, modifier = Modifier.padding(vertical = 2.dp)
                )
            }
            Text(
                "Each section reads up to ${Packs.MAX_PER_SECTION} pack feeds besides its own sources, ${Packs.MAX_POOL} in all, a few at a time. " +
                    "Their stories are judged by the section's words like any other.",
                color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 6.dp)
            )
        }
    }
}

private fun fileName(name: String): String =
    name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').take(40).ifBlank { "pack" } + ".json"

/** What the Lobster found when it read a feed. */
@Composable
private fun TestResult(t: FeedTest) {
    Column(
        Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(12.dp)).background(P.Card).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        if (t.problem.isNotBlank()) {
            Text("It didn't work: ${t.problem}", color = P.Warning, style = SlothType.Small)
            return@Column
        }
        val kind = if (t.kind == "page") "a page of stories" else "a feed"
        Text(t.name.ifBlank { "No name" }, color = P.Text, style = SlothType.Body, fontWeight = FontWeight.Medium)
        Text(
            listOfNotNull(
                kind,
                "${t.items} stories",
                if (t.newest > 0) when (val a = Editions.ago(t.newest, System.currentTimeMillis())) {
                    "now" -> "newest just now"
                    "yesterday" -> "newest yesterday"
                    else -> "newest $a ago"
                } else null,
                if (t.clean) "opens clean here" else t.why.takeIf { it.isNotBlank() }?.let { "headline only: $it" }
            ).joinToString(" · "),
            color = P.Muted, style = SlothType.Small
        )
        t.titles.forEach { Text("· $it", color = P.Faint, style = SlothType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        if (t.outlets.size > 1) Text("Outlets: " + t.outlets.joinToString(", "), color = P.Faint, style = SlothType.Small)
    }
}

@Composable
private fun PackRow(p: SourcePack, sections: List<EditionSection>, expanded: Boolean, onExpand: () -> Unit, onOn: (Boolean) -> Unit) {
    val names = sections.associate { it.id to it.name }
    val per = Packs.perSection(p).entries.sortedByDescending { it.value }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(12.dp))
            .clickable(onClickLabel = if (expanded) "Fold its feeds" else "Show its feeds", onClick = onExpand).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(p.name, color = if (p.on) P.Text else P.Faint, style = SlothType.Body)
            Text(
                "${p.feeds.size} feeds" + if (per.isEmpty()) "" else " · " + per.take(4).joinToString(", ") { (id, n) -> "${names[id] ?: "a section you removed"} $n" },
                color = P.Faint, style = SlothType.Small, maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            if (p.credit.isNotBlank()) Text(p.credit, color = P.Faint, style = SlothType.Small, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        OnSwitch(p.on, "${p.name} on") { onOn(it) }
    }
}

@Composable
private fun PackFeeds(p: SourcePack, sections: List<EditionSection>, onRemoveFeed: (app.localmind.assistant.domain.edition.PackFeed) -> Unit) {
    val names = sections.associate { it.id to it.name }
    var all by remember(p.id) { mutableStateOf(false) }
    val shown = if (all) p.feeds else p.feeds.take(40)
    Column(Modifier.fillMaxWidth().padding(start = 6.dp, bottom = 4.dp)) {
        shown.groupBy { names[it.section] ?: "A section you removed" }.forEach { (name, feeds) ->
            Text(name, color = P.Muted, style = SlothType.Section, modifier = Modifier.padding(top = 8.dp))
            feeds.forEach { f ->
                Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        f.name.ifBlank { Editions.sourceLabel(f.url) }, color = P.Text, style = SlothType.Small,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { onRemoveFeed(f) }) {
                        Icon(Icons.Outlined.Close, contentDescription = "Take out ${f.name.ifBlank { Editions.sourceLabel(f.url) }}", tint = P.Faint, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        if (!all && p.feeds.size > shown.size) QuietButton("Show all ${p.feeds.size}") { all = true }
    }
}

/**
 * A file's categories, each sent to one of your sections or left out. Categories named like a
 * section start out sent there. A long list (Kagi's has hundreds) is searched.
 */
@Composable
private fun ImportPage(i: EditionViewModel.Importing, sections: List<EditionSection>, vm: EditionViewModel) {
    BackHandler(onBack = vm::cancelImport)
    var query by rememberSaveable { mutableStateOf("") }
    var choosing by remember { mutableStateOf<String?>(null) }
    val names = sections.associate { it.id to it.name }
    val chosen = i.pack.categories.filter { it.name in i.map }.sumOf { it.feeds.size }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 48.dp)) {
        Column(Modifier.widthIn(max = 720.dp)) {
            EditorHead(i.pack.name, "${i.pack.categories.size} categories · ${i.pack.feedCount} feeds · ${i.pack.from}", onBack = vm::cancelImport) {}
            if (i.pack.credit.isNotBlank()) Text(i.pack.credit, color = P.Faint, style = SlothType.Small)
            Text(
                "Tap a category to choose the section it feeds. Only those feeds are kept, at most ${Packs.MAX_PACK_FEEDS}; each section reads up to ${Packs.MAX_PER_SECTION} pack feeds a paper.",
                color = P.Muted, style = SlothType.Small, modifier = Modifier.padding(top = 8.dp)
            )
            Field("Find a category", query, "World, Hong Kong, Business…") { query = it.take(60) }
            val q = Packs.fold(query)
            val list = i.pack.categories
                .filter { q.isEmpty() || Packs.fold(it.name).contains(q) }
                .sortedWith(compareByDescending<app.localmind.assistant.domain.edition.PackCategory> { it.name in i.map }.thenByDescending { it.feeds.size })
            list.take(SHOWN_CATEGORIES).forEach { c ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button, onClickLabel = "Choose its section") { choosing = c.name }.padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(c.name, color = P.Text, style = SlothType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(listOfNotNull("${c.feeds.size} feeds", c.lang.takeIf { it.isNotBlank() }).joinToString(" · "), color = P.Faint, style = SlothType.Small)
                    }
                    val to = i.map[c.name]?.let { names[it] }
                    Text(to?.let { "→ $it" } ?: "Not used", color = if (to != null) P.Accent else P.Faint, style = SlothType.Small)
                }
            }
            if (list.size > SHOWN_CATEGORIES) {
                Text("${list.size - SHOWN_CATEGORIES} more: search to find them.", color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 6.dp))
            }
            Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                FilledButton(if (chosen > 0) "Add ${minOf(chosen, Packs.MAX_PACK_FEEDS)} feeds" else "Add", enabled = chosen > 0) { vm.confirmImport() }
                QuietButton("Cancel", muted = true) { vm.cancelImport() }
            }
        }
    }
    choosing?.let { name ->
        AlertDialog(
            onDismissRequest = { choosing = null },
            containerColor = P.Card,
            title = { Text(name, color = P.Text) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("Feeds the section", color = P.Faint, style = SlothType.Small)
                    (sections.filter { it.id.isNotBlank() }.map { it.id to it.name } + (null to "Not used")).forEach { (id, label) ->
                        val on = i.map[name] == id
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(8.dp))
                                .background(if (on) P.AccentSoft else androidx.compose.ui.graphics.Color.Transparent)
                                .clickable(role = Role.RadioButton) {
                                    vm.mapCategory(name, id)
                                    choosing = null
                                }.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(label, color = if (on) P.Accent else P.Text, style = SlothType.Body)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { choosing = null }) { Text("Done", color = P.Accent) } }
        )
    }
}

private const val SHOWN_CATEGORIES = 120
