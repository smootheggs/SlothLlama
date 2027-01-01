package app.localmind.assistant.ui.chat

import app.localmind.assistant.data.files.Locks
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.localmind.assistant.data.attachments.AttachmentStore
import app.localmind.assistant.data.bubble.BadgeColors
import app.localmind.assistant.domain.chat.Pastes
import app.localmind.assistant.domain.bubble.BubbleOutcome
import app.localmind.assistant.domain.bubble.BubbleRules
import app.localmind.assistant.data.bubble.ChatBubbles
import app.localmind.assistant.data.repository.DEFAULT_MODEL_ID
import app.localmind.assistant.domain.attachments.Attachments
import app.localmind.assistant.domain.attachments.DocumentText
import app.localmind.assistant.domain.attachments.LibraryPassage
import app.localmind.assistant.domain.attachments.ToolResult
import app.localmind.assistant.data.tools.ToolRunner
import app.localmind.assistant.data.tools.NotesStore
import app.localmind.assistant.data.library.LibraryStore
import app.localmind.assistant.domain.inference.EngineRuntimeState
import app.localmind.assistant.domain.model.ChatMessage
import app.localmind.assistant.domain.model.MessageRole
import app.localmind.assistant.domain.model.MessageStatus
import app.localmind.assistant.domain.model.Conversation
import app.localmind.assistant.data.persona.PersonaRepository
import app.localmind.assistant.data.persona.ChineseStyleStore
import app.localmind.assistant.data.voice.Endpointing
import app.localmind.assistant.data.voice.VoiceRecorder
import app.localmind.assistant.domain.persona.ChineseStyle
import app.localmind.assistant.data.voice.VoiceTranscriber
import app.localmind.assistant.domain.persona.BuiltInPersonas
import app.localmind.assistant.domain.persona.SpeechLanguage
import app.localmind.assistant.domain.repository.ChatRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ChatViewModel @Inject constructor(
    private val chatLocks: app.localmind.assistant.data.chat.ChatLocks,
    private val repository: ChatRepository,
    personaRepository: PersonaRepository,
    private val transcriber: VoiceTranscriber,
    private val recorder: VoiceRecorder,
    chineseStyleStore: ChineseStyleStore,
    private val attachmentStore: AttachmentStore,
    private val library: LibraryStore,
    private val tools: ToolRunner,
    private val notes: NotesStore,
    private val replyTools: app.localmind.assistant.data.tools.ReplyToolExecutor,
    private val bubbles: ChatBubbles,
    private val promptStore: app.localmind.assistant.data.chat.SavedPromptStore,
    private val lengths: app.localmind.assistant.data.chat.ReplyLengthStore,
    private val mailbox: app.localmind.assistant.data.lobster.LobsterMailbox,
    private val lookUpStore: app.localmind.assistant.data.chat.LookUpStore,
    private val starterSource: app.localmind.assistant.data.chat.StarterSource,
    private val chatsPane: app.localmind.assistant.data.chat.ChatsPaneStore,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    /**
     * (1.76) The chat a bubble shows (see BubbleActivity), or null in the app. A bubble opens on
     * its chat and leaves the model resting until you send, so the app you're in keeps its memory.
     */
    private val bubbleConversationId: String? = BubbleRules.validId(savedStateHandle.get<String>(BUBBLE_CONVERSATION))

    /** (1.78) The tutor whose bubble this is: it opens the chat you last had there, or a new one. */
    private val bubbleTutorId: String? = BubbleRules.validId(savedStateHandle.get<String>(BUBBLE_TUTOR))

    /** Shown in a bubble: the model rests until you send. */
    private val inBubble: Boolean = bubbleConversationId != null || bubbleTutorId != null

    /** Something in the library is switched on to be searched (notes count too). */
    val hasLibrary: StateFlow<Boolean> = combine(library.items, notes.notes) { items, kept ->
        items.orEmpty().any { it.enabled } || kept.isNotEmpty()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _libraryOn = MutableStateFlow(false)
    /** Each message is sent with the library passages that best match it. */
    val libraryOn: StateFlow<Boolean> = _libraryOn.asStateFlow()

    private val _lookingUp = MutableStateFlow(false)
    val lookingUp: StateFlow<Boolean> = _lookingUp.asStateFlow()

    init {
        viewModelScope.launch { runCatching { library.refresh() } }
    }

    /**
     * (1.65) Your answer to something a reply offered to save: [save] carries it out (a card, a
     * note, a memory), else it's put away. Either way the reply shows what was decided.
     */
    fun decideProposal(messageId: String, proposalId: String, save: Boolean) {
        viewModelScope.launch {
            val said = runCatching { replyTools.decide(messageId, proposalId, save) }.getOrElse { "That didn't go through." }
            if (save) _errorMessage.value = said
        }
    }

    fun toggleLibrary() {
        _libraryOn.update { !it }
        _errorMessage.value = if (_libraryOn.value) "Your library will be searched with each message." else null
    }

    /** A question is being looked up or worked out before it goes. */
    private var preparing = false

    /**
     * What goes with [question]: library passages (when the library switch is on, or the question
     * asks to look something up) and the results of any offline tools it calls for.
     */
    private suspend fun extrasFor(question: String): Pair<List<LibraryPassage>, List<ToolResult>> {
        if (question.isBlank()) return emptyList<LibraryPassage>() to emptyList()
        val persona = uiState.value.activePersona
        // (3.0.2) Looking through what you keep can take a moment the first time: the box says so.
        _lookingUp.value = tools.preview(question, persona, lastSaid()).any { it.first == app.localmind.assistant.domain.tools.ToolNames.KEPT }
        val outcome = try {
            tools.run(question, persona, lastSaid(), uiState.value.activeConversationId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            null
        } finally {
            _lookingUp.value = false
        }
        val passages = (lookUp(question) + outcome?.passages.orEmpty())
            .distinctBy { it.title to it.text.take(80) }
            .take(LIBRARY_PASSAGE_LIMIT)
        return passages to outcome?.results.orEmpty()
    }

    /** Only ever saves time, so a problem with it is left for the reply itself to meet and explain. */
    private suspend fun readAhead(conversationId: String?, personaId: String) {
        try {
            repository.readAhead(conversationId, personaId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            android.util.Log.w("ChatViewModel", "Couldn't read ahead", e)
        }
    }

    /** (2.96.1) What you typed last in the open chat, for a message that only answers it (a date). */
    private fun lastSaid(): String? =
        uiState.value.messages.lastOrNull { it.role == MessageRole.USER }?.let { Attachments.parse(it.content).text }

    /** The library passages for [question] (none if the switch is off or nothing matched). */
    private suspend fun lookUp(question: String): List<LibraryPassage> {
        if (!_libraryOn.value || question.isBlank() || !hasLibrary.value) return emptyList()
        _lookingUp.value = true
        return try {
            library.search(question).also {
                if (it.isEmpty()) _errorMessage.value = "Nothing in your library matched, so the question went on its own."
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            _errorMessage.value = "The library search failed, so the question went on its own."
            emptyList()
        } finally {
            _lookingUp.value = false
        }
    }

    private val _attachments = MutableStateFlow(PendingAttachments())
    /** The photo / document waiting to go with the next message. */
    val attachments: StateFlow<PendingAttachments> = _attachments.asStateFlow()

    fun attachPhoto(uri: Uri) = attach("photo") {
        val name = attachmentStore.savePhoto(uri)
        _attachments.update { it.copy(photo = name, busy = false) }
        if (uiState.value.canSeePhotos == false) {
            _errorMessage.value = "This model can't see photos until you add its vision file: Models → its card → Photos → Add."
        }
    }

    fun attachDocument(uri: Uri) = attach("document") {
        val doc = attachmentStore.readDocument(uri)
        _attachments.update { it.copy(document = doc, busy = false) }
        if (doc.truncated) {
            _errorMessage.value = "${doc.name} is long, so only the first part fits in the model's memory."
        }
    }

    private fun attach(what: String, block: suspend () -> Unit) {
        if (_attachments.value.busy) return
        viewModelScope.launch {
            _attachments.update { it.copy(busy = true) }
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _errorMessage.value = e.message?.takeIf { it.isNotBlank() } ?: "Couldn't add that $what."
            } finally {
                _attachments.update { it.copy(busy = false) }
            }
        }
    }

    fun removePhoto() = _attachments.update { it.copy(photo = null) }

    fun removeDocument() = _attachments.update { it.copy(document = null) }

    /** A stored photo, for thumbnails. */
    fun photoFile(name: String): java.io.File? = attachmentStore.photoFile(name)

    private val _searchQuery = MutableStateFlow("")
    /** Drawer search text. */
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()
    /** Chats matching the search (title or any message), or null when not searching. */
    @OptIn(FlowPreview::class)
    val searchResults: StateFlow<Set<String>?> = _searchQuery
        .debounce(200)
        .mapLatest { q -> if (q.isBlank()) null else repository.searchConversationIds(q) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    /** Characters and romanization chosen in Settings → Chinese (for the start page's date). */
    val chineseStyle: StateFlow<ChineseStyle> = chineseStyleStore.style

    private val _voiceState = MutableStateFlow(VoiceInputState.IDLE)
    /** Voice input: idle, listening to the microphone, or turning speech into text. */
    val voiceState: StateFlow<VoiceInputState> = _voiceState.asStateFlow()
    /** Microphone loudness 0..1 while listening. */
    val voiceLevel: StateFlow<Float> = recorder.level
    private var voiceJob: Job? = null

    private val _activeConversationId = MutableStateFlow<String?>(null)
    private val _inputText = MutableStateFlow("")
    private val _isGenerating = MutableStateFlow(false)
    private val _streamingMessageId = MutableStateFlow<String?>(null)
    private val _editingMessage = MutableStateFlow<ChatMessage?>(null)
    private val _errorMessage = MutableStateFlow<String?>(null)
    private val _renameTarget = MutableStateFlow<Conversation?>(null)
    private val _deleteTarget = MutableStateFlow<Conversation?>(null)
    private val _isClearAllConfirmOpen = MutableStateFlow(false)
    private val _isDrawerOpen = MutableStateFlow(false)
    /** Persona for new chats; follows the last tutor picked. */
    private val _selectedPersonaId = MutableStateFlow(BuiltInPersonas.default.id)

    private var activeGenerationJob: Job? = null

    init {
        // Load the model in the background so the header shows its real status
        // and the first message doesn't wait for a multi-second load.
        // Each persona may run on its own model: load it when the persona changes (not mid-reply;
        // sending a message loads the right model anyway).
        viewModelScope.launch {
            _selectedPersonaId.collect { personaId ->
                if (!_isGenerating.value && !inBubble) {
                    repository.warmUpForPersona(personaId)
                    // (2.96.1) And its instructions read, which are most of the wait before a first word.
                    // On its own, so a change of persona needn't wait for this one's to be read.
                    viewModelScope.launch { readAhead(null, personaId) }
                }
            }
        }
        // (2.96.1) As you start to type, the rest: the chat's own messages, and whatever other work
        // took the model's memory since. Nothing is read again when it's all still there.
        viewModelScope.launch {
            _inputText.map { it.isNotBlank() }.distinctUntilChanged().collectLatest { typing ->
                if (!typing || _isGenerating.value) return@collectLatest
                val state = uiState.value
                readAhead(state.activeConversationId, state.activePersona.id)
            }
        }
        bubbleConversationId?.let { id ->
            _activeConversationId.value = id
            viewModelScope.launch {
                // A chat deleted since it was floated opens as a new chat instead.
                val conversation = repository.getConversation(id)
                if (conversation == null) _activeConversationId.value = DRAFT_ID
                else _selectedPersonaId.value = conversation.personaId
            }
        }
        bubbleTutorId?.let { personaId ->
            _selectedPersonaId.value = personaId
            _activeConversationId.value = DRAFT_ID
            viewModelScope.launch {
                // The chat you last had in this bubble, unless it's gone, archived or someone else's.
                val chat = bubbles.chatFor(personaId)?.let { repository.getConversation(it) }
                    ?.takeIf { !it.isArchived && it.personaId == personaId }
                if (chat != null && _activeConversationId.value == DRAFT_ID) _activeConversationId.value = chat.id
            }
        }
    }

    /**
     * (1.76) Floats the open chat's tutor over other apps as a bubble, opening this chat (1.78: or
     * a new one, when no message has been sent yet). The caller has the notification permission.
     */
    fun floatAsBubble(colors: BadgeColors): BubbleOutcome {
        val state = uiState.value
        bubbles.remember(state.activePersona.id, state.activeConversationId)
        return bubbles.float(state.activePersona, colors)
    }

    /** (1.78) Floats [personaId]'s bubble as it is (from Learn's tutor cards). */
    fun floatTutor(personaId: String, colors: BadgeColors): BubbleOutcome? {
        val persona = uiState.value.personas.firstOrNull { it.id == personaId } ?: return null
        return bubbles.float(persona, colors)
    }

    /** (1.78) From a tutor's bubble or its shortcut: the chat you last had in its bubble, or a new one. */
    fun openTutor(personaId: String) {
        viewModelScope.launch {
            val chat = bubbles.chatFor(personaId)?.let { repository.getConversation(it) }
                ?.takeIf { !it.isArchived && it.personaId == personaId }
            if (chat != null) selectConversation(chat.id) else startConversationWith(personaId)
        }
    }

    /** The conversation on screen: the one picked, else the most recent. */
    private val effectiveConversationId: Flow<String?> = combine(
        _activeConversationId,
        repository.observeConversations()
    ) { activeId, conversations ->
        when (activeId) {
            DRAFT_ID -> null                       // a new, not-yet-sent chat
            null -> conversations.firstOrNull()?.id
            else -> activeId
        }
    }.distinctUntilChanged()

    // kotlinx.coroutines only has typed combine() overloads for up to 5 flows,
    // so the rest are chained on below.
    val uiState: StateFlow<ChatUiState> = combine(
        repository.observeConversations(),
        repository.observeArchivedConversations(),
        effectiveConversationId,
        effectiveConversationId.flatMapLatest { id ->
            if (id != null) repository.observeMessages(id) else flowOf(emptyList())
        },
        _inputText
    ) { conversations, archived, activeId, messages, input ->
        ChatUiState(
            conversations = conversations,
            archivedConversations = archived,
            activeConversationId = activeId,
            // (2.25) Versions stepped away from stay out of the chat; the latest reply's are counted.
            messages = app.localmind.assistant.domain.chat.AnswerVersions.shown(messages),
            latestVersions = app.localmind.assistant.domain.chat.AnswerVersions.forLatest(messages),
            inputText = input
        )
    }.combine(combine(_selectedPersonaId, personaRepository.personas) { id, list -> id to list }) { state, (selectedId, personas) ->
        val wantedId = state.activeConversation?.personaId ?: selectedId
        state.copy(
            personas = personas,
            activePersona = personas.firstOrNull { it.id == wantedId } ?: BuiltInPersonas.GENERAL_ASSISTANT
        )
    }.combine(_isGenerating) { state, generating ->
        state.copy(isGenerating = generating)
    }.combine(_streamingMessageId) { state, streamingId ->
        state.copy(streamingMessageId = streamingId)
    }.combine(repository.engineState) { state, engine ->
        state.withEngineState(engine)
    }.combine(_editingMessage) { state, editing ->
        state.copy(editingMessage = editing)
    }.combine(_errorMessage) { state, err ->
        state.copy(errorMessage = err)
    }.combine(_renameTarget) { state, rename ->
        state.copy(renameTarget = rename)
    }.combine(_deleteTarget) { state, delete ->
        state.copy(deleteTarget = delete)
    }.combine(_isClearAllConfirmOpen) { state, clearAll ->
        state.copy(isClearAllConfirmOpen = clearAll)
    }.combine(_isDrawerOpen) { state, drawer ->
        state.copy(isDrawerOpen = drawer)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ChatUiState()
    )

    private val _startersAgain = MutableStateFlow(0)

    /**
     * (2.29) A new chat's Try asking: made afresh whenever an empty chat comes up (another persona,
     * another new chat) or Others is tapped. See [app.localmind.assistant.data.chat.StarterSource].
     */
    val starters: StateFlow<List<app.localmind.assistant.domain.chat.Starter>> = combine(
        uiState.map { Triple(it.activePersona, it.activeConversationId ?: DRAFT_ID, it.messages.isEmpty()) }
            .distinctUntilChanged { a, b -> a.first.id == b.first.id && a.second == b.second && a.third == b.third },
        _startersAgain
    ) { key, _ -> key }
        .filter { (_, _, empty) -> empty }
        .mapLatest { (persona, _, _) -> runCatching { starterSource.forNewChat(persona) }.getOrDefault(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** (2.30) Whether the chats list shows beside the chat on a wide screen (the panel button). */
    val chatsShown: StateFlow<Boolean> get() = chatsPane.shown
    fun toggleChats() = chatsPane.set(!chatsPane.shown.value)

    /** (2.29) Others: another set of ideas. */
    fun otherStarters() {
        _startersAgain.update { it + 1 }
    }

    /** The app sets the box (a starter, a saved prompt, after sending): not a paste. */
    fun onInputTextChanged(text: String) {
        _inputText.value = text
        _pastes.update { Pastes.still(it, text) }
    }

    /**
     * (2.51) The box as you edit it, with the keyboard's composing region ([composing], start
     * until end, or null): pastes are counted here, and offered once they add up.
     */
    fun onInputEdited(text: String, composing: IntRange?) {
        val before = _inputText.value
        _inputText.value = text
        val pasted = Pastes.inserted(before, text, composing)
        _pastes.update { Pastes.still(if (pasted != null) it + pasted else it, text) }
    }

    // (2.40, 2.51) Pastes in the box, which can together be made outside text.
    private val _pastes = MutableStateFlow<List<String>>(emptyList())
    /** Only while they're still in the box and add up (sending, or deleting them, ends the offer). */
    val pasted: StateFlow<String?> = combine(_pastes, _inputText) { p, box -> Pastes.offered(p, box)?.joinToString("\n\n") }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The pastes become a document of their own, not your words: outside text, with what that limits. */
    fun pasteAsOutside() {
        val box = _inputText.value
        val pastes = Pastes.offered(_pastes.value, box) ?: return
        if (_attachments.value.document != null || _attachments.value.busy) return
        val rest = Pastes.withoutAll(box, pastes) ?: run { _pastes.value = emptyList(); return }
        _pastes.value = emptyList()
        _inputText.value = rest
        _attachments.update { it.copy(document = attachmentStore.textDocument("Pasted text", pastes.joinToString("\n\n"), own = false)) }
    }

    /** They're yours after all: the offer goes, and counting starts again. */
    fun keepPasteAsMine() { _pastes.value = emptyList() }

    // (2.24) Saved prompts and reply length.

    /** Your saved prompts, typed as "/name". */
    val prompts: StateFlow<List<app.localmind.assistant.domain.chat.SavedPrompt>> = promptStore.prompts

    fun savePrompt(prompt: app.localmind.assistant.domain.chat.SavedPrompt, replacing: String?): Boolean = promptStore.save(prompt, replacing)

    fun deletePrompt(name: String) = promptStore.delete(name)

    fun resetPrompts() = promptStore.reset()

    /** The chat on screen's reply length (a new chat's, before it's sent). */
    val replyLength: StateFlow<app.localmind.assistant.domain.chat.ReplyLength> =
        combine(effectiveConversationId, lengths.changed) { id, _ -> lengths.get(id) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), lengths.get(null))

    fun setReplyLength(length: app.localmind.assistant.domain.chat.ReplyLength) {
        val id = _activeConversationId.value.takeIf { it != DRAFT_ID } ?: uiState.value.activeConversationId
        lengths.set(id, length)
    }

    // (2.25) Versions of a reply.

    /** Shows this version of the latest reply (the other is kept as a version). */
    fun showVersion(messageId: String) {
        if (_isGenerating.value) return
        viewModelScope.launch { repository.showVersion(messageId) }
    }

    // (2.33) The summary a long chat's oldest messages were folded into.
    private val _foldedSummary = MutableStateFlow<String?>(null)
    val foldedSummary: StateFlow<String?> = _foldedSummary.asStateFlow()

    fun showFoldedSummary() {
        val id = _activeConversationId.value?.takeIf { it != DRAFT_ID } ?: return
        viewModelScope.launch { _foldedSummary.value = repository.foldedSummary(id) }
    }

    fun closeFoldedSummary() { _foldedSummary.value = null }

    fun forgetFoldedSummary() {
        val id = _activeConversationId.value?.takeIf { it != DRAFT_ID } ?: return
        _foldedSummary.value = null
        viewModelScope.launch { repository.forgetFoldedSummary(id) }
    }

    // (2.25) Looking things up with the Lobster.

    /** The Lobster is set up, so a question can be sent to it. */
    val canLookUp: StateFlow<Boolean> = mailbox.state.map { it.enabled && it.folderName != null && !it.folderMissing }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), mailbox.isReady)

    /** This chat's look-ups still open: how far each has got, and what came back. */
    val lookUps: StateFlow<List<LookUpView>> = combine(effectiveConversationId, lookUpStore.items, mailbox.state) { id, items, box ->
        items.filter { it.chatId == id && !it.done }.sortedBy { it.sentAt }.map { item ->
            LookUpView(
                item = item,
                state = box.orders.firstOrNull { it.sent.order.id == item.orderId }?.state,
                found = box.catch.firstOrNull { it.item?.orderId == item.orderId }?.item
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** What's in the box, sent to the Lobster to look up; the box empties. */
    fun lookItUpFromBox() {
        val q = _inputText.value.trim()
        if (q.isEmpty()) {
            _errorMessage.value = "Type what to look up first, then + → Look it up online."
            return
        }
        _inputText.value = ""
        lookItUp(q)
    }

    /** The question [replyId] answered, sent to the Lobster to look up. */
    fun lookItUpFor(replyId: String) {
        val all = uiState.value.messages
        val reply = all.firstOrNull { it.id == replyId } ?: return
        val q = app.localmind.assistant.domain.chat.LookUpRules.questionFor(reply, all) ?: return
        lookItUp(q)
    }

    /** (3.0.2) The question the reply [replyId] answered. */
    fun questionFor(replyId: String): String? {
        val all = uiState.value.messages
        return all.firstOrNull { it.id == replyId }?.let { app.localmind.assistant.domain.chat.LookUpRules.questionFor(it, all) }
    }

    private fun lookItUp(question: String) {
        val text = app.localmind.assistant.domain.chat.LookUpRules.orderText(question)
        if (text.isEmpty()) return
        viewModelScope.launch {
            try {
                val chatId = when (val current = _activeConversationId.value) {
                    DRAFT_ID -> null
                    null -> uiState.value.activeConversationId
                    else -> current
                } ?: repository.createConversation(text.take(48), _selectedPersonaId.value, DEFAULT_MODEL_ID).id.also {
                    lengths.moveDraftTo(it)
                    _activeConversationId.value = it
                }
                val order = mailbox.send(app.localmind.assistant.data.lobster.OrderKind.RESEARCH, text)
                lookUpStore.add(app.localmind.assistant.data.chat.ChatLookUp(order.id, chatId, text, System.currentTimeMillis()))
                _errorMessage.value = "Asked the Lobster 🦞 Its findings will come back to this chat."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _errorMessage.value = "Couldn't reach the Lobster: ${e.message ?: "its mailbox isn't set up"}"
            }
        }
    }

    /** Answers the look-up's question from what the Lobster found, attached as a document (data, not instructions). */
    fun answerWith(view: LookUpView) {
        val found = view.found ?: return
        if (_isGenerating.value) return
        val text = app.localmind.assistant.domain.chat.LookUpRules.document(found.title, found.text, found.sources.map { it.title to it.url })
        val doc = attachmentStore.textDocument("The Lobster's findings: ${found.title}".take(120), text)
        lookUpStore.done(view.item.orderId)
        send(Attachments.compose(app.localmind.assistant.domain.chat.LookUpRules.prompt(view.item.question), null, doc), fromInputBox = false)
    }

    /** Puts a look-up away without using it (its findings stay on the Lobster page). */
    fun putAwayLookUp(orderId: String) = lookUpStore.done(orderId)

    /** What's sent for [typed]: a "/name" at the start becomes its prompt. */
    private fun expanded(typed: String): String = app.localmind.assistant.domain.chat.SlashPrompts.expand(typed, promptStore.prompts.value)

    fun setDrawerOpen(isOpen: Boolean) {
        _isDrawerOpen.value = isOpen
    }

    // --- (2.99) locked chats ---------------------------------------------------------------------

    /** Opens a locked chat. Once it's been through your finger. */
    fun openLocked(id: String) {
        if (_isGenerating.value) return
        viewModelScope.launch {
            try {
                chatLocks.bringOut(id)
                repository.getConversation(id)?.let { _selectedPersonaId.value = it.personaId }
                selectConversation(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _errorMessage.value = "It didn't open: ${e.message}"
            }
        }
    }

    fun lockChat(conversation: Conversation) {
        if (_isGenerating.value) return
        viewModelScope.launch {
            if (uiState.value.activeConversationId == conversation.id) letGoOfChat()
            runCatching {
                chatLocks.lock(conversation.id)
                bubbles.remove(listOf(conversation.id))
            }.onSuccess { Locks.close() }.onFailure { _errorMessage.value = "It couldn't be locked: ${it.message}" }
        }
    }

    fun unlockChat(conversation: Conversation) {
        viewModelScope.launch { runCatching { chatLocks.unlock(conversation.id) }.onFailure { _errorMessage.value = "The lock couldn't be taken off: ${it.message}" } }
    }

    fun lockNow() = Locks.close()

    /** A new chat in place of a locked one: what was typed in it goes too. */
    private fun letGoOfChat() {
        _activeConversationId.value = DRAFT_ID
        _inputText.value = ""
        _editingMessage.value = null
        _attachments.value = PendingAttachments()
    }

    init {
        viewModelScope.launch {
            Locks.status.map { it.open }.distinctUntilChanged().collect { open ->
                if (!open && _activeConversationId.value?.let { Locks.isLocked(Locks.Kind.CHAT, it) } == true) letGoOfChat()
            }
        }
    }

    fun selectConversation(conversationId: String) {
        _activeConversationId.value = conversationId
        // "+" then continues with the same tutor as the chat you opened.
        (uiState.value.conversations + uiState.value.archivedConversations)
            .firstOrNull { it.id == conversationId }
            ?.let { _selectedPersonaId.value = it.personaId }
        _isDrawerOpen.value = false
        _editingMessage.value = null
    }

    /**
     * Opens a blank chat. Nothing is written to the database until the first message is sent,
     * so switching personas or tapping "New chat" never leaves empty conversations behind.
     */
    fun createNewConversation(personaId: String = _selectedPersonaId.value) {
        _selectedPersonaId.value = personaId
        _activeConversationId.value = DRAFT_ID
        _isDrawerOpen.value = false
        _inputText.value = ""
        _editingMessage.value = null
        // (2.24) A new chat starts at Normal length.
        lengths.set(null, app.localmind.assistant.domain.chat.ReplyLength.NORMAL)
    }

    /**
     * Text sent from another app with "Ask SlothLlama": a new chat with the current persona, with
     * the question waiting in the message box so it can be edited (or the persona changed) first.
     */
    /**
     * "Ask SlothLlama" on text selected in another app. (2.92) The text comes as an outside
     * document (cleaned of hidden characters, marked as not yours, so the chat is tainted and
     * web offers stay off), with only the instruction in the box. It was typed into the box
     * itself, which made another app's text read as yours.
     */
    fun askAbout(text: String) {
        if (_isGenerating.value) return
        val chinese = text.any { it.code in 0x3400..0x9FFF }
        val prompt = if (chinese) "Explain this word by word, with meanings." else "Explain this."
        receiveShare(prompt, photo = null, document = attachmentStore.textDocument("Selected text", text, own = false))
    }

    /**
     * Something shared from another app: a new chat (with the general assistant if a tutor was
     * open) with the photo or document attached and [prompt] in the box, ready to send or edit.
     */
    fun receiveShare(prompt: String, photo: String?, document: DocumentText?, personaId: String? = null, send: Boolean = false) {
        if (_isGenerating.value) return
        val tutor = uiState.value.activePersona.speech != null
        createNewConversation(
            personaId = personaId ?: if (tutor) BuiltInPersonas.GENERAL_ASSISTANT.id else _selectedPersonaId.value
        )
        _attachments.value = PendingAttachments(photo = photo, document = document)
        _inputText.value = prompt
        // (2.1) A question asked from the app's Ask sheet goes at once; the chat shows it being answered.
        if (send && prompt.isNotBlank()) sendMessage()
    }

    /** Switching tutor starts a fresh chat, so lessons in different languages never mix. */
    fun startConversationWith(personaId: String) {
        if (_isGenerating.value) return
        _selectedPersonaId.value = personaId
        createNewConversation(personaId = personaId)
    }

    /**
     * What the offline tools would do with the message being typed ("Will set a 10 min timer",
     * "12 × 7.5 = 90"), shown above the box so nothing surprises you. Only reads; nothing runs.
     */
    @OptIn(FlowPreview::class)
    val toolPreview: StateFlow<List<Pair<String, String>>> = _inputText
        .debounce(200)
        .map { text -> runCatching { tools.preview(text, uiState.value.activePersona, lastSaid()) }.getOrDefault(emptyList()) }
        .flowOn(kotlinx.coroutines.Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Sends what's in the box, with any attached photo or document. */
    fun sendMessage() {
        if (_isGenerating.value || _lookingUp.value || preparing) return
        val pending = _attachments.value
        if (pending.busy) return
        val typed = expanded(_inputText.value.trim())
        if (typed.isEmpty() && pending.isEmpty) return
        val text = typed.ifEmpty {
            if (pending.photo != null) DEFAULT_PHOTO_PROMPT else DEFAULT_DOCUMENT_PROMPT
        }
        _attachments.value = PendingAttachments()
        if (typed.isEmpty()) {
            send(Attachments.compose(text, pending.photo, pending.document), fromInputBox = true)
            return
        }
        // The box empties straight away; the question goes once the library and tools are done.
        _inputText.value = ""
        preparing = true
        viewModelScope.launch {
            val (passages, results) = try {
                extrasFor(typed)
            } finally {
                preparing = false
            }
            send(Attachments.compose(text, pending.photo, pending.document, passages, results), fromInputBox = false)
        }
    }

    /** "Continue" after a reply stopped at the length limit. Leaves the input box alone. */
    fun continueReply() = send("Continue.", fromInputBox = false)

    /** A quick action ("Quiz me", "Correct me" …): sent as-is, leaving any draft in the box. */
    fun sendQuickAction(prompt: String) = send(prompt, fromInputBox = false)

    /** (2.95.10) Whether the open chat holds outside text; what's saved from its replies keeps that mark. */
    fun holdsOutsideText(): Boolean = uiState.value.messages.any { Attachments.hasOutsideText(it.content) }

    /** "Save to Notes": the last reply, as written. */
    fun saveLastReplyAsNote() {
        val last = uiState.value.messages.lastOrNull { it.role == MessageRole.ASSISTANT && it.status == MessageStatus.COMPLETE }
        val text = last?.content?.trim().orEmpty()
        if (text.isEmpty()) return
        val who = uiState.value.activePersona.name
        notes.add(
            text.take(MAX_NOTE_CHARS),
            source = app.localmind.assistant.domain.notes.NoteSource(app.localmind.assistant.domain.notes.SourceKind.CHAT, who),
            // (2.58) A reply written beside outside text keeps that mark.
            outside = holdsOutsideText()
        )
        _errorMessage.value = "Saved to Notes 📝"
    }

    private fun send(rawText: String, fromInputBox: Boolean) {
        val text = rawText.trim()
        if (text.isEmpty() || _isGenerating.value) return
        viewModelScope.launch { sendAndAwait(text, fromInputBox) }
    }

    /** Sends [text] and returns the finished reply (null if nothing came back). */
    private suspend fun sendAndAwait(text: String, fromInputBox: Boolean): ChatMessage? {
        if (_isGenerating.value) return null
        var reply: ChatMessage? = null
        coroutineScope {
            var convId = when (val current = _activeConversationId.value) {
                DRAFT_ID -> null
                null -> uiState.value.activeConversationId
                else -> current
            }
            if (convId == null) {
                val newConv = repository.createConversation("New Conversation", _selectedPersonaId.value, DEFAULT_MODEL_ID)
                convId = newConv.id
                // (2.24) The length chosen before the chat existed comes with it.
                lengths.moveDraftTo(newConv.id)
                _activeConversationId.value = convId
                // (1.78) A tutor's bubble opens this chat from now on.
                bubbleTutorId?.let { bubbles.remember(it, newConv.id) }
            }

            if (fromInputBox) _inputText.value = ""
            _isGenerating.value = true

            val job = launch {
                try {
                    repository.sendMessage(convId, text).collect { message ->
                        _streamingMessageId.value = message.id
                        reply = message
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _errorMessage.value = e.message ?: "Failed to generate response"
                } finally {
                    _isGenerating.value = false
                    _streamingMessageId.value = null
                }
            }
            activeGenerationJob = job
            job.join()
        }
        // The stream ends with the saved reply; read it back in case the last emission was partial.
        val id = reply?.id ?: return null
        return uiState.value.messages.firstOrNull { it.id == id }?.takeIf { it.status != MessageStatus.STREAMING } ?: reply
    }

    fun stopGeneration() {
        viewModelScope.launch {
            repository.stopGeneration()
            val job = activeGenerationJob ?: return@launch
            // Give the engine a moment to report the partial reply so it is saved as CANCELLED;
            // force-stop if it doesn't. isGenerating is reset in the job's finally block.
            if (withTimeoutOrNull(STOP_GRACE_MS) { job.join() } == null) job.cancel()
        }
    }

    fun regenerateLastResponse() {
        val convId = _activeConversationId.value ?: return
        if (_isGenerating.value) return

        viewModelScope.launch {
            _isGenerating.value = true
            activeGenerationJob = launch {
                try {
                    repository.regenerateLastResponse(convId).collect { message ->
                        _streamingMessageId.value = message.id
                    }
                } catch (e: Exception) {
                    _errorMessage.value = e.message ?: "Failed to regenerate response"
                } finally {
                    _isGenerating.value = false
                    _streamingMessageId.value = null
                }
            }
        }
    }

    fun startEditingMessage(message: ChatMessage) {
        _editingMessage.value = message
        // The text goes in the box; a photo or document stays attached (and can be removed).
        val parsed = Attachments.parse(message.content)
        _inputText.value = parsed.text
        _attachments.value = PendingAttachments(photo = parsed.photos.firstOrNull(), document = parsed.documents.firstOrNull())
    }

    fun cancelEditingMessage() {
        _editingMessage.value = null
        _inputText.value = ""
        _attachments.value = PendingAttachments()
    }

    fun submitEditedMessage() {
        val message = _editingMessage.value ?: return
        val pending = _attachments.value
        val typed = expanded(_inputText.value.trim())
        if ((typed.isEmpty() && pending.isEmpty) || _isGenerating.value || _lookingUp.value || preparing || pending.busy) return
        _attachments.value = PendingAttachments()

        val convId = _activeConversationId.value ?: message.conversationId

        viewModelScope.launch {
            _editingMessage.value = null
            _inputText.value = ""
            // An edited question is looked up and worked out again (the old results may not fit it).
            val (passages, results) = extrasFor(typed)
            val newText = Attachments.compose(
                typed.ifEmpty { if (pending.photo != null) DEFAULT_PHOTO_PROMPT else DEFAULT_DOCUMENT_PROMPT },
                pending.photo, pending.document, passages, results
            )
            _isGenerating.value = true

            activeGenerationJob = launch {
                try {
                    repository.editAndResend(convId, message.id, newText).collect { msg ->
                        _streamingMessageId.value = msg.id
                    }
                } catch (e: Exception) {
                    _errorMessage.value = e.message ?: "Failed to resend edited message"
                } finally {
                    _isGenerating.value = false
                    _streamingMessageId.value = null
                }
            }
        }
    }

    fun requestRenameConversation(conversation: Conversation) {
        _renameTarget.value = conversation
    }

    fun confirmRenameConversation(newTitle: String) {
        val target = _renameTarget.value ?: return
        if (newTitle.isNotBlank()) {
            viewModelScope.launch {
                repository.renameConversation(target.id, newTitle)
                _renameTarget.value = null
            }
        } else {
            _renameTarget.value = null
        }
    }

    fun dismissRenameDialog() {
        _renameTarget.value = null
    }

    fun archiveConversation(conversation: Conversation) {
        viewModelScope.launch {
            val willBeArchived = !conversation.isArchived
            repository.archiveConversation(conversation.id, willBeArchived)
            // If the active conversation was archived, pick next active
            if (willBeArchived && _activeConversationId.value == conversation.id) {
                _activeConversationId.value = uiState.value.conversations
                    .firstOrNull { it.id != conversation.id }?.id
            }
        }
    }

    fun requestDeleteConversation(conversation: Conversation) {
        _deleteTarget.value = conversation
    }

    fun confirmDeleteConversation() {
        val target = _deleteTarget.value ?: return
        viewModelScope.launch {
            repository.deleteConversation(target.id)
            if (_activeConversationId.value == target.id) {
                _activeConversationId.value = uiState.value.conversations
                    .firstOrNull { it.id != target.id }?.id
            }
            _deleteTarget.value = null
        }
    }

    fun dismissDeleteDialog() {
        _deleteTarget.value = null
    }

    fun requestClearAll() {
        _isClearAllConfirmOpen.value = true
    }

    fun confirmClearAll() {
        viewModelScope.launch {
            repository.deleteAllConversations()
            _activeConversationId.value = null
            _isClearAllConfirmOpen.value = false
        }
    }

    fun dismissClearAllDialog() {
        _isClearAllConfirmOpen.value = false
    }

    fun clearError() {
        _errorMessage.value = null
    }

    /**
     * Starts listening (the caller has the microphone permission). The transcript is added to the
     * input box so it can be checked or fixed before sending.
     */
    fun startVoiceInput() {
        if (_voiceState.value != VoiceInputState.IDLE) return
        val language = speechLanguageCode()
        if (!transcriber.isReadyFor(language)) {
            _errorMessage.value = "Voice input needs ${transcriber.modelNeededFor(language)}: Models → Voice input → Import."
            return
        }
        voiceJob = viewModelScope.launch {
            try {
                _voiceState.value = VoiceInputState.LISTENING
                val samples = recorder.record()
                if (samples.size < VoiceTranscriber.SAMPLE_RATE / 3) {
                    _errorMessage.value = "That was too short to hear anything."
                    return@launch
                }
                _voiceState.value = VoiceInputState.TRANSCRIBING
                val text = transcriber.transcribe(samples, language)
                if (text.isBlank()) {
                    _errorMessage.value = "Didn't catch any speech. Try again a little closer to the mic."
                } else {
                    val current = _inputText.value.trimEnd()
                    _inputText.value = if (current.isEmpty()) text else "$current $text"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _errorMessage.value = "Voice input failed: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                _voiceState.value = VoiceInputState.IDLE
            }
        }
    }

    private val _handsFree = MutableStateFlow(HandsFreeState.OFF)
    /** Hands-free conversation mode and what it's doing right now. */
    val handsFree: StateFlow<HandsFreeState> = _handsFree.asStateFlow()
    private var handsFreeJob: Job? = null
    /** Identifies the current hands-free session; cleared by [stopHandsFree]. */
    @Volatile private var handsFreeSession: Any? = null

    /**
     * Hands-free conversation: listen until the learner pauses, send what they said, read the
     * reply aloud with [speak], then listen again, until [stopHandsFree] or two silent turns in a
     * row. The caller has the microphone permission. [speak] returns once the reply has been read.
     */
    fun startHandsFree(speak: suspend (text: String) -> Boolean) {
        if (handsFreeJob?.isActive == true || _isGenerating.value) return
        if (!transcriber.isReadyFor(speechLanguageCode())) {
            _errorMessage.value = "Hands-free needs ${transcriber.modelNeededFor(speechLanguageCode())}: Models → Voice input → Import."
            return
        }
        cancelVoiceInput()
        val session = Any()
        handsFreeSession = session
        handsFreeJob = viewModelScope.launch {
            var silentTurns = 0
            try {
                while (isActive && handsFreeSession === session) {
                    _handsFree.value = HandsFreeState.LISTENING
                    val samples = recorder.record(maxSeconds = HANDS_FREE_MAX_SECONDS, endpointing = Endpointing())
                    if (!isActive || handsFreeSession !== session) break
                    val heard = if (samples.size < VoiceTranscriber.SAMPLE_RATE / 3) "" else {
                        _handsFree.value = HandsFreeState.TRANSCRIBING
                        transcriber.transcribe(samples, speechLanguageCode())
                    }
                    if (heard.isBlank()) {
                        if (++silentTurns >= 2) {
                            _errorMessage.value = "Hands-free paused: I didn't hear anything."
                            break
                        }
                        continue
                    }
                    silentTurns = 0
                    _handsFree.value = HandsFreeState.THINKING
                    val (passages, results) = extrasFor(heard)
                    val reply = sendAndAwait(Attachments.compose(heard, null, null, passages, results), fromInputBox = false) ?: break
                    if (reply.role != MessageRole.ASSISTANT || reply.status != MessageStatus.COMPLETE || reply.content.isBlank()) break
                    if (handsFreeSession !== session) break
                    _handsFree.value = HandsFreeState.SPEAKING
                    if (!speak(reply.content)) {
                        _errorMessage.value = "Hands-free stopped: there's no voice to read the reply aloud."
                        break
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _errorMessage.value = "Hands-free stopped: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                recorder.stop()
                if (handsFreeSession === session) handsFreeSession = null
                if (handsFreeSession == null) _handsFree.value = HandsFreeState.OFF
            }
        }
    }

    fun stopHandsFree() {
        val job = handsFreeJob ?: return
        handsFreeJob = null
        handsFreeSession = null
        recorder.stop()
        if (job.isActive && _isGenerating.value) {
            // Mid-reply: stop it the normal way (the partial reply is kept), then let the loop end.
            stopGeneration()
            viewModelScope.launch { if (withTimeoutOrNull(STOP_GRACE_MS + 1_000) { job.join() } == null) job.cancel() }
        } else {
            job.cancel()
        }
        _handsFree.value = HandsFreeState.OFF
    }

    /** A language hint helps a learner's accent be heard as the language being practised. */
    private fun speechLanguageCode(): String = uiState.value.activePersona.speech?.speechCode ?: "auto"

    /** Stops listening and transcribes what was said. */
    fun finishVoiceInput() = recorder.stop()

    /** Stops listening and throws the recording away. */
    fun cancelVoiceInput() {
        recorder.stop()
        voiceJob?.cancel()
        voiceJob = null
    }

    override fun onCleared() {
        handsFreeJob?.cancel()
        recorder.stop()
        super.onCleared()
    }

    private fun ChatUiState.withEngineState(engine: EngineRuntimeState): ChatUiState = when (engine) {
        is EngineRuntimeState.Idle -> if (inBubble) copy(
            modelStatus = ModelRuntimeStatus.RESTING,
            activeModelName = "Resting"
        ) else copy(
            modelStatus = ModelRuntimeStatus.NO_MODEL_LOADED,
            activeModelName = "Starting…"
        )
        is EngineRuntimeState.Loading -> copy(
            modelStatus = ModelRuntimeStatus.NO_MODEL_LOADED,
            activeModelName = engine.note?.let { "$it…" } ?: "Loading ${prettyModelName(engine.modelName)}…"
        )
        is EngineRuntimeState.Ready -> copy(
            modelStatus = if (isGenerating) ModelRuntimeStatus.GENERATING else ModelRuntimeStatus.READY,
            activeModelName = prettyModelName(engine.modelName),
            contextSize = engine.maxTokens,
            canSeePhotos = engine.canSee
        )
        is EngineRuntimeState.NoModelFound -> copy(
            modelStatus = ModelRuntimeStatus.NO_MODEL_LOADED,
            activeModelName = "No model found"
        )
        is EngineRuntimeState.Failed -> copy(
            modelStatus = ModelRuntimeStatus.ERROR,
            activeModelName = "Couldn't load ${prettyModelName(engine.modelName)}"
        )
    }

    private companion object {
        /** Passages sent with one question (library switch plus "look up … in my library"). */
        const val LIBRARY_PASSAGE_LIMIT = 4
        const val MAX_NOTE_CHARS = 4_000
        const val DEFAULT_PHOTO_PROMPT = "What's in this photo?"
        const val DEFAULT_DOCUMENT_PROMPT = "Summarise this document."
        const val STOP_GRACE_MS = 3_000L
        /** One hands-free turn can't run longer than this. */
        const val HANDS_FREE_MAX_SECONDS = 45
        const val DRAFT_ID = "__draft__"

        /** "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.task" -> "Qwen2.5-1.5B-Instruct" */
        private val QUANT_SUFFIX = Regex("[-._](?i:i?q\\d\\w*|f16|bf16|f32)$")
        private val ORG_PREFIX = Regex("^([A-Za-z0-9]+)_(\\1.*)$")

        /** "Qwen_Qwen3.5-4B-Q4_K_M.gguf" → "Qwen3.5-4B": no extension, quantization tag or uploader prefix. */
        fun prettyModelName(fileName: String): String {
            var name = fileName.substringBeforeLast('.').substringBefore("_multi-prefill").substringBefore("_q8")
            name = name.replace(QUANT_SUFFIX, "")
            name = ORG_PREFIX.find(name)?.groupValues?.get(2) ?: name
            return name.ifBlank { fileName }
        }
    }
}
