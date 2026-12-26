package app.localmind.assistant.ui.ocr

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.theme.SlothPalette as P

/**
 * (1.87) The bubble's Photo tab: the camera inside the bubble (or a picked photo or screenshot),
 * the text read on the device, a tapped word looked up, and the word into the note or the lines
 * kept as a note with the photo as its source. The picture lives only as long as the bubble.
 */
@Composable
fun PhotoPane(viewModel: PhotoReadViewModel, onAddToNote: (String) -> Unit, modifier: Modifier = Modifier) {
    val photo by viewModel.photo.collectAsStateWithLifecycle()
    val page by viewModel.page.collectAsStateWithLifecycle()
    val script by viewModel.script.collectAsStateWithLifecycle()
    val picked by viewModel.picked.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val style by viewModel.style.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val clipboard = LocalClipboardManager.current
    // Retake: back to the camera, keeping the last picture until a new one is read.
    var retaking by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            viewModel.clearMessage()
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let {
            retaking = false
            viewModel.open(it)
        }
    }
    val choose: () -> Unit = { runCatching { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } }

    Box(modifier) {
        val current = photo
        if (current == null || retaking) {
            Viewfinder(
                onShot = { bitmap, rotation ->
                    retaking = false
                    viewModel.openShot(bitmap, rotation)
                },
                onPick = choose,
                onClose = if (current != null) ({ retaking = false }) else null,
                note = "Read on this device, offline. The picture isn't saved.",
                modifier = Modifier.fillMaxSize().padding(12.dp)
            )
        } else {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val found = page?.lines?.size ?: 0
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (busy) CircularProgressIndicator(Modifier.size(16.dp), color = P.Accent, strokeWidth = 2.dp)
                    Text(
                        when {
                            busy -> "Reading…"
                            found == 0 -> "No text found"
                            else -> "$found line${if (found == 1) "" else "s"} read · tap a word to look it up"
                        },
                        style = SlothType.Small, color = P.Muted, modifier = Modifier.weight(1f)
                    )
                    PillButton("Retake") { retaking = true }
                }
                PhotoWithText(
                    current, page, picked?.let { Triple(it.line, it.start, it.end) }, viewModel::tap,
                    Modifier.fillMaxWidth().height(240.dp)
                )
                ScriptRow(script, viewModel::setScript)
                WordCard(
                    picked, script, style.script,
                    onCard = viewModel::addCard,
                    onAsk = null,
                    onCopy = { clipboard.setText(AnnotatedString(it)) },
                    onNote = { viewModel.noteLine()?.let(onAddToNote) },
                    onJaCard = viewModel::addJapaneseCard
                )
                if (found > 0) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PillButton("Keep as a note", primary = true, onClick = viewModel::saveToNotes)
                        PillButton("Copy") { clipboard.setText(AnnotatedString(page?.text.orEmpty())) }
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}
