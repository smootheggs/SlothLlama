package app.localmind.assistant.ui.chat.components

import app.localmind.assistant.data.files.Sealed
import app.localmind.assistant.ui.theme.SlothType
import androidx.compose.foundation.layout.heightIn
import app.localmind.assistant.ui.theme.SlothShapes
import androidx.compose.ui.semantics.Role
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.Sailing
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.ImageNotSupported
import androidx.compose.material.icons.outlined.LocalLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.localmind.assistant.domain.attachments.DocumentText
import app.localmind.assistant.domain.attachments.LibraryPassage
import app.localmind.assistant.domain.attachments.ToolResult
import app.localmind.assistant.domain.tools.ToolNames
import androidx.compose.ui.graphics.vector.ImageVector
import app.localmind.assistant.ui.chat.PendingAttachments
import app.localmind.assistant.ui.theme.SlothPalette as P
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Finds a stored photo by name (provided by the chat screen). */
val LocalPhotoFile = compositionLocalOf<(String) -> File?> { { null } }

/** A stored photo, decoded small enough for [maxSide]. Shows a placeholder if it's gone. */
@Composable
fun PhotoThumbnail(name: String, maxSide: Dp, modifier: Modifier = Modifier) {
    val findFile = LocalPhotoFile.current
    val pixels = with(androidx.compose.ui.platform.LocalDensity.current) { maxSide.roundToPx() }
    val image by produceState<ImageBitmap?>(initialValue = null, name, pixels) {
        value = withContext(Dispatchers.IO) {
            val file = findFile(name) ?: return@withContext null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            Sealed.picture(file, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= pixels) sample *= 2
            Sealed.picture(file, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
        }
    }
    val shape = SlothShapes.Card
    val bitmap = image
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = "Photo",
            contentScale = ContentScale.Fit,
            modifier = modifier.sizeIn(maxWidth = maxSide, maxHeight = maxSide).clip(shape)
        )
    } else {
        Box(
            modifier.size(72.dp).clip(shape).background(P.Elevated).border(1.dp, P.Border, shape),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Outlined.ImageNotSupported, contentDescription = "Photo not available", tint = P.Faint)
        }
    }
}

/**
 * A document as a compact chip: name, size, and an optional remove button. (2.85) Outside text (a
 * page, a file, a catch: not [DocumentText.own]) carries the Lobster's coral, on its icon and a
 * faint edge, and says so, so a glance tells your own words from someone else's (the house rule).
 */
@Composable
fun DocumentChip(doc: DocumentText, onRemove: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    val shape = SlothShapes.Field
    val outside = !doc.own
    Row(
        modifier
            .widthIn(max = 360.dp)
            .clip(shape)
            .background(P.Elevated)
            .border(1.dp, if (outside) P.Lobster.copy(alpha = 0.45f) else P.Border, shape)
            .padding(start = 10.dp, end = if (onRemove != null) 4.dp else 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Outlined.Description, contentDescription = null, tint = if (outside) P.Lobster else P.Accent, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f, fill = false)) {
            Text(doc.name, color = P.Text, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val detail = buildList {
                if (doc.pages > 0) add("${doc.pages} page${if (doc.pages == 1) "" else "s"}")
                add("%,d characters".format(doc.text.length))
                if (doc.truncated) add("first part only")
                if (outside) add("outside text")
            }.joinToString(" · ")
            Text(detail, color = P.Faint, fontSize = 11.sp, maxLines = 1)
        }
        if (onRemove != null) {
            Spacer(Modifier.width(4.dp))
            RemoveButton("Remove ${doc.name}", onRemove)
        }
    }
}

/**
 * (2.87) A prompt that came with a card, folded: the card's name, the first of the words, and a tap
 * for all of it. Outside text keeps its coral icon and edge, as on [DocumentChip].
 */
@Composable
fun CardPrompt(doc: DocumentText, words: String, onUnfold: () -> Unit) {
    val outside = !doc.own
    Row(
        Modifier
            .widthIn(max = 360.dp)
            .heightIn(min = 48.dp)
            .clip(SlothShapes.Field)
            .background(P.Elevated)
            .border(1.dp, if (outside) P.Lobster.copy(alpha = 0.45f) else P.Border, SlothShapes.Field)
            .clickable(role = Role.Button, onClickLabel = "Show the whole message", onClick = onUnfold)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Outlined.Description, contentDescription = null, tint = if (outside) P.Lobster else P.Accent, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f, fill = false)) {
            Text(doc.name + if (outside) " · outside text" else "", color = P.Text, style = SlothType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(words.trim().lineSequence().firstOrNull().orEmpty(), color = P.Faint, style = SlothType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(6.dp))
        Icon(Icons.Outlined.ExpandMore, contentDescription = null, tint = P.Faint, modifier = Modifier.size(18.dp))
    }
}

/**
 * (1.99) Opens where a passage came from (a Wikipedia article, a library document), so you can
 * read what the llama read. Given by the app around the chat; null where nothing can open it.
 */
val LocalOpenSource = androidx.compose.runtime.staticCompositionLocalOf<((LibraryPassage) -> Unit)?> { null }

/** The library passages sent with a question: their titles, and the passages on a tap. */
@Composable
fun LibraryChip(passages: List<LibraryPassage>, modifier: Modifier = Modifier) {
    val openSource = LocalOpenSource.current
    var expanded by remember { mutableStateOf(false) }
    val shape = SlothShapes.Field
    Column(
        modifier
            .widthIn(max = 480.dp)
            .clip(shape)
            .background(P.Elevated)
            .border(1.dp, P.Border, shape)
            .clickable(role = Role.Button) { expanded = !expanded }
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.LocalLibrary, contentDescription = null, tint = P.Accent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f, fill = false)) {
                Text(
                    if (passages.any { it.ref.isNotEmpty() }) "Found on your tablet" else "From your library",
                    color = P.Text, fontSize = 13.sp, maxLines = 1
                )
                Text(
                    passages.map { it.title }.distinct().joinToString(" · "),
                    color = P.Faint, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(4.dp))
            Icon(
                if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = if (expanded) "Hide passages" else "Show passages",
                tint = P.Muted, modifier = Modifier.size(18.dp)
            )
        }
        if (expanded) {
            passages.forEachIndexed { i, p ->
                Column(Modifier.padding(top = 10.dp)) {
                    Text(
                        "[${i + 1}] ${p.title}" + (if (p.where.isNotBlank()) " — ${p.where}" else "") + (if (openSource != null) "  ›" else ""),
                        color = P.Accent, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = if (openSource != null) Modifier.clickable(role = Role.Button, onClickLabel = "Open ${p.title}") { openSource(p) } else Modifier
                    )
                    Text(
                        p.text, color = P.Muted, fontSize = 13.sp, lineHeight = 18.sp,
                        maxLines = 8, overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/** What the offline tools worked out or did for a message: one chip each. */
@Composable
fun ToolChips(results: List<ToolResult>, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        results.forEach { r ->
            Row(
                Modifier
                    .widthIn(max = 480.dp)
                    .clip(SlothShapes.Field)
                    .background(P.AccentSoft)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(toolIcon(r.tool), contentDescription = null, tint = P.Accent, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text(r.label, color = P.Accent, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

internal fun toolIcon(tool: String): ImageVector = when (tool) {
    ToolNames.CALCULATOR -> Icons.Outlined.Calculate
    ToolNames.UNITS -> Icons.Outlined.Straighten
    ToolNames.CLOCK -> Icons.Outlined.Schedule
    ToolNames.DATES -> Icons.Outlined.Event
    ToolNames.TIMER -> Icons.Outlined.Timer
    ToolNames.ALARM -> Icons.Outlined.Alarm
    ToolNames.NOTES -> Icons.Outlined.StickyNote2
    ToolNames.CALENDAR -> Icons.Outlined.CalendarMonth
    ToolNames.DICTIONARY -> Icons.Outlined.Translate
    ToolNames.LOBSTER -> Icons.Outlined.Sailing
    ToolNames.MEMORY -> Icons.Outlined.Psychology
    ToolNames.WORKING -> Icons.Outlined.FactCheck
    ToolNames.FLASHCARDS -> Icons.Outlined.Style
    "library", ToolNames.KEPT -> Icons.Outlined.LocalLibrary
    else -> Icons.Outlined.Build
}

/** What's attached to the message being written, above the text box. */
@Composable
fun PendingAttachmentRow(
    attachments: PendingAttachments,
    onRemovePhoto: () -> Unit,
    onRemoveDocument: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        attachments.photo?.let { name ->
            Box {
                PhotoThumbnail(name, maxSide = 72.dp)
                Box(Modifier.align(Alignment.TopEnd).padding(2.dp)) { RemoveButton("Remove photo", onRemovePhoto, onImage = true) }
            }
        }
        attachments.document?.let { DocumentChip(it, onRemove = onRemoveDocument) }
        if (attachments.busy) {
            CircularProgressIndicator(color = P.Accent, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
            Text("Reading…", color = P.Muted, fontSize = 13.sp)
        }
    }
}

@Composable
private fun RemoveButton(description: String, onClick: () -> Unit, onImage: Boolean = false) {
    Box(
        Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(if (onImage) P.Canvas.copy(alpha = 0.8f) else P.Elevated)
            .clickable(role = Role.Button, onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Outlined.Close, contentDescription = description, tint = P.Muted, modifier = Modifier.size(14.dp))
    }
}
