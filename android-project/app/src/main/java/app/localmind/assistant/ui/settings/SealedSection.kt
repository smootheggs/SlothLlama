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
import app.localmind.assistant.data.files.Locks
import app.localmind.assistant.data.files.Sealed
import app.localmind.assistant.ui.common.rememberUnlocker
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.theme.SlothPalette as P

/** (2.97) Settings → Sealed on this tablet: what it does, turning it on (a checked backup first) and undoing it. */
@Composable
internal fun SealedSection(vm: SettingsViewModel, auto: AutoBackupState, busy: String?) {
    val status by vm.sealed.collectAsStateWithLifecycle()
    val progress by vm.sealing.collectAsStateWithLifecycle()
    val waiting by vm.databasesWaiting.collectAsStateWithLifecycle()
    val databases by vm.databases.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    SealedCard(
        status, progress, auto.ready, busy, vm::sealFiles, vm::unsealFiles,
        waiting = waiting.isNotEmpty(), problem = databases.values.firstNotNullOfOrNull { it.problem },
        onRestart = { app.localmind.assistant.SealLostActivity.startAgain(context) }
    )
    val locks by Locks.status.collectAsStateWithLifecycle()
    if (status.everything) LocksCard(locks, onHideTitles = vm::hideLockedTitles, onInBackups = vm::lockedInBackups)
}

/** (2.99) What you've locked, and the two choices about it. */
@Composable
internal fun LocksCard(locks: Locks.Status, onHideTitles: (Boolean) -> Unit, onInBackups: (Boolean) -> Unit) {
    val unlocker = rememberUnlocker()
    Column(Modifier.fillMaxWidth()) {
        HorizontalDivider(color = P.Border)
        Text(
            when (val n = locks.items.size) { 0 -> "Nothing locked yet"; 1 -> "1 locked item"; else -> "$n locked items" },
            color = P.Text, style = SlothType.Body, modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 12.dp)
        )
        Text(
            "Lock a note or a chat from its ⋯ menu, a Write project under Export and settings. It opens with your fingerprint or PIN, and locks again a minute after you leave the app or the screen goes off.",
            color = P.Muted, style = SlothType.Small, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
        )
        ToggleRow("Hide locked titles too", "Lists say only that something is locked", locks.hideTitles, onHideTitles)
        ToggleRow(
            "Locked items in backups",
            if (locks.inBackups) "Only in backups with a password. A copy of the lock's key is kept under this tablet's seal, so they also come back if the screen lock is taken off"
            else "Only this tablet, with your finger or PIN, can open them. Take its screen lock off, reset it or lose it, and they're gone",
            locks.inBackups
        ) { on -> if (on && locks.ready) unlocker.unlock("Put locked items in backups") { onInBackups(true) } else onInBackups(on) }
    }
}

@Composable
internal fun SealedCard(
    status: Sealed.Status,
    progress: FileSealer.Progress,
    backupReady: Boolean,
    busy: String?,
    onSeal: () -> Unit,
    onUndo: () -> Unit,
    waiting: Boolean = false,
    problem: String? = null,
    onRestart: () -> Unit = {}
) {
    var ask by remember { mutableStateOf<Boolean?>(null) }
    val on = status.mode == Sealed.Mode.ON
    Column(Modifier.fillMaxWidth()) {
        Text(
            "Your chats, cards, memories, library, notes, Writing, handwriting, photos and papers, encrypted with a key this " +
                "tablet's secure storage keeps. There's nothing to unlock.",
            color = P.Muted, style = SlothType.Small, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
        )
        if (!on || !status.everything) {
            LinkRow(
                if (on) "Back up, then seal the chats, library and settings too" else "Back up, then seal everything",
                busy ?: if (backupReady) "Saves a backup and checks it first. You can undo it here"
                else "Choose a backup folder and password above first: a backup is the way back if the tablet loses the key"
            ) { if (busy == null && backupReady) ask = true }
        }
        if (on) {
            Text(
                if (!status.settled) "Sealing…" else (if (status.everything) "Sealed" else "Files sealed") + when (status.inHardware) {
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
        if (waiting) {
            HorizontalDivider(color = P.Border)
            LinkRow(
                "Restart SlothLlama now",
                if (status.everything) "The chats and library are sealed as the app starts. The first start takes a little longer"
                else "The chats and library are opened again as the app starts"
            ) { if (busy == null) onRestart() }
        }
        if (problem != null) {
            Text(
                "A database couldn't be changed and is as it was: $problem", color = P.Warning, style = SlothType.Small,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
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
            title = { Text(if (seal) "Seal everything?" else "Undo sealing?", color = P.Text, style = SlothType.Title) },
            text = {
                Text(
                    if (seal) "A backup is saved to your folder and read back first; if anything is missing from it, nothing is sealed. " +
                        "Keep its password: if this tablet ever loses the key, that backup is the only way back. Library documents aren't in backups, so keep their files too."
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
