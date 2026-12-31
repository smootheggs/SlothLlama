package app.localmind.assistant.data.inference

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch

/**
 * (2.95.11) This flow, with [stop] called if its collector goes away before it's done. For a flow
 * whose work blocks a thread and can't be cancelled, only told to stop: [stop] is called at once,
 * and the collector still waits for the work to end, so a lock held around it is freed only then.
 * Not called when the flow ends by itself.
 */
internal fun <T> Flow<T>.whenAbandoned(stop: () -> Unit): Flow<T> = flow {
    coroutineScope {
        var done = false
        val watch = launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                awaitCancellation()
            } finally {
                if (!done) stop()
            }
        }
        emitAll(this@whenAbandoned)
        done = true
        watch.cancel()
    }
}
