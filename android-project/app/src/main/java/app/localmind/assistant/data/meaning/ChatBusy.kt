package app.localmind.assistant.data.meaning

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicInteger

/**
 * Whether the chat is using the model, so background work (reading for meaning, the Express's
 * summaries) can wait its turn. [busy] covers replies and (2.33) folding a long chat's older
 * messages; [replying] covers replies only, so the folding itself can step aside for one.
 */
object ChatBusy {
    private val count = AtomicInteger(0)
    private val replies = AtomicInteger(0)
    private val _busy = MutableStateFlow(false)
    private val _replying = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()
    val replying: StateFlow<Boolean> = _replying.asStateFlow()

    /** A reply is being written. */
    fun begin() {
        _replying.value = replies.incrementAndGet() > 0
        _busy.value = count.incrementAndGet() > 0
    }

    fun end() {
        _replying.value = replies.updateAndGet { maxOf(0, it - 1) } > 0
        _busy.value = count.updateAndGet { maxOf(0, it - 1) } > 0
    }

    /** (2.33) Chat work that isn't a reply (folding older messages). */
    fun beginTidy() {
        _busy.value = count.incrementAndGet() > 0
    }

    fun endTidy() {
        _busy.value = count.updateAndGet { maxOf(0, it - 1) } > 0
    }
}
