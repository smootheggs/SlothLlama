package app.localmind.assistant.ui.chat.components

import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import app.localmind.assistant.domain.chat.pointsAtAttached
import app.localmind.assistant.ui.theme.SlothShapes
import androidx.compose.ui.semantics.Role
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarOutline
import app.localmind.assistant.domain.trading.IdeaCard
import app.localmind.assistant.domain.desk.RuleCard
import androidx.compose.material.icons.outlined.ShowChart
import app.localmind.assistant.domain.books.GistCard
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.localmind.assistant.domain.model.ChatMessage
import app.localmind.assistant.domain.model.MessageRole
import app.localmind.assistant.domain.model.MessageStatus
import app.localmind.assistant.domain.attachments.Attachments
import app.localmind.assistant.domain.attachments.LibraryPassage
import app.localmind.assistant.domain.library.CitedLines
import app.localmind.assistant.ui.common.AppMessages
import app.localmind.assistant.ui.speech.LocalSpeakAction
import app.localmind.assistant.ui.study.LocalSaveWordAction
import app.localmind.assistant.domain.model.MessageNotes
import app.localmind.assistant.domain.model.hasNote
import app.localmind.assistant.domain.calc.Checks
import app.localmind.assistant.domain.calc.PlainMaths
import app.localmind.assistant.ui.theme.SlothPalette as P
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material3.IconButton
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import app.localmind.assistant.ui.theme.SlothType

@Composable
fun MessageBubble(
    message: ChatMessage,
    isLatestAssistantMessage: Boolean,
    onEditUserMessage: (ChatMessage) -> Unit,
    onRegenerate: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    /** (2.62) The library passages the question carried: the reply's [1], [2]… are checked against them. */
    cited: List<LibraryPassage> = emptyList()
) {
    when (message.role) {
        MessageRole.USER -> UserMessageBubble(message, onEdit = { onEditUserMessage(message) }, modifier = modifier)
        MessageRole.ASSISTANT -> AssistantMessageBubble(
            message = message,
            isLatest = isLatestAssistantMessage,
            onRegenerate = onRegenerate,
            onRetry = onRetry,
            modifier = modifier,
            cited = cited
        )
        MessageRole.SYSTEM -> SystemDirectiveNotice(message, modifier)
        MessageRole.TOOL -> ToolInvocationNotice(message, modifier)
    }
}

/** Your message: a soft rounded bubble on the right, edit action beneath. */
@Composable
fun UserMessageBubble(message: ChatMessage, onEdit: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp),
        horizontalAlignment = Alignment.End
    ) {
        // Photos and documents ride inside the text; show them as a picture and a chip.
        val parsed = remember(message.content) { Attachments.parse(message.content) }
        // (2.87) A card's own prompt ("From this card only: …") folds to one small card named after
        // it: the words are the app's, so they needn't fill the chat. A tap shows them.
        val card = parsed.documents.singleOrNull()?.takeIf { parsed.photos.isEmpty() && pointsAtAttached(parsed.text) }
        var unfolded by rememberSaveable(message.id) { mutableStateOf(false) }
        if (card != null && !unfolded) {
            CardPrompt(card, parsed.text) { unfolded = true }
            ActionIcon(Icons.Outlined.Edit, "Edit message", Modifier.padding(top = 2.dp), onClick = onEdit)
            return@Column
        }
        parsed.photos.forEach { name ->
            PhotoThumbnail(name, maxSide = 240.dp, modifier = Modifier.padding(bottom = 6.dp))
        }
        parsed.documents.forEach { doc ->
            DocumentChip(doc, modifier = Modifier.padding(bottom = 6.dp))
        }
        if (parsed.library.isNotEmpty()) {
            LibraryChip(parsed.library, modifier = Modifier.padding(bottom = 6.dp))
        }
        if (parsed.tools.isNotEmpty()) {
            ToolChips(parsed.tools, modifier = Modifier.padding(bottom = 6.dp))
        }
        if (parsed.text.isNotBlank()) {
            SelectionContainer {
                Text(
                    text = parsed.text,
                    color = P.Text,
                    fontSize = 16.sp,
                    lineHeight = 24.sp,
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(P.Elevated)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }
        ActionIcon(Icons.Outlined.Edit, "Edit message", Modifier.padding(top = 2.dp), onClick = onEdit)
    }
}

/** The assistant's reply: plain text across the reading column, quiet actions underneath. */
@Composable
fun AssistantMessageBubble(
    message: ChatMessage,
    isLatest: Boolean,
    onRegenerate: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    cited: List<LibraryPassage> = emptyList()
) {
    val context = LocalContext.current
    val speak = LocalSpeakAction.current
    val saveWord = LocalSaveWordAction.current
    val practise = LocalChatActions.current.onPractise
    val saveIdea = LocalChatActions.current.onSaveIdea
    val hasIdea = remember(message.content, saveIdea != null) { saveIdea != null && IdeaCard.has(message.content) }
    val saveRule = LocalChatActions.current.onSaveRule
    val hasRule = remember(message.content, saveRule != null) { saveRule != null && RuleCard.has(message.content) }
    val saveGist = LocalChatActions.current.onSaveGist
    val hasGist = remember(message.content, saveGist != null) { saveGist != null && GistCard.has(message.content) }
    val keepOnDesk = LocalChatActions.current.onKeepOnDesk
    val onProposal = LocalChatActions.current.onProposal
    // (1.65) What the model looked up while answering, and saves it offered, ride in the text.
    val parsed = remember(message.content) { Attachments.parse(message.content) }
    val replyText = if (parsed.tools.isEmpty() && parsed.proposals.isEmpty()) message.content else parsed.text
    // (2.62) A finished reply citing the library, held to its passages line by line.
    val checked = remember(replyText, cited, message.status) {
        if (cited.isEmpty() || message.status != MessageStatus.COMPLETE) emptyList() else CitedLines.check(replyText, cited.map { it.text })
    }
    val markedLines = remember(checked) { checked.filter { it.holds == false }.map { it.text } }

    Column(modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp)) {
        when (message.status) {
            MessageStatus.PENDING -> ThinkingIndicator("Thinking")

            MessageStatus.FAILED -> Column(
                Modifier
                    .fillMaxWidth()
                    .clip(SlothShapes.Card)
                    .background(P.DangerSoft)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    message.content.ifBlank { "Something went wrong while generating." },
                    color = P.Danger, fontSize = 14.sp, lineHeight = 20.sp
                )
                message.errorCode?.let { Text(it, color = P.Muted, fontSize = 11.sp) }
                Text(
                    "Try again",
                    color = P.Danger, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(SlothShapes.Row).clickable(role = Role.Button, onClick = onRetry).padding(vertical = 4.dp)
                )
            }

            else -> {
                if (parsed.tools.isNotEmpty()) LookedUp(parsed.tools)
                if (replyText.isBlank() && message.status == MessageStatus.STREAMING) {
                    ThinkingIndicator(if (parsed.tools.isEmpty()) "Thinking" else "Looking things up")
                } else {
                    SelectionContainer {
                        // (1.60) LaTeX in a reply shown as plain maths: $\sin(x)$ → sin(x).
                        MarkdownContent(content = remember(replyText) { PlainMaths.text(replyText) }, marked = markedLines)
                    }
                    CitedNote(checked, cited, message.id)
                }
                parsed.proposals.forEach { p ->
                    Suggestion(p, enabled = message.status == MessageStatus.COMPLETE && onProposal != null) { save ->
                        onProposal?.invoke(message.id, p.id, save)
                    }
                }
                if (message.status == MessageStatus.CANCELLED) {
                    Text("Stopped", color = P.Faint, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }

        val finished = message.status == MessageStatus.COMPLETE || message.status == MessageStatus.CANCELLED
        if (finished && replyText.isNotBlank()) {
            val chat = LocalChatActions.current
            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                // (2.25) ‹ 2 / 3 ›: the versions Try again made of the latest reply.
                val versions = chat.versions?.takeIf { isLatest && it.first == message.id }?.second
                val step = chat.onShowVersion
                if (versions != null && step != null) VersionSwitcher(versions, step)
                ActionIcon(Icons.Outlined.ContentCopy, "Copy") {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Response", replyText))
                    AppMessages.show("Copied")
                }
                if (speak != null) {
                    ActionIcon(Icons.AutoMirrored.Filled.VolumeUp, "Read aloud") { speak(replyText) }
                }
                if (saveWord != null) {
                    ActionIcon(Icons.Outlined.StarOutline, "Save words to flashcards") { saveWord(replyText) }
                }
                if (practise != null) {
                    ActionIcon(Icons.Outlined.RecordVoiceOver, "Practise saying it") { practise(replyText) }
                }
                if (saveIdea != null && hasIdea) {
                    ActionIcon(Icons.Outlined.BookmarkAdd, "Save the idea to SlothDesk") { saveIdea(message.content) }
                }
                if (saveRule != null && hasRule) {
                    ActionIcon(Icons.Outlined.ShowChart, "Take the rule to SlothDesk") { saveRule(message.content) }
                }
                if (saveGist != null && hasGist) {
                    ActionIcon(Icons.Outlined.LibraryAdd, "Save the gist to the book's card") { saveGist(message.content) }
                }
                if (keepOnDesk != null) {
                    ActionIcon(Icons.Outlined.Newspaper, "Keep on today's desk") { keepOnDesk(replyText) }
                }
                ActionIcon(Icons.Outlined.Share, "Share") {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        putExtra(Intent.EXTRA_TEXT, replyText)
                        type = "text/plain"
                    }
                    context.startActivity(Intent.createChooser(send, "Share response"))
                }
                if (isLatest) {
                    ActionIcon(Icons.Outlined.Refresh, "Try again (the answer you have is kept)", onClick = onRegenerate)
                }
                // (2.25) The question this answered, sent to the Lobster to look up with sources.
                chat.onLookItUp?.let { look ->
                    ActionIcon(Icons.Outlined.TravelExplore, "Look it up online with the Lobster") { look(message.id) }
                }
            }
            if (message.status == MessageStatus.COMPLETE) ReplyFooter(message, isLatest)
        }
    }
}

/** (2.25) ‹ 2 / 3 ›: step to the previous or next version of the latest reply. */
@Composable
private fun VersionSwitcher(v: app.localmind.assistant.domain.chat.Versions, onShow: (String) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { v.previous?.let(onShow) }, enabled = v.previous != null) {
            Icon(Icons.Outlined.ChevronLeft, contentDescription = "Previous version", tint = if (v.previous != null) P.Muted else P.Border)
        }
        Text(v.label, color = P.Muted, style = SlothType.Small, modifier = Modifier.semantics { contentDescription = "Version ${v.index + 1} of ${v.count}" })
        IconButton(onClick = { v.next?.let(onShow) }, enabled = v.next != null) {
            Icon(Icons.Outlined.ChevronRight, contentDescription = "Next version", tint = if (v.next != null) P.Muted else P.Border)
        }
    }
}

/** (3.0.2) Under a reply that speaks of your own things when nothing of them was read. */
@Composable
private fun Unlooked(onAsk: (() -> Unit)?) {
    Column(Modifier.padding(top = 6.dp)) {
        Text(
            "Nothing was looked up for this reply, so what it says about your own things, and any title it names, may be made up.",
            color = P.Warning, style = SlothType.Small
        )
        if (onAsk != null) Text(
            "Look it up with Ask my tablet", color = P.Accent, style = SlothType.Small, fontWeight = FontWeight.Medium,
            modifier = Modifier.clip(SlothShapes.Row).clickable(role = Role.Button, onClick = onAsk).heightIn(min = 48.dp).wrapContentHeight(Alignment.CenterVertically)
        )
    }
}

/** Continue (if cut off), a note when the chat outgrew the context, and a quiet speed / context line. */
@Composable
private fun ReplyFooter(message: ChatMessage, isLatest: Boolean) {
    val chat = LocalChatActions.current
    val onContinue = chat.onContinue
    if (isLatest && onContinue != null && message.hasNote(MessageNotes.LENGTH)) {
        Text(
            "Continue",
            color = P.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .padding(top = 6.dp)
                .clip(SlothShapes.Field)
                .border(1.dp, P.Accent, SlothShapes.Field)
                .clickable(role = Role.Button, onClick = onContinue)
                .padding(horizontal = 14.dp, vertical = 7.dp)
        )
    }
    // (2.33) Said once, on the first reply after the oldest messages were folded into a summary.
    val onShowFolded = chat.onShowFolded
    if (message.hasNote(MessageNotes.FOLDED)) {
        Text(
            androidx.compose.ui.text.buildAnnotatedString {
                append("The oldest messages are now kept as a short summary, so the chat can go on.")
                if (onShowFolded != null) {
                    append("  ")
                    withStyle(androidx.compose.ui.text.SpanStyle(color = P.Accent, fontWeight = FontWeight.Medium)) { append("See it") }
                }
            },
            color = P.Faint, style = app.localmind.assistant.ui.theme.SlothType.Small,
            modifier = Modifier.padding(top = 6.dp).then(
                if (onShowFolded != null) Modifier.clickable(role = Role.Button, onClickLabel = "See the summary", onClick = onShowFolded) else Modifier
            )
        )
    }
    if (message.hasNote(MessageNotes.TRIMMED)) {
        Text(
            "This chat has outgrown the model's memory: the earliest messages were left out of this reply. " +
                "Start a new chat for a fresh topic.",
            color = P.Faint, fontSize = 11.sp, lineHeight = 15.sp, modifier = Modifier.padding(top = 6.dp)
        )
    }
    // (3.0.2) The app knows whether anything was looked up; the model only says so.
    if (message.hasNote(MessageNotes.UNSOURCED)) Unlooked(chat.onAskTablet?.let { ask -> { ask(message.id) } })
    // (1.59) The sums written in the reply, checked by the number engine: the model never marks
    // its own arithmetic. (1.60) Worked out off the main thread, and remembered, so scrolling
    // through a long chat doesn't redo it.
    val sums by produceState<String?>(null, message.content) {
        value = withContext(Dispatchers.Default) { Checks.replyLineCached(message.content) }
    }
    val line = sums
    if (line != null) {
        Text(
            line,
            color = if (line.startsWith("⚠")) P.Warning else P.Faint,
            fontSize = 11.sp, lineHeight = 15.sp,
            modifier = Modifier.padding(top = 6.dp)
        )
    }
    val stats = buildList {
        app.localmind.assistant.domain.chat.ReplyTimes.label(message.id)?.let { add(it) }
        message.generationSpeedTps?.takeIf { it > 0f }?.let { add("%.1f tokens/s".format(it)) }
        if (message.promptTokens > 0) {
            add(
                if (chat.contextSize > 0) "%,d / %,d context".format(message.promptTokens, chat.contextSize)
                else "%,d tokens in context".format(message.promptTokens)
            )
        }
    }
    if (stats.isNotEmpty()) {
        Text(stats.joinToString(" · "), color = P.Faint, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp, start = 2.dp))
    }
}


@Composable
private fun ActionIcon(icon: ImageVector, description: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .size(36.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = description, tint = P.Faint, modifier = Modifier.size(18.dp))
    }
}

/** Three softly pulsing dots and a label, shown before the first token arrives. */
@Composable
private fun ThinkingIndicator(label: String) {
    val transition = rememberInfiniteTransition(label = "thinking")
    val pulse by transition.animateFloat(
        initialValue = 0.3f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "pulse"
    )
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 6.dp)) {
        repeat(3) { i ->
            Box(
                Modifier
                    .padding(end = 4.dp)
                    .size(6.dp)
                    .alpha((if (i == 1) 1.3f - pulse else pulse).coerceIn(0f, 1f))
                    .clip(CircleShape)
                    .background(P.Accent)
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(label, color = P.Muted, fontSize = 14.sp)
    }
}

@Composable
fun SystemDirectiveNotice(message: ChatMessage, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
        Text("System instruction applied", color = P.Faint, fontSize = 11.sp)
    }
}

@Composable
fun ToolInvocationNotice(message: ChatMessage, modifier: Modifier = Modifier) {
    Text(
        text = "Calculator: ${message.content}",
        color = P.Accent,
        fontSize = 13.sp,
        modifier = modifier
            .padding(vertical = 4.dp)
            .clip(SlothShapes.Row)
            .background(P.AccentSoft)
            .border(1.dp, Color.Transparent, SlothShapes.Row)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    )
}


/** (1.65) What the model looked up while it answered: a quiet checked line each. */
@Composable
private fun LookedUp(results: List<app.localmind.assistant.domain.attachments.ToolResult>) {
    Column(Modifier.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        results.forEach { r ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Check, contentDescription = null, tint = P.Accent, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(8.dp))
                Text(r.label, color = P.Muted, fontSize = 13.sp, maxLines = 2)
            }
        }
    }
}

/**
 * (1.65) Something the model offered to save: what exactly would be saved, Save it and Not now.
 * Nothing is saved until you tap; afterwards the card says what was decided. (2.28) Timers and
 * alarms say Set it; a question for the Lobster says Look it up and shows the whole question.
 */
@Composable
private fun Suggestion(p: app.localmind.assistant.domain.tools.Proposal, enabled: Boolean, onDecide: (Boolean) -> Unit) {
    val shape = SlothShapes.Card
    Column(
        Modifier
            .padding(top = 10.dp)
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, if (p.isOpen) P.Accent else P.Border, shape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        val (doIt, done, notDone) = app.localmind.assistant.domain.tools.ReplyTools.offerWords(p.kind)
        Text("Suggested", color = P.Muted, style = app.localmind.assistant.ui.theme.SlothType.Section)
        // (2.32) Made in a chat holding outside text: a page may have put it there.
        if (p.fields[app.localmind.assistant.domain.tools.ReplyTools.OUTSIDE_FIELD] == "1") Text(
            "Suggested in a chat with outside text (a page, file or shared article): check it before you tap.",
            color = P.Warning, style = app.localmind.assistant.ui.theme.SlothType.Small
        )
        Text(p.label, color = P.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        when (p.state) {
            app.localmind.assistant.domain.tools.Proposal.SAVED -> Text(done, color = P.Accent, fontSize = 13.sp)
            app.localmind.assistant.domain.tools.Proposal.DISMISSED -> Text(notDone, color = P.Faint, fontSize = 13.sp)
            else -> if (enabled) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    doIt, color = P.OnAccent, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.clip(SlothShapes.Card).background(P.Accent).clickable(role = Role.Button) { onDecide(true) }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                )
                Text(
                    "Not now", color = P.Text, fontSize = 14.sp,
                    modifier = Modifier.clip(SlothShapes.Card).border(1.dp, P.BorderStrong, SlothShapes.Card)
                        .clickable(role = Role.Button) { onDecide(false) }.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }
    }
}
