package app.localmind.assistant

import app.localmind.assistant.data.files.Locks
import app.localmind.assistant.data.files.SealedDb
import app.localmind.assistant.data.files.KeystoreWrapper
import app.localmind.assistant.data.files.Sealed
import app.localmind.assistant.domain.recall.RecallRef
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.onPreviewKeyEvent
import app.localmind.assistant.ui.common.RailMenuItem
import androidx.compose.foundation.shape.RoundedCornerShape
import app.localmind.assistant.ui.theme.LocalSlothColors
import app.localmind.assistant.ui.theme.SharedLook
import android.app.Application
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import app.localmind.assistant.ui.common.LocalRailShown
import app.localmind.assistant.ui.common.windowRoom
import app.localmind.assistant.ui.common.Room
import app.localmind.assistant.ui.common.SlothBar
import app.localmind.assistant.ui.common.SlothRail
import app.localmind.assistant.ui.common.Place
import app.localmind.assistant.ui.common.NavSlot
import app.localmind.assistant.ui.common.slotIcon
import app.localmind.assistant.data.home.BarSlot
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import app.localmind.assistant.ui.chat.components.LocalChineseScale
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import app.localmind.assistant.data.ask.AppShortcuts
import app.localmind.assistant.domain.bubble.BubbleRules
import app.localmind.assistant.data.study.ReviewReminder
import app.localmind.assistant.data.ask.AskInbox
import app.localmind.assistant.data.ask.LaunchRequest
import app.localmind.assistant.data.persona.ChineseStyleStore
import app.localmind.assistant.data.attachments.AttachmentStore
import kotlinx.coroutines.launch
import app.localmind.assistant.ui.dictionary.DictionaryScreen
import app.localmind.assistant.ui.core.CoreWordsScreen
import app.localmind.assistant.ui.trading.TradingViewModel
import app.localmind.assistant.ui.core.CoreWordsViewModel
import app.localmind.assistant.ui.home.drillTutor
import app.localmind.assistant.ui.home.tutorGroups
import app.localmind.assistant.ui.library.LibraryScreen
import app.localmind.assistant.ui.library.LibraryViewModel
import app.localmind.assistant.ui.lobster.LobsterScreen
import app.localmind.assistant.ui.lobster.LobsterViewModel
import app.localmind.assistant.ui.notes.NotesScreen
import app.localmind.assistant.ui.desk.DeskScreen
import app.localmind.assistant.ui.desk.DeskViewModel
import app.localmind.assistant.ui.reader.ReaderScreen
import app.localmind.assistant.ui.reader.ReaderSource
import app.localmind.assistant.ui.reader.ReaderViewModel
import app.localmind.assistant.ui.notes.NotesViewModel
import app.localmind.assistant.ui.home.HomeRoute
import app.localmind.assistant.ui.study.FlashcardsScreen
import app.localmind.assistant.ui.study.FlashcardsViewModel
import app.localmind.assistant.data.settings.AssistantSettingsStore
import app.localmind.assistant.domain.persona.ChineseScript
import app.localmind.assistant.domain.persona.ChineseStyle
import app.localmind.assistant.ui.chat.ChatScreen
import app.localmind.assistant.ui.chat.ChatViewModel
import app.localmind.assistant.ui.models.ModelsScreen
import app.localmind.assistant.ui.models.ModelsViewModel
import app.localmind.assistant.ui.personas.PersonasScreen
import app.localmind.assistant.ui.personas.PersonasViewModel
import app.localmind.assistant.ui.settings.SettingsScreen
import app.localmind.assistant.ui.theme.AppearanceStore
import app.localmind.assistant.ui.theme.SlothTheme
import app.localmind.assistant.ui.theme.ThemeMode
import app.localmind.assistant.ui.theme.resolveColors
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import app.localmind.assistant.ui.theme.SlothPalette as P

@HiltAndroidApp
class LocalMindApp : Application(), Configuration.Provider {

    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var assistantSettings: AssistantSettingsStore
    @Inject lateinit var attachmentStore: AttachmentStore
    @Inject lateinit var autoBackup: app.localmind.assistant.data.backup.AutoBackup
    // (1.89) Made when the app first comes to the front, so changes to notes are passed on.
    @Inject lateinit var deviceSync: dagger.Lazy<app.localmind.assistant.data.sync.DeviceSync>
    @Inject lateinit var library: dagger.Lazy<app.localmind.assistant.data.library.LibraryStore>
    @Inject lateinit var recall: dagger.Lazy<app.localmind.assistant.data.recall.RecallIndex>
    @Inject lateinit var chatLocks: dagger.Lazy<app.localmind.assistant.data.chat.ChatLocks>
    @Inject lateinit var fileSealer: dagger.Lazy<app.localmind.assistant.data.files.FileSealer>
    // (1.96) Sends the Express's settings to the Lobster a little after they change.
    @Inject lateinit var expressSender: dagger.Lazy<app.localmind.assistant.data.edition.ExpressSender>

    // WorkManager starts on demand with Hilt's worker factory (the default initializer is removed
    // in the manifest), so workers such as the flashcard reminder get their dependencies injected.
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(if (Sealed.lost) NothingRuns else workerFactory).build()

    /** (2.97) The sealing key first of all: everything made after this may read or write a file of yours. */
    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(base)
        Sealed.install(java.io.File(noBackupFilesDir, "seal"), KeystoreWrapper())
        // (2.99) What you locked starts closed.
        Locks.install(filesDir, java.io.File(noBackupFilesDir, "locks"), app.localmind.assistant.data.files.KeystoreAuthKey(this), android.os.SystemClock::elapsedRealtime)
    }

    override fun onCreate() {
        if (Sealed.lost) SealLostActivity.guard(this)
        super.onCreate()
        // Crashes are noted in private storage for Settings → Diagnostics (nothing is sent).
        app.localmind.assistant.data.diagnostics.Diagnostics.install(this)
        // (2.97) Without the key, nothing else starts: tidying and keeping in step would act on empty stores.
        if (Sealed.lost) return
        AppShortcuts.publish(this)
        app.localmind.assistant.data.backup.AutoBackup.schedule(this, autoBackup.state.value.enabled)
        // (2.10) The Express's summaries are written while charging, with the app closed too.
        app.localmind.assistant.data.edition.ExpressWriting.schedule(this)
        // Keep the daily review reminder scheduled (or cancelled) to match the setting.
        ReviewReminder.schedule(this, assistantSettings.reviewReminder.value, assistantSettings.reminderHour.value, replace = false)
        // Tidy photos left behind by deleted chats, in the background.
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO).launch {
            // (2.97) Goes on with sealing (or undoing it) where the last run was cut off.
            runCatching { fileSealer.get().start() }
            // (2.99) Anything locked that was open, or half way, when the app was last stopped. Before the photos are tidied.
            runCatching { chatLocks.get().putAway() }
            runCatching { Locks.tidy() }
            // (2.98) The chats are done as they open; the library now, not when it's next searched.
            runCatching { if (SealedDb.LIBRARY in SealedDb.waiting(this@LocalMindApp)) library.get().refresh() }
            // (3.0) Anything locked leaves Ask my tablet's index as it's locked; the index itself waits for its page.
            runCatching { recall.get().watch() }
            runCatching { if (SealedDb.RECALL in SealedDb.waiting(this@LocalMindApp)) recall.get().refresh() }
            runCatching { app.localmind.assistant.data.files.SharedCopies.clearOld(cacheDir) }
            runCatching { attachmentStore.cleanUp() }
            // (2.16) Projects, the calls, World and the pasted briefings left the app: their data goes, once.
            runCatching { app.localmind.assistant.data.retired.RetiredData.clear(filesDir) }
        }
        // (1.89) Whatever the Lobster brought from your other devices, merged as the app opens.
        androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.addObserver(object : androidx.lifecycle.DefaultLifecycleObserver {
            override fun onStart(owner: androidx.lifecycle.LifecycleOwner) {
                Locks.back()
                deviceSync.get().syncSoon()
                expressSender.get().start()
            }
            // (2.98) What was just changed in settings is on the disk before the app may be closed.
            override fun onStop(owner: androidx.lifecycle.LifecycleOwner) {
                // (2.99) Left, or the screen went off: what's open locks in a minute.
                Locks.left()
                app.localmind.assistant.data.files.SealedPrefs.settle()
            }
        })
    }
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var appearance: AppearanceStore
    @Inject lateinit var chineseStyleStore: ChineseStyleStore
    @Inject lateinit var assistantSettings: AssistantSettingsStore
    @Inject lateinit var askInbox: AskInbox

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // (1.76) Only a bubble opens a chat this way; the app is never told to act as one.
        intent?.removeExtra(app.localmind.assistant.ui.chat.BUBBLE_CONVERSATION)
        intent?.removeExtra(app.localmind.assistant.ui.chat.BUBBLE_TUTOR)
        if (savedInstanceState == null) handleAsk(intent)
        enableEdgeToEdge()
        // Read once, here rather than inside the content (lint: StateFlowValueCalledInComposition):
        // the setting decides where a fresh start lands, and changing it waits for the next start.
        val startAtHome = assistantSettings.openToHome.value
        setContent {
            val mode by appearance.mode.collectAsStateWithLifecycle()
            val privacyScreen by appearance.privacyScreen.collectAsStateWithLifecycle()
            val fullScreen by appearance.fullScreen.collectAsStateWithLifecycle()
            val compactRail by appearance.compactRail.collectAsStateWithLifecycle()
            val chineseStyle by chineseStyleStore.style.collectAsStateWithLifecycle()
            val thinking by assistantSettings.thinking.collectAsStateWithLifecycle()
            val colors = resolveColors(mode)
            // (2.77) A page that asks for the whole screen (Writing's full screen).
            val immersive = remember { app.localmind.assistant.ui.common.ImmersiveState() }

            // Privacy screen: no screenshots or recordings, and a blank card in Recents.
            // (2.99) And while something locked is open, whatever that setting says.
            val locks by Locks.status.collectAsStateWithLifecycle()
            val secure = privacyScreen || locks.open
            DisposableEffect(secure) {
                if (secure) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                onDispose { }
            }

            // Full screen: the status bar and the tablet's taskbar hide; a swipe from the edge shows them for a moment.
            // (2.77) So do they while a page asks for the whole screen.
            val barsHidden = fullScreen || immersive.on
            DisposableEffect(barsHidden) {
                WindowInsetsControllerCompat(window, window.decorView).apply {
                    if (barsHidden) {
                        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                        hide(WindowInsetsCompat.Type.systemBars())
                    } else {
                        show(WindowInsetsCompat.Type.systemBars())
                    }
                }
                onDispose { }
            }

            // Dark icons on the white theme, light icons on OLED black.
            DisposableEffect(colors.isDark) {
                val transparent = android.graphics.Color.TRANSPARENT
                val style = if (colors.isDark) SystemBarStyle.dark(transparent)
                else SystemBarStyle.light(transparent, transparent)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose { }
            }

            SlothTheme(colors) {
                // Chinese characters in replies are drawn at the size chosen in Settings → Chinese.
                CompositionLocalProvider(
                    LocalChineseScale provides chineseStyle.charScale,
                    app.localmind.assistant.ui.common.LocalImmersive provides immersive
                ) {
                    // (2.1) One Ask sheet for every screen.
                    app.localmind.assistant.ui.ask.AskHost {
                        SlothRoot(
                            themeMode = mode,
                            onThemeModeChange = appearance::set,
                            privacyScreen = privacyScreen,
                            onPrivacyScreenChange = appearance::setPrivacyScreen,
                            fullScreen = fullScreen,
                            onFullScreenChange = appearance::setFullScreen,
                            compactRail = compactRail,
                            onCompactRailChange = appearance::setCompactRail,
                            chineseStyle = chineseStyle,
                            onChineseScriptChange = chineseStyleStore::setScript,
                            onRomanizationChange = chineseStyleStore::setRomanization,
                            onCharScaleChange = chineseStyleStore::setCharScale,
                            thinking = thinking,
                            onThinkingChange = assistantSettings::setThinking,
                            askInbox = askInbox,
                            startAtHome = startAtHome
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleAsk(intent)
    }

    /** Text forwarded by [AskActivity], or a home-screen shortcut. */
    private fun handleAsk(intent: Intent?) {
        when (intent?.action) {
            ACTION_ASK -> intent.getStringExtra(EXTRA_ASK_TEXT)?.takeIf { it.isNotBlank() }
                ?.let { askInbox.post(LaunchRequest.Ask(it)) }
            // (1.99) "Look up in Wikipedia" from another app's selection.
            ACTION_WIKI -> intent.getStringExtra(EXTRA_ASK_TEXT)?.takeIf { it.isNotBlank() }
                ?.let { askInbox.post(LaunchRequest.Wikipedia(it.take(200))) }
            ACTION_SHORTCUT -> {
                val target = intent.getStringExtra(EXTRA_TARGET).orEmpty()
                when {
                    target == AppShortcuts.TARGET_FLASHCARDS -> askInbox.post(LaunchRequest.Flashcards)
                    target == AppShortcuts.TARGET_LOBSTER -> askInbox.post(LaunchRequest.Lobster)
                    target == AppShortcuts.TARGET_EXPRESS -> askInbox.post(LaunchRequest.Express)
                    target.startsWith(AppShortcuts.TARGET_PERSONA_PREFIX) ->
                        askInbox.post(LaunchRequest.StartChat(target.removePrefix(AppShortcuts.TARGET_PERSONA_PREFIX)))
                    target.startsWith(BubbleRules.TUTOR_PREFIX) ->
                        BubbleRules.validId(target.removePrefix(BubbleRules.TUTOR_PREFIX))
                            ?.let { askInbox.post(LaunchRequest.OpenTutor(it)) }
                    target == BubbleRules.NOTES_TARGET -> askInbox.post(LaunchRequest.OpenNotes(null))
                    target.startsWith(BubbleRules.NOTE_PREFIX) ->
                        BubbleRules.validId(target.removePrefix(BubbleRules.NOTE_PREFIX))
                            ?.let { askInbox.post(LaunchRequest.OpenNotes(it)) }
                    target.startsWith(BubbleRules.SHORTCUT_PREFIX) ->
                        BubbleRules.validId(target.removePrefix(BubbleRules.SHORTCUT_PREFIX))
                            ?.let { askInbox.post(LaunchRequest.OpenChat(it)) }
                }
            }
            // (2.27) The screen check, in debug builds only (BuildConfig.DEBUG is a constant, so
            // a release build has no such branch). Only a page's name is taken, and only a known one.
            ACTION_SCREEN_CHECK -> if (BuildConfig.DEBUG) {
                intent.getStringExtra(EXTRA_TARGET)?.takeIf { it in screenCheckTargets() }
                    ?.let { askInbox.post(LaunchRequest.OpenScreen(it)) }
            }
        }
    }

    companion object {
        const val ACTION_ASK = "app.localmind.assistant.ASK"
        const val ACTION_WIKI = "app.localmind.assistant.WIKI"
        const val EXTRA_ASK_TEXT = "ask_text"
        const val ACTION_SHORTCUT = "app.localmind.assistant.SHORTCUT"
        const val EXTRA_TARGET = "target"
        const val ACTION_SCREEN_CHECK = "app.localmind.assistant.SCREEN_CHECK"

        /** (2.27) Every page, by name, for the screen check. */
        fun screenCheckTargets(): List<String> = Destination.entries.map { it.name }
    }
}

/** (2.82) Where a phone's bar shows: the four places, Today (and the fifth you chose, worked out where it's drawn). */
private val BAR_PLACES = setOf(Destination.HOME, Destination.TODAY, Destination.LEARN, Destination.KNOW, Destination.CHAT)

private enum class Destination { HOME, LEARN, KNOW, CHAT, PERSONAS, MODELS, BENCHMARK, SAFETY, SETTINGS, FLASHCARDS, DICTIONARY, LIBRARY, NOTES, LOBSTER, READER, DESK, CORE, BOOKS, EDITION, ATLAS, MUSIC, SPORTS, CALC, ECON, PHOTO, PINYIN, SEARCH, DEVICES, PRACTICE, WIKI, CODE, WRITE, ASK, TODAY, SUGGEST }

/**
 * (1.73) Which place a screen belongs to, for the rail and the bar. Models, Personas, the benchmark
 * and Settings belong to none: Settings is marked instead. (1.74) Markets and Sports are Know's
 * "The world"; the calculator and the Lobster are Home's (pinned there).
 */
private fun placeOf(d: Destination): Place? = when (d) {
    Destination.HOME, Destination.LOBSTER, Destination.CALC -> Place.HOME
    Destination.TODAY, Destination.SUGGEST -> Place.TODAY
    Destination.CHAT -> Place.CHATS
    Destination.LEARN, Destination.FLASHCARDS, Destination.DICTIONARY, Destination.CORE, Destination.MUSIC, Destination.PHOTO,
    Destination.PINYIN, Destination.PRACTICE, Destination.CODE -> Place.LEARN
    Destination.KNOW, Destination.LIBRARY, Destination.BOOKS, Destination.NOTES, Destination.EDITION, Destination.ATLAS, Destination.WIKI,
    Destination.READER, Destination.DESK, Destination.SPORTS, Destination.ECON, Destination.WRITE, Destination.ASK -> Place.KNOW
    Destination.PERSONAS, Destination.MODELS, Destination.BENCHMARK, Destination.SAFETY, Destination.SETTINGS, Destination.SEARCH,
    Destination.DEVICES -> null
}

/** Screens under Settings: the rail marks Settings while one is open. */
private fun underSettings(d: Destination): Boolean =
    d == Destination.SETTINGS || d == Destination.MODELS || d == Destination.PERSONAS || d == Destination.BENCHMARK ||
        d == Destination.SAFETY || d == Destination.DEVICES

/**
 * Home (or the last chat, per Settings) on a fresh start. Screens open on top of each other and
 * Back returns to where you came from; from the chat, Back goes Home; from Home it leaves.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SlothRoot(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    privacyScreen: Boolean,
    onPrivacyScreenChange: (Boolean) -> Unit,
    fullScreen: Boolean,
    onFullScreenChange: (Boolean) -> Unit,
    compactRail: Boolean,
    onCompactRailChange: (Boolean) -> Unit,
    chineseStyle: ChineseStyle,
    onChineseScriptChange: (ChineseScript) -> Unit,
    onRomanizationChange: (Boolean) -> Unit,
    onCharScaleChange: (Float) -> Unit,
    thinking: Boolean,
    onThinkingChange: (Boolean) -> Unit,
    askInbox: AskInbox,
    startAtHome: Boolean
) {
    val first = if (startAtHome) Destination.HOME else Destination.CHAT
    // Back stack of screen names, saved as one string so it survives rotation and restarts.
    var savedStack by rememberSaveable { mutableStateOf(first.name) }
    val stack: List<String> = savedStack.split(',')
        .filter { name -> Destination.entries.any { it.name == name } }
        .ifEmpty { listOf(first.name) }
    // (1.69) Each screen keeps its place (scroll, tabs, what's open) while it's in the stack, so
    // Back lands where you were; a screen that leaves the stack starts fresh next time.
    val saved = rememberSaveableStateHolder()
    fun setStack(value: List<String>) {
        stack.filter { it !in value }.forEach { saved.removeState(it) }
        savedStack = value.joinToString(",")
    }
    val destination = Destination.valueOf(stack.last())
    val chatViewModel: ChatViewModel = hiltViewModel()
    // (1.82) The same one the Notes page uses, so a note can be opened from a bubble.
    val notesViewModel: NotesViewModel = hiltViewModel()
    fun navigate(to: Destination) {
        if (to == destination) return
        // Opening something already in the stack returns to it rather than piling up copies.
        val at = stack.indexOf(to.name)
        setStack(if (at >= 0) stack.take(at + 1) else stack + to.name)
    }
    val goBack: () -> Unit = {
        when {
            stack.size > 1 -> setStack(stack.dropLast(1))
            destination != Destination.HOME -> setStack(listOf(Destination.HOME.name))
        }
    }
    // Leaving a chat for something it opened (Personas → "chat with") lands back in the chat.
    val goToChat: () -> Unit = { navigate(Destination.CHAT) }
    val goHome = goBack
    // (1.62) Econometrics is reached from the calculator's tools; back from it, the tools are open again.
    var calcTools by rememberSaveable { mutableStateOf(false) }

    // (1.99) Wikipedia: one for the whole app, so a place, a story's place, a word selected in
    // another app or a chat's source opens there; its own reader, so the Reader keeps its text.
    val wikiVm: app.localmind.assistant.ui.wiki.WikiViewModel = hiltViewModel()
    val wikiReader: ReaderViewModel = hiltViewModel(key = "wiki")
    val wikiFiles by wikiVm.files.collectAsStateWithLifecycle()
    val lookUpWiki: (String) -> Unit = { text ->
        wikiVm.lookUp(text)
        navigate(Destination.WIKI)
    }
    // Offered from the Atlas and the Express only when there's a Wikipedia file to read.
    val wikiOrNull: ((String) -> Unit)? = if (wikiFiles.isNullOrEmpty()) null else lookUpWiki

    // "Ask SlothLlama" from another app, or a home-screen shortcut.
    val pendingLaunch by askInbox.pending.collectAsStateWithLifecycle()
    LaunchedEffect(pendingLaunch) {
        when (val request = askInbox.take()) {
            is LaunchRequest.Ask -> {
                navigate(Destination.CHAT)
                chatViewModel.askAbout(request.text)
            }
            is LaunchRequest.StartChat -> {
                navigate(Destination.CHAT)
                chatViewModel.startConversationWith(request.personaId)
            }
            LaunchRequest.Flashcards -> navigate(Destination.FLASHCARDS)
            is LaunchRequest.Shared -> {
                navigate(Destination.CHAT)
                chatViewModel.receiveShare(request.prompt, request.photo, request.document, request.personaId, send = request.send)
            }
            LaunchRequest.Lobster -> navigate(Destination.LOBSTER)
            LaunchRequest.Express -> navigate(Destination.EDITION)
            is LaunchRequest.OpenChat -> {
                navigate(Destination.CHAT)
                chatViewModel.selectConversation(request.conversationId)
            }
            is LaunchRequest.OpenTutor -> {
                navigate(Destination.CHAT)
                chatViewModel.openTutor(request.personaId)
            }
            is LaunchRequest.OpenNotes -> {
                navigate(Destination.NOTES)
                request.notebook?.let(notesViewModel::pickNotebook)
                request.noteId?.let(notesViewModel::open)
            }
            is LaunchRequest.Wikipedia -> lookUpWiki(request.text)
            is LaunchRequest.OpenScreen -> Destination.entries.firstOrNull { it.name == request.name }?.let(::navigate)
            null -> Unit
        }
    }

    BackHandler(enabled = destination != Destination.HOME, onBack = goBack)

    // The SlothLobster shows up on Home and in the chat list once it's switched on.
    val lobster: LobsterViewModel = hiltViewModel()
    val lobsterState by lobster.state.collectAsStateWithLifecycle()
    val openLobster: (() -> Unit)? = if (lobsterState.enabled) ({ navigate(Destination.LOBSTER) }) else null
    // (1.91) The tutor loop: habits worth a card light up Practice on Learn.
    val practice: app.localmind.assistant.ui.practice.PracticeViewModel = hiltViewModel()
    val practiceWorth by practice.worth.collectAsStateWithLifecycle()
    LaunchedEffect(lobsterState.enabled) {
        if (lobsterState.enabled) lobster.refresh()
    }
    // SlothDesk's ideas and calculators: one for the whole app, so a Trader card saved from a chat lands in its editor.
    val trading: TradingViewModel = hiltViewModel()
    // (1.59) A question about the graph, an equation or a regression, ready in the maths tutor's box.
    // (2.1) The calculator's and Econometrics' questions, written from the app's own numbers, go
    // through the one Ask: the maths tutor first, the question in the box to edit or send.
    val askSheet = app.localmind.assistant.ui.ask.LocalAsk.current
    val askTutor: (String) -> Unit = { prompt ->
        askSheet.open(
            app.localmind.assistant.ui.ask.AskSubject(
                place = "maths", about = "the maths", draft = prompt,
                suggested = app.localmind.assistant.domain.persona.BuiltInPersonas.MATHS_TUTOR.id,
                toChat = { who, q ->
                    chatViewModel.startConversationWith(who)
                    chatViewModel.onInputTextChanged(q)
                    if (q.isNotBlank()) chatViewModel.sendMessage()
                    goToChat()
                }
            )
        )
    }
    // SlothBooks: one for the whole app, so a gist saved from a Librarian chat finds its book.
    val books: app.localmind.assistant.ui.books.BooksViewModel = hiltViewModel()
    // The edition: one for the whole app, so a desk persona's reply from a chat lands on its edition.
    val edition: app.localmind.assistant.ui.edition.EditionViewModel = hiltViewModel()
    val deskAsk by edition.pendingDesk.collectAsStateWithLifecycle()
    // The Express's own reader for stories read clean: its own instance, so the Reader screen's
    // open text is left alone.
    val expressReader: app.localmind.assistant.ui.reader.ReaderViewModel = hiltViewModel(key = "express")
    // "Read it clean in SlothLlama" from the Lobster's Chrome tab: to the Express, which opens it.
    val expressAsk by edition.openAsk.collectAsStateWithLifecycle()
    LaunchedEffect(expressAsk) {
        if (expressAsk != null) navigate(Destination.EDITION)
    }
    // The Atlas: one for the whole app, so a place in a story or an article opens on its map.
    val atlas: app.localmind.assistant.ui.atlas.AtlasViewModel = hiltViewModel()
    val showPlace: (app.localmind.assistant.domain.atlas.PlaceHit) -> Unit = { hit ->
        atlas.focusPlace(hit)
        navigate(Destination.ATLAS)
    }
    val rootScope = androidx.compose.runtime.rememberCoroutineScope()
    // The reader: one for the whole app, so Back from a chat it opened returns to the same text.
    val reader: ReaderViewModel = hiltViewModel()
    val read: (ReaderSource, String) -> Unit = { source, ref ->
        reader.open(source, ref)
        navigate(Destination.READER)
    }
    // (1.99) A source under a reply opens: a Wikipedia article in Wikipedia, a document in the reader.
    val openSource: (app.localmind.assistant.domain.attachments.LibraryPassage) -> Unit = { p ->
        val wikiFile = wikiFiles.orEmpty().firstOrNull { it.title == p.where }
        val doc = reader.libraryItems.value.orEmpty().firstOrNull {
            it.kind == app.localmind.assistant.data.library.LibraryKind.DOCUMENT && it.name == p.title
        }
        if (wikiFile != null) {
            wikiVm.lookUp(p.title, wikiFile.lang)
            navigate(Destination.WIKI)
        } else if (doc != null) {
            read(ReaderSource.LIBRARY, doc.id.toString())
        }
    }
    fun withCatch(fileName: String, action: (app.localmind.assistant.data.lobster.CaughtItem) -> Unit) {
        lobsterState.catch.firstOrNull { it.fileName == fileName }?.let(action)
    }

    // (1.73) The five places on every screen: a rail on the left everywhere but a phone held
    // upright, which gets them as a bar along the bottom. A place opens on top of Home, so Back
    // from it returns Home; tapping the place you're in returns to its first page.
    val room = windowRoom()
    val railed = room != Room.PHONE
    val cardsVm: FlashcardsViewModel = hiltViewModel()
    val cardsDue = cardsVm.uiState.collectAsStateWithLifecycle().value.dueCount
    val paperNow by edition.latest.collectAsStateWithLifecycle()
    val freshPaper = paperNow?.takeIf { System.currentTimeMillis() - it.edition.made < 20L * 60 * 60 * 1000 }
    val unreadNews = freshPaper
        ?.let { it.stories.size - it.readCount }?.takeIf { it > 0 } ?: 0
    val counts = mapOf(Place.LEARN to cardsDue, Place.KNOW to unreadNews)
    val openPlace: (Place) -> Unit = { p ->
        // (1.75) Chats again while a chat is open shows the list (beside it on a wide screen, it
        // already is): the place's first page, as for the others.
        if (p == Place.CHATS && destination == Destination.CHAT) {
            chatViewModel.setDrawerOpen(true)
        } else {
            val to = when (p) {
                Place.HOME -> null
                Place.TODAY -> Destination.TODAY
                Place.CHATS -> Destination.CHAT
                Place.LEARN -> Destination.LEARN
                Place.KNOW -> Destination.KNOW
            }
            setStack(listOfNotNull(Destination.HOME.name, to?.name))
        }
    }
    // (1.86) Search everything, over Home: Back returns there. (2.4) Beside the rail it opens as a
    // sheet over the page you're on instead, and closing it leaves you there.
    var searchSheet by rememberSaveable { mutableStateOf(false) }
    val openSearch: () -> Unit = {
        if (railed) searchSheet = true else setStack(listOf(Destination.HOME.name, Destination.SEARCH.name))
    }
    // Turned upright with the sheet open: the search carries on as a page.
    LaunchedEffect(railed) {
        if (!railed && searchSheet) {
            searchSheet = false
            setStack(listOf(Destination.HOME.name, Destination.SEARCH.name))
        }
    }
    val searchVm: app.localmind.assistant.ui.search.SearchViewModel = hiltViewModel()
    val wordsVm: app.localmind.assistant.ui.words.WordsViewModel = hiltViewModel()
    // A result opens where it lives, over Search, so Back returns to the results.
    val openHit: (app.localmind.assistant.domain.search.SearchHit) -> Unit = { hit ->
        when (hit.kind) {
            app.localmind.assistant.domain.search.SearchKind.NOTE -> {
                notesViewModel.open(hit.id)
                navigate(Destination.NOTES)
            }
            app.localmind.assistant.domain.search.SearchKind.CHAT -> {
                chatViewModel.selectConversation(hit.id)
                navigate(Destination.CHAT)
            }
            app.localmind.assistant.domain.search.SearchKind.BOOK -> {
                books.showBook(hit.id)
                navigate(Destination.BOOKS)
            }
            app.localmind.assistant.domain.search.SearchKind.DOCUMENT -> read(ReaderSource.LIBRARY, hit.id)
            app.localmind.assistant.domain.search.SearchKind.WORD -> {
                wordsVm.open(app.localmind.assistant.domain.words.WordLanguage.MANDARIN, hit.id)
                navigate(Destination.DICTIONARY)
            }
            app.localmind.assistant.domain.search.SearchKind.CARD -> navigate(Destination.FLASHCARDS)
            app.localmind.assistant.domain.search.SearchKind.PLACE -> {
                atlas.focus(hit.id)
                navigate(Destination.ATLAS)
            }
        }
    }
    // (3.0) Ask my tablet: one for the whole app, so Back from a source returns to its answer.
    val askTabletVm: app.localmind.assistant.ui.recall.AskTabletViewModel = hiltViewModel()
    // Everywhere, unless it's asked from a place: what was picked last time isn't meant now.
    val askTablet: (String) -> Unit = { q -> askTabletVm.look(null); if (q.isNotBlank()) askTabletVm.ask(q); navigate(Destination.ASK) }
    val askNotes: (String) -> Unit = { q ->
        askTabletVm.look(app.localmind.assistant.domain.recall.RecallPlace.NOTES)
        if (q.isNotBlank()) askTabletVm.ask(q)
        navigate(Destination.ASK)
    }
    val writingVm: app.localmind.assistant.ui.write.WritingViewModel = hiltViewModel()
    val openRecalled: (RecallRef, String) -> Unit = { ref, passage ->
        when (ref) {
            is RecallRef.OfNote -> { notesViewModel.open(ref.id); navigate(Destination.NOTES) }
            is RecallRef.OfChat -> { chatViewModel.selectConversation(ref.id); navigate(Destination.CHAT) }
            is RecallRef.OfDraft -> { writingVm.openAt(ref.project, ref.doc); navigate(Destination.WRITE) }
            is RecallRef.OfCard -> { books.showBook(ref.book); navigate(Destination.BOOKS) }
            is RecallRef.OfHighlight -> navigate(Destination.BOOKS)
            is RecallRef.OfPage -> { reader.open(ReaderSource.LATER, ref.id, passage = passage); navigate(Destination.READER) }
            // A paper at its page; a document that isn't a PDF on the shelf, in the reader at the passage.
            is RecallRef.OfDocument ->
                if (books.openPassage(ref.id, ref.passage)) navigate(Destination.BOOKS)
                else { reader.open(ReaderSource.LIBRARY, ref.id.toString(), passage = passage); navigate(Destination.READER) }
        }
    }
    // (3.0.2) A passage a chat found in what you keep opens where it lives, as Ask my tablet's sources do.
    val openPassage: (app.localmind.assistant.domain.attachments.LibraryPassage) -> Unit = { p ->
        RecallRef.of(p.ref)?.let { openRecalled(it, p.text) } ?: openSource(p)
    }
    // "Open in Notes" and the like: the kind's own page, searching the same words.
    val seeAll: (app.localmind.assistant.domain.search.SearchKind, String) -> Unit = { kind, q ->
        when (kind) {
            app.localmind.assistant.domain.search.SearchKind.NOTE -> {
                notesViewModel.pickNotebook(app.localmind.assistant.domain.notes.NoteRules.ALL)
                notesViewModel.search(q)
                navigate(Destination.NOTES)
            }
            app.localmind.assistant.domain.search.SearchKind.WORD -> {
                wordsVm.closeAll()
                wordsVm.onQuery(q)
                navigate(Destination.DICTIONARY)
            }
            app.localmind.assistant.domain.search.SearchKind.PLACE -> {
                atlas.search(q)
                navigate(Destination.ATLAS)
            }
            else -> Unit
        }
    }
    val openSettings: () -> Unit = { setStack(listOf(Destination.HOME.name, Destination.SETTINGS.name)) }
    // (2.83) A command from Search: a page opened as its tile or menu would, or one of the gear's
    // settings. None of them sends or acts outside the app.
    val runCommand: (String) -> Unit = { id ->
        when (id) {
            "do:new-chat" -> { chatViewModel.createNewConversation(); goToChat() }
            "do:compact-rail" -> onCompactRailChange(!compactRail)
            "do:theme-dark" -> onThemeModeChange(ThemeMode.OLED)
            "do:theme-light" -> onThemeModeChange(ThemeMode.LIGHT)
            "go:SETTINGS" -> openSettings()
            "go:HOME" -> setStack(listOf(Destination.HOME.name))
            "go:READER" -> { reader.close(); navigate(Destination.READER) }
            "go:CALC" -> { calcTools = false; navigate(Destination.CALC) }
            else -> Destination.entries.firstOrNull { "go:" + it.name == id }?.let { navigate(it) }
        }
    }
    // (1.74) The fifth place, chosen in Settings → Home: Settings to start. The Lobster's slot
    // falls back to Settings while the Lobster is off.
    val homePrefsVm: app.localmind.assistant.ui.home.HomeViewModel = hiltViewModel()
    val homeSettings by homePrefsVm.settings.collectAsStateWithLifecycle()
    val chosen = homeSettings.barSlot.takeIf { it != BarSlot.LOBSTER || openLobster != null } ?: BarSlot.SETTINGS
    fun openFromSlot(to: Destination) = setStack(listOf(Destination.HOME.name, to.name))
    val slot = NavSlot(
        chosen.label, slotIcon(chosen),
        selected = when (chosen) {
            BarSlot.SETTINGS -> underSettings(destination)
            BarSlot.SEARCH -> destination == Destination.SEARCH
            BarSlot.CALCULATOR -> destination == Destination.CALC
            BarSlot.NOTES -> destination == Destination.NOTES
            BarSlot.MARKETS -> destination == Destination.DESK
            BarSlot.LOBSTER -> destination == Destination.LOBSTER
            BarSlot.TODAY -> destination == Destination.TODAY
        },
        onClick = when (chosen) {
            BarSlot.SETTINGS -> openSettings
            BarSlot.SEARCH -> openSearch
            BarSlot.CALCULATOR -> ({ calcTools = false; openFromSlot(Destination.CALC) })
            BarSlot.NOTES -> ({ openFromSlot(Destination.NOTES) })
            BarSlot.MARKETS -> ({ openFromSlot(Destination.DESK) })
            BarSlot.LOBSTER -> ({ openFromSlot(Destination.LOBSTER) })
            BarSlot.TODAY -> ({ openFromSlot(Destination.TODAY) })
        }
    )
    // While your fifth place is open, it's the one marked, not the place it belongs to.
    // (3.0.4) Today is on the rail itself; a phone's bar has no Today of its own, so there it's Home's.
    val current = when {
        railed && placeOf(destination) == Place.TODAY -> Place.TODAY
        slot.selected && chosen != BarSlot.SETTINGS -> null
        else -> placeOf(destination).let { if (it == Place.TODAY) Place.HOME else it }
    }
    // The camera's preview has the screen to itself; (2.77) so does a page that asks for it.
    val immersive = app.localmind.assistant.ui.common.LocalImmersive.current?.on == true
    val navShown = destination != Destination.PHOTO && !immersive
    // (2.87) Write asks the rail alone to step aside (upright, or while you type).
    val railAside = app.localmind.assistant.ui.common.LocalImmersive.current?.railAside == true
    val keyboardUp = WindowInsets.isImeVisible
    // (2.82) On a phone the bar is for the places (Home, Chats, Learn, Know and your fifth): a
    // page you went into has its back arrow and the screen's whole height, as Android's own
    // apps do. Beside the rail nothing changes.
    val atAPlace = destination in BAR_PLACES || slot.selected
    val barShown = !railed && navShown && !keyboardUp && atAPlace

    // Every page stays clear of the navigation bar and a tablet's taskbar (they draw over the app
    // edge to edge); padding here also covers pages, snackbars and buttons that don't pad themselves.
    var crashReportOpen by remember { mutableStateOf(false) }
    if (crashReportOpen) app.localmind.assistant.ui.settings.CrashReportDialog(onDismiss = { crashReportOpen = false })
    // (2.83) Ctrl+K opens Search everything (the command palette) from anywhere, with a keyboard.
    Box(
        Modifier.fillMaxSize().background(P.Canvas).navigationBarsPadding().onPreviewKeyEvent { e ->
            val k = e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown && e.isCtrlPressed && e.key == androidx.compose.ui.input.key.Key.K
            if (k) openSearch()
            k
        }
    ) {
        Row(Modifier.fillMaxSize()) {
            if (railed && navShown && !railAside) {
                SlothRail(
                    current = current, settingsOpen = underSettings(destination), counts = counts,
                    compact = room == Room.PHONE_SIDEWAYS,
                    slot = slot.takeIf { chosen != BarSlot.SETTINGS && chosen != BarSlot.SEARCH && chosen != BarSlot.TODAY },
                    onPlace = openPlace, onSearch = openSearch, onSettings = openSettings,
                    modifier = Modifier.statusBarsPadding(),
                    searchOpen = destination == Destination.SEARCH || searchSheet,
                    labels = !compactRail,
                    settingsMenu = buildList {
                        add(RailMenuItem("Settings", openSettings))
                        ThemeMode.entries.forEachIndexed { i, mode ->
                            add(RailMenuItem(mode.label, { onThemeModeChange(mode) }, checked = themeMode == mode, section = if (i == 0) "Look" else null))
                        }
                        add(RailMenuItem("Compact rail", { onCompactRailChange(!compactRail) }, checked = compactRail))
                        add(RailMenuItem("Models", { navigate(Destination.MODELS) }, section = "Behind Settings"))
                        add(RailMenuItem("Personas", { navigate(Destination.PERSONAS) }))
                        // (2.26.1) Outside Settings, so a crash there can still be read and copied.
                        add(RailMenuItem("Crash report", { crashReportOpen = true }))
                    },
                    onNewChat = {
                        chatViewModel.createNewConversation()
                        goToChat()
                    }
                )
            }
            // (2.3) Beside the rail, the page sits in a rounded sheet, as in SlothLobster: the gap,
            // not a line, divides them. Inside the sheet the theme's canvas is the sheet, so every
            // page painting "the background" paints the sheet. The theme is provided either way (on
            // a phone with its own colours), so turning the phone doesn't rebuild the page.
            val sheeted = railed && navShown
            val pageColors = LocalSlothColors.current
            Column(Modifier.weight(1f).fillMaxHeight()) {
                // (1.73.1) Clipped to its own bounds: the chat's drawer waits just off this area's
                // left edge, and unclipped it was drawn over the rail.
                Box(
                    Modifier.weight(1f).fillMaxWidth().then(
                        if (sheeted) {
                            Modifier.statusBarsPadding()
                                // (2.87) With the rail aside, the sheet keeps the same gap on its left.
                                .padding(start = if (railAside) SharedLook.SheetGap else 0.dp, top = 4.dp, end = SharedLook.SheetGap, bottom = SharedLook.SheetGap)
                                .clip(RoundedCornerShape(SharedLook.SheetCorner))
                                .background(P.Sheet)
                        } else {
                            Modifier.clipToBounds()
                        }
                    )
                ) {
                    SlothTheme(if (sheeted) pageColors.inSheet() else pageColors) {
                    CompositionLocalProvider(LocalRailShown provides (railed && navShown)) {
                    Crossfade(targetState = destination, animationSpec = tween(180), label = "destination") { screen ->
                        // (1.69) Every screen but the chat (which places its composer over the keyboard
                        // itself) is kept clear of the keyboard, so a field near the bottom stays in view.
                        saved.SaveableStateProvider(screen.name) {
                        Box(if (screen == Destination.CHAT) Modifier.fillMaxSize() else Modifier.fillMaxSize().imePadding()) {
                        when (screen) {
                            Destination.HOME, Destination.LEARN, Destination.KNOW -> HomeRoute(
                                page = placeOf(screen) ?: Place.HOME,
                                railed = railed,
                                chatViewModel = chatViewModel,
                                script = chineseStyle.script,
                                onOpenChat = goToChat,
                                onOpenChats = {
                                    chatViewModel.setDrawerOpen(true)
                                    goToChat()
                                },
                                onFlashcards = { navigate(Destination.FLASHCARDS) },
                                onDictionary = { navigate(Destination.DICTIONARY) },
                                onCoreWords = { navigate(Destination.CORE) },
                                onPinyin = { navigate(Destination.PINYIN) },
                                onPractice = { navigate(Destination.PRACTICE) },
                                practiceWorth = practiceWorth.size,
                                onPersonas = { navigate(Destination.PERSONAS) },
                                onModels = { navigate(Destination.MODELS) },
                                onSettings = { navigate(Destination.SETTINGS) },
                                onBooks = { navigate(Destination.BOOKS) },
                                onEdition = { navigate(Destination.EDITION) },
                                onAtlas = { navigate(Destination.ATLAS) },
                                onMusic = { navigate(Destination.MUSIC) },
                                onCode = { navigate(Destination.CODE) },
                                onWriting = { navigate(Destination.WRITE) },
                                onSports = { navigate(Destination.SPORTS) },
                                onNotes = { navigate(Destination.NOTES) },
                                onAskTablet = { askTablet("") },
                                onToday = { navigate(Destination.TODAY) },
                                onCalc = { calcTools = false; navigate(Destination.CALC) },
                                onDesk = { navigate(Destination.DESK) },
                                onLater = {
                                    reader.close()
                                    navigate(Destination.READER)
                                },
                                onLobster = openLobster,
                                lobster = lobsterState.takeIf { it.enabled },
                                onSearch = openSearch
                            )
                            Destination.CHAT -> androidx.compose.runtime.CompositionLocalProvider(
                                app.localmind.assistant.ui.chat.components.LocalOpenSource provides openPassage
                            ) { ChatScreen(
                                viewModel = chatViewModel,
                                onOpenPersonas = { navigate(Destination.PERSONAS) },
                                onOpenModels = { navigate(Destination.MODELS) },
                                onOpenSettings = { navigate(Destination.SETTINGS) },
                                onOpenFlashcards = { navigate(Destination.FLASHCARDS) },
                                onOpenDictionary = { navigate(Destination.DICTIONARY) },
                                onOpenHome = { navigate(Destination.HOME) },
                                onOpenLibrary = { navigate(Destination.LIBRARY) },
                                onOpenNotes = { navigate(Destination.NOTES) },
                                onOpenLobster = openLobster,
                                onAskTablet = askTablet,
                                onSaveIdea = { reply ->
                                    // (2.58) An idea from a chat holding outside text keeps that mark.
                                    if (trading.draftFrom(reply, chatViewModel.holdsOutsideText())) navigate(Destination.DESK)
                                },
                                onSaveRule = { reply -> if (trading.offerRuleCard(reply, chatViewModel.holdsOutsideText())) navigate(Destination.DESK) },
                                onSaveGist = { reply ->
                                    val outside = chatViewModel.holdsOutsideText()
                                    rootScope.launch {
                                        app.localmind.assistant.ui.common.AppMessages.show(books.saveGistFrom(reply, outside))
                                    }
                                },
                                deskPersonaId = deskAsk?.second,
                                onKeepOnDesk = { reply ->
                                    rootScope.launch {
                                        app.localmind.assistant.ui.common.AppMessages.show(edition.keepDesk(reply))
                                    }
                                }
                            ) }
                            Destination.PERSONAS -> PersonasScreen(
                                viewModel = hiltViewModel<PersonasViewModel>(),
                                onChatWith = { personaId ->
                                    chatViewModel.startConversationWith(personaId)
                                    goToChat()
                                },
                                onBack = goHome,
                                defaultModelName = chatViewModel.uiState.collectAsStateWithLifecycle().value.activeModelName,
                                onModels = { navigate(Destination.MODELS) },
                                script = chineseStyle.script
                            )
                            Destination.MODELS -> ModelsScreen(
                                viewModel = hiltViewModel<ModelsViewModel>(), onBack = goHome,
                                onBenchmark = { navigate(Destination.BENCHMARK) },
                                onSafety = { navigate(Destination.SAFETY) }
                            )
                            // (2.57) The safety check, beside the benchmark.
                            Destination.SAFETY -> app.localmind.assistant.ui.models.SafetyCheckScreen(
                                viewModel = hiltViewModel<app.localmind.assistant.ui.models.SafetyCheckViewModel>(), onBack = goBack
                            )
                            Destination.BENCHMARK -> app.localmind.assistant.ui.models.BenchmarkScreen(
                                viewModel = hiltViewModel<app.localmind.assistant.ui.models.BenchmarkViewModel>(), onBack = goBack
                            )
                            Destination.FLASHCARDS -> FlashcardsScreen(viewModel = hiltViewModel<FlashcardsViewModel>(), onBack = goHome)
                            Destination.DICTIONARY -> DictionaryScreen(
                                viewModel = wordsVm, onBack = goHome,
                                onReadPhoto = { navigate(Destination.PHOTO) },
                                onPinyinTable = { navigate(Destination.PINYIN) }
                            )
                            Destination.PRACTICE -> app.localmind.assistant.ui.practice.PracticeScreen(
                                viewModel = practice, onBack = goBack,
                                scenarios = { app.localmind.assistant.ui.practice.ScenariosSection(onStart = practice::start) }
                            )
                            Destination.PINYIN -> app.localmind.assistant.ui.pinyin.PinyinTableScreen(
                                viewModel = hiltViewModel(), onBack = goBack
                            )
                            Destination.PHOTO -> app.localmind.assistant.ui.ocr.PhotoReadScreen(viewModel = hiltViewModel(), onBack = goBack)
                            Destination.CORE -> CoreWordsScreen(
                                viewModel = hiltViewModel<CoreWordsViewModel>(),
                                onBack = goHome,
                                onAsk = { language, prompt ->
                                    // The language's tutor, with the question in the box to send or edit.
                                    val tutor = tutorGroups(chatViewModel.uiState.value.personas)
                                        .firstOrNull { it.language == language }
                                        ?.let(::drillTutor)
                                    if (tutor != null) chatViewModel.startConversationWith(tutor.id) else chatViewModel.createNewConversation()
                                    chatViewModel.onInputTextChanged(prompt)
                                    goToChat()
                                }
                            )
                            // The Library (1.44) is one place: SlothBooks' tabs, and what the llama reads. From
                            // a chat's "Library" it opens on what the llama reads; from Home, on the shelf.
                            Destination.LIBRARY, Destination.BOOKS -> {
                                val reads = hiltViewModel<LibraryViewModel>()
                                app.localmind.assistant.ui.books.BooksScreen(
                                    viewModel = books, onBack = goHome,
                                    onNote = { n -> notesViewModel.open(n.id); navigate(Destination.NOTES) },
                                    // (2.1) From Home it opens on the tab you were on last.
                                    start = if (screen == Destination.LIBRARY) app.localmind.assistant.ui.books.BooksTab.READS else null,
                                    reads = {
                                        LibraryScreen(
                                            viewModel = reads, onBack = goHome, topBar = false,
                                            onRead = { id -> read(ReaderSource.LIBRARY, id.toString()) },
                                            onOpenWiki = { id ->
                                                wikiVm.setOnly(id)
                                                navigate(Destination.WIKI)
                                            }
                                        )
                                    }
                                )
                            }
                            Destination.SEARCH -> app.localmind.assistant.ui.search.SearchScreen(
                                viewModel = searchVm, onBack = goBack, onOpen = openHit, onSeeAll = seeAll, onCommand = runCommand, onAsk = askTablet
                            )
                            Destination.NOTES -> NotesScreen(
                                viewModel = notesViewModel,
                                onBack = goHome,
                                onRead = { id -> read(ReaderSource.NOTE, id) },
                                onAsk = askNotes,
                                onPaper = { s ->
                                    if (books.openAt(s.book, app.localmind.assistant.domain.books.PaperMarks.pageOf(s.page))) navigate(Destination.BOOKS)
                                    else app.localmind.assistant.ui.common.AppMessages.show("“${s.title}” isn't on your shelf any more.")
                                }
                            )
                            Destination.DEVICES -> app.localmind.assistant.ui.sync.DevicesScreen(
                                viewModel = hiltViewModel<app.localmind.assistant.ui.sync.DevicesViewModel>(),
                                onBack = { navigate(Destination.SETTINGS) },
                                onOpenLobster = { navigate(Destination.LOBSTER) }
                            )
                            Destination.LOBSTER -> LobsterScreen(
                                viewModel = lobster,
                                onBack = goHome,
                                onRead = { fileName -> read(ReaderSource.CATCH, fileName) },
                                onDesk = { navigate(Destination.DESK) },
                                onSports = { navigate(Destination.SPORTS) }
                            )
                            Destination.DESK -> DeskScreen(
                                viewModel = hiltViewModel<DeskViewModel>(),
                                trading = trading,
                                onBack = goHome,
                                onOpenLobster = { navigate(Destination.LOBSTER) },
                                onEconometrics = { navigate(Destination.ECON) }
                            )
                            Destination.EDITION -> app.localmind.assistant.ui.edition.EditionScreen(
                                viewModel = edition, reader = expressReader, onBack = goHome, onPlace = showPlace,
                                onNewIdea = { st ->
                                    trading.newPathIdea(listOf(st.title, st.outlet).filter { it.isNotBlank() }.joinToString(" · "))
                                    navigate(Destination.DESK)
                                },
                                onWikipedia = wikiOrNull
                            )
                            Destination.ATLAS -> app.localmind.assistant.ui.atlas.AtlasScreen(viewModel = atlas, onBack = goHome, onWikipedia = wikiOrNull)
                            Destination.WIKI -> app.localmind.assistant.ui.wiki.WikiScreen(
                                wiki = wikiVm, reader = wikiReader, onBack = goBack,
                                onLibrary = { navigate(Destination.LIBRARY) }, onPlace = showPlace
                            )
                            Destination.MUSIC -> app.localmind.assistant.ui.music.MusicScreen(viewModel = hiltViewModel(), onBack = goHome)
                            Destination.CODE -> app.localmind.assistant.ui.code.CodeScreen(viewModel = hiltViewModel(), onBack = goHome)
                            Destination.TODAY -> app.localmind.assistant.ui.today.TodayRoute(
                                notes = notesViewModel, flashcards = cardsVm, writing = writingVm, books = books,
                                lobster = lobsterState.takeIf { it.enabled }, paper = freshPaper,
                                onAsk = { askTablet("") },
                                onNotes = { navigate(Destination.NOTES) },
                                onFlashcards = { navigate(Destination.FLASHCARDS) },
                                onWrite = { navigate(Destination.WRITE) },
                                onBooks = { navigate(Destination.BOOKS) },
                                onLater = { id -> read(ReaderSource.LATER, id) },
                                onLobster = { navigate(Destination.LOBSTER) },
                                onPaper = { navigate(Destination.EDITION) },
                                onSuggestions = { navigate(Destination.SUGGEST) }
                            )
                            Destination.SUGGEST -> app.localmind.assistant.ui.suggest.SuggestScreen(viewModel = hiltViewModel(), onBack = goBack)
                            Destination.ASK -> app.localmind.assistant.ui.recall.AskTabletScreen(viewModel = askTabletVm, onBack = goBack, onOpen = { openRecalled(it.ref, it.text) })
                            Destination.WRITE -> app.localmind.assistant.ui.write.WritingScreen(viewModel = hiltViewModel(), onBack = goHome)
                            Destination.SPORTS -> app.localmind.assistant.ui.sports.SportsScreen(viewModel = hiltViewModel(), onBack = goHome)
                            Destination.CALC -> app.localmind.assistant.ui.calc.CalcScreen(
                                viewModel = hiltViewModel(), graphViewModel = hiltViewModel(), onBack = goHome,
                                // (1.59) A question about the graph or an equation, ready in the maths tutor's box.
                                onAskTutor = askTutor,
                                onEconometrics = { calcTools = true; navigate(Destination.ECON) },
                                toolsAtStart = calcTools
                            )
                            // (1.62) Econometrics: from the calculator's tools or SlothDesk's Calculators, never Home.
                            Destination.ECON -> app.localmind.assistant.ui.econ.EconScreen(
                                viewModel = hiltViewModel(), onBack = goBack, onAskTutor = askTutor,
                                onKeepOnDesk = { line ->
                                    trading.newPathIdea(line)
                                    navigate(Destination.DESK)
                                }
                            )
                            Destination.READER -> ReaderScreen(
                                viewModel = reader,
                                onBack = goHome,
                                onCatchToLibrary = { f -> withCatch(f, lobster::toLibrary) },
                                onCatchToNotes = { f -> withCatch(f, lobster::toNotes) },
                                onCatchDismiss = { f -> withCatch(f, lobster::dismiss) },
                                onPlace = showPlace
                            )
                            Destination.SETTINGS -> SettingsScreen(
                                themeMode = themeMode,
                                onThemeModeChange = onThemeModeChange,
                                privacyScreen = privacyScreen,
                                onPrivacyScreenChange = onPrivacyScreenChange,
                                fullScreen = fullScreen,
                                onFullScreenChange = onFullScreenChange,
                                compactRail = compactRail,
                                onCompactRailChange = onCompactRailChange,
                                chineseStyle = chineseStyle,
                                onChineseScriptChange = onChineseScriptChange,
                                onRomanizationChange = onRomanizationChange,
                                onCharScaleChange = onCharScaleChange,
                                thinking = thinking,
                                onThinkingChange = onThinkingChange,
                                onOpenModels = { navigate(Destination.MODELS) },
                                onOpenPersonas = { navigate(Destination.PERSONAS) },
                                onOpenLobster = { navigate(Destination.LOBSTER) },
                                onOpenDevices = { navigate(Destination.DEVICES) },
                                onBack = goHome
                            )
                        }
                        }
                        }
                    }
                    }
                    }
                }
                if (barShown) SlothBar(current, counts, slot, openPlace)
            }
        }
        // (2.4) Search everything as a sheet over the app, beside the rail.
        if (railed && searchSheet) {
            app.localmind.assistant.ui.common.FloatingSheet(onClose = { searchSheet = false }) {
                app.localmind.assistant.ui.search.SearchScreen(
                    viewModel = searchVm,
                    onBack = { searchSheet = false },
                    onOpen = { hit ->
                        searchSheet = false
                        openHit(hit)
                    },
                    onSeeAll = { kind, q ->
                        searchSheet = false
                        seeAll(kind, q)
                    },
                    onCommand = { id -> searchSheet = false; runCommand(id) },
                    onAsk = { q -> searchSheet = false; askTablet(q) }
                )
            }
        }
        // (1.69) The app's messages ("Copied", "Kept on the desk"), over the keyboard and clear of
        // the composer and the places' bar.
        app.localmind.assistant.ui.common.AppMessageHost(
            Modifier.align(androidx.compose.ui.Alignment.BottomCenter).imePadding()
                .padding(start = 16.dp, end = 16.dp, bottom = if (barShown) 148.dp else 80.dp)
        )
    }
}
