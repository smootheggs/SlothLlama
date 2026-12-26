package app.localmind.assistant.ui.sync

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.TabletAndroid
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.data.sync.DevicesState
import app.localmind.assistant.domain.sync.SyncRules
import app.localmind.assistant.ui.common.ConfirmDialog
import app.localmind.assistant.ui.common.SectionLabel
import app.localmind.assistant.ui.common.SlothButton
import app.localmind.assistant.ui.common.SlothField
import app.localmind.assistant.ui.common.SlothLink
import app.localmind.assistant.ui.common.SlothPanel
import app.localmind.assistant.ui.common.SlothTopBar
import app.localmind.assistant.ui.common.Toggle
import app.localmind.assistant.ui.common.room
import app.localmind.assistant.ui.notes.ago
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.theme.SlothPalette as P

/**
 * (1.89) Settings → Devices in step: pair this device with your others, see them, choose what
 * travels, and sync now. The Lobster carries sealed files through your Google Drive; the key
 * that opens them moves only screen to camera (or typed), and stays on your devices.
 */
@Composable
fun DevicesScreen(viewModel: DevicesViewModel, onBack: () -> Unit, onOpenLobster: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val lobster by viewModel.lobster.collectAsStateWithLifecycle()
    var joining by rememberSaveable { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    BackHandler(enabled = joining) { joining = false }

    BoxWithConstraints(Modifier.fillMaxSize().background(P.Canvas)) {
        val wide = room().wide
        Column(Modifier.fillMaxSize()) {
            SlothTopBar(title = "Devices in step", subtitle = "Carried by the Lobster, sealed", onBack = { if (joining) joining = false else onBack() })
            val lobsterReady = lobster.enabled && lobster.folderName != null
            val body: @Composable ColumnScope.() -> Unit = {
                when {
                    !lobsterReady -> NeedsLobster(onOpenLobster)
                    joining -> Join(onJoin = { code -> viewModel.join(code).also { if (it) joining = false } }, onCancel = { joining = false })
                    !state.paired -> Start(onStart = viewModel::startNew, onJoin = { joining = true })
                    else -> Unit
                }
            }
            if (!lobsterReady || joining || !state.paired) {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 12.dp)
                        .widthIn(max = 720.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp), content = body
                )
            } else if (wide) {
                Row(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        Status(state, viewModel::syncNow)
                        Devices(state)
                        AddDevice(viewModel::code)
                    }
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        Travels(state, viewModel::setKind)
                        Fine { leaving = true }
                    }
                }
            } else {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Status(state, viewModel::syncNow)
                    Devices(state)
                    Travels(state, viewModel::setKind)
                    AddDevice(viewModel::code)
                    Fine { leaving = true }
                }
            }
        }
    }
    if (leaving) {
        ConfirmDialog(
            title = "Stop keeping this device in step?",
            text = "This device forgets the key. Its notes stay as they are here, and your other devices keep theirs. To join again, use the code from another device.",
            confirm = "Stop",
            onDismiss = { leaving = false },
            onConfirm = viewModel::leave
        )
    }
}

@Composable
private fun NeedsLobster(onOpenLobster: () -> Unit) {
    SlothPanel {
        Text("Your devices keep in step through the Lobster", style = SlothType.Title, color = P.Text)
        Text(
            "SlothLlama never goes online. The SlothLobster, on each device, carries sealed files to a private folder in your Google Drive and back. Set it up first, then come back here.",
            style = SlothType.Body, color = P.Muted
        )
        SlothButton("Open the Lobster", primary = true, onClick = onOpenLobster)
    }
}

@Composable
private fun Start(onStart: () -> Unit, onJoin: () -> Unit) {
    SlothPanel {
        Text("Keep your notes the same on every device", style = SlothType.Title, color = P.Text)
        Text(
            "Notes made on your phone show on your tablet, and the other way round. Each device seals its changes before the Lobster puts them in your Google Drive, so Google keeps only scrambled files. The key stays on your paired devices.",
            style = SlothType.Body, color = P.Muted
        )
        Text("On your first device, start here. On the others, join with its code.", style = SlothType.Small, color = P.Faint)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SlothButton("Start on this device", primary = true, onClick = onStart)
            SlothButton("Join with a code", onClick = onJoin)
        }
    }
}

@Composable
private fun Join(onJoin: (String) -> Boolean, onCancel: () -> Unit) {
    var typed by rememberSaveable { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    Text(
        "On a device that's already in step: Settings → Devices in step → Add a device. Point this camera at the code it shows.",
        style = SlothType.Body, color = P.Muted
    )
    QrScanner(
        onCode = { text -> if (!onJoin(text)) wrong = true },
        modifier = Modifier.fillMaxWidth().height(300.dp)
    )
    SlothPanel {
        Text("Or type the code", style = SlothType.Heading, color = P.Text)
        SlothField(value = typed, onChange = { typed = it.take(40); wrong = false }, label = "Pairing code", placeholder = "XXXX XXXX XXXX XXXX XXXX XXXX XXX", max = 40)
        if (wrong) Text("That isn't a pairing code, or a character is off. Check it and try again.", style = SlothType.Small, color = P.Danger)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SlothButton("Join", primary = true, enabled = typed.isNotBlank()) { if (!onJoin(typed)) wrong = true }
            SlothButton("Cancel", onClick = onCancel)
        }
    }
    Text("The code carries the key screen to camera. It never goes through the Lobster or Drive.", style = SlothType.Small, color = P.Faint)
}

@Composable
private fun Status(state: DevicesState, onSync: () -> Unit) {
    val problem = state.problem
    Column(
        Modifier.fillMaxWidth().clip(SlothShapes.Card).background(P.AccentSoft).border(1.dp, P.Accent, SlothShapes.Card).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (state.syncing) CircularProgressIndicator(Modifier.size(28.dp), color = P.Accent, strokeWidth = 3.dp)
            else Icon(if (problem == null) Icons.Outlined.CheckCircle else Icons.Outlined.Sync, contentDescription = null, tint = P.Accent, modifier = Modifier.size(28.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    when {
                        state.syncing -> "Syncing…"
                        problem != null -> "Not in step"
                        state.peers.isEmpty() -> "Waiting for your other devices"
                        else -> "In step"
                    },
                    style = SlothType.Title, color = P.Text
                )
                Text(
                    problem ?: if (state.lastSync > 0) "Last synced ${ago(state.lastSync)}" else "Not synced yet",
                    style = SlothType.Small, color = P.Muted
                )
            }
            SlothButton("Sync now", enabled = !state.syncing, onClick = onSync)
        }
        Text(
            "This device → sealed → the Lobster → your Google Drive → the Lobster → your other devices. Google keeps only scrambled files; the key stays on your paired devices.",
            style = SlothType.Small, color = P.Muted
        )
    }
}

@Composable
private fun Devices(state: DevicesState) {
    Column {
        SectionLabel("Your devices", Modifier.padding(bottom = 4.dp))
        val tablet = LocalConfiguration.current.smallestScreenWidthDp >= 600
        DeviceRow(state.name, "This device", if (tablet) Icons.Outlined.TabletAndroid else Icons.Outlined.PhoneAndroid, here = true)
        state.peers.forEach { p ->
            HorizontalDivider(color = P.Border)
            DeviceRow(p.name, listOfNotNull("Last change ${ago(p.seen)}", p.app.takeIf { it.isNotBlank() }?.let { "SlothLlama $it" }).joinToString(" · "), Icons.Outlined.Devices, here = false)
        }
        if (state.peers.isEmpty()) {
            Text("Your other devices show here once their Lobster has brought their first sync.", style = SlothType.Small, color = P.Faint, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
private fun DeviceRow(name: String, detail: String, icon: ImageVector, here: Boolean) {
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(40.dp).clip(SlothShapes.Field).background(P.Elevated), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = P.Muted, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(name, style = SlothType.Heading, color = P.Text)
            Text(detail, style = SlothType.Small, color = P.Muted)
        }
        if (here) {
            Text(
                "This one", style = SlothType.Small, color = P.Accent,
                modifier = Modifier.border(1.dp, P.Accent, SlothShapes.Field).padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}

/** The pairing code, shown only on a tap, with screenshots blocked while it's on screen. */
@Composable
private fun AddDevice(code: () -> String?) {
    var shown by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionLabel("Add a device")
        if (!shown) {
            Text(
                "On the other device: install SlothLlama and the Lobster, set up the Lobster, then Settings → Devices in step → Join with a code.",
                style = SlothType.Body, color = P.Muted
            )
            SlothButton("Show the pairing code", onClick = { shown = true })
            return@Column
        }
        val c = code() ?: return@Column
        NoScreenshots()
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            QrImage(SyncRules.QR_PREFIX + c.replace(" ", ""), 180.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Point the other device's camera here, or type:", style = SlothType.Small, color = P.Muted)
                Text(c, style = SlothType.Data, color = P.Text)
                Text("Anyone with this code can open your synced notes: show it only to your own devices.", style = SlothType.Small, color = P.Faint)
                SlothLink("Hide the code") { shown = false }
            }
        }
    }
}

/** Blocks screenshots and the recents preview while shown, unless the privacy screen already does. */
@Composable
private fun NoScreenshots() {
    val activity = LocalContext.current as? Activity ?: return
    DisposableEffect(activity) {
        val window = activity.window
        val already = window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0
        if (!already) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { if (!already) window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
}

@Composable
private fun Travels(state: DevicesState, onKind: (String, Boolean) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel("What travels")
        listOf(
            "notes" to "Notes: notebooks, quotes, lists",
            "ink" to "Handwritten notes' pages (with notes)",
            "cards" to "Flashcards, and where you are in each review",
            "books" to "SlothBooks: your shelf, progress, quotes, verdicts",
            "later" to "Reading list: saved pages and how far you got",
            "memory" to "Memory: what you asked SlothLlama to remember",
            "express" to "The Sloth Express: one paper, its settings, what you've read"
        ).forEach { (kind, label) -> Toggle(label, state.travels[kind] ?: true) { onKind(kind, it) } }
        Text("Chats stay on the device they were had on. A book's file and cover, and papers the Lobster brought, stay on their device.", style = SlothType.Small, color = P.Muted)
    }
}

@Composable
private fun Fine(onLeave: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Edited on two devices at once? The later edit wins and the other is kept as a copy, so nothing is lost. Something deleted on one device is deleted on the others, unless it was edited there afterwards.",
            style = SlothType.Small, color = P.Muted
        )
        Text("Lose every device and the copy in Drive can't be opened: keep making backups.", style = SlothType.Small, color = P.Muted)
        SlothButton("Stop on this device", onClick = onLeave)
    }
}
