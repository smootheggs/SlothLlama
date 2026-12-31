package app.localmind.assistant.data.inference

import android.app.ApplicationExitInfo

/**
 * (2.96.1) Whether the GPU is to blame when the app ended while a model was starting on it. A model
 * that's blamed runs on the CPU until you retry it, several times slower, so it has to be earned.
 */
object GpuBlame {
    enum class Verdict { GPU, DOUBT, NOT_THE_GPU }

    /** This many doubtful endings in a row, with no reply written on the GPU between them, count as its fault. */
    const val MAX_DOUBTS = 3
    private const val KILLED = 9

    /**
     * [reason]: an [ApplicationExitInfo] reason, null when Android recorded none. [doubts]: doubtful
     * endings in a row for this model, this one included. [status]: the signal, for one that was signalled.
     */
    fun of(reason: Int?, doubts: Int, status: Int = KILLED): Verdict = when (reason) {
        // The app was replaced or changed from outside: nothing to do with the model.
        ApplicationExitInfo.REASON_PACKAGE_UPDATED,
        ApplicationExitInfo.REASON_PACKAGE_STATE_CHANGE,
        ApplicationExitInfo.REASON_PERMISSION_CHANGE,
        ApplicationExitInfo.REASON_DEPENDENCY_DIED,
        ApplicationExitInfo.REASON_FREEZER -> Verdict.NOT_THE_GPU
        // Closed by you, or by Android for its memory. Once is ordinary; again and again, the model
        // hangs the GPU or doesn't fit.
        ApplicationExitInfo.REASON_USER_REQUESTED,
        ApplicationExitInfo.REASON_USER_STOPPED,
        ApplicationExitInfo.REASON_LOW_MEMORY,
        ApplicationExitInfo.REASON_EXIT_SELF,
        ApplicationExitInfo.REASON_OTHER -> if (doubts >= MAX_DOUBTS) Verdict.GPU else Verdict.DOUBT
        // Killed from outside is the same; any other signal is a crash.
        ApplicationExitInfo.REASON_SIGNALED -> if (status == KILLED && doubts < MAX_DOUBTS) Verdict.DOUBT else Verdict.GPU
        // A crash, a freeze, or no record at all: as before.
        else -> Verdict.GPU
    }
}
