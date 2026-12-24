package app.localmind.assistant.ui.ask

import app.localmind.assistant.ui.theme.SlothShapes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.domain.persona.Persona
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.theme.SlothPalette as P

/** (2.1) A quick ask: its chip's name, and the prompt it sends. */
data class QuickAsk(val label: String, val prompt: String)

/** (2.1) The text a reading screen shows, answered in the sheet beside it. [key] tells texts apart. */
class AskText(val key: String, val title: String, val load: suspend () -> String)

/**
 * (2.1) What an Ask is about, from the screen that asks.
 *
 * - [place]: the kind of screen ("reader", "desk"…); the person you pick is remembered per place.
 * - [about]: what goes with the question, shown as "About: …" ("the paper", "this report").
 * - [suggested]: the persona this screen offers first (null: SlothLlama).
 * - [quick]: ready-made asks for this screen; a tap sends one at once.
 * - [here]: on a reading screen, the text; the answer then comes in the sheet.
 * - [toChat]: anywhere else, opens a chat with what this screen attaches, the question sent
 *   (an empty question leaves the box empty, ready to type).
 * - [draft]: a question the screen wrote from its own numbers, in the box to edit or send.
 */
class AskSubject(
    val place: String,
    val about: String,
    val suggested: String? = null,
    val quick: List<QuickAsk> = emptyList(),
    val hint: String = "Ask…",
    val here: AskText? = null,
    val toChat: ((personaId: String, prompt: String) -> Unit)? = null,
    val draft: String = ""
)

/** Opens the Ask sheet. */
fun interface AskLauncher {
    fun open(subject: AskSubject)
}

/** The app's one Ask sheet, provided by [AskHost] at the top of the app. */
val LocalAsk = staticCompositionLocalOf { AskLauncher { } }

/** Holds the Ask sheet for everything inside it: any screen opens it with `LocalAsk.current.open(…)`. */
@Composable
fun AskHost(content: @Composable () -> Unit) {
    val vm: AskViewModel = hiltViewModel()
    var showing by remember { mutableStateOf<AskSubject?>(null) }
    val launcher = remember(vm) { AskLauncher { s -> vm.open(s); showing = s } }
    CompositionLocalProvider(LocalAsk provides launcher) { content() }
    showing?.let { s -> AskSheet(s, vm, onDismiss = { showing = null }) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AskSheet(subject: AskSubject, vm: AskViewModel, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = P.Card,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        AskBody(
            subject, vm, onClose = onDismiss,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 16.dp).navigationBarsPadding().imePadding()
        )
    }
}

/** (2.1) The same Ask, as a pane beside a text on a very wide screen (it was "Ask beside"). */
@Composable
fun AskPane(subject: AskSubject, modifier: Modifier = Modifier) {
    val vm: AskViewModel = hiltViewModel()
    LaunchedEffect(subject.here?.key) { vm.open(subject) }
    AskBody(subject, vm, onClose = null, modifier = modifier.background(P.Canvas).padding(horizontal = 16.dp, vertical = 14.dp))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AskBody(subject: AskSubject, vm: AskViewModel, onClose: (() -> Unit)?, modifier: Modifier) {
    val state by vm.state.collectAsStateWithLifecycle()
    val people by vm.personas.collectAsStateWithLifecycle()
    val byId = remember(people) { people.associateBy { it.id } }
    var question by rememberSaveable(subject.place, subject.here?.key, subject.draft) { mutableStateOf(subject.draft) }
    val here = subject.here != null
    val send: (String, String?) -> Unit = { text, label ->
        if (vm.ask(text, label)) onClose?.invoke()
        if (here) question = ""
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Ask", color = P.Text, style = SlothType.Title)
            Spacer(Modifier.width(10.dp))
            Text(
                "About: ${subject.about}", color = P.Muted, style = SlothType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false).border(1.dp, P.BorderStrong, SlothShapes.Field).padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }

        Text("Who answers", color = P.Faint, style = SlothType.Small)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            state.row.forEach { id ->
                byId[id]?.let { p -> Person(p, selected = id == state.selected) { vm.pick(id) } }
            }
            More(people, state.selected, onPick = vm::pick)
        }

        if (state.turns.isNotEmpty()) {
            val list = rememberLazyListState()
            LaunchedEffect(state.turns.size, state.turns.lastOrNull()?.answer?.length) {
                list.animateScrollToItem(state.turns.lastIndex)
            }
            LazyColumn(
                Modifier.fillMaxWidth().then(if (onClose == null) Modifier.weight(1f) else Modifier.heightIn(max = 380.dp)),
                state = list, verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state.turns.size) { i ->
                    val t = state.turns[i]
                    val writing = state.busy && i == state.turns.lastIndex
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            t.question, color = P.Text, style = SlothType.Body,
                            modifier = Modifier.align(Alignment.End).widthIn(max = 520.dp).clip(SlothShapes.Card)
                                .background(P.AccentSoft).padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                        Column(Modifier.fillMaxWidth().clip(SlothShapes.Card).background(P.Elevated).padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Text("${t.badge} · ${t.name}", color = P.Faint, style = SlothType.Small)
                            Text(t.answer.ifBlank { if (writing) "…" else "No answer." }, color = P.Text, style = SlothType.Body)
                        }
                    }
                }
            }
        } else if (subject.quick.isNotEmpty()) {
            Text("Quick", color = P.Faint, style = SlothType.Small)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                subject.quick.forEach { q ->
                    Chip(q.label, enabled = !state.busy && !state.loading) { send(q.prompt, q.label) }
                }
            }
        }

        state.error?.let { Text(it, color = P.Warning, style = SlothType.Small) }
        if (state.loading) Text("Reading the text…", color = P.Faint, style = SlothType.Small)

        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(22.dp)).background(P.Elevated).padding(horizontal = 14.dp, vertical = 11.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                BasicTextField(
                    value = question,
                    onValueChange = { question = it },
                    textStyle = SlothType.Body.copy(color = P.Text),
                    cursorBrush = SolidColor(P.Accent),
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { if (question.isNotBlank() || !here) send(question, null) }),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Your question" },
                    decorationBox = { inner ->
                        Box {
                            if (question.isEmpty()) Text(if (state.turns.isEmpty()) subject.hint else "Ask a follow-up…", color = P.Faint, style = SlothType.Body, maxLines = 1)
                            inner()
                        }
                    }
                )
            }
            Spacer(Modifier.width(8.dp))
            if (state.busy) {
                Pill("Stop", filled = false, onClick = vm::stop)
            } else {
                Pill("Ask", filled = true, enabled = !state.loading && (question.isNotBlank() || !here)) { send(question, null) }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (here) "Answers come from the text, on this tablet" else "Opens a chat with ${subject.about} attached",
                color = P.Faint, style = SlothType.Small, modifier = Modifier.weight(1f)
            )
            if (here && state.turns.isNotEmpty()) {
                Text(
                    "Continue in a chat", color = P.Accent, style = SlothType.Small,
                    modifier = Modifier.clip(SlothShapes.Row).clickable(role = Role.Button) { vm.continueInChat(); onClose?.invoke() }
                        .padding(horizontal = 6.dp, vertical = 8.dp)
                )
            }
        }
    }
}

/** A face in the row: the persona's badge and name; one is selected. */
@Composable
private fun Person(p: Persona, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Row(
        Modifier.heightIn(min = 44.dp).clip(shape)
            .then(if (selected) Modifier.background(P.AccentSoft).border(1.5.dp, P.Accent, shape) else Modifier.border(1.dp, P.BorderStrong, shape))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(start = 6.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(28.dp).clip(CircleShape).background(if (selected) P.Accent else P.Elevated),
            contentAlignment = Alignment.Center
        ) { Text(p.badge, color = if (selected) P.OnAccent else P.Muted, style = SlothType.Small, maxLines = 1) }
        Spacer(Modifier.width(8.dp))
        Text(p.name, color = P.Text, style = SlothType.Small, maxLines = 1)
    }
}

/** Everyone else, in a menu. */
@Composable
private fun More(people: List<Persona>, selected: String, onPick: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(22.dp)).border(1.dp, P.BorderStrong, RoundedCornerShape(22.dp))
                .clickable(role = Role.Button, onClickLabel = "Choose who answers") { expanded = true }.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) { Text("More", color = P.Muted, style = SlothType.Small) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, modifier = Modifier.background(P.Elevated)) {
            people.forEach { p ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text("${p.badge}  ${p.name}", color = if (p.id == selected) P.Accent else P.Text, style = SlothType.Body)
                            if (p.tagline.isNotBlank()) Text(p.tagline, color = P.Faint, style = SlothType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    },
                    onClick = { expanded = false; onPick(p.id) }
                )
            }
        }
    }
}

@Composable
private fun Chip(label: String, enabled: Boolean, onClick: () -> Unit) {
    Text(
        label, color = if (enabled) P.Text else P.Faint, style = SlothType.Small,
        modifier = Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(20.dp)).border(1.dp, P.BorderStrong, RoundedCornerShape(20.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp)
    )
}

@Composable
private fun Pill(label: String, filled: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        Modifier.heightIn(min = 44.dp).clip(shape)
            .then(if (filled) Modifier.background(if (enabled) P.Accent else P.Elevated) else Modifier.border(1.dp, P.BorderStrong, shape))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, color = if (filled && enabled) P.OnAccent else P.Muted, style = SlothType.Body, fontWeight = FontWeight.SemiBold) }
}
