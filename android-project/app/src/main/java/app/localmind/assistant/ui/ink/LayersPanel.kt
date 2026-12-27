package app.localmind.assistant.ui.ink

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.localmind.assistant.domain.ink.InkLayer
import app.localmind.assistant.domain.ink.InkRules
import app.localmind.assistant.ui.common.SectionLabel
import app.localmind.assistant.ui.common.SlothButton
import app.localmind.assistant.ui.common.SlothField
import app.localmind.assistant.ui.theme.SlothShapes
import app.localmind.assistant.ui.theme.SlothType
import kotlin.math.roundToInt
import app.localmind.assistant.ui.theme.SlothPalette as P

/**
 * (2.72) A page's layers, top first as they're stacked: tap one to draw on it, the eye shows or
 * hides it, the lock keeps it from the eraser and Select. [compact] (the tablet's strip) keeps to
 * the list, with each layer's actions behind a long press; otherwise the chosen layer shows its
 * opacity and actions under it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LayerList(ui: NotepadUi, vm: NotepadViewModel, compact: Boolean, onActions: (String) -> Unit) {
    val page = ui.current ?: return
    val active = ui.activeLayer
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        page.layers.asReversed().forEach { layer ->
            val on = layer.id == active
            Column(
                Modifier.fillMaxWidth().clip(SlothShapes.Row).background(if (on) P.AccentSoft else P.Card)
                    .border(if (on) 1.5.dp else 1.dp, if (on) P.Accent else P.Border, SlothShapes.Row)
                    .combinedClickable(role = Role.Button, onClick = { vm.pickLayer(layer.id) }, onLongClick = { onActions(layer.id) })
                    .semantics { selected = on; contentDescription = "Layer ${layer.name}" + if (on) ", drawing here" else "" }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(layer.name, color = if (layer.visible) P.Text else P.Faint, style = SlothType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val note = listOfNotNull(
                            if (layer.photo != null) "photo" else null,
                            if (on) "drawing here" else null,
                            if (layer.opacity < 1f) "${(layer.opacity * 100).roundToInt()}%" else null
                        ).joinToString(" · ")
                        if (note.isNotEmpty()) Text(note, color = P.Muted, style = SlothType.Label)
                    }
                    IconButton(onClick = { vm.toggleVisible(layer.id) }) {
                        Icon(
                            if (layer.visible) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                            contentDescription = if (layer.visible) "Hide ${layer.name}" else "Show ${layer.name}",
                            tint = if (layer.visible) P.Muted else P.Faint
                        )
                    }
                    IconButton(onClick = { vm.toggleLocked(layer.id) }) {
                        Icon(
                            if (layer.locked) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                            contentDescription = if (layer.locked) "Unlock ${layer.name}" else "Lock ${layer.name}",
                            tint = if (layer.locked) P.Warning else P.Faint
                        )
                    }
                }
                if (on && !compact) LayerControls(page.layers, layer, vm)
            }
        }
        // (2.76) A picture to trace over: the system's photo picker (no permission), one picture.
        val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(vm::addPhoto) }
        if (page.layers.size < InkRules.MAX_LAYERS) {
            SlothButton("+ Layer", modifier = Modifier.fillMaxWidth()) { vm.addLayer() }
            SlothButton(
                if (ui.addingPhoto) "Adding the photo…" else "+ Photo", modifier = Modifier.fillMaxWidth(), enabled = !ui.addingPhoto
            ) { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
        } else Text("${InkRules.MAX_LAYERS} layers: the most a page holds.", color = P.Faint, style = SlothType.Small)
        if (compact) Text("Long-press a layer for its opacity and actions.", color = P.Faint, style = SlothType.Label)
    }
}

/** The chosen layer's opacity and actions: rename, duplicate, merge down, move, delete. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LayerControls(layers: List<InkLayer>, layer: InkLayer, vm: NotepadViewModel) {
    var renaming by rememberSaveable(layer.id) { mutableStateOf(false) }
    var deleting by rememberSaveable(layer.id) { mutableStateOf(false) }
    val index = layers.indexOfFirst { it.id == layer.id }
    Column(Modifier.padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Opacity", color = P.Muted, style = SlothType.Small)
            Slider(
                value = layer.opacity,
                onValueChange = { vm.setOpacity(layer.id, it, done = false) },
                onValueChangeFinished = { vm.setOpacity(layer.id, vm.ui.value.current?.layers?.firstOrNull { it.id == layer.id }?.opacity ?: layer.opacity, done = true) },
                colors = SliderDefaults.colors(thumbColor = P.Accent, activeTrackColor = P.Accent),
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp).semantics { contentDescription = "Opacity of ${layer.name}" }
            )
            Text("${(layer.opacity * 100).roundToInt()}%", color = P.Text, style = SlothType.Small)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SlothButton("Rename") { renaming = true }
            if (layers.size < InkRules.MAX_LAYERS) SlothButton("Duplicate") { vm.duplicateLayer(layer.id) }
            // (2.76) A photo layer can't be merged: its picture would be lost.
            if (index > 0 && layer.photo == null) SlothButton("Merge down") { vm.mergeDown(layer.id) }
            if (index < layers.lastIndex) SlothButton("Up") { vm.moveLayer(layer.id, 1) }
            if (index > 0) SlothButton("Down") { vm.moveLayer(layer.id, -1) }
            SlothButton(if (layers.size == 1) "Clear" else "Delete") { deleting = true }
        }
    }
    if (renaming) RenameDialog(layer.name, onDone = { name -> renaming = false; name?.let { vm.renameLayer(layer.id, it) } })
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            containerColor = P.Elevated,
            title = { Text(if (layers.size == 1) "Clear “${layer.name}”?" else "Delete “${layer.name}”?", color = P.Text, style = SlothType.Heading) },
            text = { Text("Its drawing goes too. Undo brings it back.", color = P.Muted, style = SlothType.Body) },
            confirmButton = { TextButton(onClick = { deleting = false; vm.deleteLayer(layer.id) }) { Text(if (layers.size == 1) "Clear" else "Delete", color = P.Danger) } },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text("Keep", color = P.Muted) } }
        )
    }
}

@Composable
private fun RenameDialog(current: String, onDone: (String?) -> Unit) {
    var name by rememberSaveable { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = { onDone(null) },
        containerColor = P.Elevated,
        title = { Text("Rename the layer", color = P.Text, style = SlothType.Heading) },
        text = { SlothField(value = name, onChange = { name = it }, label = "Name", max = InkRules.MAX_LAYER_NAME) },
        confirmButton = { TextButton(onClick = { onDone(name) }, enabled = name.isNotBlank()) { Text("Rename", color = P.Accent) } },
        dismissButton = { TextButton(onClick = { onDone(null) }) { Text("Cancel", color = P.Muted) } }
    )
}

/** (2.72) The layers as a sheet: upright on a phone (from the page bar), and a layer's actions on the tablet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LayersSheet(ui: NotepadUi, vm: NotepadViewModel, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = P.Card) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Layers", color = P.Text, style = SlothType.Title, modifier = Modifier.semantics { heading() })
            Text("Page ${ui.page + 1}. Top of the list is drawn on top. Hidden layers aren't drawn, saved pictures included; locked ones are kept from the eraser and Select.", color = P.Muted, style = SlothType.Small)
            SectionLabel("This page")
            LayerList(ui, vm, compact = false, onActions = vm::pickLayer)
        }
    }
}

/** The layer chosen to draw on, when it can't take ink (hidden or locked). */
internal fun blockedLayer(ui: NotepadUi): InkLayer? =
    ui.current?.layers?.firstOrNull { it.id == ui.activeLayer }?.takeIf { !it.visible || it.locked }

/** What the tablet's right-hand strip shows. */
internal enum class StripTab(val label: String) { PAGES("Pages"), LAYERS("Layers") }
