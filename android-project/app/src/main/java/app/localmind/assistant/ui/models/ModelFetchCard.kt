package app.localmind.assistant.ui.models

import app.localmind.assistant.ui.theme.SlothShapes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.data.lobster.OrderState
import app.localmind.assistant.data.models.ModelLibrary
import app.localmind.assistant.ui.common.AppMessages
import app.localmind.assistant.ui.common.SectionLabel
import app.localmind.assistant.ui.common.SlothButton
import app.localmind.assistant.ui.common.SlothCard
import app.localmind.assistant.ui.common.SlothChip
import app.localmind.assistant.ui.common.SlothField
import app.localmind.assistant.ui.theme.SlothFonts
import app.localmind.assistant.ui.theme.SlothPalette as P
import app.localmind.assistant.ui.theme.SlothType

/**
 * (1.67) Fetch a model with the Lobster: a Hugging Face repository and file, sent as an order;
 * the download's progress from the Lobster's heartbeat; and Import for what it brought, checked
 * against the SHA-256 Hugging Face publishes. Before the Lobster is paired, a one-line pointer.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LobsterFetchCard() {
    val vm: ModelFetchViewModel = hiltViewModel()
    val s by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(s.message) {
        s.message?.let {
            AppMessages.show(it, long = true)
            vm.clearMessage()
        }
    }
    if (!s.lobsterReady) {
        SlothCard {
            SectionLabel("Fetch a model with the Lobster", Modifier.padding(bottom = 6.dp))
            Text(
                "Once the Lobster is paired (on the Lobster page), it can download a model from Hugging Face for you and " +
                    "leave it in the shared mailbox folder, checked against the SHA-256 Hugging Face publishes.",
                color = P.Muted, fontSize = 13.sp, lineHeight = 18.sp
            )
        }
        return
    }
    var repo by rememberSaveable { mutableStateOf("") }
    var file by rememberSaveable { mutableStateOf("") }
    var vision by rememberSaveable { mutableStateOf("") }
    SlothCard {
        SectionLabel("Fetch a model with the Lobster", Modifier.padding(bottom = 6.dp))
        PathField("Hugging Face repository", repo, "unsloth/Qwen3.5-4B-GGUF") { repo = it }
        PathField("Model file", file, "Qwen3.5-4B-Q4_K_M.gguf", "A .gguf file. Leave it empty and the Lobster lists the repository's files.") { file = it }
        PathField("Vision file (optional)", vision, "mmproj-F16.gguf") { vision = it }
        Text(
            "The Lobster downloads only from huggingface.co, on Wi-Fi, checks each file against the SHA-256 Hugging Face " +
                "publishes, and leaves it in the mailbox's models folder. SlothLlama checks it again as it imports. Nothing " +
                "runs until you load it.",
            color = P.Muted, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(vertical = 8.dp)
        )
        SlothButton(if (file.isBlank()) "List the files" else "Send the order", primary = true, enabled = repo.isNotBlank()) {
            if (repo.isNotBlank() && vm.send(repo, file, vision)) {
                file = ""
                vision = ""
            }
        }
    }
    // (2.62) Notices of newer files have their own card at the top of the page.
    val arrived = s.arrived.filter { it.update == null }
    if (s.pending.isEmpty() && arrived.isEmpty() && s.progress == null) return
    Spacer(Modifier.height(12.dp))
    SlothCard {
        SectionLabel("Fetches", Modifier.padding(bottom = 6.dp))
        s.progress?.let { p ->
            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(p.file, color = P.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Text("${ModelLibrary.formatBytes(p.done)} / ${ModelLibrary.formatBytes(p.total)}", color = P.Muted, fontSize = 13.sp, fontFamily = SlothFonts.Mono)
                }
                LinearProgressIndicator(
                    progress = { if (p.total > 0) (p.done.toFloat() / p.total).coerceIn(0f, 1f) else 0f },
                    color = P.Accent, trackColor = P.Border, modifier = Modifier.fillMaxWidth().clip(SlothShapes.Tag)
                )
                Text("The Lobster is downloading · on Wi-Fi only", color = P.Faint, fontSize = 13.sp)
            }
            HorizontalDivider(color = P.Border)
        }
        if (s.progress == null) s.pending.forEach { o ->
            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text(o.sent.order.text.take(120), color = P.Text, fontSize = 14.sp)
                Text(
                    if (o.state == OrderState.WAITING) "Waiting in the mailbox" else "With the Lobster: it downloads on Wi-Fi, ten minutes at a time",
                    color = P.Faint, fontSize = 13.sp
                )
            }
        }
        arrived.forEach { mc ->
            mc.ready?.let { ready ->
                val main = ready.files.firstOrNull { it.role == "model" } ?: ready.files.first()
                // (2.64) A file replacing one you have, with a different chat template: said before you import it.
                val templateChanged by androidx.compose.runtime.produceState<Boolean?>(null, mc.fileName) { value = vm.templateChanged(mc) }
                val importing = s.importing?.takeIf { it.first == mc.fileName }
                Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(main.name, color = P.Text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text(
                        "${ModelLibrary.formatBytes(main.size)} · SHA-256 matches Hugging Face" +
                            (ready.files.firstOrNull { it.role == "vision" }?.let { " · with ${it.name} for photos" } ?: "") + " · ${ready.repo}",
                        color = P.Faint, fontSize = 13.sp
                    )
                    if (templateChanged == true) Text(
                        "Its chat template differs from the ${main.name} you have. That changes how it's prompted while Settings › Model's own chat format is on (off, llama.cpp's built-in formats are used). The safety check under Models tries it after import.",
                        style = SlothType.Small, color = P.Warning
                    )
                    if (importing != null) {
                        LinearProgressIndicator(progress = { importing.second }, color = P.Accent, trackColor = P.Border, modifier = Modifier.fillMaxWidth())
                        Text("Importing and checking… ${(importing.second * 100).toInt()}%", color = P.Muted, fontSize = 13.sp)
                    } else FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SlothButton("Import", primary = true) { vm.import(mc) }
                        SlothButton("Not now") { vm.dismiss(mc, deleteFiles = false) }
                    }
                }
            }
            mc.problem?.let { why ->
                Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("The Lobster couldn't fetch it", color = P.Text, fontSize = 14.sp)
                    Text(why, color = P.Muted, fontSize = 13.sp, lineHeight = 18.sp)
                    SlothButton("Dismiss") { vm.dismiss(mc) }
                }
            }
            mc.listing?.let { listing ->
                Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Files in ${listing.repo}: tap one to fill it in", color = P.Text, fontSize = 14.sp)
                    if (listing.files.isEmpty()) {
                        Text("No single-file .gguf models there. Models split into parts aren't fetched yet.", color = P.Faint, fontSize = 13.sp)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listing.files.forEach { f ->
                            SlothChip("${f.path.substringAfterLast('/')} · ${ModelLibrary.formatBytes(f.size)}") {
                                repo = listing.repo
                                if (f.vision) vision = f.path else file = f.path
                            }
                        }
                    }
                    SlothButton("Done with this list") { vm.dismiss(mc) }
                }
            }
            HorizontalDivider(color = P.Border)
        }
    }
}

/**
 * (2.62) The Lobster's notices that a model you brought has a newer file on Hugging Face: the
 * same file uploaded again, or a new one in its repository. Nothing has been downloaded; Fetch
 * it sends an ordinary model order (Wi-Fi, checked against the SHA-256 Hugging Face publishes).
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ModelUpdateCards() {
    val vm: ModelFetchViewModel = hiltViewModel()
    val s by vm.state.collectAsStateWithLifecycle()
    val notices = s.arrived.filter { it.update != null }
    if (notices.isEmpty()) return
    val sent = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(listOf<String>()) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        notices.forEach { mc ->
            val items = mc.update?.updates.orEmpty()
            // Everything in it was from repositories you muted: it goes.
            if (items.isEmpty()) {
                LaunchedEffect(mc.fileName) { vm.dismiss(mc) }
                return@forEach
            }
            SlothCard(borderColor = P.Accent.copy(alpha = 0.45f)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("From the Lobster · " + noticeDay(mc.catch.createdAt), style = SlothType.Small, color = P.Accent)
                    items.forEach { u ->
                        val key = "${u.repo}|${u.path}"
                        val name = u.path.substringAfterLast('/')
                        val model = u.repo.substringAfterLast('/').removeSuffix("-GGUF").removeSuffix("-gguf")
                        Text(
                            if (u.kind == "CHANGED") "$model has a newer file" else "The $model repository lists a new file",
                            style = SlothType.Heading, color = P.Text
                        )
                        Text(
                            if (u.kind == "CHANGED") "$name was replaced on Hugging Face (its SHA-256 changed). Yours still works."
                            else "$name is new since you brought ${u.yours.substringAfterLast('/').ifBlank { "your file" }}. The Lobster hasn't fetched it.",
                            style = SlothType.Body, color = P.Muted
                        )
                        Text("${ModelLibrary.formatBytes(u.size)} · ${u.repo} · on Wi-Fi, in slices", style = SlothType.Small, color = P.Faint)
                        // (2.64) Who changed it, when, and how they described it: look before you approve.
                        if (u.commit.isNotBlank()) {
                            Text(
                                buildString {
                                    append("Commit ${u.commit.take(7)}")
                                    if (u.by.isNotBlank()) append(" by ${u.by}")
                                    if (u.at.isNotBlank()) append(" on ${u.at}")
                                    if (u.title.isNotBlank()) append(": “${u.title}”")
                                },
                                style = SlothType.Small, color = P.Muted
                            )
                            Text("Fetch it brings exactly this commit.", style = SlothType.Small, color = P.Faint)
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (key in sent.value) Text("Sent to the Lobster", style = SlothType.Small, color = P.Accent, modifier = Modifier.padding(vertical = 12.dp))
                            else SlothButton("Fetch it", primary = true) {
                                vm.fetchUpdate(u)
                                sent.value = sent.value + key
                                if (items.size == 1) vm.dismiss(mc)
                            }
                            SlothButton("Stop telling me about this repository") { vm.mute(mc, u.repo) }
                        }
                    }
                    SlothButton("Not now") { vm.dismiss(mc) }
                    Text("Checked weekly. A fetch is checked against Hugging Face's SHA-256, as always.", style = SlothType.Small, color = P.Faint)
                }
            }
        }
    }
}

/** "Tue 24 Dec" for when a notice was sent (nothing for an undated one). */
private fun noticeDay(at: Long): String =
    if (at <= 0) "" else java.text.SimpleDateFormat("EEE d MMM", java.util.Locale.getDefault()).format(java.util.Date(at))

/** A repository or file path: monospaced, no capitals or autocorrect, one line. */
@Composable
private fun PathField(label: String, value: String, placeholder: String, hint: String? = null, onChange: (String) -> Unit) {
    SlothField(
        value, { onChange(it.replace("\n", "")) }, label, Modifier.padding(vertical = 4.dp),
        placeholder = placeholder, hint = hint, textStyle = SlothType.Data, max = 200,
        keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Next)
    )
}
