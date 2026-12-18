package app.localmind.assistant.ui.edition

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.localmind.assistant.domain.edition.Roundups
import app.localmind.assistant.domain.edition.CornerLanguage
import app.localmind.assistant.domain.edition.EditionCorner
import app.localmind.assistant.domain.edition.EditionSection
import app.localmind.assistant.domain.edition.EditionSetup
import app.localmind.assistant.domain.edition.EditionTime
import app.localmind.assistant.domain.edition.Editions
import app.localmind.assistant.domain.edition.Sections
import app.localmind.assistant.domain.persona.Persona
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.ui.common.room
import app.localmind.assistant.ui.settings.ToggleRow
import app.localmind.assistant.ui.theme.SlothPalette as P
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.trading.Field
import app.localmind.assistant.ui.trading.FilledButton
import app.localmind.assistant.ui.trading.Pill
import app.localmind.assistant.ui.trading.QuietButton
import java.text.DateFormat
import java.util.Date

/** What's being edited in a dialog. */
private sealed interface Editing {
    data class Time(val index: Int) : Editing
    data class Corner(val index: Int) : Editing
}

/**
 * The edition's settings: when it comes, how long it is, its sections (tap one, then another, to
 * swap them), words to lift or mute, the language corners and who sits on the desk. Changes stay
 * on the tablet until they're sent to the Lobster.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EditionSettings(setup: EditionSetup, personas: List<Persona>, vm: EditionViewModel) {
    val plan = setup.plan
    var editing by remember { mutableStateOf<Editing?>(null) }
    var swapFrom by rememberSaveable { mutableStateOf(-1) }
    // (1.95) A section's own page, or a new one being made (kept in the view model, so turning the tablet keeps them).
    val draft by vm.draft.collectAsStateWithLifecycle()
    val picking by vm.picking.collectAsStateWithLifecycle()
    val lobsterVersion by vm.lobsterVersion.collectAsStateWithLifecycle()

    // (2.6) Sources & packs, outlets and the markets strip have pages of their own.
    var page by rememberSaveable { mutableStateOf("") }
    val replacing by vm.replacing.collectAsStateWithLifecycle()
    val saveSettings = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> uri?.let(vm::saveSettings) }
    val openSettings = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::openSettings) }

    draft?.let { d ->
        SectionEditor(d.section, d.isNew, vm, onChange = vm::changeDraft, onClose = vm::closeSection)
        return
    }
    when (page) {
        PAGE_SOURCES -> {
            SourcesPage(setup, vm, onBack = { page = "" })
            return
        }
        PAGE_OUTLETS -> {
            OutletsPage(setup, vm, onBack = { page = "" })
            return
        }
        PAGE_STRIP -> {
            StripPage(setup, vm, onBack = { page = "" })
            return
        }
        PAGE_ROUNDUPS -> {
            RoundupsPage(setup, vm, onBack = { page = "" })
            return
        }
        PAGE_TICKER -> {
            TickerPage(setup, vm, onBack = { page = "" })
            return
        }
        PAGE_SPECTRUM -> {
            SpectrumPage(setup, vm.builtInRatings, vm, onBack = { page = "" })
            return
        }
    }
    if (picking) {
        NewSectionPage(setup, vm, onPicked = { vm.openSection(it, isNew = true) }, onCancel = { vm.setPicking(false) })
        return
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = room().wide
        val pad = if (wide) 40.dp else 20.dp
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = pad).padding(bottom = 48.dp)) {
            SendCard(setup, lobsterVersion, onSend = { vm.send(now = false) }, onSendNow = { vm.send(now = true) })
            val devices by vm.devices.collectAsStateWithLifecycle()
            if (devices.paired) PressCard(setup, devices, onPress = vm::setPress)

            val left: @Composable () -> Unit = {
                ToggleRow("The edition", "Off: the Lobster goes back to its daily brief.", plan.on) { on -> vm.edit { it.copy(plan = it.plan.copy(on = on)) } }

                SectionHead("Editions")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    plan.times.forEachIndexed { i, t -> Pill("${t.name} %02d:%02d".format(t.h, t.m), selected = true, quiet = true) { editing = Editing.Time(i) } }
                    if (plan.times.size < 4) {
                        Pill("+ Edition", selected = false) {
                            val name = listOf("Evening", "Midday", "Night", "Edition").first { n -> plan.times.none { it.name == n } }
                            vm.edit { it.copy(plan = it.plan.copy(times = it.plan.times + EditionTime(name, 18, 30))) }
                        }
                    }
                }
                ToggleRow("Weekends too", "Off: weekdays only.", plan.weekends) { on -> vm.edit { it.copy(plan = it.plan.copy(weekends = on)) } }

                // (2.12) When it's ready, and breaking headlines between papers.
                SectionHead("When it's ready")
                val took by vm.took.collectAsStateWithLifecycle()
                ReadyByTime(setup, took, vm::setEarly)

                SectionHead("Breaking headlines")
                BreakingSettings(setup, vm.lobsterReadsBreaking(), vm::setBreaking)

                SectionHead("Length")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("quick" to "Quick", "standard" to "Standard", "long" to "Long").forEach { (key, label) ->
                        Pill("$label · ${Editions.sizes(key)} a section", selected = setup.length == key, quiet = true, small = true) {
                            vm.edit { it.copy(length = key, plan = Editions.withLength(it.plan, key)) }
                        }
                    }
                }

                SectionHead("Sections", if (swapFrom >= 0) "now tap where it goes" else "tap one, then another, to swap")
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Top stories", color = P.Text, style = SlothType.Body, modifier = Modifier.weight(1f))
                    Text("from every section", color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(end = 8.dp))
                    Stepper(plan.top, 0, Editions.MAX_TOP) { n -> vm.edit { it.copy(plan = it.plan.copy(top = n)) } }
                }
                // (2.6) What makes a top story: how many different outlets carried it.
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("A top story needs", color = P.Text, style = SlothType.Body, modifier = Modifier.weight(1f))
                    Text("outlets carrying it", color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(end = 8.dp))
                    Stepper(plan.topAtLeast, 2, 5) { n -> vm.edit { it.copy(plan = it.plan.copy(topAtLeast = n)) } }
                }
                if (plan.top > 6 && !Editions.lobsterAtLeast(lobsterVersion, 1, 25)) {
                    Text("This Lobster makes six at most: update it to 1.25 for more.", color = P.Warning, style = SlothType.Small)
                }
                plan.sections.forEachIndexed { i, s ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .then(if (swapFrom == i) Modifier.background(P.AccentSoft) else Modifier)
                            .clickable(onClickLabel = if (swapFrom < 0) "Choose to move" else "Swap with this") {
                                if (swapFrom < 0) swapFrom = i
                                else {
                                    val from = swapFrom
                                    swapFrom = -1
                                    vm.edit { it.copy(plan = it.plan.copy(sections = Editions.swap(it.plan.sections, from, i))) }
                                }
                            }
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(s.name, color = P.Text, fontSize = 15.sp)
                            Text(
                                Sections.summary(s).ifBlank { s.sources.joinToString(", ", transform = Editions::sourceLabel) },
                                color = P.Faint, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                        QuietButton("Edit", muted = true) { vm.openSection(s, isNew = false) }
                        Stepper(s.count, 1, 12) { n -> vm.edit { st -> st.copy(plan = st.plan.copy(sections = st.plan.sections.mapIndexed { j, x -> if (j == i) x.copy(count = n) else x })) } }
                    }
                }
                if (plan.sections.size < 12) {
                    QuietButton("+ New section") { vm.setPicking(true) }
                }

                SectionHead("Filters", "every section")
                WordChips("Lift", "Stories with these words come first in their section", plan.lift) { words -> vm.edit { it.copy(plan = it.plan.copy(lift = words)) } }
                WordChips("Mute", "Stories with these words are left out", plan.mute) { words -> vm.edit { it.copy(plan = it.plan.copy(mute = words)) } }
                WordChips("Outlets left out", "As the paper names them (needs SlothLobster 1.17)", plan.muteOutlets) { vm.setMuteOutlets(it) }
                // (2.11) Headlines that gather several stories.
                NavRow(
                    "Round-ups",
                    (if (setup.roundups == Roundups.OUT) "Left out" else "Kept, marked") +
                        " · ${Roundups.words(setup).size} words" + if (setup.roundupAdded.isNotEmpty()) ", ${setup.roundupAdded.size} yours" else ""
                ) { page = PAGE_ROUNDUPS }

                // (2.6) Everything here is data: sources, outlets and the strip change without an update.
                SectionHead("Sources, outlets and markets")
                val pool by vm.pool.collectAsStateWithLifecycle()
                NavRow("Sources & packs", "${pool.feeds.size} pack feeds · ${setup.packs.size} packs" + if (pool.over.isNotEmpty()) " · some over a section's allowance" else "") { page = PAGE_SOURCES }
                val headlines = setup.outlets.count { it.read == app.localmind.assistant.domain.edition.Outlets.HEADLINE }
                NavRow("Outlets", "${setup.outlets.size} noted by you" + (if (headlines > 0) " · $headlines headline only" else "") + " · ${plan.muteOutlets.size} left out") { page = PAGE_OUTLETS }
                NavRow("Markets strip", setup.strip.joinToString(", ", transform = Editions::stripLabel).ifBlank { "Hidden" }) { page = PAGE_STRIP }
                // (2.14) The spectrum: how the outlets that carried a story lean.
                NavRow(
                    "Spectrum",
                    if (!setup.spectrum.on) "Off" else listOfNotNull(
                        setup.spectrum.file?.name,
                        if (setup.spectrum.builtIn) "AllSides 2019" else null,
                        setup.outlets.count { it.lean.isNotEmpty() }.takeIf { it > 0 }?.let { "$it yours" }
                    ).joinToString(" · ").ifBlank { "No ratings yet" }
                ) { page = PAGE_SPECTRUM }
                // (2.13) The moving ticker, from the Lobster's looks at Tiingo.
                NavRow("Ticker", plan.ticker.symbols.joinToString(", ") { app.localmind.assistant.domain.edition.Ticker.label(it) }.ifBlank { "Hidden" } +
                    if (plan.ticker.symbols.isEmpty()) "" else " · every ${plan.ticker.everyMin} min") { page = PAGE_TICKER }

                // (2.9) Summaries written and checked on the tablet.
                SectionHead("Summaries you can check")
                Summaries(setup, vm)

                // (2.8) The same story in other languages, joined on the tablet by the meaning model.
                SectionHead("Stories across languages")
                AcrossLanguages(setup, vm, lobsterVersion)

                SectionHead("Keeping")
                Text("Papers, and the clean copies in them, are kept", color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(bottom = 6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Editions.KEEP_CHOICES.forEach { d -> Pill("$d days", selected = setup.keepDays == d, quiet = true, small = true) { vm.setKeepDays(d) } }
                }
                Text("What you save for later stays on Later until you archive it.", color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 6.dp))
                Row(Modifier.padding(top = 8.dp)) {
                    QuietButton("Save the settings as a file") { saveSettings.launch("sloth-express-settings.json") }
                    QuietButton("Open a settings file") { openSettings.launch(arrayOf("*/*")) }
                }
            }

            val right: @Composable () -> Unit = {
                SectionHead("Language corners", "stories each")
                plan.corners.forEachIndexed { i, c ->
                    val lang = CornerLanguage.of(c.lang)
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(12.dp))
                            .clickable(onClickLabel = "Edit the corner") { editing = Editing.Corner(i) }.padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Badge(lang?.badge ?: c.lang, 28.dp)
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(lang?.label ?: c.name, color = if (c.on) P.Text else P.Faint, fontSize = 15.sp)
                            Text(
                                (c.sources.take(1).map(Editions::sourceLabel) + listOfNotNull(c.topic.takeIf { it.isNotBlank() }?.let { "topic: $it" }, lang?.help)).joinToString(" · "),
                                color = P.Faint, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
                            )
                        }
                        Stepper(c.count, 1, 4) { n -> vm.edit { st -> st.copy(plan = st.plan.copy(corners = st.plan.corners.mapIndexed { j, x -> if (j == i) x.copy(count = n) else x })) } }
                        Spacer(Modifier.width(8.dp))
                        OnSwitch(c.on, "${lang?.label ?: c.name} corner") { on ->
                            vm.edit { st -> st.copy(plan = st.plan.copy(corners = st.plan.corners.mapIndexed { j, x -> if (j == i) x.copy(on = on) else x })) }
                        }
                    }
                }
                val missing = CornerLanguage.entries.filter { l -> plan.corners.none { it.lang == l.code } }
                if (missing.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        missing.forEach { l ->
                            Pill("+ ${l.badge} ${l.label}", selected = false, small = true) {
                                val default = Editions.defaultCorners().firstOrNull { it.lang == l.code } ?: EditionCorner(l.code, l.label, listOf("top"))
                                vm.edit { it.copy(plan = it.plan.copy(corners = it.plan.corners + default.copy(on = true))) }
                            }
                        }
                    }
                }
                Text(
                    "Mandarin key words are those above your HSK level, set in Settings → Tutors.",
                    color = P.Faint, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)
                )

                SectionHead("The desk")
                val candidates = personas.filter { it.speech == null && it.id !in NOT_DESK }
                candidates.forEach { p ->
                    val seated = p.id in setup.desk
                    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                        Badge(p.badge, 28.dp)
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(p.name, color = P.Text, fontSize = 15.sp)
                            Text(p.tagline, color = P.Faint, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OnSwitch(seated, "${p.name} on the desk") { on ->
                            vm.edit { st -> st.copy(desk = if (on) (st.desk + p.id).distinct() else st.desk - p.id) }
                        }
                    }
                }
                Text(
                    "A crypto or equities desk: make the persona in Personas, then seat it here. Its notes are written in a chat, from the edition's headlines and SlothDesk's prices.",
                    color = P.Faint, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 6.dp)
                )
            }

            if (wide) {
                Row(Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) { left() }
                    Spacer(Modifier.width(32.dp))
                    Column(Modifier.weight(1f)) { right() }
                }
            } else {
                left()
                right()
            }
        }
    }

    replacing?.let { r ->
        AlertDialog(
            onDismissRequest = vm::cancelReplace,
            containerColor = P.Card,
            title = { Text("Use this file's settings?", color = P.Text) },
            text = {
                Text(
                    "${r.plan.sections.size} sections, ${r.packs.size} packs, ${r.outlets.size} outlets noted, ${r.plan.times.size} editions a day. " +
                        "They take the place of the Express's settings here, and go to the Lobster like any change.",
                    color = P.Muted, style = SlothType.Body
                )
            },
            confirmButton = { TextButton(onClick = vm::confirmReplace) { Text("Use them", color = P.Accent) } },
            dismissButton = { TextButton(onClick = vm::cancelReplace) { Text("Cancel", color = P.Muted) } }
        )
    }

    when (val e = editing) {
        is Editing.Time -> plan.times.getOrNull(e.index)?.let { t ->
            TimeDialog(
                t, canRemove = plan.times.size > 1,
                onDone = { next -> vm.edit { st -> st.copy(plan = st.plan.copy(times = st.plan.times.mapIndexed { j, x -> if (j == e.index) next else x })) }; editing = null },
                onRemove = { vm.edit { st -> st.copy(plan = st.plan.copy(times = st.plan.times.filterIndexed { j, _ -> j != e.index })) }; editing = null },
                onDismiss = { editing = null }
            )
        }
        is Editing.Corner -> plan.corners.getOrNull(e.index)?.let { c ->
            SourcesDialog(
                title = "${CornerLanguage.of(c.lang)?.label ?: c.name} corner", name = null, sources = c.sources, topic = c.topic,
                onDone = { _, sources, topic ->
                    vm.edit { st -> st.copy(plan = st.plan.copy(corners = st.plan.corners.mapIndexed { j, x -> if (j == e.index) x.copy(sources = sources, topic = topic.orEmpty()) else x })) }
                    editing = null
                },
                onRemove = { vm.edit { st -> st.copy(plan = st.plan.copy(corners = st.plan.corners.filterIndexed { j, _ -> j != e.index })) }; editing = null },
                onDismiss = { editing = null }
            )
        }
        null -> Unit
    }
}

/**
 * (1.96) Which device's Lobster prints the paper for all your devices in step; the others read
 * it, with what you've read and the desk's notes, and their Lobsters stay quiet.
 */
@Composable
private fun PressCard(setup: EditionSetup, devices: app.localmind.assistant.data.sync.DevicesState, onPress: (String) -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(16.dp)).background(P.Card).border(1.dp, P.Border, RoundedCornerShape(16.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text("PRINTED ON", color = P.Faint, style = SlothType.Label)
        PressRow("Each device's own Lobster", "Every device makes its own paper, as before", setup.press.isBlank()) { onPress("") }
        PressRow(devices.name.ifBlank { "This device" } + " · this device", "Its Lobster makes the paper for all of them", setup.press == devices.deviceId) { onPress(devices.deviceId) }
        devices.peers.forEach { p ->
            PressRow(p.name, "Its Lobster makes the paper; this device reads it", setup.press == p.id) { onPress(p.id) }
        }
        Text(
            "Your devices in step share the Express's settings, what you've read and the desk's notes. The others' Lobsters stay quiet; if a paper is late, Make one here asks this device's.",
            color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 6.dp)
        )
    }
}

@Composable
private fun PressRow(title: String, detail: String, chosen: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(8.dp))
            .background(if (chosen) P.AccentSoft else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(role = Role.RadioButton, onClick = onClick).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        androidx.compose.material3.RadioButton(
            selected = chosen, onClick = null,
            colors = androidx.compose.material3.RadioButtonDefaults.colors(selectedColor = P.Accent, unselectedColor = P.Control)
        )
        Column(Modifier.weight(1f)) {
            Text(title, color = if (chosen) P.Accent else P.Text, style = SlothType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, color = P.Faint, style = SlothType.Small)
        }
    }
}

@Composable
private fun SendCard(setup: EditionSetup, lobsterVersion: String?, onSend: () -> Unit, onSendNow: () -> Unit) {
    val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    val status = when {
        setup.sentAt == 0L -> "Not sent yet: the Lobster makes its daily brief until it has these."
        setup.unsent -> "Changed since you sent them on ${fmt.format(Date(setup.sentAt))}: they go to the Lobster on their own in a moment."
        setup.acceptedAt >= setup.sentAt -> "The Lobster has these (sent ${fmt.format(Date(setup.sentAt))})."
        else -> "In the mailbox since ${fmt.format(Date(setup.sentAt))}: the Lobster takes them at its next check."
    }
    Column(
        Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(18.dp)).background(P.Card).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(status, color = P.Muted, fontSize = 14.sp, lineHeight = 20.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilledButton("Send to the Lobster", onClick = onSend)
            QuietButton("Send and make one now", onClick = onSendNow)
        }
        // (1.95) An older Lobster makes the sections as before, without their words.
        val old = !Editions.lobsterAtLeast(lobsterVersion, 1, 17)
        Text(
            if (old) "This Lobster (${lobsterVersion.orEmpty()}) makes the sections without their words, and takes shorter settings: update it to 1.17 or newer."
            else "Sections judged by their words need SlothLobster 1.17 or newer.",
            color = if (old) P.Warning else P.Faint, style = SlothType.Small
        )
    }
}

@Composable
internal fun Stepper(value: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
    Row(
        Modifier.height(36.dp).border(1.dp, P.Control, RoundedCornerShape(18.dp)).padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        StepButton("−", "Fewer", value > min) { onChange(value - 1) }
        Text("$value", color = P.Text, fontSize = 14.sp, modifier = Modifier.width(22.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        StepButton("+", "More", value < max) { onChange(value + 1) }
    }
}

@Composable
private fun StepButton(label: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(32.dp).clip(RoundedCornerShape(16.dp)).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (enabled) P.Muted else P.Border, fontSize = 16.sp)
    }
}

@Composable
internal fun OnSwitch(checked: Boolean, description: String, onChange: (Boolean) -> Unit) {
    Switch(
        checked = checked,
        onCheckedChange = onChange,
        modifier = Modifier.semantics { contentDescription = description },
        colors = SwitchDefaults.colors(
            checkedThumbColor = P.OnAccent,
            checkedTrackColor = P.Accent,
            uncheckedThumbColor = P.Muted,
            uncheckedTrackColor = P.Elevated,
            uncheckedBorderColor = P.BorderStrong
        )
    )
}

/** Words as chips (a tap takes one off) and a field to add one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WordChips(label: String, detail: String, words: List<String>, onChange: (List<String>) -> Unit) {
    var adding by remember { mutableStateOf("") }
    Column(Modifier.padding(vertical = 6.dp)) {
        Text("$label · $detail", color = P.Faint, fontSize = 12.sp)
        FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            words.forEach { w -> Pill("$w  ×", selected = true, quiet = true, small = true) { onChange(words - w) } }
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Box(Modifier.weight(1f)) { Field("Add a word", adding, "gold, HKMA…") { adding = it.take(40) } }
            QuietButton("Add") {
                val add = adding.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                if (add.isNotEmpty()) onChange((words + add).distinct().take(30))
                adding = ""
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(t: EditionTime, canRemove: Boolean, onDone: (EditionTime) -> Unit, onRemove: () -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(initialHour = t.h, initialMinute = t.m, is24Hour = true)
    var name by remember { mutableStateOf(t.name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = P.Card,
        title = { Text("Edition time", color = P.Text) },
        text = {
            Column {
                Field("Name", name, "Morning") { name = it.take(20) }
                Spacer(Modifier.height(12.dp))
                TimePicker(
                    state = state,
                    colors = TimePickerDefaults.colors(
                        clockDialColor = P.Elevated,
                        selectorColor = P.Accent,
                        timeSelectorSelectedContainerColor = P.AccentSoft,
                        timeSelectorUnselectedContainerColor = P.Elevated,
                        timeSelectorSelectedContentColor = P.Text,
                        timeSelectorUnselectedContentColor = P.Muted
                    )
                )
            }
        },
        confirmButton = { TextButton(onClick = { onDone(EditionTime(name.trim().ifBlank { t.name }, state.hour, state.minute)) }) { Text("Done", color = P.Accent) } },
        dismissButton = {
            Row {
                if (canRemove) TextButton(onClick = onRemove) { Text("Remove", color = P.Muted) }
                TextButton(onClick = onDismiss) { Text("Cancel", color = P.Muted) }
            }
        }
    )
}

/**
 * A section's or corner's sources, one a line: a feed or page link, "search: words", or "top".
 * Plain words are taken as a news search.
 */
@Composable
private fun SourcesDialog(
    title: String,
    name: String?,
    sources: List<String>,
    topic: String?,
    onDone: (String, List<String>, String?) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit
) {
    var newName by remember { mutableStateOf(name.orEmpty()) }
    var lines by remember { mutableStateOf(sources.joinToString("\n")) }
    var newTopic by remember { mutableStateOf(topic.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = P.Card,
        title = { Text(title, color = P.Text) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (name != null) Field("Name", newName, "World") { newName = it.take(40) }
                Field("Sources, one a line", lines, "https://…/rss.xml\nsearch: gold OR silver\ntop", lines = 5) { lines = it.take(2_000) }
                Text(
                    "A feed or a page that lists stories (sites without a feed), \"search:\" and words for a news search, or \"top\" for the region's top stories. At most six.",
                    color = P.Faint, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 6.dp)
                )
                if (topic != null) Field("Topic (words to prefer)", newTopic, "economy, trade") { newTopic = it.take(80) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val list = lines.lines().mapNotNull(Editions::source).distinct().take(6)
                onDone(newName.trim().ifBlank { name ?: "" }.ifBlank { "News" }, list, if (topic != null) newTopic.trim() else null)
            }) { Text("Done", color = P.Accent) }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onRemove) { Text("Remove", color = P.Muted) }
                TextButton(onClick = onDismiss) { Text("Cancel", color = P.Muted) }
            }
        }
    )
}

/**
 * (2.8) Joining the same story across languages: the meaning model (fetched through the Lobster
 * and imported here), how strict a join is, and the other languages' editions each top story is
 * also looked for in.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun AcrossLanguages(setup: EditionSetup, vm: EditionViewModel, lobsterVersion: String?) {
    val model by vm.meaningState.collectAsStateWithLifecycle()
    val arrived by vm.embedArrived.collectAsStateWithLifecycle()
    val onItsWay by vm.embedOnItsWay.collectAsStateWithLifecycle()
    val importing by vm.embedImporting.collectAsStateWithLifecycle()
    val state by vm.groupingState.collectAsStateWithLifecycle()
    var adding by rememberSaveable { mutableStateOf(false) }
    val ready = model is app.localmind.assistant.data.meaning.MeaningModelState.Ready
    Text(
        when (val m = model) {
            is app.localmind.assistant.data.meaning.MeaningModelState.Ready ->
                "${m.name} groups the paper's stories by meaning, offline: the same event told in German, French or Chinese becomes one story."
            is app.localmind.assistant.data.meaning.MeaningModelState.Importing -> "Importing the meaning model… ${(m.fraction * 100).toInt()}%"
            is app.localmind.assistant.data.meaning.MeaningModelState.Failed -> m.message
            else -> "Needs the meaning model, EmbeddingGemma (334 MB). The Lobster fetches it from Hugging Face; it's checked by its SHA-256 and runs here, offline."
        },
        color = if (ready) P.Muted else P.Faint, style = SlothType.Small
    )
    when {
        ready -> Unit
        arrived != null -> Row(Modifier.padding(top = 6.dp)) {
            FilledButton(if (importing) "Importing…" else "Import EmbeddingGemma", enabled = !importing) { vm.importMeaningModel() }
        }
        onItsWay -> Text("Asked for: the Lobster is fetching it.", color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 6.dp))
        else -> Row(Modifier.padding(top = 6.dp)) { QuietButton("Fetch EmbeddingGemma with the Lobster") { vm.fetchMeaningModel() } }
    }
    (state as? app.localmind.assistant.data.edition.GroupingState.Failed)?.let {
        Text(it.message, color = P.Warning, style = SlothType.Small, modifier = Modifier.padding(top = 6.dp))
    }

    Text("Join stories when they're", color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            app.localmind.assistant.domain.edition.Grouping.STRICT to "Clearly the same",
            app.localmind.assistant.domain.edition.Grouping.USUAL to "Usual",
            app.localmind.assistant.domain.edition.Grouping.LOOSE to "Loosely the same"
        ).forEach { (level, label) -> Pill(label, selected = setup.group == level, quiet = true, small = true) { vm.setGroupLevel(level) } }
    }

    Text("Also look for top stories in", color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        setup.plan.coverage.forEach { spec ->
            Pill("${app.localmind.assistant.domain.edition.Sections.editionLabel(spec)}  ×", selected = true, quiet = true, small = true) {
                vm.setCoverage(setup.plan.coverage - spec)
            }
        }
        if (setup.plan.coverage.size < Editions.MAX_COVERAGE_EDITIONS) Pill("+ An edition", selected = false, small = true) { adding = true }
    }
    Text(
        "Each top story is searched for by its names in these Google News editions; what comes back joins only when the meaning model agrees." +
            if (!lobsterVersion.isNullOrBlank() && !Editions.lobsterAtLeast(lobsterVersion, 1, 27)) " Needs SlothLobster 1.27." else "",
        color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(top = 6.dp)
    )
    if (adding) {
        AlertDialog(
            onDismissRequest = { adding = false },
            containerColor = P.Card,
            title = { Text("Also look in", color = P.Text) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    app.localmind.assistant.domain.edition.Sections.EDITIONS
                        .filter { it.lang != "en" && it.spec !in setup.plan.coverage }
                        .forEach { ed ->
                            Text(
                                ed.label, color = P.Text, style = SlothType.Body,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(8.dp))
                                    .clickable(role = Role.Button) {
                                        vm.setCoverage(setup.plan.coverage + ed.spec)
                                        adding = false
                                    }.padding(horizontal = 10.dp, vertical = 13.dp)
                            )
                        }
                }
            },
            confirmButton = { TextButton(onClick = { adding = false }) { Text("Close", color = P.Muted) } }
        )
    }
}

/**
 * (2.9) What gets a summary written on the tablet, what makes a story corroborated, and what the
 * writer is doing now.
 */
@Composable
private fun Summaries(setup: EditionSetup, vm: EditionViewModel) {
    val writer by vm.writerState.collectAsStateWithLifecycle()
    Text(
        "Your chat model writes what we know for each story, from its sources, with their numbers; every line is checked against " +
            "the sources it cites, and taken out if they don't say it. Written while the tablet is charging or the Express is open; " +
            "a chat always comes first.",
        color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(bottom = 8.dp)
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            app.localmind.assistant.domain.edition.Briefs.OFF to "Off",
            app.localmind.assistant.domain.edition.Briefs.TOP to "Top stories",
            app.localmind.assistant.domain.edition.Briefs.ALL to "And sections"
        ).forEach { (scope, label) -> Pill(label, selected = setup.summaries == scope, quiet = true, small = true) { vm.setSummaries(scope) } }
    }
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Corroborated from", color = P.Text, style = SlothType.Body, modifier = Modifier.weight(1f))
        Text("outlets", color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(end = 8.dp))
        Stepper(setup.corroboratedAt, 2, 8) { vm.setCorroboratedAt(it) }
    }
    val now = when (val w = writer) {
        is app.localmind.assistant.data.edition.WriterState.Writing ->
            "Writing: ${w.title.take(60)}" + if (w.left > 0) " (${w.left} more after it)" else ""
        is app.localmind.assistant.data.edition.WriterState.Failed -> w.message
        is app.localmind.assistant.data.edition.WriterState.Waiting -> if (w.why.isBlank()) "" else "Waiting: next one ${w.why}."
    }
    if (now.isNotBlank()) Text(now, color = if (writer is app.localmind.assistant.data.edition.WriterState.Failed) P.Warning else P.Faint, style = SlothType.Small)
}

private const val PAGE_SOURCES = "sources"
private const val PAGE_OUTLETS = "outlets"
private const val PAGE_STRIP = "strip"
private const val PAGE_ROUNDUPS = "roundups"
private const val PAGE_TICKER = "ticker"
private const val PAGE_SPECTRUM = "spectrum"

/** A row that opens a page of its own. */
@Composable
private fun NavRow(title: String, detail: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClickLabel = "Open $title", onClick = onClick).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = P.Text, style = SlothType.Body)
            Text(detail, color = P.Faint, style = SlothType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text("›", color = P.Faint, style = SlothType.Heading)
    }
}

/** Built-in personas that aren't desks: the general assistant, the language partner, the Librarian, the two project helpers and (1.59) the two tutors. */
private val NOT_DESK = setOf(
    "persona-general-assistant", "persona-language-partner", "persona-librarian", "persona-scribe", "persona-grill",
    "persona-maths-tutor", "persona-physics-tutor"
)
