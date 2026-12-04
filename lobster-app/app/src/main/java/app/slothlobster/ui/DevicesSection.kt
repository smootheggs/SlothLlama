package app.slothlobster.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.slothlobster.core.Lobster
import app.slothlobster.sync.Route
import kotlinx.coroutines.launch

/**
 * (1.16) Settings → Devices in step: how SlothLlama's sealed files travel between your devices.
 * Off, your Google Drive (a hidden folder only this app can see), or a folder you choose.
 */
@Composable
fun DevicesSection() {
    val context = LocalContext.current
    val carrier = remember { Lobster.get(context).carrier }
    val state by carrier.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var asking by remember { mutableStateOf<String?>(null) }
    val google = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        carrier.allowed(result.data)
    }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) runCatching { carrier.setFolder(uri) }
    }
    val useDrive: () -> Unit = {
        scope.launch {
            asking = null
            runCatching { carrier.ask() }
                .onSuccess { pending -> pending?.let { google.launch(IntentSenderRequest.Builder(it.intentSender).build()) } }
                .onFailure { asking = "Google's sign-in isn't available here. Use a folder instead." }
        }
    }
    val now = System.currentTimeMillis()

    Section("Devices in step") {
        Panel {
            SwitchRow(
                "Carry through Google Drive",
                "A hidden folder in your Drive that only the Lobster can see. Files are sealed by SlothLlama; the Lobster can't open them.",
                state.route == Route.DRIVE,
                { on -> if (on) useDrive() else carrier.setRoute(Route.OFF) }
            )
            SwitchRow(
                "Carry through a folder",
                state.folderName?.let { "$it · kept in step by an app such as Syncthing" } ?: "For devices without Google's services: a folder another app keeps in step",
                state.route == Route.FOLDER,
                { on -> if (on) pickFolder.launch(null) else carrier.setRoute(Route.OFF) },
                divider = false
            )
        }
        val line = asking ?: state.problem ?: when {
            state.route == Route.OFF -> "Off. Turn one on, on each device that has SlothLlama, to keep notes the same everywhere."
            state.lastCarried > 0 -> "Carried ${ago(state.lastCarried, now)} · ${state.devices} other ${if (state.devices == 1) "device" else "devices"}"
            else -> "Carries at the next round."
        }
        Text(line, color = if (asking != null || state.problem != null) Sea.Danger else Sea.Faint, fontSize = 12.sp)
        // What Google Cloud asks for when you make the Android client that allows the Drive folder.
        val print = remember { signingSha1(context) }
        val clipboard = LocalClipboardManager.current
        Panel {
            ListRow(
                "For Google Cloud's Android client",
                "${context.packageName} · SHA-1 ${print ?: "unknown"}",
                onClick = { print?.let { clipboard.setText(AnnotatedString(it)) } },
                divider = false,
                titleLines = 1
            ) { Text("Copy", color = Sea.Coral, fontSize = 14.sp) }
        }
    }
}

/** This build's signing certificate's SHA-1, as Google Cloud shows it (AA:BB:…). */
private fun signingSha1(context: android.content.Context): String? = runCatching {
    val info = context.packageManager.getPackageInfo(context.packageName, android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES)
    val cert = info.signingInfo?.apkContentsSigners?.firstOrNull() ?: return@runCatching null
    java.security.MessageDigest.getInstance("SHA-1").digest(cert.toByteArray()).joinToString(":") { "%02X".format(it) }
}.getOrNull()
