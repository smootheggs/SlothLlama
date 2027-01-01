package app.localmind.assistant.ui.chat.components

import app.localmind.assistant.ui.theme.SlothShapes
import androidx.compose.ui.semantics.Role
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.HeadsetMic
import androidx.compose.material.icons.outlined.LocalLibrary
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.localmind.assistant.domain.model.ChatMessage
import app.localmind.assistant.domain.persona.Persona
import app.localmind.assistant.ui.chat.HandsFreeState
import app.localmind.assistant.ui.chat.PendingAttachments
import app.localmind.assistant.ui.chat.VoiceInputState
import app.localmind.assistant.ui.theme.SlothPalette as P
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.automirrored.outlined.ShortText
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import app.localmind.assistant.domain.chat.ReplyLength
import app.localmind.assistant.domain.chat.SavedPrompt
import app.localmind.assistant.domain.chat.SlashPrompts
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.theme.SharedLook

/** Reading/typing column width on tablets; phones simply use the full width. */
val ChatColumnMaxWidth = 760.dp

/**
 * The composer: one rounded container holding the text field, the persona selector
 * and the send / stop button — the layout Claude and most modern chat apps use.
 */
@Composable
fun ChatInputBar(
    inputText: String,
    onInputTextChanged: (String) -> Unit,
    /** (2.51) Your own edits, with the keyboard's composing region (start until end), so a paste can be told from typing. */
    onInputEdited: (String, IntRange?) -> Unit = { text, _ -> onInputTextChanged(text) },
    onSendMessage: () -> Unit,
    onStopGeneration: () -> Unit,
    isGenerating: Boolean,
    editingMessage: ChatMessage?,
    onCancelEdit: () -> Unit,
    onSubmitEdit: () -> Unit,
    activePersona: Persona,
    personas: List<Persona>,
    onSelectPersona: (Persona) -> Unit,
    voiceState: VoiceInputState,
    voiceLevel: Float,
    onStartVoice: () -> Unit,
    onFinishVoice: () -> Unit,
    onCancelVoice: () -> Unit,
    quickActions: List<QuickAction> = emptyList(),
    onQuickAction: (QuickAction) -> Unit = {},
    handsFree: HandsFreeState = HandsFreeState.OFF,
    onStartHandsFree: () -> Unit = {},
    onStopHandsFree: () -> Unit = {},
    attachments: PendingAttachments = PendingAttachments(),
    onAttachPhoto: () -> Unit = {},
    onAttachDocument: () -> Unit = {},
    onRemovePhoto: () -> Unit = {},
    onRemoveDocument: () -> Unit = {},
    /** The library has something in it, so the "search my library" switch is shown. */
    hasLibrary: Boolean = false,
    libraryOn: Boolean = false,
    lookingUp: Boolean = false,
    onToggleLibrary: () -> Unit = {},
    /** What the offline tools would do with the text in the box: (tool, a few words). */
    toolPreview: List<Pair<String, String>> = emptyList(),
    /** (2.24) Your saved prompts, and the sheet to edit them. */
    prompts: List<SavedPrompt> = emptyList(),
    onManagePrompts: () -> Unit = {},
    /** (2.24) This chat's reply length. */
    replyLength: ReplyLength = ReplyLength.NORMAL,
    onReplyLength: (ReplyLength) -> Unit = {},
    /** (2.25) Ask the Lobster to look up what's in the box; null when the Lobster isn't set up. */
    onLookItUp: (() -> Unit)? = null,
    /** (2.40) A long paste in the box: make it outside text, or keep it as yours. */
    pasted: String? = null,
    onPasteAsOutside: () -> Unit = {},
    onKeepPaste: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) onStartVoice()
    }
    val startVoice = {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) onStartVoice()
        else micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }
    val handsFreePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) onStartHandsFree()
    }
    val startHandsFree = {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) onStartHandsFree()
        else handsFreePermission.launch(Manifest.permission.RECORD_AUDIO)
    }
    // A photo or document can go on its own (it gets a default question).
    val canSubmit = (inputText.isNotBlank() || !attachments.isEmpty) && !attachments.busy && !lookingUp
    val submit = {
        if (canSubmit) {
            if (editingMessage != null) onSubmitEdit() else onSendMessage()
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(P.Canvas)
            // Sit above the gesture bar, and above the keyboard when it's open.
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
            .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 12.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(Modifier.widthIn(max = ChatColumnMaxWidth).fillMaxWidth()) {
        // One-tap follow-ups, only when there's nothing else going on in the composer.
        val showQuick = quickActions.isNotEmpty() && inputText.isEmpty() && !isGenerating &&
            editingMessage == null && voiceState == VoiceInputState.IDLE && handsFree == HandsFreeState.OFF
        AnimatedVisibility(visible = showQuick) {
            QuickActionRow(quickActions, onQuickAction, Modifier.padding(bottom = 8.dp))
        }
        val box = RoundedCornerShape(SharedLook.WritingBoxCorner)
        Column(
            Modifier
                .fillMaxWidth()
                .clip(box)
                .background(P.Elevated)
                .border(1.dp, P.Border, box)
                // (2.26) The same insides as the Lobster's order box (SharedLook).
                .padding(
                    start = SharedLook.WritingPadStart, end = SharedLook.WritingPadEnd,
                    top = SharedLook.WritingPadTop, bottom = SharedLook.WritingPadBottom
                )
        ) {
            AnimatedVisibility(visible = editingMessage != null) {
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Editing your message",
                        color = P.Accent, style = SlothType.Small.copy(fontWeight = FontWeight.Medium),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onCancelEdit, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Cancel edit", tint = P.Muted, modifier = Modifier.size(16.dp))
                    }
                }
            }

            if (handsFree != HandsFreeState.OFF) {
                HandsFreeBar(handsFree, voiceLevel, onStopHandsFree)
            } else if (voiceState != VoiceInputState.IDLE) {
                VoiceBar(voiceState, voiceLevel, onFinishVoice, onCancelVoice)
            } else {
                // (2.24) Typing "/" lists your saved prompts; a tap puts the name in the box.
                val suggestions = SlashPrompts.suggestions(inputText, prompts)
                if (suggestions.isNotEmpty()) {
                    PromptSuggestions(suggestions, onPick = { p -> onInputTextChanged("/${p.name} ") }, onManage = onManagePrompts)
                }
                if (!attachments.isEmpty || attachments.busy) {
                    PendingAttachmentRow(attachments, onRemovePhoto, onRemoveDocument)
                }
                // (2.40) Only while no other document waits: a message carries one.
                if (pasted != null && attachments.document == null && !attachments.busy) {
                    PasteOffer(onPasteAsOutside, onKeepPaste)
                }
                // (2.24) What a "/name" at the start will send in its place.
                SlashPrompts.leading(inputText, prompts)?.let { p ->
                    Text(
                        "↳ ${p.text}", color = P.Faint, style = SlothType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
                if (toolPreview.isNotEmpty() && inputText.isNotBlank()) {
                    toolPreview.forEach { (tool, text) ->
                        Row(Modifier.padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(toolIcon(tool), contentDescription = null, tint = P.Faint, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(text, color = P.Faint, style = SlothType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                if (lookingUp) {
                    Row(Modifier.padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(12.dp), color = P.Accent, strokeWidth = 1.5.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Looking through what you keep…", color = P.Accent, style = SlothType.Small)
                    }
                }
                val placeholder = when {
                    editingMessage != null -> "Edit your message"
                    activePersona.speech == null -> "Ask anything, or / for your prompts"
                    else -> "Message ${activePersona.name}"
                }
                // (2.51) Kept as a TextFieldValue so the keyboard's composing region is known; when
                // the app sets the box itself (a prompt, after sending) the field follows it, with
                // the cursor at the end.
                var field by remember { mutableStateOf(TextFieldValue(inputText, TextRange(inputText.length))) }
                val shown = if (field.text == inputText) field else TextFieldValue(inputText, TextRange(inputText.length))
                LaunchedEffect(inputText) { if (field.text != inputText) field = TextFieldValue(inputText, TextRange(inputText.length)) }
                BasicTextField(
                    value = shown,
                    onValueChange = { v ->
                        field = v
                        if (v.text != inputText) onInputEdited(v.text, v.composition?.let { it.min until it.max })
                    },
                    textStyle = SlothType.Writing.copy(color = P.Text),
                    cursorBrush = SolidColor(P.Accent),
                    maxLines = 8,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 8.dp)
                        .heightIn(min = 24.dp)
                        .semantics { contentDescription = placeholder },
                    decorationBox = { inner ->
                        Box {
                            if (inputText.isEmpty()) {
                                Text(placeholder, color = P.Faint, style = SlothType.Writing, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            inner()
                        }
                    }
                )

                Spacer(Modifier.size(SharedLook.WritingGap))

                // (2.26) One row across the whole box: + for everything else, the persona and what's
                // switched on on the left; the mic, then Send, at the right. Send is always in the
                // corner, grey until there's something to send, Stop while a reply comes, so the
                // way to send never moves or disappears (2.24 swapped it for the mic and let the
                // row stop short of the edge).
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    PlusMenu(
                        enabled = !isGenerating && !attachments.busy,
                        onPhoto = onAttachPhoto,
                        onDocument = onAttachDocument,
                        hasLibrary = hasLibrary,
                        libraryOn = libraryOn,
                        onToggleLibrary = onToggleLibrary,
                        canTalk = editingMessage == null,
                        onTalk = startHandsFree,
                        onPrompts = onManagePrompts,
                        onLookItUp = onLookItUp,
                        replyLength = replyLength,
                        onReplyLength = onReplyLength
                    )
                    // The middle takes what's left, so the mic and Send keep their corner however
                    // long the persona's name; the name shortens before they move.
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        PersonaChip(
                            active = activePersona,
                            personas = personas,
                            enabled = !isGenerating && editingMessage == null,
                            onSelect = onSelectPersona,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (libraryOn || replyLength != ReplyLength.NORMAL) {
                            Row(
                                Modifier.weight(1f, fill = false).horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (libraryOn) OnChip("Library", "Stop searching my library", onToggleLibrary)
                                if (replyLength != ReplyLength.NORMAL) OnChip(replyLength.label, "Back to normal-length replies") { onReplyLength(ReplyLength.NORMAL) }
                            }
                        }
                    }
                    if (!isGenerating && editingMessage == null) MicAction(onSpeak = startVoice, onTalk = startHandsFree)
                    if (isGenerating) {
                        RoundAction(
                            onClick = onStopGeneration,
                            filled = true,
                            contentDescription = "Stop generating"
                        ) { tint -> Icon(Icons.Default.Stop, null, tint = tint, modifier = Modifier.size(20.dp)) }
                    } else {
                        RoundAction(
                            onClick = submit,
                            filled = canSubmit,
                            enabled = canSubmit,
                            contentDescription = if (editingMessage != null) "Send the edited message" else "Send"
                        ) { tint -> Icon(Icons.Default.ArrowUpward, null, tint = tint, modifier = Modifier.size(20.dp)) }
                    }
                }
            }
        }
        }
    }
}

/** (2.24) A saved prompt to pick while typing "/", and the way to your list. */
@Composable
private fun PromptSuggestions(list: List<SavedPrompt>, onPick: (SavedPrompt) -> Unit, onManage: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(end = 8.dp, bottom = 8.dp).clip(SlothShapes.Card).background(P.Card)
            .border(1.dp, P.Border, SlothShapes.Card)
    ) {
        list.forEachIndexed { i, p ->
            if (i > 0) HorizontalDivider(color = P.Border)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable(role = Role.Button) { onPick(p) }.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("/${p.name}", color = if (i == 0) P.Accent else P.Text, style = SlothType.Body.copy(fontWeight = FontWeight.Medium))
                Text(p.hint.ifBlank { p.text }, color = P.Muted, style = SlothType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            }
        }
        HorizontalDivider(color = P.Border)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable(role = Role.Button, onClick = onManage).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) { Text("Edit your prompts", color = P.Accent, style = SlothType.Small) }
    }
}

/** (2.24) Something switched on for this chat, shown so it isn't forgotten; a tap switches it off. */
@Composable
private fun OnChip(text: String, spoken: String, onClick: () -> Unit) {
    Row(
        Modifier.heightIn(min = 44.dp).clip(SlothShapes.Round).clickable(role = Role.Button, onClickLabel = spoken, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            Modifier.clip(SlothShapes.Round).background(P.AccentSoft).border(1.dp, P.Accent, SlothShapes.Round).padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("$text ×", color = P.Accent, style = SlothType.Label, maxLines = 1)
        }
    }
}

/**
 * (2.24) The mic: a tap dictates into the box, holding it starts a hands-free conversation (also
 * under +). (2.26) A quiet icon beside Send, not a second round button: Send is the one to find.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MicAction(onSpeak: () -> Unit, onTalk: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .combinedClickable(
                role = Role.Button,
                onClickLabel = "Speak",
                onLongClickLabel = "Talk hands-free",
                onClick = onSpeak,
                onLongClick = onTalk
            )
            .semantics { contentDescription = "Speak. Hold for a hands-free conversation" },
        contentAlignment = Alignment.Center
    ) { Icon(Icons.Outlined.Mic, contentDescription = null, tint = P.Muted, modifier = Modifier.size(22.dp)) }
}

/**
 * (2.24) "+": what used to crowd the row. Attach a photo (for models with a vision file) or a
 * document, search your library with each message, talk hands-free, your saved prompts, (2.25)
 * ask the Lobster to look it up, and this chat's reply length.
 */
@Composable
private fun PlusMenu(
    enabled: Boolean,
    onPhoto: () -> Unit,
    onDocument: () -> Unit,
    hasLibrary: Boolean,
    libraryOn: Boolean,
    onToggleLibrary: () -> Unit,
    canTalk: Boolean,
    onTalk: () -> Unit,
    onPrompts: () -> Unit,
    onLookItUp: (() -> Unit)?,
    replyLength: ReplyLength,
    onReplyLength: (ReplyLength) -> Unit
) {
    var menuShown by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { menuShown = true }, enabled = enabled) {
            Icon(Icons.Outlined.Add, contentDescription = "More: attach, library, talk, prompts, length", tint = if (enabled) P.Muted else P.Faint)
        }
        DropdownMenu(expanded = menuShown, onDismissRequest = { menuShown = false }, modifier = Modifier.background(P.Elevated)) {
            PlusItem(Icons.Outlined.PhotoLibrary, "Photo") { menuShown = false; onPhoto() }
            PlusItem(Icons.Outlined.Description, "Document", "PDF, EPUB, HTML or text") { menuShown = false; onDocument() }
            if (hasLibrary) {
                PlusItem(
                    Icons.Outlined.LocalLibrary, "Search my library", if (libraryOn) "On: each message looks in it" else "Off",
                    checked = libraryOn
                ) { menuShown = false; onToggleLibrary() }
            }
            if (canTalk) PlusItem(Icons.Outlined.HeadsetMic, "Talk", "A hands-free conversation (or hold the mic)") { menuShown = false; onTalk() }
            PlusItem(Icons.AutoMirrored.Outlined.ShortText, "Your prompts", "Type / in the box to use one") { menuShown = false; onPrompts() }
            if (onLookItUp != null) {
                PlusItem(Icons.Outlined.TravelExplore, "Look it up online", "The Lobster searches; the answer comes back here") { menuShown = false; onLookItUp() }
            }
            HorizontalDivider(color = P.Border)
            Text("Reply length", color = P.Faint, style = SlothType.Label, modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 2.dp))
            ReplyLength.entries.forEach { l ->
                PlusItem(null, l.label, checked = l == replyLength) { menuShown = false; onReplyLength(l) }
            }
        }
    }
}

@Composable
private fun PlusItem(icon: ImageVector?, text: String, detail: String? = null, checked: Boolean = false, onClick: () -> Unit) {
    DropdownMenuItem(
        text = {
            Column {
                Text(text, color = P.Text, style = SlothType.Body)
                if (detail != null) Text(detail, color = P.Faint, style = SlothType.Small)
            }
        },
        leadingIcon = icon?.let { { Icon(it, contentDescription = null, tint = P.Muted) } },
        trailingIcon = if (checked) ({ Icon(Icons.Default.Check, contentDescription = "On", tint = P.Accent) }) else null,
        onClick = onClick
    )
}

/** Hands-free conversation in progress: what it's doing, and a way out. */
@Composable
private fun HandsFreeBar(state: HandsFreeState, level: Float, onStop: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
            if (state == HandsFreeState.LISTENING) {
                Box(
                    Modifier
                        .size((10 + 18 * level).dp)
                        .clip(CircleShape)
                        .background(P.Danger.copy(alpha = 0.25f + 0.5f * level))
                )
                Box(Modifier.size(10.dp).clip(CircleShape).background(P.Danger))
            } else {
                CircularProgressIndicator(color = P.Accent, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                when (state) {
                    HandsFreeState.LISTENING -> "Listening… just talk"
                    HandsFreeState.TRANSCRIBING -> "Got it…"
                    HandsFreeState.THINKING -> "Thinking…"
                    HandsFreeState.SPEAKING -> "Speaking…"
                    HandsFreeState.OFF -> ""
                },
                color = P.Text, style = SlothType.Body
            )
            Text("Hands-free · pause to send", color = P.Faint, style = SlothType.Small)
        }
        RoundAction(onClick = onStop, filled = true, contentDescription = "Stop hands-free") { tint ->
            Icon(Icons.Default.Stop, null, tint = tint, modifier = Modifier.size(18.dp))
        }
    }
}

/** Shown in place of the text field while listening or transcribing. */
@Composable
private fun VoiceBar(state: VoiceInputState, level: Float, onFinish: () -> Unit, onCancel: () -> Unit) {
    val listening = state == VoiceInputState.LISTENING
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        if (listening) {
            // A dot that swells with the voice: simple feedback that the mic is hearing you.
            Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .size((10 + 18 * level).dp)
                        .clip(CircleShape)
                        .background(P.Danger.copy(alpha = 0.25f + 0.5f * level))
                )
                Box(Modifier.size(10.dp).clip(CircleShape).background(P.Danger))
            }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text("Listening…", color = P.Text, style = SlothType.Body)
                Text("Tap ✓ when you're done", color = P.Faint, style = SlothType.Small)
            }
            IconButton(onClick = onCancel) {
                Icon(Icons.Default.Close, contentDescription = "Discard recording", tint = P.Muted)
            }
            RoundAction(onClick = onFinish, filled = true, contentDescription = "Done speaking") { tint ->
                Icon(Icons.Default.Check, null, tint = tint, modifier = Modifier.size(18.dp))
            }
        } else {
            CircularProgressIndicator(color = P.Accent, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Text("Turning speech into text…", color = P.Muted, style = SlothType.Body, modifier = Modifier.weight(1f))
            IconButton(onClick = onCancel) {
                Icon(Icons.Default.Close, contentDescription = "Cancel", tint = P.Muted)
            }
        }
    }
}

@Composable
private fun RoundAction(
    onClick: () -> Unit,
    filled: Boolean,
    contentDescription: String,
    enabled: Boolean = true,
    icon: @Composable (Color) -> Unit
) {
    Box(
        Modifier
            // (2.24) 44 points, the size of a thumb, now that it stands alone.
            .size(44.dp)
            .clip(CircleShape)
            // (2.3) Send and Stop in white on OLED black (black on White), as in SlothLobster.
            .background(if (filled) P.Inverse else P.Border)
            .clickable(role = Role.Button, enabled = enabled, onClick = onClick)
            // (3.0.2) Its name, as a screen reader says it: the icon has none.
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        icon(if (filled) P.OnInverse else P.Faint)
    }
}

@Composable
private fun PersonaChip(
    active: Persona,
    personas: List<Persona>,
    enabled: Boolean,
    onSelect: (Persona) -> Unit,
    modifier: Modifier = Modifier
) {
    var menuOpen by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(
            Modifier
                .heightIn(min = 44.dp)
                .clip(SlothShapes.Field)
                .clickable(role = Role.Button, enabled = enabled) { menuOpen = true }
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(active.badge, color = P.Accent, style = SlothType.Body)
            Spacer(Modifier.width(6.dp))
            // (2.26) The name gives way first, so the arrow stays and nothing pushes Send off the row.
            Text(
                active.name, color = P.Muted, style = SlothType.Small.copy(fontWeight = FontWeight.Medium),
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false).widthIn(max = 220.dp)
            )
            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Choose persona", tint = P.Faint, modifier = Modifier.size(18.dp))
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            personas.forEach { persona ->
                DropdownMenuItem(
                    text = {
                        Column(Modifier.padding(vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                "${persona.badge}  ${persona.name}",
                                color = if (persona.id == active.id) P.Accent else P.Text,
                                style = SlothType.Body.copy(fontWeight = FontWeight.Medium)
                            )
                            if (persona.tagline.isNotBlank()) {
                                Text(persona.tagline, color = P.Muted, style = SlothType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    },
                    onClick = {
                        menuOpen = false
                        onSelect(persona)
                    }
                )
            }
        }
    }
}

/**
 * (2.40) After a long paste: "Treat as outside text" makes it a document of its own, so the model
 * reads it as reference and can't be steered by it into remembering or looking things up;
 * "It's mine" leaves it as your words.
 */
@Composable
private fun PasteOffer(onOutside: () -> Unit, onMine: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "Pasted text", color = P.Muted, style = SlothType.Small,
            modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        Text(
            "Treat as outside text", color = P.Accent, style = SlothType.Small,
            modifier = Modifier.clip(SlothShapes.Row).clickable(role = Role.Button, onClick = onOutside).padding(horizontal = 10.dp, vertical = 12.dp)
        )
        Text(
            "It's mine", color = P.Muted, style = SlothType.Small,
            modifier = Modifier.clip(SlothShapes.Row).clickable(role = Role.Button, onClick = onMine).padding(horizontal = 10.dp, vertical = 12.dp)
        )
    }
}
