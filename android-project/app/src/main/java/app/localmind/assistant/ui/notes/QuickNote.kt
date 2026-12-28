package app.localmind.assistant.ui.notes

import android.Manifest
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.domain.notes.NoteSource
import app.localmind.assistant.domain.notes.SourceKind
import app.localmind.assistant.domain.voice.SpeechSegments
import app.localmind.assistant.ui.common.FormField
import app.localmind.assistant.ui.common.SectionLabel
import app.localmind.assistant.ui.common.SlothButton
import app.localmind.assistant.ui.common.SlothLink
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.theme.SlothPalette as P

/**
 * (1.82) A note while you read: what you're reading (kept until you change it), a quote pasted
 * from the clipboard when there's text on it, your words (typed or dictated on the tablet), and
 * Save, which keeps the box open for the next one. Below, the newest notes from the same source.
 * Used by the bubble's Note tab.
 */
@Composable
fun QuickNotePane(
    viewModel: QuickNoteViewModel,
    onOpenNotes: (noteId: String?) -> Unit,
    modifier: Modifier = Modifier,
    /** The newest notes from what you're reading, under the box (the bubble shows them). */
    showLatest: Boolean = true,
    /** After a save that wasn't undone (the selection's quick note closes then). */
    onSaved: (() -> Unit)? = null,
    /**
     * (2.86.3) The box takes the keyboard as it opens. The selection's note does (you came with
     * words to answer); the bubble doesn't, as you may be there to speak, look or jot by hand.
     */
    focusOnOpen: Boolean = true
) {
    val context = LocalContext.current
    val reading by viewModel.reading.collectAsStateWithLifecycle()
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    val latest by viewModel.latest.collectAsStateWithLifecycle()
    val count by viewModel.count.collectAsStateWithLifecycle()
    val dictation by viewModel.dictation.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val saved by viewModel.saved.collectAsStateWithLifecycle()
    val replaced by viewModel.replaced.collectAsStateWithLifecycle()
    // (2.81) Where the next note goes: Notes, or a Write project.
    val jotTo by viewModel.jotTo.collectAsStateWithLifecycle()
    val jotted by viewModel.jotted.collectAsStateWithLifecycle()
    var choosingTarget by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    var picking by remember { mutableStateOf(false) }

    // Paste quote shows only when there's text to paste. Only the clip's type is looked at
    // here; its words are read when you tap Paste quote.
    val clipboard = remember { context.getSystemService(ClipboardManager::class.java) }
    var clipHasText by remember { mutableStateOf(false) }
    fun checkClip() {
        clipHasText = runCatching {
            clipboard?.primaryClipDescription?.let { it.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) || it.hasMimeType("text/*") } == true
        }.getOrDefault(false)
    }
    DisposableEffect(clipboard) {
        val listener = ClipboardManager.OnPrimaryClipChangedListener { checkClip() }
        clipboard?.addPrimaryClipChangedListener(listener)
        onDispose { clipboard?.removePrimaryClipChangedListener(listener) }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { checkClip() }

    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.startDictation()
    }

    LaunchedEffect(Unit) { if (focusOnOpen) runCatching { focus.requestFocus() } }
    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            viewModel.clearMessage()
        }
    }
    LaunchedEffect(saved) {
        val n = saved ?: return@LaunchedEffect
        val where = n.source?.title?.takeIf { it.isNotBlank() } ?: "Notes"
        val result = snackbar.showSnackbar("Saved to $where", actionLabel = "Undo", duration = SnackbarDuration.Short)
        if (result == SnackbarResult.ActionPerformed) viewModel.undoSave() else {
            viewModel.clearSaved()
            onSaved?.invoke()
        }
    }
    LaunchedEffect(jotted) {
        val j = jotted ?: return@LaunchedEffect
        val result = snackbar.showSnackbar("Jotted into “${j.title}”" + if (j.copy != null) ", and kept in Notes" else "", actionLabel = "Undo", duration = SnackbarDuration.Short)
        if (result == SnackbarResult.ActionPerformed) viewModel.undoJot() else {
            viewModel.clearJotted()
            onSaved?.invoke()
        }
    }
    LaunchedEffect(replaced) {
        if (replaced == null) return@LaunchedEffect
        val result = snackbar.showSnackbar("The quote you hadn't saved was replaced", actionLabel = "Undo", duration = SnackbarDuration.Long)
        if (result == SnackbarResult.ActionPerformed) viewModel.undoReplace() else viewModel.clearReplaced()
    }

    Box(modifier.background(P.Canvas).imePadding()) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ReadingChip(reading) { picking = true }
            JotTargetChip(jotTo) { choosingTarget = true }
            Column(
                Modifier.fillMaxWidth().clip(SlothShapes.Card).background(P.Card).border(1.dp, P.Border, SlothShapes.Card).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (draft.quote.isNotEmpty()) QuoteField(draft.quote, onChange = viewModel::setQuote) { viewModel.setQuote("") }
                NoteField(
                    value = draft.text,
                    onChange = viewModel::setText,
                    placeholder = if (draft.quote.isNotEmpty()) "Your thoughts on it" else "Write a note",
                    modifier = Modifier.focusRequester(focus)
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (clipHasText) {
                        SmallAction(Icons.Outlined.ContentPaste, "Paste quote") {
                            val text = runCatching { clipboard?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString() }
                                .getOrNull().orEmpty()
                            viewModel.pasteQuote(text)
                        }
                    }
                    MicButton(dictation) {
                        // (2.86.3) Speaking needs no keyboard, and the recorder shows under the box.
                        keyboard?.hide()
                        focusManager.clearFocus()
                        when {
                            dictation == DictationState.LISTENING -> viewModel.finishDictation()
                            dictation != DictationState.IDLE -> Unit
                            context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> viewModel.startDictation()
                            else -> mic.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }
                    Box(Modifier.weight(1f))
                    SlothButton(if (jotTo != null) "Jot into the project" else "Save", primary = true, enabled = !draft.isEmpty) { viewModel.save() }
                }
            }
            if (dictation != DictationState.IDLE) MemoRecorder(viewModel, dictation)
            if (showLatest) Row(verticalAlignment = Alignment.CenterVertically) {
                SectionLabel(
                    reading?.title?.takeIf { it.isNotBlank() }?.let { "In $it · $count" } ?: "Latest notes",
                    modifier = Modifier.weight(1f)
                )
                SlothLink("All notes") { onOpenNotes(null) }
            }
            if (showLatest) latest.forEach { n -> NoteCard(n, isSelected = false) { onOpenNotes(n.id) } }
            if (showLatest && latest.isEmpty()) {
                Text(
                    if (reading != null) "Nothing from here yet: your first note will show here." else "Your notes will show here.",
                    color = P.Faint, style = SlothType.Small
                )
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }

    if (choosingTarget) JotTargetSheet(viewModel, onDismiss = { choosingTarget = false })
    if (picking) {
        ReadingPicker(
            reading = reading,
            choices = viewModel.choices.collectAsStateWithLifecycle().value,
            onPick = { viewModel.setReading(it); picking = false },
            onPage = viewModel::setPage,
            onDismiss = { picking = false }
        )
    }
}

/** (2.81) Where the next note goes: "For: Notes", or "For: ‹a Write project›". */
@Composable
private fun JotTargetChip(target: app.localmind.assistant.domain.write.Project?, onClick: () -> Unit) {
    val on = target != null
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(SlothShapes.Round)
            .background(if (on) P.AccentSoft else P.Card)
            .border(1.dp, if (on) P.Accent else P.Control, SlothShapes.Round)
            .clickable(role = Role.Button, onClickLabel = "Change where it goes", onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(Icons.Outlined.EditNote, contentDescription = null, tint = P.Accent, modifier = Modifier.size(18.dp))
        Text("For", color = P.Muted, style = SlothType.Small)
        Text(target?.title ?: "Notes", color = P.Text, style = SlothType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Icon(Icons.Outlined.ExpandMore, contentDescription = null, tint = P.Muted, modifier = Modifier.size(18.dp))
    }
}

/**
 * (2.81) Where the next note goes: Notes, or one of Write's projects (into its Notes folder), and
 * whether a jot keeps a copy in Notes too (off unless you turn it on). Remembered.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun JotTargetSheet(viewModel: QuickNoteViewModel, onDismiss: () -> Unit) {
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val target by viewModel.jotTo.collectAsStateWithLifecycle()
    val keep by viewModel.keepCopy.collectAsStateWithLifecycle()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = P.Card) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Where it goes", color = P.Text, style = SlothType.Title, modifier = Modifier.semantics { heading() })
            TargetRow("Notes", "as always", target == null) { viewModel.setJotTo(null); onDismiss() }
            projects.forEach { p ->
                TargetRow(p.title, "", target?.id == p.id) { viewModel.setJotTo(p.id); onDismiss() }
            }
            if (projects.isEmpty()) Text("No Write projects yet: make one under Know › Your own › Write.", color = P.Muted, style = SlothType.Small)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Keep a copy in Notes too", color = P.Text, style = SlothType.Body)
                    Text("Off: a jot lives in its project only, in its Notes folder.", color = P.Muted, style = SlothType.Small)
                }
                Switch(
                    checked = keep, onCheckedChange = viewModel::setKeepCopy,
                    colors = SwitchDefaults.colors(checkedTrackColor = P.Accent, checkedThumbColor = P.OnAccent)
                )
            }
            Text("The choice stays until you change it.", color = P.Faint, style = SlothType.Small)
        }
    }
}

@Composable
private fun TargetRow(title: String, note: String, on: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(SlothShapes.Row).background(if (on) P.AccentSoft else P.Card)
            .clickable(role = Role.Button, onClick = onClick).semantics { selected = on }.padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = if (on) P.Accent else P.Text, style = SlothType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (note.isNotEmpty()) Text(note, color = P.Faint, style = SlothType.Small)
    }
}

@Composable
private fun ReadingChip(reading: NoteSource?, onClick: () -> Unit) {
    val label = reading?.label?.takeIf { it.isNotBlank() } ?: reading?.url
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(SlothShapes.Round)
            .background(if (reading != null) P.AccentSoft else P.Card)
            .border(1.dp, if (reading != null) P.Accent else P.Control, SlothShapes.Round)
            .clickable(role = Role.Button, onClickLabel = "Change what you're reading", onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(reading?.kind?.let(::kindIcon) ?: Icons.Outlined.AutoStories, contentDescription = null, tint = P.Accent, modifier = Modifier.size(18.dp))
        if (label != null) {
            Text("Reading", color = P.Muted, style = SlothType.Small)
            Text(label, color = P.Text, style = SlothType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        } else {
            Text("What are you reading?", color = P.Muted, style = SlothType.Body, modifier = Modifier.weight(1f))
        }
        Icon(Icons.Outlined.ExpandMore, contentDescription = null, tint = P.Muted, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun MicButton(state: DictationState, onClick: () -> Unit) {
    val on = state != DictationState.IDLE
    Box(
        Modifier.size(44.dp).clip(SlothShapes.Round).background(if (on) P.AccentSoft else P.Card)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = when (state) {
                    DictationState.IDLE -> "Dictate or record a voice memo, on this device"
                    DictationState.LISTENING -> "Stop and write it down"
                    DictationState.WRITING -> "Writing it down"
                }
            },
        contentAlignment = Alignment.Center
    ) {
        if (state == DictationState.WRITING) CircularProgressIndicator(color = P.Accent, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
        else Icon(Icons.Outlined.Mic, contentDescription = null, tint = if (on) P.Accent else P.Muted, modifier = Modifier.size(20.dp))
    }
}

/** What you're reading: the page for the current one, then recent sources and SlothBooks, or something new. */
@Composable
private fun ReadingPicker(
    reading: NoteSource?,
    choices: List<NoteSource>,
    onPick: (NoteSource?) -> Unit,
    onPage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var adding by remember { mutableStateOf(false) }
    var page by remember { mutableStateOf(reading?.page.orEmpty()) }
    if (adding) {
        SourceDialog(initial = null, onDismiss = { adding = false }, onSave = { s -> adding = false; if (s != null) onPick(s) })
        return
    }
    AlertDialog(
        onDismissRequest = { onPage(page); onDismiss() },
        containerColor = P.Card,
        title = { Text("What are you reading?", color = P.Text, style = SlothType.Title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (reading != null && reading.kind == SourceKind.BOOK) {
                    FormField("Page or chapter in ${reading.title}", page, { page = it.take(40) }, hint = "p. 27")
                }
                val others = choices.filter { it.title != reading?.title || it.url != reading?.url }
                if (others.isNotEmpty()) {
                    SectionLabel("Recent and in SlothBooks", modifier = Modifier.padding(top = 8.dp))
                    others.forEach { s ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(SlothShapes.Row)
                                .clickable(role = Role.Button) { onPick(s) }.padding(horizontal = 4.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(kindIcon(s.kind), contentDescription = null, tint = P.Muted, modifier = Modifier.size(18.dp))
                            Text(s.title.ifBlank { s.url }, color = P.Text, style = SlothType.Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                HorizontalDivider(color = P.Border, modifier = Modifier.padding(vertical = 4.dp))
                SlothLink("Something else…") { adding = true }
                if (reading != null) SlothLink("Not reading anything") { onPick(null) }
            }
        },
        confirmButton = { TextButton(onClick = { onPage(page); onDismiss() }) { Text("Done", color = P.Accent) } }
    )
}

/**
 * (1.88) A voice memo being recorded or written down: the clock against the ten-minute limit, the
 * loudness, Cancel, and Stop and write it down. Written down, the words go into the box above.
 */
@Composable
private fun MemoRecorder(viewModel: QuickNoteViewModel, state: DictationState) {
    val seconds by viewModel.seconds.collectAsStateWithLifecycle()
    val level by viewModel.level.collectAsStateWithLifecycle()
    val piece by viewModel.piece.collectAsStateWithLifecycle()
    val listening = state == DictationState.LISTENING
    Column(
        Modifier.fillMaxWidth().clip(SlothShapes.Card).background(P.Card).border(1.dp, P.Accent, SlothShapes.Card).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (listening) Box(Modifier.size(8.dp).clip(SlothShapes.Round).background(P.Danger))
            Text(
                if (listening) "Recording · offline"
                else piece?.let { (part, of) -> "Writing it down · part $part of $of" } ?: "Writing it down…",
                color = P.Accent, style = SlothType.Small
            )
        }
        Text(
            SpeechSegments.clock(seconds), color = P.Text, style = SlothType.Display,
            modifier = Modifier.semantics { contentDescription = "${seconds / 60} minutes ${seconds % 60} seconds recorded" }
        )
        if (listening) {
            LinearProgressIndicator(
                progress = { level.coerceIn(0f, 1f) },
                color = P.Accent, trackColor = P.Control,
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Loudness" }
            )
        } else {
            val p = piece
            if (p != null) LinearProgressIndicator(
                progress = { (p.first - 1f) / p.second },
                color = P.Accent, trackColor = P.Control, modifier = Modifier.fillMaxWidth()
            ) else LinearProgressIndicator(color = P.Accent, trackColor = P.Control, modifier = Modifier.fillMaxWidth())
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SlothButton("Cancel", modifier = Modifier.weight(1f)) { viewModel.cancelDictation() }
            if (listening) SlothButton("Stop and write it down", primary = true, modifier = Modifier.weight(2f)) { viewModel.finishDictation() }
        }
        Text(
            if (listening) "Keep this open while you talk. Up to ${SpeechSegments.MEMO_SECONDS / 60} minutes; the recording is written down here, then let go."
            else "Written down on this device. The recording isn't kept.",
            color = P.Faint, style = SlothType.Small
        )
    }
}
