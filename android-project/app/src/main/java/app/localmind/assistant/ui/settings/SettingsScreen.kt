package app.localmind.assistant.ui.settings

import androidx.compose.material3.IconButton
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.compose.BackHandler
import app.localmind.assistant.domain.settings.SettingsGroups
import app.localmind.assistant.ui.theme.SlothShapes
import androidx.compose.ui.semantics.Role
import app.localmind.assistant.data.settings.AssistantSettingsStore

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.BoxWithConstraints
import app.localmind.assistant.ui.common.room
import app.localmind.assistant.ui.home.WIDE
import app.localmind.assistant.domain.persona.SpeechLanguage
import app.localmind.assistant.domain.persona.TutorLevel
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.localmind.assistant.data.dictionary.ChineseDictionary
import app.localmind.assistant.data.japanese.JapaneseDictionary
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarHost
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Slider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.localmind.assistant.BuildConfig
import app.localmind.assistant.R
import app.localmind.assistant.domain.persona.ChineseScript
import app.localmind.assistant.domain.persona.ChineseStyle
import app.localmind.assistant.ui.common.SlothTopBar
import app.localmind.assistant.ui.theme.LightColors
import app.localmind.assistant.ui.theme.OledColors
import app.localmind.assistant.ui.theme.SlothColors
import app.localmind.assistant.ui.theme.ThemeMode
import app.localmind.assistant.ui.theme.SlothPalette as P

@Composable
fun SettingsScreen(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    privacyScreen: Boolean,
    onPrivacyScreenChange: (Boolean) -> Unit,
    fullScreen: Boolean,
    onFullScreenChange: (Boolean) -> Unit,
    /** (2.3) The rail without the places' names. */
    compactRail: Boolean,
    onCompactRailChange: (Boolean) -> Unit,
    chineseStyle: ChineseStyle,
    onChineseScriptChange: (ChineseScript) -> Unit,
    onRomanizationChange: (Boolean) -> Unit,
    onCharScaleChange: (Float) -> Unit,
    thinking: Boolean,
    onThinkingChange: (Boolean) -> Unit,
    onOpenModels: () -> Unit,
    onOpenPersonas: () -> Unit,
    onOpenLobster: () -> Unit,
    onOpenDevices: () -> Unit,
    onBack: () -> Unit
) {
    val vm: SettingsViewModel = hiltViewModel()
    val reminderOn by vm.reviewReminder.collectAsStateWithLifecycle()
    val reminderHour by vm.reminderHour.collectAsStateWithLifecycle()
    val openToHome by vm.openToHome.collectAsStateWithLifecycle()
    val toolsOn by vm.toolsOn.collectAsStateWithLifecycle()
    val toolsForTutors by vm.toolsForTutors.collectAsStateWithLifecycle()
    val calendarOn by vm.calendarOn.collectAsStateWithLifecycle()
    val replyTools by vm.replyTools.collectAsStateWithLifecycle()
    val personalStarters by vm.personalStarters.collectAsStateWithLifecycle()
    val contextTokens by vm.contextTokens.collectAsStateWithLifecycle()
    val cache8Bit by vm.cache8Bit.collectAsStateWithLifecycle()
    val modelTemplate by vm.modelTemplate.collectAsStateWithLifecycle()
    val savedStarts by vm.savedStarts.collectAsStateWithLifecycle()
    val shapeCards by vm.shapeCards.collectAsStateWithLifecycle()
    val levels by vm.levels.collectAsStateWithLifecycle()
    val backupDialog by vm.dialog.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            vm.clearMessage()
        }
    }
    val context = LocalContext.current
    var dictionarySources by remember { mutableStateOf<String?>(null) }
    val dictionaryLicense = remember { ChineseDictionary.licenseText(context) }
    val japaneseLicense = remember { JapaneseDictionary.licenseText(context) }
    val wordsLicense = remember { app.localmind.assistant.data.words.WordBooks.licenseText(context) }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        vm.setReviewReminder(granted)
    }
    val calendarPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        vm.setCalendarOn(granted)
    }
    val saveBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        vm.export(uri)
    }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        vm.restore(uri)
    }
    val auto by vm.autoBackupState.collectAsStateWithLifecycle()
    val memoryOn by vm.memoryOn.collectAsStateWithLifecycle()
    val memories by vm.memories.collectAsStateWithLifecycle()
    var memoryOpen by remember { mutableStateOf(false) }
    val waitingMemories by vm.waitingMemories.collectAsStateWithLifecycle()
    var reviewOpen by remember { mutableStateOf(false) }
    val toImport by vm.toImport.collectAsStateWithLifecycle()
    var autoPassword by remember { mutableStateOf(false) }
    // Switching weekly backups on walks through what's missing: folder, then password.
    var pendingEnable by remember { mutableStateOf(false) }
    val continueEnable: () -> Unit = {
        val now = vm.autoBackupState.value
        when {
            !pendingEnable -> Unit
            now.folder == null -> pendingEnable = false
            !now.hasPassword -> autoPassword = true
            else -> {
                pendingEnable = false
                vm.setAutoBackup(true)
            }
        }
    }
    val pickBackupFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        vm.setAutoBackupFolder(uri)
        if (uri == null) pendingEnable = false else continueEnable()
    }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var diagnosticsOpen by remember { mutableStateOf(false) }
    var diagnostics by remember { mutableStateOf<String?>(null) }
    val crashCount = remember(diagnosticsOpen) { vm.crashCount() }
    val loadDiagnostics: () -> Unit = {
        diagnostics = null
        scope.launch { diagnostics = vm.diagnosticsReport() }
    }

    // (2.83) Four groups and a search: a phone shows the groups, then a group's sections; a wide
    // screen shows the groups beside the open one's sections. ← and Back go up to the groups first.
    var groupName by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    val picked = groupName?.let { g -> SettingsGroups.Group.entries.firstOrNull { it.name == g } }

    // (2.83.1) Measured here, around the whole page: room() reads a BoxWithConstraints' size, so it
    // can't be asked before one (2.83's call above the page didn't compile).
    BoxWithConstraints(Modifier.fillMaxSize().background(P.Canvas)) {
    val wideRoom = room().wide
    val inGroup = !wideRoom && (picked != null || query.isNotBlank())
    BackHandler(enabled = inGroup) { groupName = null; query = "" }
    Column(Modifier.fillMaxSize()) {
        SlothTopBar(
            title = if (inGroup && picked != null && query.isBlank()) picked.label else "Settings",
            subtitle = if (inGroup) "Settings" else null,
            onBack = { if (inGroup) { groupName = null; query = "" } else onBack() }
        )
        // (2.93.1) A plain Box: the width is measured once, around the whole page (wideRoom above).
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            val twoColumns = wideRoom
            val leftSections: @Composable () -> Unit = {
                Section("Appearance") {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ThemeOption(ThemeMode.LIGHT, LightColors, themeMode, onThemeModeChange, Modifier.weight(1f))
                        ThemeOption(ThemeMode.OLED, OledColors, themeMode, onThemeModeChange, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(10.dp))
                    SettingRow(
                        title = ThemeMode.SYSTEM.label,
                        detail = "Follow the tablet's light / dark setting",
                        selected = themeMode == ThemeMode.SYSTEM,
                        onClick = { onThemeModeChange(ThemeMode.SYSTEM) }
                    )
                    HorizontalDivider(color = P.Border)
                    ToggleRow(
                        title = "Full screen",
                        detail = "Hide the status bar and the taskbar. Swipe in from the bottom or top edge to show them for a moment.",
                        checked = fullScreen,
                        onCheckedChange = onFullScreenChange
                    )
                    HorizontalDivider(color = P.Border)
                    ToggleRow(
                        title = "Compact rail",
                        detail = "On the tablet or a phone on its side, show the places' icons without their names.",
                        checked = compactRail,
                        onCheckedChange = onCompactRailChange
                    )
                    HorizontalDivider(color = P.Border)
                    ToggleRow(
                        title = "Open on the Home page",
                        detail = "Off: SlothLlama opens straight into your last chat. Home is always in the menu.",
                        checked = openToHome,
                        onCheckedChange = vm::setOpenToHome
                    )
                    if (remember { GameMode.onThisDevice() }) {
                        HorizontalDivider(color = P.Border)
                        GameModeRow()
                    }
                }

                HomeSettingsSection()

                Section("Chinese") {
                    Text(
                        "How the Mandarin and Cantonese tutors write. Applies from their next reply.",
                        color = P.Muted, fontSize = 13.sp, lineHeight = 18.sp,
                        modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
                    )
                    ChineseScript.entries.forEach { script ->
                        SettingRow(
                            title = script.label,
                            detail = script.detail,
                            selected = chineseStyle.script == script,
                            onClick = { onChineseScriptChange(script) }
                        )
                    }
                    HorizontalDivider(color = P.Border, modifier = Modifier.padding(vertical = 6.dp))
                    CharSizeRow(chineseStyle.charScale, onCharScaleChange)
                    HorizontalDivider(color = P.Border, modifier = Modifier.padding(vertical = 6.dp))
                    ToggleRow(
                        title = "Pinyin & Jyutping",
                        detail = "Pinyin with tone marks under Mandarin, Jyutping with tone numbers under Cantonese.",
                        checked = chineseStyle.romanization,
                        onCheckedChange = onRomanizationChange
                    )
                }

                Section("Tutors") {
                    Text(
                        "Your level in each language. Tutors pitch their replies to it; from C1 up they " +
                            "drop the English and romaji lines.",
                        color = P.Muted, fontSize = 13.sp, lineHeight = 19.sp,
                        modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
                    )
                    SpeechLanguage.entries.forEach { language ->
                        LevelRow(language, levels[language] ?: TutorLevel.defaultFor(language)) { vm.setLevel(language, it) }
                    }
                }

                VoiceSettingsSection()

                Section("Privacy") {
                    val context = LocalContext.current
                    val networkBlocked = remember {
                        context.checkSelfPermission(Manifest.permission.INTERNET) != PackageManager.PERMISSION_GRANTED
                    }
                    StatusRow(
                        ok = networkBlocked,
                        title = if (networkBlocked) "No network access" else "Network access allowed",
                        detail = if (networkBlocked) "This app has no internet permission, so Android blocks every connection. Chats and models can't leave the tablet."
                        else "This build can reach the network."
                    )
                    StatusRow(
                        ok = true,
                        title = "Stays out of backups",
                        detail = "Chats, personas and models are excluded from cloud backup and device transfer."
                    )
                    HorizontalDivider(color = P.Border, modifier = Modifier.padding(vertical = 6.dp))
                    ToggleRow(
                        title = "Privacy screen",
                        detail = "Block screenshots and screen recording, and hide chats in Recents.",
                        checked = privacyScreen,
                        onCheckedChange = onPrivacyScreenChange
                    )
                }

                Section("Assistant") {
                    ToggleRow(
                        title = "Thinking",
                        detail = "For reasoning models such as Qwen3.5 and Gemma 4: think before answering. Better on hard " +
                            "questions, but adds a 20–60 s pause per reply on the tablet. Off is best for conversation practice. " +
                            "A persona can have its own choice (Personas, ⋯ on its tile).",
                        checked = thinking,
                        onCheckedChange = onThinkingChange
                    )
                    HorizontalDivider(color = P.Border)
                    ToggleRow(
                        title = "Offline tools",
                        detail = "Sums, unit conversions, the time in other cities, dates, timers and alarms, notes, " +
                            "your calendar and the Chinese dictionary: worked out on the tablet when a message asks, " +
                            "and handed to the assistant so it doesn't guess.",
                        checked = toolsOn,
                        onCheckedChange = vm::setToolsOn
                    )
                    if (toolsOn) {
                        ToggleRow(
                            title = "Look things up while answering",
                            detail = "GGUF models may use the dictionary, sums, conversions, the date, your library, " +
                                "notes, flashcards and calendar as they answer, each shown as a line above the reply. A " +
                                "card, note, timer, alarm or web question they suggest waits under the reply for your tap.",
                            checked = replyTools,
                            onCheckedChange = vm::setReplyTools
                        )
                        ToggleRow(
                            title = "Tools in tutor chats too",
                            detail = "Off: tutors teach without them (\"what is 学习?\" stays a lesson).",
                            checked = toolsForTutors,
                            onCheckedChange = vm::setToolsForTutors
                        )
                        ToggleRow(
                            title = "Read my calendar",
                            detail = "For \"what's on my calendar tomorrow?\". Read only, and only when you ask; nothing leaves the tablet.",
                            checked = calendarOn && context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED,
                            onCheckedChange = { on ->
                                val granted = context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
                                if (on && !granted) calendarPermission.launch(Manifest.permission.READ_CALENDAR)
                                else vm.setCalendarOn(on)
                            }
                        )
                        // (2.29) A new chat's Try asking.
                        if (replyTools) ToggleRow(
                            title = "Suggest from my cards, calendar and notes",
                            detail = "A new chat's Try asking may start one or two ideas from what's on this tablet, such " +
                                "as cards that are due. Off: general ideas only.",
                            checked = personalStarters,
                            onCheckedChange = vm::setPersonalStarters
                        )
                    }
                    HorizontalDivider(color = P.Border)
                    LinkRow("Models", "Import, choose and delete on-device models", onOpenModels)
                    HorizontalDivider(color = P.Border)
                    LinkRow("Personas", "Built-in and custom personas", onOpenPersonas)
                    HorizontalDivider(color = P.Border)
                    LinkRow("SlothLobster 🦞", "The separate app that goes online for you: mailbox and pairing", onOpenLobster)
                    HorizontalDivider(color = P.Border)
                    LinkRow("Devices in step", "Your notes on your phone and tablets, sealed, through the Lobster", onOpenDevices)
                }

                Section("Model engine") {
                    Text(
                        "How llama.cpp runs GGUF models. A change applies from the next message; the context " +
                            "and 8-bit memory reload the model.",
                        color = P.Muted, fontSize = 13.sp, lineHeight = 18.sp,
                        modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
                    )
                    Text("Context", color = P.Text, fontSize = 14.sp, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
                    Text(
                        "How much of a chat the model keeps in view, in tokens (about ¾ of a word each). Longer uses " +
                            "more memory; a model's own limit still applies.",
                        color = P.Muted, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(start = 4.dp)
                    )
                    Row(Modifier.padding(start = 4.dp, top = 6.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssistantSettingsStore.CONTEXT_CHOICES.forEach { tokens ->
                            val selected = tokens == contextTokens
                            Text(
                                "${tokens / 1024}K",
                                color = if (selected) P.Accent else P.Muted, fontSize = 13.sp,
                                modifier = Modifier
                                    .clip(SlothShapes.Field)
                                    .border(1.dp, if (selected) P.Accent else P.Border, SlothShapes.Field)
                                    .clickable(role = Role.Button) { vm.setContextTokens(tokens) }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                    HorizontalDivider(color = P.Border)
                    ToggleRow(
                        title = "8-bit memory",
                        detail = "About half the memory for the same context, so a longer one fits. Answers stay " +
                            "nearly the same; on the GPU it can be a little slower. Off if this device can't.",
                        checked = cache8Bit,
                        onCheckedChange = vm::setCache8Bit
                    )
                    HorizontalDivider(color = P.Border)
                    ToggleRow(
                        title = "Model's own chat format",
                        detail = "Use the chat template that ships inside the model file, as its makers intended. " +
                            "Off: llama.cpp's built-in formats, for a model whose template misbehaves.",
                        checked = modelTemplate,
                        onCheckedChange = vm::setModelTemplate
                    )
                    HorizontalDivider(color = P.Border)
                    ToggleRow(
                        title = "Quicker starts",
                        detail = "A persona's long instructions are read once and kept in the app's private cache " +
                            "(a few files, at most 600 MB, never backed up), so a new chat starts sooner. Off deletes them.",
                        checked = savedStarts,
                        onCheckedChange = vm::setSavedStarts
                    )
                    HorizontalDivider(color = P.Border)
                    ToggleRow(
                        title = "Shape cards",
                        detail = "Once the Trader starts an idea or rule card, or the Librarian a gist, the model " +
                            "can only write that card's lines, in order, so Save always finds a whole card.",
                        checked = shapeCards,
                        onCheckedChange = vm::setShapeCards
                    )
                }

                Section("Memory") {
                    ToggleRow(
                        title = "Remember things about me",
                        detail = "Facts you ask SlothLlama to keep (\"remember that I'm vegetarian\") go with each " +
                            "message as background. Only what you add is kept, and it stays on the tablet.",
                        checked = memoryOn,
                        onCheckedChange = vm::setMemoryOn
                    )
                    HorizontalDivider(color = P.Border)
                    LinkRow(
                        "What SlothLlama remembers",
                        when (memories.size) {
                            0 -> "Nothing yet. Add a fact, or say \"remember that …\" in a chat"
                            1 -> "1 memory · add, edit or delete"
                            else -> "${memories.size} memories · add, edit or delete"
                        }
                    ) { memoryOpen = true }
                    // (2.41) Synced memories that wait for a look.
                    if (waitingMemories.isNotEmpty()) {
                        HorizontalDivider(color = P.Border)
                        LinkRow(
                            if (waitingMemories.size == 1) "1 memory from another device" else "${waitingMemories.size} memories from other devices",
                            "Each new one waits for a look before chats use it"
                        ) { reviewOpen = true }
                    }
                }

            }
            val rightSections: @Composable () -> Unit = {
                Section("Flashcards") {
                    ToggleRow(
                        title = "Daily review reminder",
                        detail = "A notification at ${hourLabel(reminderHour)} when cards are due. Nothing if there's nothing to review.",
                        checked = reminderOn,
                        onCheckedChange = { on ->
                            val granted = context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                            if (on && !granted) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                            else vm.setReviewReminder(on)
                        }
                    )
                    if (reminderOn) {
                        Row(Modifier.padding(start = 4.dp, top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(8, 12, 18, 21).forEach { hour ->
                                val selected = hour == reminderHour
                                Text(
                                    hourLabel(hour),
                                    color = if (selected) P.Accent else P.Muted, fontSize = 13.sp,
                                    modifier = Modifier
                                        .clip(SlothShapes.Field)
                                        .border(1.dp, if (selected) P.Accent else P.Border, SlothShapes.Field)
                                        .clickable(role = Role.Button) { vm.setReviewReminder(true, hour) }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                Section("Backup") {
                    Text(
                        "Cloud backup is off, so your chats live only on this tablet. A backup file keeps " +
                            "chats, custom personas, flashcards and settings safe (models aren't included). " +
                            "Keep it somewhere other than this tablet.",
                        color = P.Muted, fontSize = 13.sp, lineHeight = 18.sp,
                        modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
                    )
                    LinkRow("Export backup", busy ?: "Save everything to one file, optionally with a password") {
                        if (busy == null) vm.startExport()
                    }
                    HorizontalDivider(color = P.Border)
                    LinkRow("Restore from backup", "Add a backup's chats, personas and flashcards to this tablet") {
                        if (busy == null) openBackup.launch(arrayOf("*/*"))
                    }
                    HorizontalDivider(color = P.Border)
                    ToggleRow("Back up every week", autoBackupLine(auto), auto.enabled) { on ->
                        when {
                            !on -> vm.setAutoBackup(false)
                            auto.folder == null -> {
                                pendingEnable = true
                                pickBackupFolder.launch(null)
                            }
                            !auto.hasPassword -> {
                                pendingEnable = true
                                autoPassword = true
                            }
                            else -> vm.setAutoBackup(true)
                        }
                    }
                    HorizontalDivider(color = P.Border)
                    LinkRow("Backup folder", auto.folder ?: "Where weekly backups go. An SD card or USB stick is safest") {
                        pickBackupFolder.launch(null)
                    }
                    HorizontalDivider(color = P.Border)
                    LinkRow(
                        "Backup password",
                        if (auto.hasPassword) "Set. Tap to change it" else "Needed: weekly backups are always encrypted"
                    ) { autoPassword = true }
                    if (auto.ready) {
                        HorizontalDivider(color = P.Border)
                        LinkRow("Back up now", busy ?: "Save a weekly-style backup into the folder now") {
                            if (busy == null) vm.autoBackupNow()
                        }
                    }
                }

                Section("Sealed on this tablet") { SealedSection(vm, auto, busy) }

                Section("About") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(R.drawable.sloth_llama),
                            contentDescription = null,
                            modifier = Modifier.size(width = 32.dp, height = 28.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("SlothLlama ${BuildConfig.VERSION_NAME}", color = P.Text, fontSize = 15.sp)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Runs entirely on this device with llama.cpp (GGUF) and Google AI Edge (.task / .litertlm). " +
                            "Conversations never leave the tablet.",
                        color = P.Muted, fontSize = 13.sp, lineHeight = 19.sp
                    )
                    dictionaryLicense?.let { text ->
                        LinkRow("Dictionary sources", "CC-CEDICT (CC BY-SA 4.0) and ToJyutping") { dictionarySources = text }
                    }
                    japaneseLicense?.let { text ->
                        LinkRow("Japanese sources", "JMdict, KANJIDIC2 (EDRDG, CC BY-SA 4.0), KanjiVG, Kanjium and TinySegmenter") { dictionarySources = text }
                    }
                    wordsLicense?.let { text ->
                        LinkRow("Word and synonym sources", "Open English WordNet, Wiktionary, OpenThesaurus, Open Multilingual Wordnet and others") { dictionarySources = text }
                    }
                    LinkRow("Encryption", "SQLCipher, by Zetetic (BSD licence)") {
                        dictionarySources = runCatching { context.assets.open("licenses/sqlcipher.txt").bufferedReader().use { it.readText() } }.getOrNull()
                    }
                    LinkRow(
                        "Diagnostics",
                        "Version, device and " + when (crashCount) {
                            0 -> "no crashes recorded"
                            1 -> "1 recent crash"
                            else -> "$crashCount recent crashes"
                        } + ", to copy into a bug report"
                    ) {
                        diagnosticsOpen = true
                        loadDiagnostics()
                    }
                }
            }
            val sectionColumn = Modifier.padding(horizontal = 20.dp, vertical = 24.dp)
            val sections: @Composable () -> Unit = { leftSections(); rightSections() }
            val nothing = query.isNotBlank() && !SettingsGroups.anyMatch(query)
            if (twoColumns) {
                val shown = picked ?: SettingsGroups.Group.LOOK
                Row(Modifier.widthIn(max = 1280.dp).fillMaxSize().padding(horizontal = 16.dp)) {
                    Column(
                        Modifier.width(320.dp).fillMaxHeight().verticalScroll(rememberScrollState()).navigationBarsPadding()
                            .padding(vertical = 20.dp, horizontal = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SettingsSearch(query) { query = it }
                        SettingsGroups.Group.entries.forEach { g ->
                            GroupRow(g, on = query.isBlank() && g == shown) { groupName = g.name; query = "" }
                        }
                    }
                    VerticalDivider(color = P.Border)
                    Column(
                        Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).navigationBarsPadding().then(sectionColumn),
                        verticalArrangement = Arrangement.spacedBy(28.dp)
                    ) {
                        if (nothing) NoSetting(query)
                        CompositionLocalProvider(LocalSettingsView provides SettingsGroups.View(shown, query)) { sections() }
                    }
                }
            } else {
                Column(
                    Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding()
                        .then(sectionColumn),
                    verticalArrangement = Arrangement.spacedBy(if (inGroup) 28.dp else 4.dp)
                ) {
                    SettingsSearch(query) { query = it }
                    if (!inGroup) {
                        SettingsGroups.Group.entries.forEach { g -> GroupRow(g, on = false) { groupName = g.name } }
                    } else {
                        if (nothing) NoSetting(query)
                        CompositionLocalProvider(LocalSettingsView provides SettingsGroups.View(picked, query)) { sections() }
                    }
                }
            }
        }
    }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }

    when (val dialog = backupDialog) {
        BackupDialog.ExportPassword -> ExportPasswordDialog(
            onConfirm = { password ->
                vm.confirmExportPassword(password)
                saveBackup.launch("SlothLlama backup ${java.time.LocalDate.now()}.slothllama")
            },
            onDismiss = vm::dismissDialog
        )
        is BackupDialog.RestorePassword -> RestorePasswordDialog(
            wrongBefore = dialog.wrongBefore,
            onConfirm = { password -> vm.restoreWithPassword(dialog.uri, password) },
            onDismiss = vm::dismissDialog
        )
        null -> Unit
    }
    if (autoPassword) {
        AutoBackupPasswordDialog(
            changing = auto.hasPassword,
            onConfirm = { password ->
                vm.setAutoBackupPassword(password)
                autoPassword = false
                continueEnable()
            },
            onDismiss = {
                autoPassword = false
                pendingEnable = false
            }
        )
    }
    toImport?.let { items -> ToImportDialog(items, onDismiss = vm::dismissToImport) }
    if (memoryOpen) {
        MemoryDialog(
            memories = memories,
            onSave = vm::saveMemory,
            onDelete = vm::deleteMemory,
            onDeleteAll = vm::deleteAllMemories,
            onDismiss = { memoryOpen = false }
        )
    }
    if (reviewOpen && waitingMemories.isNotEmpty()) {
        MemoryReviewDialog(
            waiting = waitingMemories,
            onKeep = vm::keepWaiting,
            onDecline = vm::declineWaiting,
            onDismiss = { reviewOpen = false }
        )
    }
    if (diagnosticsOpen) {
        DiagnosticsDialog(
            report = diagnostics,
            onCopy = {
                val clipboard = context.getSystemService(android.content.ClipboardManager::class.java)
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("SlothLlama diagnostics", diagnostics.orEmpty()))
                scope.launch { snackbar.showSnackbar("Diagnostics copied.") }
            },
            onClear = {
                vm.clearCrashes()
                loadDiagnostics()
            },
            onDismiss = { diagnosticsOpen = false }
        )
    }
    dictionarySources?.let { text ->
        AlertDialog(
            onDismissRequest = { dictionarySources = null },
            confirmButton = { TextButton(onClick = { dictionarySources = null }) { Text("Close", color = P.Accent) } },
            title = { Text("Dictionary sources", color = P.Text) },
            text = {
                Text(
                    text, color = P.Muted, fontSize = 13.sp, lineHeight = 18.sp,
                    modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())
                )
            },
            containerColor = P.Card
        )
    }
}

@Composable
internal fun Section(title: String, content: @Composable () -> Unit) {
    // (2.83) Only the sections of the group that's open, or that the search finds.
    if (!LocalSettingsView.current.shows(title)) return
    Column {
        Text(
            title, color = P.Muted, style = app.localmind.assistant.ui.theme.SlothType.Section,
            modifier = Modifier.padding(bottom = 10.dp, start = 2.dp)
        )
        content()
    }
}

/** (2.83) Which of Settings' sections are shown; everything, outside the Settings page. */
internal val LocalSettingsView = androidx.compose.runtime.compositionLocalOf { SettingsGroups.View(all = true) }

/** (2.83) Find a setting: by a section's name or the words of what's in it. */
@Composable
private fun SettingsSearch(query: String, onChange: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 8.dp).heightIn(min = 48.dp).clip(SlothShapes.Round).border(1.dp, P.Control, SlothShapes.Round)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(Icons.Outlined.Search, contentDescription = null, tint = P.Faint, modifier = Modifier.size(18.dp))
        androidx.compose.foundation.text.BasicTextField(
            value = query, onValueChange = { onChange(it.take(60).replace('\n', ' ')) }, singleLine = true,
            textStyle = app.localmind.assistant.ui.theme.SlothType.Body.copy(color = P.Text),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(P.Accent),
            modifier = Modifier.weight(1f).semantics { contentDescription = "Find a setting" },
            decorationBox = { inner ->
                Box { if (query.isEmpty()) Text("Find a setting", color = P.Faint, style = app.localmind.assistant.ui.theme.SlothType.Body); inner() }
            }
        )
        if (query.isNotEmpty()) IconButton(onClick = { onChange("") }) { Icon(Icons.Outlined.Close, contentDescription = "Clear", tint = P.Muted) }
    }
}

/** (2.83) One of the four groups (and About): its name and what's in it; picked, a soft block. */
@Composable
private fun GroupRow(g: SettingsGroups.Group, on: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(SlothShapes.Card).background(if (on) P.Card else P.Canvas)
            .clickable(role = Role.Button, onClick = onClick).semantics { selected = on }.padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(g.label, color = P.Text, style = app.localmind.assistant.ui.theme.SlothType.Body)
            Text(g.about, color = P.Faint, style = app.localmind.assistant.ui.theme.SlothType.Small, maxLines = 2)
        }
        Text("›", color = P.Faint, style = app.localmind.assistant.ui.theme.SlothType.Body)
    }
}

@Composable
private fun NoSetting(query: String) {
    Text("No setting matches \"${query.trim()}\". Try another word.", color = P.Muted, style = app.localmind.assistant.ui.theme.SlothType.Body)
}

/** A miniature preview of the theme: canvas, a user bubble and two text lines. */
@Composable
private fun ThemeOption(
    mode: ThemeMode,
    preview: SlothColors,
    current: ThemeMode,
    onSelect: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val selected = current == mode
    Column(
        modifier
            .clip(SlothShapes.Card)
            .border(if (selected) 2.dp else 1.dp, if (selected) P.Accent else P.Border, SlothShapes.Card)
            .clickable(role = Role.Button) { onSelect(mode) }
            .padding(10.dp)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .height(96.dp)
                .clip(SlothShapes.Field)
                .background(preview.canvas)
                .border(1.dp, preview.border, SlothShapes.Field)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                Modifier.align(Alignment.End).width(56.dp).height(14.dp)
                    .clip(SlothShapes.Row).background(preview.elevated)
            )
            Box(Modifier.fillMaxWidth(0.85f).height(6.dp).clip(SlothShapes.Tag).background(preview.muted.copy(alpha = 0.6f)))
            Box(Modifier.fillMaxWidth(0.6f).height(6.dp).clip(SlothShapes.Tag).background(preview.muted.copy(alpha = 0.6f)))
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.fillMaxWidth().height(14.dp).clip(SlothShapes.Row)
                    .background(preview.elevated).border(1.dp, preview.border, SlothShapes.Row)
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioDot(selected)
            Spacer(Modifier.width(8.dp))
            Text(mode.label, color = P.Text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun SettingRow(title: String, detail: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(SlothShapes.Field)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioDot(selected)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = P.Text, fontSize = 15.sp)
            Text(detail, color = P.Muted, fontSize = 13.sp)
        }
    }
}

/** Size of Chinese characters in replies, with a live preview. */
@Composable
private fun CharSizeRow(scale: Float, onChange: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Character size", color = P.Text, fontSize = 15.sp, modifier = Modifier.weight(1f))
            Text("${(scale * 100).roundToInt()}%", color = P.Muted, fontSize = 13.sp)
        }
        Text(
            buildAnnotatedString {
                append("Reads like this: ")
                withStyle(SpanStyle(fontSize = (15 * scale).sp)) { append("你好嗎？") }
                append(" nǐ hǎo ma?")
            },
            color = P.Muted, fontSize = 15.sp, lineHeight = (22 * scale).sp,
            modifier = Modifier.padding(top = 4.dp)
        )
        Slider(
            value = scale,
            onValueChange = { onChange((it * 20).roundToInt() / 20f) },
            valueRange = 1f..1.6f,
            steps = 11,
            colors = SliderDefaults.colors(thumbColor = P.Accent, activeTrackColor = P.Accent, inactiveTrackColor = P.Border)
        )
    }
}

@Composable
private fun StatusRow(ok: Boolean, title: String, detail: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.Top) {
        Icon(
            if (ok) Icons.Outlined.Shield else Icons.Outlined.Info,
            contentDescription = null,
            tint = if (ok) P.Success else P.Warning,
            modifier = Modifier.padding(top = 2.dp).size(18.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = P.Text, fontSize = 15.sp)
            Text(detail, color = P.Muted, fontSize = 13.sp, lineHeight = 18.sp)
        }
    }
}

/** A language and its level chips. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LevelRow(language: SpeechLanguage, level: TutorLevel, onChange: (TutorLevel) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp)) {
        Text(language.label, color = P.Text, fontSize = 15.sp)
        Spacer(Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            TutorLevel.entries.forEach { option ->
                val selected = option == level
                Text(
                    option.label,
                    color = if (selected) P.Accent else P.Muted, fontSize = 13.sp,
                    modifier = Modifier
                        .clip(SlothShapes.Field)
                        .border(1.dp, if (selected) P.Accent else P.Border, SlothShapes.Field)
                        .clickable(role = Role.Button) { onChange(option) }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
internal fun ToggleRow(title: String, detail: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(SlothShapes.Field)
            .clickable(role = Role.Button) { onCheckedChange(!checked) }
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = P.Text, fontSize = 15.sp)
            Text(detail, color = P.Muted, fontSize = 13.sp, lineHeight = 18.sp)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = P.OnAccent,
                checkedTrackColor = P.Accent,
                uncheckedThumbColor = P.Muted,
                uncheckedTrackColor = P.Elevated,
                uncheckedBorderColor = P.BorderStrong
            )
        )
    }
}

@Composable
internal fun LinkRow(title: String, detail: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 14.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = P.Text, fontSize = 15.sp)
            Text(detail, color = P.Muted, fontSize = 13.sp)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = P.Faint)
    }
}

@Composable
private fun RadioDot(selected: Boolean) {
    Box(
        Modifier
            .size(20.dp)
            .clip(CircleShape)
            .background(if (selected) P.Accent else Color.Transparent)
            .border(if (selected) 0.dp else 1.5.dp, if (selected) P.Accent else P.BorderStrong, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (selected) Icon(Icons.Default.Check, contentDescription = null, tint = P.OnAccent, modifier = Modifier.size(14.dp))
    }
}

/** "8:00 AM" / "20:00", following the tablet's 12/24-hour setting. */
@Composable
private fun hourLabel(hour: Int): String {
    val context = LocalContext.current
    val cal = java.util.Calendar.getInstance().apply {
        set(java.util.Calendar.HOUR_OF_DAY, hour)
        set(java.util.Calendar.MINUTE, 0)
    }
    return android.text.format.DateFormat.getTimeFormat(context).format(cal.time)
}

private fun autoBackupLine(auto: app.localmind.assistant.data.backup.AutoBackupState): String {
    val day = { ms: Long -> java.text.SimpleDateFormat("d MMM", java.util.Locale.getDefault()).format(java.util.Date(ms)) }
    return when {
        !auto.enabled -> "Keeps the newest ${app.localmind.assistant.data.backup.AutoBackup.KEEP} encrypted backups in a folder you choose"
        auto.lastAt == 0L -> "On. The first backup runs within a day"
        !auto.lastOk -> "Last try (${day(auto.lastAt)}) failed: ${auto.lastResult.orEmpty()}"
        else -> "On. Last saved ${day(auto.lastAt)}: ${auto.lastResult.orEmpty()}"
    }
}
