package app.localmind.assistant.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import app.localmind.assistant.data.diagnostics.Diagnostics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * (2.26.1) The crash report, reachable from the gear's menu without opening Settings, so a crash
 * on the Settings page (or anywhere behind it) can still be read and copied. It needs nothing but
 * the app's own files: no view model, no stores, nothing Settings builds. The same report as
 * Settings → Diagnostics, minus the model and backup lines (those need Settings' view model).
 */
@Composable
fun CrashReportDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var report by remember { mutableStateOf<String?>(null) }
    var round by remember { mutableIntStateOf(0) }
    LaunchedEffect(round) {
        report = null
        report = withContext(Dispatchers.IO) {
            runCatching { Diagnostics.report(context) }.getOrElse { "The report couldn't be made: ${it.javaClass.simpleName}" }
        }
    }
    DiagnosticsDialog(
        report = report,
        onCopy = {
            runCatching {
                context.getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText("SlothLlama diagnostics", report.orEmpty()))
            }
            // Android 13+ shows its own "copied" note.
        },
        onClear = {
            Diagnostics.clear(context)
            round++
        },
        onDismiss = onDismiss
    )
}
