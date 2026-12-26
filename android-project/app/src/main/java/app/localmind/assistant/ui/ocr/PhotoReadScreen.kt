package app.localmind.assistant.ui.ocr

import app.localmind.assistant.ui.theme.SlothShapes
import androidx.compose.ui.semantics.Role
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.data.dictionary.DictionaryEntry
import app.localmind.assistant.domain.ocr.OcrPage
import app.localmind.assistant.domain.ocr.OcrScript
import app.localmind.assistant.domain.persona.SpeechLanguage
import app.localmind.assistant.domain.japanese.JaWords
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.common.Room
import app.localmind.assistant.ui.common.SlothTopBar
import app.localmind.assistant.ui.common.room
import app.localmind.assistant.ui.theme.SlothPalette as P
import kotlin.math.min

private enum class Layout { PHONE, SIDE, WIDE }

/**
 * Read a photo (1.64): take or pick a photo, see the text found in it, tap a word for the offline
 * dictionary, or read all of it with readings. A phone shows Words and All text in turn; a phone
 * on its side or a tablet in landscape puts the photo beside both.
 */
@Composable
fun PhotoReadScreen(viewModel: PhotoReadViewModel, onBack: () -> Unit) {
    // The view model lives as long as the app; going back lets the photo go. (Going on to a chat
    // with the tutor keeps it, so back from the chat finds it again.)
    val leave: () -> Unit = {
        viewModel.close()
        onBack()
    }
    // (1.87) The camera inside the app is open over the screen; Back closes it first.
    var taking by rememberSaveable { mutableStateOf(false) }
    androidx.activity.compose.BackHandler { if (taking) taking = false else leave() }
    val photo by viewModel.photo.collectAsStateWithLifecycle()
    val page by viewModel.page.collectAsStateWithLifecycle()
    val script by viewModel.script.collectAsStateWithLifecycle()
    val picked by viewModel.picked.collectAsStateWithLifecycle()
    val lines by viewModel.lines.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val style by viewModel.style.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val clipboard = LocalClipboardManager.current
    var allText by rememberSaveable { mutableStateOf(false) }
    // (2.62) A Japanese word's full sheet, from its card's More.
    var jaSheet by remember { mutableStateOf<app.localmind.assistant.data.japanese.JaWord?>(null) }
    val jaSpeaker = app.localmind.assistant.ui.speech.rememberTutorSpeaker()

    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let {
            taking = false
            viewModel.open(it)
        }
    }
    val take: () -> Unit = { taking = true }
    val choose: () -> Unit = { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    val copy: (String) -> Unit = { clipboard.setText(AnnotatedString(it)) }

    BoxWithConstraints(Modifier.fillMaxSize().background(P.Canvas)) {
        // (1.69) From the app's shared rooms: a phone on its side, or wide; else one column.
        val room = when (room()) {
            Room.PHONE_SIDEWAYS -> Layout.SIDE
            Room.WIDE, Room.ULTRA -> Layout.WIDE
            else -> Layout.PHONE
        }
        val found = page?.lines?.size ?: 0
        Column(Modifier.fillMaxSize()) {
            SlothTopBar(
                title = "Read a photo",
                subtitle = when {
                    photo == null -> "Menus, signs and pages · read on this tablet"
                    busy -> "Reading…"
                    found == 0 -> "No text found"
                    else -> "${script.label} · $found line${if (found == 1) "" else "s"} found"
                },
                onBack = leave
            ) {
                if (busy) CircularProgressIndicator(Modifier.padding(horizontal = 12.dp).size(16.dp), color = P.Accent, strokeWidth = 2.dp)
            }
            if (taking) {
                Viewfinder(
                    onShot = { bitmap, rotation ->
                        taking = false
                        viewModel.openShot(bitmap, rotation)
                    },
                    onPick = choose,
                    onClose = { taking = false },
                    note = "Read on this device. The picture isn't saved.",
                    modifier = Modifier.fillMaxSize().padding(12.dp)
                )
                return@Column
            }
            val current = photo
            if (current == null) {
                Start(take, choose)
                return@Column
            }
            val photoView: @Composable (Modifier) -> Unit = { m ->
                PhotoWithText(current, page, picked?.let { Triple(it.line, it.start, it.end) }, viewModel::tap, m)
            }
            val word: @Composable () -> Unit = {
                WordCard(
                    picked, script, style.script, onCard = viewModel::addCard, onAsk = { viewModel.askTutor(aboutWord = true) }, onCopy = copy,
                    onJaCard = viewModel::addJapaneseCard, onJaMore = { jaSheet = it }
                )
            }
            val text: @Composable () -> Unit = {
                AllTextCard(lines, script, onAsk = { viewModel.askTutor(aboutWord = false) }, onNotes = viewModel::saveToNotes, onCopy = { copy(page?.text.orEmpty()) })
            }
            when (room) {
                Layout.PHONE -> Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    photoView(Modifier.fillMaxWidth().height(if (allText) 170.dp else 270.dp))
                    ScriptRow(script, viewModel::setScript)
                    Pills(listOf("Words", "All text"), if (allText) 1 else 0) { allText = it == 1 }
                    if (allText) text() else {
                        Text("Tap a word on the photo. Pinch to zoom.", color = P.Muted, fontSize = 13.sp)
                        word()
                    }
                    Actions {
                        Pill("Take a photo", onClick = take)
                        Pill("Choose a photo", onClick = choose)
                    }
                }
                Layout.SIDE, Layout.WIDE -> Row(Modifier.fillMaxSize().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1.25f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        photoView(Modifier.fillMaxWidth().weight(1f))
                        ScriptRow(script, viewModel::setScript)
                        Actions {
                            Pill("Take a photo", onClick = take)
                            Pill("Choose a photo", onClick = choose)
                        }
                    }
                    Column(
                        Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Tap a word on the photo. Pinch to zoom.", color = P.Muted, fontSize = 13.sp)
                        word()
                        text()
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
    jaSheet?.let { w ->
        app.localmind.assistant.ui.dictionary.JapaneseWordSheet(
            word = w,
            onSpeak = { jaSpeaker.speak(it, SpeechLanguage.JAPANESE) },
            onSave = viewModel::addJapaneseCard,
            onDismiss = { jaSheet = null }
        )
    }
}

@Composable
private fun Start(take: () -> Unit, choose: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 480.dp).clip(SlothShapes.Card).background(P.Card).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(Icons.Outlined.PhotoCamera, contentDescription = null, tint = P.Accent, modifier = Modifier.size(28.dp))
            Text("Read the text in a photo", color = P.Text, lineHeight = 24.sp, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "A menu, a sign, a page: the text is found on this tablet, in Chinese, Japanese or Latin letters. " +
                    "Tap a word for the dictionary, or read it all with Pinyin. The photo isn't kept.",
                color = P.Muted, fontSize = 14.sp, lineHeight = 20.sp
            )
            Actions {
                Pill("Take a photo", primary = true, onClick = take)
                Pill("Choose a photo", onClick = choose)
            }
        }
    }
}

/**
 * The photo with a box round each line found, the picked characters in the accent colour.
 * Pinch to zoom and drag to move; a tap is handed on in the photo's own pixels.
 */
@Composable
internal fun PhotoWithText(
    bitmap: Bitmap,
    page: OcrPage?,
    picked: Triple<Int, Int, Int>?,
    onTap: (Float, Float) -> Unit,
    modifier: Modifier
) {
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    var scale by remember(bitmap) { mutableFloatStateOf(1f) }
    var offset by remember(bitmap) { mutableStateOf(Offset.Zero) }
    var area by remember { mutableStateOf(IntSize.Zero) }
    val lineColor = Color(0xFF5B8DB8)
    val accent = P.Accent
    val found = page?.lines?.size ?: 0
    // Where the photo sits, fitted in the area (before zoom).
    fun fit(): Triple<Float, Float, Float> {
        val f = min(area.width / bitmap.width.toFloat(), area.height / bitmap.height.toFloat()).takeIf { it > 0f } ?: 1f
        return Triple(f, (area.width - bitmap.width * f) / 2, (area.height - bitmap.height * f) / 2)
    }
    Canvas(
        modifier
            .clip(SlothShapes.Field)
            .background(Color(0xFF2A2620))
            .onSizeChanged { area = it }
            .semantics { contentDescription = "The photo, with $found line${if (found == 1) "" else "s"} of text found. Tap a word to look it up." }
            .pointerInput(bitmap) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    val next = (scale * zoom).coerceIn(1f, 6f)
                    val moved = centroid - (centroid - offset) * (next / scale) + pan
                    scale = next
                    offset = Offset(
                        moved.x.coerceIn(size.width * (1 - next), 0f),
                        moved.y.coerceIn(size.height * (1 - next), 0f)
                    )
                }
            }
            .pointerInput(bitmap, page) {
                detectTapGestures { p ->
                    val (f, dx, dy) = fit()
                    val q = (p - offset) / scale
                    onTap((q.x - dx) / f, (q.y - dy) / f)
                }
            }
    ) {
        val (f, dx, dy) = fit()
        withTransform({
            translate(offset.x, offset.y)
            scale(scale, scale, pivot = Offset.Zero)
        }) {
            drawImage(image, dstOffset = IntOffset(dx.toInt(), dy.toInt()), dstSize = IntSize((bitmap.width * f).toInt(), (bitmap.height * f).toInt()))
            val thin = Stroke(width = 1.dp.toPx() / scale)
            val thick = Stroke(width = 2.dp.toPx() / scale)
            page?.lines?.forEach { line ->
                val tl = Offset(dx + line.box.left * f, dy + line.box.top * f)
                val sz = Size(line.box.width * f, line.box.height * f)
                drawRect(lineColor.copy(alpha = 0.10f), tl, sz)
                drawRect(lineColor, tl, sz, style = thin)
            }
            if (page != null && picked != null) {
                val boxes = page.boxesOf(picked.first, picked.second, picked.third)
                    .ifEmpty { listOfNotNull(page.lines.getOrNull(picked.first)?.box) }
                for (b in boxes) {
                    val tl = Offset(dx + b.left * f, dy + b.top * f)
                    val sz = Size(b.width * f, b.height * f)
                    drawRect(accent.copy(alpha = 0.28f), tl, sz)
                    drawRect(accent, tl, sz, style = thick)
                }
            }
        }
    }
}

@Composable
internal fun ScriptRow(script: OcrScript, onPick: (OcrScript) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Script", color = P.Faint, fontSize = 13.sp)
        OcrScript.entries.forEach { s -> ChipPill(s.label, s == script) { onPick(s) } }
    }
}

@Composable
private fun Pills(items: List<String>, chosen: Int, onPick: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEachIndexed { i, t -> ChipPill(t, i == chosen) { onPick(i) } }
    }
}

@Composable
private fun ChipPill(text: String, on: Boolean, onClick: () -> Unit) {
    val shape = SlothShapes.Field
    Text(
        text,
        color = if (on) P.Accent else P.Muted, fontSize = 13.sp,
        modifier = Modifier
            .clip(shape)
            .border(1.dp, if (on) P.Accent else P.Border, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 32.dp)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    )
}

@Composable
private fun Pill(text: String, primary: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        Modifier
            .clip(shape)
            .then(if (primary) Modifier.background(P.Accent) else Modifier.border(1.dp, P.BorderStrong, shape))
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 40.dp)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = if (primary) P.OnAccent else P.Text, fontSize = 14.sp, fontWeight = if (primary) FontWeight.Medium else FontWeight.Normal)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Actions(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

@Composable
private fun Card(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(SlothShapes.Card).background(P.Card).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content
    )
}

/**
 * The word tapped on the photo. [onAsk] hands it to a tutor; (1.87) in a bubble, where a new chat
 * can't open, [onNote] puts it into the note instead.
 */
@Composable
internal fun WordCard(
    picked: Picked?,
    script: OcrScript,
    chineseScript: app.localmind.assistant.domain.persona.ChineseScript,
    onCard: (DictionaryEntry) -> Unit,
    onAsk: (() -> Unit)?,
    onCopy: (String) -> Unit,
    onNote: (() -> Unit)? = null,
    /** (2.62) A Japanese word to flashcards, and its full sheet. */
    onJaCard: ((app.localmind.assistant.data.japanese.JaEntry) -> Unit)? = null,
    onJaMore: ((app.localmind.assistant.data.japanese.JaWord) -> Unit)? = null
) {
    if (picked == null) return
    Card {
        val entry = picked.lookup?.entries?.firstOrNull()
        val ja = picked.ja?.lookup?.hits?.firstOrNull()
        if (ja != null) {
            val e = ja.entry
            Text(e.headword, color = P.Text, style = SlothType.Display)
            e.kana.firstOrNull()?.let { k ->
                Text(if (k == e.headword) JaWords.romaji(k) else "$k · ${JaWords.romaji(k)}", color = P.Accent, style = SlothType.Body)
            }
            if (ja.reasons.isNotEmpty()) Text("From ${picked.word} · ${JaWords.reasonsLine(ja.reasons)}", color = P.Muted, style = SlothType.Small)
            Text(e.senses.flatMap { it.g }.take(3).joinToString("; "), color = P.Text, style = SlothType.Body)
            Text("Offline dictionary (JMdict)", color = P.Faint, style = SlothType.Small)
            Actions {
                if (onNote != null) Pill("Add to note", primary = true, onClick = onNote)
                if (onJaCard != null) Pill("Add a card", primary = onNote == null) { onJaCard(e) }
                if (onJaMore != null) Pill("More") { onJaMore(picked.ja!!) }
                if (onAsk != null) Pill("Ask the tutor", onClick = onAsk)
                Pill("Copy") { onCopy(picked.word) }
            }
        } else if (entry != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(entry.headword(chineseScript, SpeechLanguage.MANDARIN), color = P.Text, lineHeight = 24.sp, fontSize = 34.sp)
                Column {
                    Text(entry.reading(SpeechLanguage.MANDARIN), color = P.Accent, fontSize = 15.sp)
                    val canto = listOfNotNull(entry.jyutping.takeIf { it.isNotBlank() }?.let { "Cantonese $it" },
                        entry.traditional.takeIf { it != entry.simplified })
                    if (canto.isNotEmpty()) Text(canto.joinToString(" · "), color = P.Muted, fontSize = 13.sp)
                }
            }
            Text(entry.definitions.take(3).joinToString("; "), color = P.Text, fontSize = 15.sp, lineHeight = 21.sp)
            Text("Offline dictionary (CC-CEDICT)", color = P.Faint, fontSize = 13.sp)
            Actions {
                if (onNote != null) Pill("Add to note", primary = true, onClick = onNote)
                Pill("Add a card", primary = onNote == null) { onCard(entry) }
                if (onAsk != null) Pill("Ask the tutor", onClick = onAsk)
                Pill("Copy") { onCopy(picked.word) }
            }
        } else {
            Text(picked.word, color = P.Text, lineHeight = 24.sp, fontSize = 28.sp)
            Text(
                when {
                    script == OcrScript.CHINESE && picked.lookup != null -> picked.lookup.cantoneseReading?.let { "Cantonese $it · not in the dictionary as a word" }
                        ?: "Not in the offline dictionary."
                    script == OcrScript.CHINESE -> "Not in the offline dictionary."
                    script == OcrScript.JAPANESE -> "Not in the offline Japanese dictionary."
                    onAsk == null -> "The offline dictionaries are for Chinese and Japanese."
                    else -> "The offline dictionaries are for Chinese and Japanese; the tutor can explain this one."
                },
                color = P.Muted, fontSize = 13.sp
            )
            Actions {
                if (onNote != null) Pill("Add to note", primary = true, onClick = onNote)
                if (onAsk != null) Pill("Ask the tutor", primary = onNote == null, onClick = onAsk)
                Pill("Copy") { onCopy(picked.word) }
            }
        }
    }
}

@Composable
private fun AllTextCard(lines: List<ReadLine>, script: OcrScript, onAsk: () -> Unit, onNotes: () -> Unit, onCopy: () -> Unit) {
    if (lines.isEmpty()) return
    var shown by remember(lines) { mutableIntStateOf(minOf(lines.size, 40)) }
    Card {
        Text("ALL TEXT · ${lines.size} LINE${if (lines.size == 1) "" else "S"}", color = P.Faint, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        lines.take(shown).forEach { l ->
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    Text(l.text, color = P.Text, lineHeight = 24.sp, fontSize = 18.sp, modifier = Modifier.weight(1f))
                    if (l.reading.isNotBlank()) Text(l.reading, color = P.Muted, fontSize = 13.sp, modifier = Modifier.padding(start = 10.dp).widthIn(max = 180.dp))
                }
                if (l.gloss.isNotBlank()) Text(l.gloss, color = P.Muted, fontSize = 13.sp)
            }
            HorizontalDivider(color = P.Border)
        }
        if (shown < lines.size) Pill("Show ${lines.size - shown} more") { shown = lines.size }
        Actions {
            Pill("Ask the tutor about it", primary = true, onClick = onAsk)
            Pill("Save to Notes", onClick = onNotes)
            Pill("Copy", onClick = onCopy)
        }
        if (script == OcrScript.CHINESE) Text("Pinyin and meanings from the offline dictionary; the tutor only explains.", color = P.Faint, fontSize = 13.sp)
    }
}
