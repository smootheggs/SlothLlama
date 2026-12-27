package app.slothlobster.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.slothlobster.core.Diagnostics

/**
 * (1.46.1) The page a start opens on after a crash: what happened, the error to copy for a bug
 * report (it stays on this device unless you paste it somewhere), and Open the Lobster. Copy
 * comes first and the page does nothing else, so it can be read even if the crash comes back.
 */
@Composable
fun CrashFirst(crash: Diagnostics.Crash, onOpen: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().background(Sea.Canvas).safeDrawingPadding().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("SlothLobster stopped last time", color = Sea.Text, fontSize = 20.sp, lineHeight = 26.sp)
        Text(
            "Copy the error below for a bug report: it stays on this device unless you paste it somewhere. " +
                "Then open the Lobster, or keep it closed for now.",
            color = Sea.Muted, fontSize = 14.sp, lineHeight = 20.sp
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = {
                    val clip = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clip.setPrimaryClip(ClipData.newPlainText("SlothLobster crash", crash.text))
                    copied = true
                },
                colors = ButtonDefaults.buttonColors(containerColor = Sea.Inverse, contentColor = Sea.OnInverse),
                modifier = Modifier.heightIn(min = 48.dp)
            ) { Text(if (copied) "Copied" else "Copy the error") }
            OutlinedButton(onClick = onOpen, modifier = Modifier.heightIn(min = 48.dp)) { Text("Open the Lobster", color = Sea.Text) }
            OutlinedButton(onClick = onClose, modifier = Modifier.heightIn(min = 48.dp)) { Text("Close", color = Sea.Muted) }
        }
        SelectionContainer(Modifier.weight(1f).fillMaxWidth().background(Sea.Card).padding(12.dp)) {
            Text(
                crash.text, color = Sea.Soft, fontSize = 12.sp, lineHeight = 17.sp, fontFamily = FontFamily.Monospace,
                modifier = Modifier.verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState())
            )
        }
    }
}
