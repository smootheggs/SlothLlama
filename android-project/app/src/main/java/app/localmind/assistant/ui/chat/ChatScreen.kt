package app.localmind.assistant.ui.chat

import app.localmind.assistant.ui.common.rememberUnlocker
import app.localmind.assistant.ui.common.LockStrip
import app.localmind.assistant.ui.common.LockQuestion
import app.localmind.assistant.domain.model.Conversation
import app.localmind.assistant.data.files.Locks
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Lock
import app.localmind.assistant.domain.chat.shortModelName
import app.localmind.assistant.ui.theme.SlothType
import app.localmind.assistant.ui.theme.SlothShapes
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.localmind.assistant.domain.persona.BuiltInPersonas
import app.localmind.assistant.ui.chat.components.ChatInputBar
import app.localmind.assistant.ui.chat.components.QuickAction
import app.localmind.assistant.ui.chat.components.ClearAllConversationsDialog
import app.localmind.assistant.ui.chat.components.FoldedSummaryDialog
import app.localmind.assistant.ui.chat.components.ConversationDrawerContent
import app.localmind.assistant.ui.chat.components.DefaultStarterPrompts
import app.localmind.assistant.ui.chat.components.DeleteConversationDialog
import app.localmind.assistant.ui.chat.components.MessageList
import app.localmind.assistant.ui.chat.components.RenameConversationDialog
import app.localmind.assistant.ui.common.windowRoom
import app.localmind.assistant.ui.speech.LocalSpeakAction
import app.localmind.assistant.ui.speech.rememberTutorSpeaker
import app.localmind.assistant.data.study.StudyLanguage
import app.localmind.assistant.ui.study.AddFlashcardDialog
import app.localmind.assistant.ui.study.FlashcardsViewModel
import app.localmind.assistant.ui.study.LocalSaveWordAction
import app.localmind.assistant.ui.chat.components.ChatActions
import app.localmind.assistant.ui.chat.components.LocalChatActions
import app.localmind.assistant.ui.chat.components.StartPage
import app.localmind.assistant.ui.chat.components.rememberFloatAsBubble
import app.localmind.assistant.ui.chat.components.QuickActions
import app.localmind.assistant.domain.model.MessageStatus
import app.localmind.assistant.domain.model.MessageRole
import androidx.hilt.navigation.compose.hiltViewModel
import kotlinx.coroutines.launch
import app.localmind.assistant.domain.persona.SpeechLanguage
import app.localmind.assistant.domain.practice.SpeakingCheck
import app.localmind.assistant.ui.chat.components.LocalWordTapAction
import app.localmind.assistant.ui.dictionary.DictionaryViewModel
import app.localmind.assistant.ui.dictionary.JapaneseWordSheet
import app.localmind.assistant.ui.dictionary.WordLookupSheet
import app.localmind.assistant.ui.practice.PracticeSentencePicker
import app.localmind.assistant.ui.practice.SpeakingPracticeSheet
import app.localmind.assistant.ui.speech.TutorSpeaker
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.material3.VerticalDivider
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.statusBarsPadding
import app.localmind.assistant.ui.home.WIDE
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import app.localmind.assistant.ui.chat.components.LocalPhotoFile
import app.localmind.assistant.ui.theme.SlothPalette as P
import app.localmind.assistant.domain.chat.ContextMeter
import app.localmind.assistant.ui.chat.components.PromptsSheet
import app.localmind.assistant.ui.chat.components.LookUpCard
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.material.icons.outlined.ViewSidebar
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.RoundedCornerShape
import app.localmind.assistant.ui.common.LocalRailShown
import app.localmind.assistant.ui.theme.SharedLook

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    onOpenPersonas: () -> Unit,
    onOpenModels: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenFlashcards: () -> Unit,
    onOpenDictionary: () -> Unit = {},
    onOpenHome: () -> Unit = {},
    onOpenLibrary: () -> Unit = {},
    onOpenNotes: () -> Unit = {},
    onOpenLobster: (() -> Unit)? = null,
    /** An idea card from a Trader reply, to SlothDesk's idea book. */
    onSaveIdea: ((String) -> Unit)? = null,
    /** A rule card from a Trader reply, to SlothDesk as an idea's draft (1.49). */
    onSaveRule: ((String) -> Unit)? = null,
    /** A gist card from a Librarian reply, to the book's card in SlothBooks. */
    onSaveGist: ((String) -> Unit)? = null,
    /** The persona the edition asked for desk notes, and where its reply is kept. */
    deskPersonaId: String? = null,
    onKeepOnDesk: ((String) -> Unit)? = null,
    /**
     * (1.76) Set when the chat is shown in a bubble over another app: just this chat, its tutor's
     * name, the model and a way into the app, with no chat list.
     */
    onOpenInApp: (() -> Unit)? = null,
    /** (3.0.2) A question taken to Ask my tablet. */
    onAskTablet: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val inBubble = onOpenInApp != null
    // Landscape on a tablet: the chat list stays open on the left instead of sliding over.
    val wide = !inBubble && windowRoom().wide
    // (2.30) The chats list sits beside the chat only where both fit (the rail, a 340 dp list and a
    // chat of 560 dp or more); a narrower window, like half the Ultra, slides it over instead. There
    // the panel button at the top left hides or shows it, and the choice is kept.
    val beside = wide && LocalConfiguration.current.screenWidthDp >= CHATS_BESIDE_FROM_DP
    val chatsShown by viewModel.chatsShown.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // (2.29) A new chat's Try asking, made fresh each time.
    val starters by viewModel.starters.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val voiceLevel by viewModel.voiceLevel.collectAsStateWithLifecycle()
    val chineseStyle by viewModel.chineseStyle.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val floatAsBubble = rememberFloatAsBubble(snackbarHostState) { _, colors -> viewModel.floatAsBubble(colors) }
    val speaker = rememberTutorSpeaker()
    val persona = uiState.activePersona
    val speakAction: ((String) -> Unit)? = persona.speech?.let { language ->
        { text: String -> speaker.speak(text, language) }
    }
    val flashcards: FlashcardsViewModel = hiltViewModel()
    val flashcardState by flashcards.uiState.collectAsStateWithLifecycle()
    val flashcardMessage by flashcards.message.collectAsStateWithLifecycle()
    var saveWordsFrom by remember { mutableStateOf<String?>(null) }
    val saveWords: ((String) -> Unit)? = if (persona.speech != null) ({ text: String -> saveWordsFrom = text }) else null

    // Dictionary: tap a character in a reply. Practice: repeat a sentence after the tutor.
    val dictionary: DictionaryViewModel = hiltViewModel()
    val lookup by dictionary.lookup.collectAsStateWithLifecycle()
    val japaneseWord by dictionary.japaneseWord.collectAsStateWithLifecycle()
    val dictionaryMessage by dictionary.message.collectAsStateWithLifecycle()
    val studyLanguage = persona.speech ?: SpeechLanguage.MANDARIN
    var practiseSentences by remember { mutableStateOf<List<String>>(emptyList()) }
    var practiseTarget by remember { mutableStateOf<String?>(null) }
    val handsFree by viewModel.handsFree.collectAsStateWithLifecycle()
    val attachments by viewModel.attachments.collectAsStateWithLifecycle()
    val hasLibrary by viewModel.hasLibrary.collectAsStateWithLifecycle()
    val libraryOn by viewModel.libraryOn.collectAsStateWithLifecycle()
    val lookingUp by viewModel.lookingUp.collectAsStateWithLifecycle()
    val toolPreview by viewModel.toolPreview.collectAsStateWithLifecycle()
    // (2.24) Saved prompts and this chat's reply length.
    val prompts by viewModel.prompts.collectAsStateWithLifecycle()
    val replyLength by viewModel.replyLength.collectAsStateWithLifecycle()
    val pasted by viewModel.pasted.collectAsStateWithLifecycle()
    var promptsOpen by remember { mutableStateOf(false) }
    // (2.25) The Lobster, for looking things up, and this chat's look-ups.
    val canLookUp by viewModel.canLookUp.collectAsStateWithLifecycle()
    val lookUps by viewModel.lookUps.collectAsStateWithLifecycle()
    val lookUpAllowed = canLookUp && persona.speech == null && !inBubble
    // The system photo picker needs no permission and only shares the photo chosen.
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let(viewModel::attachPhoto)
    }
    val documentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::attachDocument)
    }
    LaunchedEffect(dictionaryMessage) {
        dictionaryMessage?.let {
            snackbarHostState.showSnackbar(it)
            dictionary.clearMessage()
        }
    }
    // Leaving the chat ends a hands-free conversation (the speaker goes with the screen).
    DisposableEffect(Unit) {
        onDispose {
            viewModel.stopHandsFree()
            dictionary.dismiss()
        }
    }
    // Chinese dictionary for the Chinese tutors; (2.62) the Japanese one for the Japanese tutor;
    // the general assistant (no study language) picks by the text: kana nearby means Japanese.
    val wordTap: ((String, Int) -> Unit)? = when {
        persona.speech == SpeechLanguage.JAPANESE ->
            if (dictionary.isJapaneseAvailable) { t: String, o: Int -> dictionary.lookUpJapaneseAt(t, o) } else null
        persona.speech?.isChinese == true -> if (dictionary.isAvailable) { t: String, o: Int -> dictionary.lookUpAt(t, o) } else null
        persona.speech == null ->
            if (dictionary.isAvailable || dictionary.isJapaneseAvailable) { t: String, o: Int -> dictionary.lookUpEitherAt(t, o) } else null
        else -> null
    }
    val openPractice: (String) -> Unit = { reply ->
        viewModel.stopHandsFree()
        val language = persona.speech ?: SpeechLanguage.MANDARIN
        val kind = when {
            language.isChinese -> SpeakingCheck.Units.HAN
            language == SpeechLanguage.JAPANESE -> SpeakingCheck.Units.JAPANESE
            else -> SpeakingCheck.Units.WORDS
        }
        val sentences = SpeakingCheck.sentencesFrom(TutorSpeaker.spokenText(reply, language), kind)
        when (sentences.size) {
            0 -> Unit
            1 -> practiseTarget = sentences.first()
            else -> practiseSentences = sentences
        }
    }
    LaunchedEffect(flashcardMessage) {
        flashcardMessage?.let {
            snackbarHostState.showSnackbar(it)
            flashcards.clearMessage()
        }
    }

    // The slide-over drawer only exists in portrait; in landscape the list is always showing.
    LaunchedEffect(uiState.isDrawerOpen, beside) {
        when {
            beside -> if (uiState.isDrawerOpen) viewModel.setDrawerOpen(false)
            uiState.isDrawerOpen && drawerState.isClosed -> drawerState.open()
            !uiState.isDrawerOpen && drawerState.isOpen -> drawerState.close()
        }
    }
    LaunchedEffect(drawerState.isOpen) {
        if (!beside && drawerState.isOpen != uiState.isDrawerOpen) viewModel.setDrawerOpen(drawerState.isOpen)
    }
    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearError()
        }
    }

    fun closeDrawerThen(action: () -> Unit) {
        if (!beside) scope.launch { drawerState.close() }
        action()
    }

    // (2.99) Locked chats have a group of their own, open or not.
    val locks by Locks.status.collectAsStateWithLifecycle()
    val unlocker = rememberUnlocker()
    var locking by remember { mutableStateOf<Conversation?>(null) }
    locking?.let { c -> LockQuestion("chat", onDismiss = { locking = null }, onLock = { viewModel.lockChat(c) }) }
    val drawerContent: @Composable () -> Unit = {
                ConversationDrawerContent(
                    conversations = (searchResults?.let { ids ->
                        (uiState.conversations + uiState.archivedConversations).filter { it.id in ids }
                    } ?: uiState.conversations).filterNot { locks.has(Locks.Kind.CHAT, it.id) },
                    archivedConversations = if (searchResults == null) uiState.archivedConversations.filterNot { locks.has(Locks.Kind.CHAT, it.id) } else emptyList(),
                    locks = locks,
                    onOpenLocked = { id -> closeDrawerThen { unlocker.unlock("Open a locked chat") { viewModel.openLocked(id) } } },
                    searchQuery = searchQuery,
                    onSearchQueryChange = viewModel::onSearchQueryChange,
                    activeConversationId = uiState.activeConversationId,
                    onSelectConversation = { id -> closeDrawerThen { viewModel.selectConversation(id) } },
                    onNewConversation = { closeDrawerThen { viewModel.createNewConversation() } },
                    onRenameConversation = viewModel::requestRenameConversation,
                    onArchiveConversation = viewModel::archiveConversation,
                    onDeleteConversation = viewModel::requestDeleteConversation,
                    onClearAll = viewModel::requestClearAll,
                    personaOf = { id -> uiState.personas.firstOrNull { it.id == id } }
                )
    }

    val chatContent: @Composable () -> Unit = {
        CompositionLocalProvider(
            LocalSpeakAction provides speakAction,
            // Tutors only: "save words" makes no sense for the general assistant.
            LocalSaveWordAction provides saveWords,
            LocalChatActions provides ChatActions(
                contextSize = uiState.contextSize,
                onContinue = viewModel::continueReply,
                onPractise = if (persona.speech != null) openPractice else null,
                onSaveIdea = if (persona.id == BuiltInPersonas.TRADER.id) onSaveIdea else null,
                onSaveRule = if (persona.id == BuiltInPersonas.TRADER.id) onSaveRule else null,
                onSaveGist = if (persona.id == BuiltInPersonas.LIBRARIAN.id) onSaveGist else null,
                onKeepOnDesk = if (persona.id == deskPersonaId) onKeepOnDesk else null,
                onProposal = viewModel::decideProposal,
                versions = uiState.latestVersions,
                onShowVersion = viewModel::showVersion,
                onLookItUp = if (lookUpAllowed) viewModel::lookItUpFor else null,
                onShowFolded = viewModel::showFoldedSummary,
                onAskTablet = onAskTablet?.let { ask -> { reply -> viewModel.questionFor(reply)?.let(ask) } }
            ),
            LocalWordTapAction provides wordTap,
            LocalPhotoFile provides viewModel::photoFile
        ) {
            Scaffold(
                containerColor = P.Canvas,
                // Insets are handled once: the top bar takes the status bar, the composer
                // takes the gesture bar and keyboard.
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                // (2.82) In a bubble no bar at all: the persona is on the writing box's chip, and
                // New chat, the model and Open in SlothLlama are on the bubble's own row (⤢, ⋯).
                topBar = if (inBubble) ({}) else ({
                    Column {
                        // (1.75) The rail (or the bar) gets you around, so no Home here. Beside the
                        // list on a wide screen there's nothing to open; otherwise ☰ opens it. The
                        // model is a chip that opens Models; ⋯ holds what you can do with this chat.
                        TopAppBar(
                            // A bubble has no status bar to clear.
                            windowInsets = if (inBubble) WindowInsets(0, 0, 0, 0) else TopAppBarDefaults.windowInsets,
                            navigationIcon = {
                                if (beside) {
                                    // (2.30) The panel button, as in desktop chat apps: hide or show the list.
                                    IconButton(onClick = viewModel::toggleChats, modifier = Modifier.roundButton()) {
                                        Icon(
                                            Icons.Outlined.ViewSidebar,
                                            contentDescription = if (chatsShown) "Hide chats" else "Show chats",
                                            tint = if (chatsShown) P.Muted else P.Text,
                                            // The icon's panel is on the right; ours is on the left.
                                            modifier = Modifier.graphicsLayer(scaleX = -1f)
                                        )
                                    }
                                } else if (!inBubble) {
                                    IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                        Icon(Icons.Default.Menu, contentDescription = "Chats", tint = P.Text)
                                    }
                                }
                            },
                            title = {
                                Column {
                                    Text(
                                        if (inBubble) persona.name else uiState.activeConversation?.title ?: "New chat",
                                        color = P.Text, style = SlothType.Title.copy(fontWeight = FontWeight.Medium),
                                        maxLines = 1, overflow = TextOverflow.Ellipsis
                                    )
                                    // (2.24) How full the model's memory of this chat is.
                                    val used = uiState.messages.lastOrNull { it.role == MessageRole.ASSISTANT && it.promptTokens > 0 }?.promptTokens ?: 0
                                    if (used > 0 && uiState.contextSize > 0) ContextMeterLine(ContextMeter(used, uiState.contextSize))
                                }
                            },
                            actions = {
                                ModelChip(uiState, compact = !wide, onClick = onOpenModels)
                                if (onOpenInApp != null) {
                                    // (1.78) A fresh chat with the same tutor, still in the bubble.
                                    IconButton(onClick = viewModel::createNewConversation, enabled = !uiState.isGenerating) {
                                        Icon(Icons.Outlined.EditNote, contentDescription = "New chat", tint = P.Text)
                                    }
                                    IconButton(onClick = onOpenInApp) {
                                        Icon(Icons.Outlined.OpenInFull, contentDescription = "Open in SlothLlama", tint = P.Text)
                                    }
                                } else ChatMenu(
                                    canChange = uiState.activeConversation != null,
                                    generating = uiState.isGenerating,
                                    onNew = viewModel::createNewConversation,
                                    onFloat = { floatAsBubble(persona.id) },
                                    locked = uiState.activeConversation?.let { locks.has(Locks.Kind.CHAT, it.id) } == true,
                                    onLock = { uiState.activeConversation?.let { c -> if (locks.has(Locks.Kind.CHAT, c.id)) viewModel.unlockChat(c) else locking = c } },
                                    onRename = { uiState.activeConversation?.let(viewModel::requestRenameConversation) },
                                    onArchive = { uiState.activeConversation?.let(viewModel::archiveConversation) },
                                    onDelete = { uiState.activeConversation?.let(viewModel::requestDeleteConversation) }
                                )
                            },
                            colors = TopAppBarDefaults.topAppBarColors(containerColor = P.Canvas)
                        )
                        HorizontalDivider(color = P.Border)
                        if (!inBubble && uiState.activeConversation?.let { locks.has(Locks.Kind.CHAT, it.id) } == true) LockStrip(onLockNow = viewModel::lockNow)
                    }
                }),
                bottomBar = {
                  Column {
                    // (2.25) Questions sent to the Lobster from this chat, and their findings once back.
                    lookUps.forEach { view ->
                        LookUpCard(
                            view,
                            busy = uiState.isGenerating,
                            onAnswer = { viewModel.answerWith(view) },
                            onPutAway = { viewModel.putAwayLookUp(view.item.orderId) }
                        )
                    }
                    ChatInputBar(
                        inputText = uiState.inputText,
                        onInputTextChanged = viewModel::onInputTextChanged,
                        onInputEdited = viewModel::onInputEdited,
                        onSendMessage = viewModel::sendMessage,
                        onStopGeneration = viewModel::stopGeneration,
                        isGenerating = uiState.isGenerating,
                        editingMessage = uiState.editingMessage,
                        onCancelEdit = viewModel::cancelEditingMessage,
                        onSubmitEdit = viewModel::submitEditedMessage,
                        activePersona = persona,
                        // A bubble is one chat with one tutor; another tutor means another chat.
                        personas = if (inBubble) listOf(persona) else uiState.personas,
                        onSelectPersona = { selected ->
                            if (!inBubble) {
                                speaker.stop()
                                viewModel.startConversationWith(selected.id)
                            }
                        },
                        voiceState = voiceState,
                        voiceLevel = voiceLevel,
                        onStartVoice = {
                            speaker.stop()
                            viewModel.startVoiceInput()
                        },
                        onFinishVoice = viewModel::finishVoiceInput,
                        onCancelVoice = viewModel::cancelVoiceInput,
                        // Follow-ups make sense once the persona has replied at least once; (1.60) the
                        // maths tutors' Check my working is there from the first message.
                        quickActions = uiState.messages
                            .lastOrNull { it.role == MessageRole.ASSISTANT && it.status == MessageStatus.COMPLETE }
                            ?.let { last -> QuickActions.forPersona(persona, last.content) }
                            ?: QuickActions.opening(persona),
                        onQuickAction = { action ->
                            when (action.kind) {
                                QuickAction.Kind.SAVE_NOTE -> viewModel.saveLastReplyAsNote()
                                QuickAction.Kind.SEND -> viewModel.sendQuickAction(action.prompt)
                                QuickAction.Kind.FILL -> viewModel.onInputTextChanged(action.prompt + uiState.inputText.removePrefix(action.prompt))
                            }
                        },
                        handsFree = handsFree,
                        onStartHandsFree = {
                            speaker.stop()
                            val voice = persona.speech
                            viewModel.startHandsFree { reply -> speaker.speakAndWait(reply, voice) }
                        },
                        onStopHandsFree = {
                            viewModel.stopHandsFree()
                            speaker.stop()
                        },
                        attachments = attachments,
                        onAttachPhoto = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        onAttachDocument = {
                            documentPicker.launch(arrayOf("application/pdf", "application/epub+zip", "text/*", "application/json", "application/x-subrip"))
                        },
                        onRemovePhoto = viewModel::removePhoto,
                        onRemoveDocument = viewModel::removeDocument,
                        hasLibrary = hasLibrary,
                        libraryOn = libraryOn,
                        lookingUp = lookingUp,
                        onToggleLibrary = viewModel::toggleLibrary,
                        toolPreview = toolPreview,
                        prompts = prompts,
                        onManagePrompts = { promptsOpen = true },
                        replyLength = replyLength,
                        onReplyLength = viewModel::setReplyLength,
                        onLookItUp = if (lookUpAllowed) viewModel::lookItUpFromBox else null,
                        pasted = pasted,
                        onPasteAsOutside = viewModel::pasteAsOutside,
                        onKeepPaste = viewModel::keepPasteAsMine
                    )
                  }
                },
                snackbarHost = { SnackbarHost(snackbarHostState) },
                modifier = modifier
            ) { innerPadding ->
                Box(Modifier.fillMaxSize().padding(innerPadding).background(P.Canvas)) {
                    MessageList(
                        messages = uiState.messages,
                        isGenerating = uiState.isGenerating,
                        onEditUserMessage = viewModel::startEditingMessage,
                        onRegenerate = viewModel::regenerateLastResponse,
                        onRetry = viewModel::regenerateLastResponse,
                        onStarterPromptSelected = { prompt ->
                            viewModel.onInputTextChanged(prompt)
                            viewModel.sendMessage()
                        },
                        emptyBadge = persona.badge,
                        emptyTitle = persona.name,
                        emptySubtitle = persona.tagline.ifBlank { "Private · on-device · offline" },
                        starterPrompts = persona.starterPrompts.ifEmpty { DefaultStarterPrompts },
                        showMascot = persona.id == BuiltInPersonas.GENERAL_ASSISTANT.id,
                        emptyContent = {
                            StartPage(
                                persona = persona,
                                // (2.29) A fresh mix for each new chat; the old fixed list until it's ready.
                                suggestions = starters.ifEmpty {
                                    persona.starterPrompts.ifEmpty { DefaultStarterPrompts }.map { app.localmind.assistant.domain.chat.Starter(it) }
                                },
                                onSuggestion = { prompt ->
                                    viewModel.onInputTextChanged(prompt)
                                    viewModel.sendMessage()
                                },
                                onOthers = viewModel::otherStarters,
                                compact = inBubble
                            )
                        }
                    )
                }
            }
        }
    }

    if (inBubble) {
        chatContent()
    } else if (beside) {
        // (2.31) Beside the rail the page's sheet splits in two, the list and the chat each a
        // rounded panel with the canvas between, as the sheet sits on the canvas.
        val panels = LocalRailShown.current
        val panel = if (panels) Modifier.clip(RoundedCornerShape(SharedLook.SheetCorner)).background(P.Canvas) else Modifier
        Row(Modifier.fillMaxSize().background(if (panels) P.Frame else P.Canvas)) {
            // (1.75) The list as a page of its own beside the chat, on the canvas like the rail.
            // (2.30) It folds away to the left with the panel button, and the chat takes the room.
            AnimatedVisibility(
                visible = chatsShown,
                enter = expandHorizontally(expandFrom = Alignment.Start) + fadeIn(),
                exit = shrinkHorizontally(shrinkTowards = Alignment.Start) + fadeOut()
            ) {
                Row(Modifier.fillMaxHeight()) {
                    Box(
                        Modifier
                            .width(340.dp)
                            .fillMaxHeight()
                            .then(panel)
                            .statusBarsPadding()
                    ) { drawerContent() }
                    if (panels) Spacer(Modifier.width(SharedLook.SheetGap)) else VerticalDivider(color = P.Border)
                }
            }
            Box(Modifier.weight(1f).fillMaxHeight().then(panel)) { chatContent() }
        }
    } else {
        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                ModalDrawerSheet(
                    drawerContainerColor = P.Card,
                    drawerShape = androidx.compose.foundation.shape.RoundedCornerShape(topEnd = 20.dp, bottomEnd = 20.dp),
                    modifier = Modifier.width(320.dp)
                ) { drawerContent() }
            },
            content = chatContent
        )
    }

    val foldedSummary by viewModel.foldedSummary.collectAsStateWithLifecycle()
    foldedSummary?.let { text ->
        FoldedSummaryDialog(
            summary = text,
            onForget = viewModel::forgetFoldedSummary,
            onDismiss = viewModel::closeFoldedSummary
        )
    }
    uiState.renameTarget?.let { conv ->
        RenameConversationDialog(
            conversation = conv,
            onConfirm = viewModel::confirmRenameConversation,
            onDismiss = viewModel::dismissRenameDialog
        )
    }
    uiState.deleteTarget?.let { conv ->
        DeleteConversationDialog(
            conversation = conv,
            onConfirm = viewModel::confirmDeleteConversation,
            onDismiss = viewModel::dismissDeleteDialog
        )
    }
    saveWordsFrom?.let { text ->
        AddFlashcardDialog(
            replyText = text,
            defaultLanguage = StudyLanguage.from(persona.speech),
            onSave = flashcards::add,
            onDismiss = { saveWordsFrom = null }
        )
    }
    japaneseWord?.let { word ->
        JapaneseWordSheet(
            word = word,
            onSpeak = { speaker.speak(it, SpeechLanguage.JAPANESE) },
            onSave = dictionary::saveJapanese,
            onDismiss = dictionary::dismiss
        )
    }
    lookup?.let { found ->
        WordLookupSheet(
            lookup = found,
            script = chineseStyle.script,
            language = studyLanguage,
            onSpeak = { speaker.speak(it, studyLanguage) },
            onPractise = {
                dictionary.dismiss()
                viewModel.stopHandsFree()
                practiseTarget = it
            },
            onSave = { dictionary.save(it, studyLanguage) },
            onDismiss = dictionary::dismiss
        )
    }
    if (practiseSentences.isNotEmpty()) {
        PracticeSentencePicker(
            sentences = practiseSentences,
            onPick = {
                practiseSentences = emptyList()
                practiseTarget = it
            },
            onDismiss = { practiseSentences = emptyList() }
        )
    }
    practiseTarget?.let { target ->
        SpeakingPracticeSheet(target = target, language = studyLanguage, speaker = speaker, onDismiss = { practiseTarget = null })
    }
    if (uiState.isClearAllConfirmOpen) {
        ClearAllConversationsDialog(
            onConfirm = viewModel::confirmClearAll,
            onDismiss = viewModel::dismissClearAllDialog
        )
    }
    if (promptsOpen) {
        PromptsSheet(
            prompts = prompts,
            onSave = viewModel::savePrompt,
            onDelete = viewModel::deletePrompt,
            onReset = viewModel::resetPrompts,
            onUse = { p -> promptsOpen = false; viewModel.onInputTextChanged("/${p.name} ") },
            onDismiss = { promptsOpen = false }
        )
    }
}

/**
 * (2.24) How full the model's context is: a thin bar and "2.3K of 6K", amber as it fills and red
 * when nearly full, when older messages start to be left out and a new chat answers better.
 */
@Composable
private fun ContextMeterLine(meter: ContextMeter) {
    val colour = when (meter.level) {
        ContextMeter.Level.ROOMY -> P.Accent
        ContextMeter.Level.FILLING -> P.Warning
        ContextMeter.Level.FULL -> P.Danger
    }
    val words = when (meter.level) {
        ContextMeter.Level.FULL -> "${meter.label} · nearly full: a new chat will answer better"
        else -> meter.label
    }
    Row(
        Modifier.semantics(mergeDescendants = true) { contentDescription = "Context: $words" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(Modifier.width(48.dp).height(4.dp).clip(SlothShapes.Round).background(P.Border)) {
            Box(Modifier.fillMaxWidth(meter.fraction).fillMaxHeight().clip(SlothShapes.Round).background(colour))
        }
        Text(words, color = if (meter.level == ContextMeter.Level.ROOMY) P.Faint else colour, style = SlothType.Label, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * (1.75) The model as a chip: its state as a dot (moss writing, green ready, amber none loaded,
 * red trouble) and its name, or "Writing…". A tap opens Models, to change it. (2.87) On a phone ([compact]) the name is cut to
 * its family and size, so the chat's title has the room; TalkBack still says the whole name.
 */
@Composable
private fun ModelChip(uiState: ChatUiState, compact: Boolean, onClick: () -> Unit) {
    val dot = when (uiState.modelStatus) {
        ModelRuntimeStatus.GENERATING -> P.Accent
        ModelRuntimeStatus.READY -> P.Success
        ModelRuntimeStatus.NO_MODEL_LOADED -> P.Warning
        ModelRuntimeStatus.RESTING -> P.Faint
        ModelRuntimeStatus.ERROR -> P.Danger
    }
    val name = when {
        uiState.isGenerating -> "Writing…"
        uiState.activeModelName.isBlank() -> "Choose a model"
        else -> uiState.activeModelName
    }
    // Only a model's name is shortened, never "Loading…" or "No model found".
    val shown = if (compact && uiState.modelStatus == ModelRuntimeStatus.READY && !uiState.isGenerating) shortModelName(name) else name
    Row(
        Modifier
            .heightIn(min = 44.dp)
            .clickable(role = Role.Button, onClickLabel = "Change the model", onClick = onClick)
            .semantics { contentDescription = "Model: $name" }
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            Modifier
                .widthIn(max = if (compact) 124.dp else 260.dp)
                .clip(SlothShapes.Round)
                .border(1.dp, P.Control, SlothShapes.Round)
                .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(dot))
            Text(shown, color = P.Muted, style = SlothType.Small, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            Icon(Icons.Outlined.ExpandMore, contentDescription = null, tint = P.Muted, modifier = Modifier.size(16.dp))
        }
    }
}

/**
 * (1.75) What you can do with this chat: start another, rename it, archive it, delete it, and
 * (1.76) float it over other apps as a bubble.
 */
@Composable
private fun ChatMenu(
    canChange: Boolean,
    generating: Boolean,
    onNew: () -> Unit,
    onFloat: () -> Unit,
    locked: Boolean,
    onLock: () -> Unit,
    onRename: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit
) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.roundButton()) {
            Icon(Icons.Outlined.MoreHoriz, contentDescription = "More for this chat", tint = P.Text)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.background(P.Elevated)) {
            DropdownMenuItem(
                text = { Text("New chat", color = P.Text) },
                leadingIcon = { Icon(Icons.Outlined.EditNote, contentDescription = null, tint = P.Muted) },
                enabled = !generating,
                onClick = { open = false; onNew() }
            )
            // (1.78) Any chat can float, a new one too: the bubble is the tutor's. (2.99) Not a locked one.
            if (!locked) DropdownMenuItem(
                text = { Text("Float as a bubble", color = P.Text) },
                leadingIcon = { Icon(Icons.Outlined.PictureInPictureAlt, contentDescription = null, tint = P.Muted) },
                onClick = { open = false; onFloat() }
            )
            if (canChange) {
                // (2.99) Opens only with your fingerprint or PIN.
                DropdownMenuItem(
                    text = { Text(if (locked) "Remove the lock" else "Lock this chat", color = P.Text) },
                    leadingIcon = { Icon(if (locked) Icons.Outlined.LockOpen else Icons.Outlined.Lock, contentDescription = null, tint = P.Muted) },
                    enabled = !generating,
                    onClick = { open = false; onLock() }
                )
                DropdownMenuItem(
                    text = { Text("Rename", color = P.Text) },
                    leadingIcon = { Icon(Icons.Outlined.DriveFileRenameOutline, contentDescription = null, tint = P.Muted) },
                    onClick = { open = false; onRename() }
                )
                DropdownMenuItem(
                    text = { Text("Archive", color = P.Text) },
                    leadingIcon = { Icon(Icons.Outlined.Archive, contentDescription = null, tint = P.Muted) },
                    onClick = { open = false; onArchive() }
                )
                DropdownMenuItem(
                    text = { Text("Delete", color = P.Danger) },
                    leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = P.Danger) },
                    onClick = { open = false; onDelete() }
                )
            }
        }
    }
}

/** (2.30) The narrowest window that keeps the chats list beside the chat (rail + list + 560 dp of chat). */
private const val CHATS_BESIDE_FROM_DP = 1000

/**
 * (2.31) A top-bar button as a soft round bubble, as the rail's buttons are: 44 dp with the
 * raised grey behind it, a little in from the bar's edge.
 */
@Composable
private fun Modifier.roundButton(): Modifier =
    padding(horizontal = 6.dp).size(44.dp).clip(CircleShape).background(P.Elevated)
