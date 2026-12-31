package app.localmind.assistant

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.activity.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.data.bubble.BubbleTabsStore
import app.localmind.assistant.data.bubble.ChatBubbles
import app.localmind.assistant.data.persona.ChineseStyleStore
import app.localmind.assistant.domain.bubble.BubbleRules
import app.localmind.assistant.domain.bubble.BubbleTab
import app.localmind.assistant.domain.bubble.BubbleTabRules
import app.localmind.assistant.domain.bubble.BubbleTarget
import app.localmind.assistant.domain.persona.BuiltInPersonas
import app.localmind.assistant.ui.chat.BUBBLE_CONVERSATION
import app.localmind.assistant.ui.chat.BUBBLE_TUTOR
import app.localmind.assistant.ui.chat.ChatViewModel
import app.localmind.assistant.ui.chat.ChatScreen
import app.localmind.assistant.ui.chat.components.BubbleTabs
import app.localmind.assistant.ui.chat.components.BubbleTabsSheet
import app.localmind.assistant.ui.chat.components.LocalChineseScale
import app.localmind.assistant.ui.dictionary.DictionaryViewModel
import app.localmind.assistant.ui.dictionary.LookUpPane
import app.localmind.assistant.ui.ink.NotepadViewModel
import app.localmind.assistant.ui.ink.WritePane
import app.localmind.assistant.ui.notes.QuickNotePane
import app.localmind.assistant.ui.notes.QuickNoteViewModel
import app.localmind.assistant.ui.ocr.PhotoPane
import app.localmind.assistant.ui.ocr.PhotoReadViewModel
import app.localmind.assistant.ui.pinyin.TonesPane
import app.localmind.assistant.ui.theme.AppearanceStore
import app.localmind.assistant.ui.theme.SlothPalette
import app.localmind.assistant.ui.theme.SlothTheme
import app.localmind.assistant.ui.theme.resolveColors
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * (1.76) A chat floating over other apps in an Android bubble. Not exported: only the bubble's own
 * notification can open it. The chat is the app's, so it shares the model and the history; the
 * model rests until you send, so the app behind isn't pushed out of memory just by opening it.
 * (1.78) A tutor's bubble opens the chat you last had with it there, or a new one.
 * (1.82) Every bubble has tabs: Chat and Note. SlothLlama's own bubble opens on Note.
 * (1.84) And Look up and Tones, shown in place; a word goes into the note in one tap.
 * (1.87) And Photo: the camera inside the bubble, so the app behind stays put.
 * (2.20) Which tabs show, and their order, is yours: the button at the end of the row.
 * (2.21) And Write: a page for the pen or a finger, saved to Notes as a handwritten note.
 */
@AndroidEntryPoint
class BubbleActivity : ComponentActivity() {

    @Inject lateinit var appearance: AppearanceStore
    @Inject lateinit var chineseStyleStore: ChineseStyleStore
    @Inject lateinit var tabsStore: BubbleTabsStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val target = ChatBubbles.targetOf(intent)
        if (target == null) {
            finish()
            return
        }
        // The chat view model reads what to open from its saved state, which starts from these
        // extras: set here from the checked id, over anything else that came in.
        intent.removeExtra(BUBBLE_CONVERSATION)
        intent.removeExtra(BUBBLE_TUTOR)
        // SlothLlama's own bubble chats with the general assistant.
        val tutorId = when (target) {
            is BubbleTarget.Chat -> null
            is BubbleTarget.Tutor -> target.personaId
            BubbleTarget.Toolkit -> BuiltInPersonas.default.id
        }
        when {
            target is BubbleTarget.Chat -> intent.putExtra(BUBBLE_CONVERSATION, target.conversationId)
            tutorId != null -> intent.putExtra(BUBBLE_TUTOR, tutorId)
        }
        enableEdgeToEdge()
        // Made only when the Chat tab is first shown, so a quick note doesn't wake the chat.
        val chat: ChatViewModel by viewModels()
        val notes: QuickNoteViewModel by viewModels()
        val dictionary: DictionaryViewModel by viewModels()
        val photo: PhotoReadViewModel by viewModels()
        val write: NotepadViewModel by viewModels()
        // Open in SlothLlama: the chat on screen, or a new chat with the tutor if none's started.
        val openInApp: () -> Unit = {
            val open = chat.uiState.value.activeConversationId
            ChatBubbles.openApp(
                this,
                when {
                    open != null -> ChatBubbles.openChatIntent(this, open)
                    tutorId != null -> ChatBubbles.openTutorIntent(this, tutorId)
                    else -> ChatBubbles.openChatIntent(this, (target as BubbleTarget.Chat).conversationId)
                }
            )
        }
        val openNotes: (String?) -> Unit = { noteId -> ChatBubbles.openApp(this, ChatBubbles.openNotesIntent(this, noteId)) }
        setContent {
            val mode by appearance.mode.collectAsStateWithLifecycle()
            val privacyScreen by appearance.privacyScreen.collectAsStateWithLifecycle()
            val chineseStyle by chineseStyleStore.style.collectAsStateWithLifecycle()
            // The privacy screen covers the bubble too: no screenshots or recordings of it.
            DisposableEffect(privacyScreen) {
                if (privacyScreen) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                onDispose { }
            }
            val shownTabs by tabsStore.tabs.collectAsStateWithLifecycle()
            var tab by rememberSaveable { mutableStateOf(BubbleRules.startTab(target, tabsStore.tabs.value)) }
            var choosing by rememberSaveable { mutableStateOf(false) }
            // (1.84) The syllable on the Tones tab, and the tone it was opened for.
            var syllable by rememberSaveable { mutableStateOf("ma") }
            var tone by rememberSaveable { mutableStateOf<Int?>(null) }
            SlothTheme(resolveColors(mode)) {
                CompositionLocalProvider(LocalChineseScale provides chineseStyle.charScale) {
                    Column(Modifier.fillMaxSize().background(SlothPalette.Canvas)) {
                        BubbleTabs(
                            BubbleTabRules.row(shownTabs, tab), tab, onPick = { tab = it }, onChoose = { choosing = true },
                            onOpenInApp = openInApp,
                            // (2.82) A chat's own actions, now its bar is gone: a fresh chat with the same
                            // persona, and the model (Models, in the app, as the chip opened).
                            menu = if (tab == BubbleTab.CHAT) listOf("New chat" to { chat.createNewConversation() }, "Change the model" to openInApp) else emptyList()
                        )
                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            when (tab) {
                                BubbleTab.CHAT -> ChatScreen(
                                    viewModel = chat,
                                    onOpenPersonas = openInApp,
                                    onOpenModels = openInApp,
                                    onOpenSettings = openInApp,
                                    onOpenFlashcards = openInApp,
                                    onOpenNotes = { openNotes(null) },
                                    onOpenInApp = openInApp
                                )
                                BubbleTab.NOTE -> QuickNotePane(notes, onOpenNotes = openNotes, modifier = Modifier.fillMaxSize(), focusOnOpen = false)
                                BubbleTab.LOOK_UP -> LookUpPane(
                                    dictionary,
                                    onAddToNote = { line -> notes.appendText(line); tab = BubbleTab.NOTE },
                                    onTones = { s, t -> syllable = s; tone = t; tab = BubbleTab.TONES },
                                    modifier = Modifier.fillMaxSize()
                                )
                                BubbleTab.WRITE -> WritePane(
                                    write,
                                    onOpen = { noteId -> openNotes(noteId) },
                                    onUseText = { text -> notes.appendText(text); tab = BubbleTab.NOTE },
                                    modifier = Modifier.fillMaxSize()
                                )
                                BubbleTab.TONES -> TonesPane(
                                    syllable, tone,
                                    onSyllable = { s -> syllable = s; tone = null },
                                    onCharacter = { c -> dictionary.lookUpAt(c, 0); tab = BubbleTab.LOOK_UP },
                                    modifier = Modifier.fillMaxSize()
                                )
                                BubbleTab.PHOTO -> PhotoPane(
                                    photo,
                                    onAddToNote = { line -> notes.appendText(line, outside = true); tab = BubbleTab.NOTE },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                    if (choosing) {
                        BubbleTabsSheet(
                            shown = shownTabs,
                            onChange = tabsStore::set,
                            onReset = tabsStore::reset,
                            onDismiss = { choosing = false }
                        )
                    }
                }
            }
        }
    }
}
