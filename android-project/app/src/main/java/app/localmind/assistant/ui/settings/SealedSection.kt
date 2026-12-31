package app.localmind.assistant.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.data.backup.AutoBackupState
import app.localmind.assistant.data.files.FileSealer
import app.localmind.assistant.data.files.Sealed
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.theme.SlothPalette as P

/** (2.97) Settings → Sealed on this tablet: what it does, turning it on (a checked backup first) and undoing it. */
@Composable
internal fun SealedSection(vm: SettingsViewModel, auto: AutoBackupState, busy: String?) {
    val status by vm.sealed.collectAsStateWithLifecycle()
    val progress by vm.sealing.collectAsStateWithLifecycle()
    SealedCard(status, progress, auto.ready, busy, vm::sealFiles, vm::unsealFiles)
}

@Composable
internal fun SealedCard(
    status: Sealed.Status,
    progress: FileSealer.Progress,
    backupReady: Boolean,
    busy: String?,
    onSeal: () -> Unit,
    onUndo: () -> Unit
) {
    var ask by remember { mutableStateOf<Boolean?>(null) }
    val on = status.mode == Sealed.Mode.ON
    Column(Modifier.fillMaxWidth()) {
        Text(
            "Notes, Writing, handwriting, photos, papers, books, cards' schedule and the rest of your files, encrypted with a key " +
                "this tablet's secure storage keeps. There's nothing to unlock. Chats, the library and settings " +
                "come next; until then they aren't sealed.",
            color = P.Muted, style = SlothType.Small, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
        )
        if (!on) {
            LinkRow(
                "Back up, then seal my files",
                busy ?: if (backupReady) "Saves a backup and checks it first. You can undo it here"
                else "Choose a backup folder and password above first: a backup is the way back if the tablet loses the key"
            ) { if (busy == null && backupReady) ask = true }
        } else {
            Text(
                if (!status.settled) "Sealing…" else "Sealed" + when (status.inHardware) {
                    true -> ". The key is in secure hardware"
                    false -> ". This tablet keeps the key in software"
                    null -> ""
                },
                color = P.Text, style = SlothType.Body, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
            )
        }
        if (progress.running && progress.total > 0) {
            LinearProgressIndicator(
                progress = { progress.done.toFloat() / progress.total }, color = P.Accent, trackColor = P.Border,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp)
            )
            Text("${progress.done} of ${progress.total} files", color = P.Faint, style = SlothType.Small, modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 10.dp))
        }
        if (!progress.running && progress.failed.isNotEmpty()) {
            Text(
                "${progress.failed.size} couldn't be done and are as they were: ${progress.failed.take(3).joinToString(", ")}. They're tried again when the app next opens.",
                color = P.Warning, style = SlothType.Small, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
        if (on) {
            HorizontalDivider(color = P.Border)
            LinkRow("Undo sealing", busy ?: "Your files go back to plain ones in the app's private storage") { if (busy == null) ask = false }
        }
    }
    ask?.let { seal ->
        AlertDialog(
            onDismissRequest = { ask = null },
            containerColor = P.Elevated,
            title = { Text(if (seal) "Seal your files?" else "Undo sealing?", color = P.Text, style = SlothType.Title) },
            text = {
                Text(
                    if (seal) "A backup is saved to your folder and read back first; if anything is missing from it, nothing is sealed. " +
                        "Keep its password: if this tablet ever loses the key, that backup is the only way to these files."
                    else "New and existing files are kept plain again. Android still encrypts the tablet's storage as it does for every app.",
                    color = P.Muted, style = SlothType.Body
                )
            },
            confirmButton = {
                TextButton(onClick = { ask = null; if (seal) onSeal() else onUndo() }) {
                    Text(if (seal) "Back up and seal" else "Undo", color = P.Accent, style = SlothType.Label)
                }
            },
            dismissButton = { TextButton(onClick = { ask = null }) { Text("Cancel", color = P.Muted, style = SlothType.Label) } }
        )
    }
}
