package app.localmind.assistant.ui.notes

import app.localmind.assistant.ui.common.slidingRow
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.data.voice.RecordingPhase
import app.localmind.assistant.domain.voice.Recordings
import app.localmind.assistant.ui.common.SlothButton
import app.localmind.assistant.ui.common.SlothLink
import app.localmind.assistant.ui.theme.SlothPalette as P
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType

/**
 * (2.44) Under the Notes bar: a recording under way (open it again), or one cut short before
 * (finish it, or let it go).
 */
@Composable
internal fun RecordingBar(viewModel: NotesViewModel, onOpen: () -> Unit) {
    val s by viewModel.recording.collectAsStateWithLifecycle()
    val leftOver by viewModel.leftOver.collectAsStateWithLifecycle()
    if (s.phase != RecordingPhase.IDLE) {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Open the recording", onClick = onOpen)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(if (s.phase == RecordingPhase.RECORDING) P.Danger else P.Accent))
            Spacer(Modifier.width(10.dp))
            Text(
                if (s.phase == RecordingPhase.RECORDING) "Recording · ${Recordings.stamp(s.seconds * 1000L)} · ${s.pieces.size} written down"
                else "Writing the recording down · ${s.behind} to go",
                color = P.Text, style = SlothType.Small, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            SlothLink("Open", onClick = onOpen)
        }
        return
    }
    leftOver.firstOrNull()?.let { m ->
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            val at = java.text.SimpleDateFormat("d MMM, HH:mm", java.util.Locale.getDefault()).format(java.util.Date(m.startedAt))
            Text("A recording from $at was cut short. What was said so far is kept.", color = P.Text, style = SlothType.Small)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SlothLink("Finish and save to Notes") { viewModel.finishLeftOver(m.id) }
                SlothLink("Let it go") { viewModel.discardLeftOver(m.id) }
            }
        }
    }
}

/**
 * (2.44) Record a talk: the language it's in, the button, the time, and the words as they're
 * written down, each after its time. Closing this keeps the recording going (the notification
 * has Stop too); stopping writes down what's left and saves it as a note.
 */
@Composable
internal fun RecordingDialog(viewModel: NotesViewModel, onDismiss: () -> Unit) {
    val s by viewModel.recording.collectAsStateWithLifecycle()
    val language by viewModel.recordingLanguage.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.startRecording()
    }
    val idle = s.phase == RecordingPhase.IDLE
    val ready = viewModel.recordingReadyFor(language)

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(P.Canvas), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 720.dp).fillMaxSize().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Record", color = P.Text, style = SlothType.Title, modifier = Modifier.weight(1f))
                    SlothLink(if (idle) "Close" else "Keep it going, close", onClick = onDismiss)
                }
                Text(
                    "Up to ${Recordings.MAX_MINUTES} minutes: a talk, a lesson, a meeting. It's written down on the tablet as it goes, " +
                        "cut ${if (s.vad) "where the speaker pauses" else "at quiet moments"}, each piece with its time, and saved to Notes " +
                        "when you stop. The sound itself isn't kept.",
                    color = P.Muted, style = SlothType.Small
                )

                Text("LANGUAGE", color = P.Faint, style = SlothType.Label)
                Row(Modifier.slidingRow(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Recordings.LANGUAGES.forEach { (code, name) ->
                        app.localmind.assistant.ui.trading.Pill(name, selected = code == language, quiet = true, small = true) {
                            if (idle) viewModel.setRecordingLanguage(code)
                        }
                    }
                }
                if (idle && !ready) {
                    Text("This one needs ${viewModel.recordingModelFor(language)}: Models → Voice input → Import.", color = P.Warning, style = SlothType.Small)
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    val recording = s.phase == RecordingPhase.RECORDING
                    Box(
                        Modifier.size(72.dp).clip(CircleShape)
                            .background(if (recording) P.Danger else if (idle && ready) P.Accent else P.Control)
                            .clickable(enabled = recording || (idle && ready), role = Role.Button) {
                                when {
                                    recording -> viewModel.stopRecording()
                                    context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> viewModel.startRecording()
                                    else -> mic.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                            .semantics { contentDescription = if (recording) "Stop recording" else "Start recording" },
                        contentAlignment = Alignment.Center
                    ) {
                        // A square to stop, a dot to record.
                        Box(
                            Modifier.size(if (recording) 24.dp else 28.dp)
                                .clip(if (recording) SlothShapes.Tag else CircleShape)
                                .background(P.OnAccent)
                        )
                    }
                    Spacer(Modifier.width(18.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            when (s.phase) {
                                RecordingPhase.RECORDING -> Recordings.stamp(s.seconds * 1000L)
                                RecordingPhase.FINISHING -> "Writing down what's left"
                                RecordingPhase.IDLE -> "Ready"
                            },
                            color = P.Text, style = SlothType.Display
                        )
                        when (s.phase) {
                            RecordingPhase.RECORDING -> LinearProgressIndicator(progress = { s.level }, color = P.Accent, trackColor = P.Control, modifier = Modifier.fillMaxWidth())
                            RecordingPhase.FINISHING -> LinearProgressIndicator(color = P.Accent, trackColor = P.Control, modifier = Modifier.fillMaxWidth())
                            RecordingPhase.IDLE -> Unit
                        }
                        if (s.behind > 1) Text("${s.behind} pieces waiting to be written down", color = P.Faint, style = SlothType.Small)
                    }
                }
                s.message?.let { m ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(m, color = P.Muted, style = SlothType.Small, modifier = Modifier.weight(1f))
                        SlothLink("OK", onClick = viewModel::clearRecordingMessage)
                    }
                }

                // The words so far, newest at the bottom, kept in view.
                val list = rememberLazyListState()
                LaunchedEffect(s.pieces.size) { if (s.pieces.isNotEmpty()) list.animateScrollToItem(s.pieces.size - 1) }
                LazyColumn(
                    Modifier.fillMaxWidth().weight(1f).clip(SlothShapes.Card).border(1.dp, P.Border, SlothShapes.Card).padding(horizontal = 14.dp),
                    state = list
                ) {
                    if (s.pieces.isEmpty()) item {
                        Text(
                            if (idle) "What's said will appear here as it's written down." else "Listening…",
                            color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(vertical = 14.dp)
                        )
                    }
                    items(s.pieces, key = { it.startMs }) { p ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 32.dp).padding(vertical = 6.dp)) {
                            Text(Recordings.stamp(p.startMs), color = P.Faint, style = SlothType.Data, modifier = Modifier.width(64.dp))
                            Text(p.text, color = P.Text, style = SlothType.Body, modifier = Modifier.weight(1f))
                        }
                    }
                }
                if (!idle) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        if (s.phase == RecordingPhase.RECORDING) SlothButton("Stop and save", primary = true) { viewModel.stopRecording() }
                    }
                }
            }
        }
    }
}
