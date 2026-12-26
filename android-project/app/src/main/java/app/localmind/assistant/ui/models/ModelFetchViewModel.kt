package app.localmind.assistant.ui.models

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.localmind.assistant.data.lobster.FetchProgress
import app.localmind.assistant.data.lobster.LobsterMailbox
import app.localmind.assistant.data.lobster.ModelCatch
import app.localmind.assistant.data.lobster.OrderKind
import app.localmind.assistant.data.lobster.OrderState
import app.localmind.assistant.data.lobster.OrderView
import app.localmind.assistant.data.models.ModelLibrary
import app.localmind.assistant.domain.models.ModelOrder
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What the "Fetch with the Lobster" card shows. */
data class FetchUiState(
    val lobsterReady: Boolean = false,
    /** Model orders on their way (not yet brought back). */
    val pending: List<OrderView> = emptyList(),
    val progress: FetchProgress? = null,
    val arrived: List<ModelCatch> = emptyList(),
    /** The catch being imported, and how far (0–1). */
    val importing: Pair<String, Float>? = null,
    val message: String? = null
)

/**
 * (1.67) Models through the Lobster: an order for a Hugging Face file, its progress from the
 * Lobster's heartbeat, and the Import of what it brought, checked against the SHA-256 Hugging
 * Face publishes before it's kept. SlothLlama itself still never goes online.
 */
@HiltViewModel
class ModelFetchViewModel @Inject constructor(
    private val mailbox: LobsterMailbox,
    private val library: ModelLibrary,
    private val meaning: app.localmind.assistant.data.meaning.MeaningModel
) : ViewModel() {

    private val local = MutableStateFlow(FetchUiState())

    val state: StateFlow<FetchUiState> = combine(local, mailbox.state) { l, m ->
        l.copy(
            lobsterReady = mailbox.isReady,
            pending = m.orders.filter { it.sent.order.kind == OrderKind.MODEL.id && it.state != OrderState.DONE },
            progress = m.status?.fetch,
            arrived = m.models
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), local.value)

    init {
        viewModelScope.launch { runCatching { mailbox.refresh() } }
    }

    /** Sends the order; [file] empty asks for the repository's list. False when it isn't a valid ask. */
    fun send(repo: String, file: String, vision: String): Boolean {
        val text = ModelOrder.text(repo, file, vision)
        if (text == null) {
            local.update {
                it.copy(message = "Give the repository as owner/name, and the model's .gguf file as Hugging Face lists it (a vision file needs its model).")
            }
            return false
        }
        val listOnly = file.isBlank()
        viewModelScope.launch {
            runCatching { mailbox.send(OrderKind.MODEL, text, deliver = "models") }
                .onSuccess { local.update { it.copy(message = if (listOnly) "Asked the Lobster for the files in ${text.substringBefore(' ')}" else "Sent to the Lobster: ${file.trim()}") } }
                .onFailure { e -> local.update { it.copy(message = e.message ?: "Couldn't write to the mailbox") } }
        }
        return true
    }

    /** Copies the model (and its vision file) in, each checked against its published SHA-256. */
    fun import(mc: ModelCatch) {
        val ready = mc.ready ?: return
        if (local.value.importing != null) return
        viewModelScope.launch {
            local.update { it.copy(importing = mc.fileName to 0f) }
            try {
                val main = ready.files.firstOrNull { it.role == "model" } ?: ready.files.first()
                val uri = mailbox.modelFile(main.name) ?: error("${main.name} isn't in the mailbox's models folder (still syncing?)")
                // (2.8) An embedding model goes to search by meaning (and the Express's grouping).
                if (ModelOrder.isEmbedding(main.name)) {
                    meaning.import(uri, expectedSha256 = main.sha256).getOrThrow()
                    mailbox.doneWithModel(mc, deleteFiles = true)
                    local.update { it.copy(message = "${main.name} is ready for search by meaning and the Express: its SHA-256 matches Hugging Face.") }
                    return@launch
                }
                val model = library.import(uri, expectedSha256 = main.sha256) { p -> local.update { s -> s.copy(importing = mc.fileName to p * 0.9f) } }
                ready.files.firstOrNull { it.role == "vision" }?.let { v ->
                    val vu = mailbox.modelFile(v.name) ?: error("${v.name} isn't in the mailbox's models folder")
                    library.importProjector(model, vu, expectedSha256 = v.sha256) { p -> local.update { s -> s.copy(importing = mc.fileName to 0.9f + p * 0.1f) } }
                }
                mailbox.doneWithModel(mc, deleteFiles = true)
                local.update { it.copy(message = "Imported ${model.displayName}: its SHA-256 matches Hugging Face. Tap it to load.") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                local.update { it.copy(message = "Import failed: ${e.message}") }
            } finally {
                local.update { it.copy(importing = null) }
            }
        }
    }

    /** Puts a catch away (the files stay in the mailbox folder unless [deleteFiles]). */
    fun dismiss(mc: ModelCatch, deleteFiles: Boolean = false) {
        viewModelScope.launch { mailbox.doneWithModel(mc, deleteFiles) }
    }

    fun clearMessage() = local.update { it.copy(message = null) }

    /**
     * (2.62) A newer file fetched: an ordinary model order, checked as every one is. (2.64) At
     * the commit the notice named, so what you approved is what comes.
     */
    fun fetchUpdate(item: app.localmind.assistant.data.lobster.ModelUpdateItem) {
        val text = ModelOrder.pinnedText(item.repo, item.path, item.commit)
        if (text == null) { send(item.repo, item.path, ""); return }
        viewModelScope.launch {
            runCatching { mailbox.send(OrderKind.MODEL, text, deliver = "models") }
                .onSuccess { local.update { it.copy(message = "Sent to the Lobster: ${item.path.substringAfterLast('/')} at commit ${item.commit.take(7)}") } }
                .onFailure { e -> local.update { it.copy(message = e.message ?: "Couldn't write to the mailbox") } }
        }
    }

    /** (2.64) Whether a model waiting in the mailbox changes the chat template of the one you have (null: nothing to compare). */
    suspend fun templateChanged(mc: ModelCatch): Boolean? {
        val main = mc.ready?.files?.firstOrNull { it.role == "model" } ?: return null
        val uri = runCatching { mailbox.modelFile(main.name) }.getOrNull() ?: return null
        return runCatching { library.templateChanged(uri, main.name) }.getOrNull()
    }

    /** (2.62) No more notices about [repo]; this one goes. */
    fun mute(mc: ModelCatch, repo: String) {
        viewModelScope.launch {
            runCatching { mailbox.muteModelRepo(repo) }
            runCatching { mailbox.doneWithModel(mc, deleteFiles = false) }
            local.update { it.copy(message = "You won't be told about newer files in $repo") }
        }
    }
}
