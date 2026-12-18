package app.localmind.assistant.data.edition

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.localmind.assistant.domain.edition.Briefs
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit

/**
 * (2.10) Writes the newest paper's summaries while the tablet is charging, with the app closed:
 * it wakes the app (grouping across languages first, then the writer) and keeps it awake until
 * there's nothing left to write, or for nine minutes; the next run carries on. Runs hourly while
 * charging, and soon after a paper arrives. Nothing is sent anywhere: it's the same writing as
 * with the Express open.
 */
@HiltWorker
class ExpressWritingWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val store: EditionStore,
    private val grouping: ExpressGrouping,
    private val writer: ExpressWriter
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        store.load()
        if (store.setup.value.summaries == Briefs.OFF || store.latest.value == null) return Result.success()
        grouping.start()
        writer.start()
        withTimeoutOrNull(ExpressWriting.LIMIT_MS) {
            // Let it pick up, then stay while there's writing to do (or joining before it).
            delay(5_000)
            var idle = 0
            while (idle < 2) {
                val busy = writer.pending() || writer.state.value is WriterState.Writing ||
                    grouping.state.value is GroupingState.Working
                idle = if (busy) 0 else idle + 1
                delay(15_000)
            }
        }
        return Result.success()
    }
}

object ExpressWriting {
    private const val PERIODIC = "express-writing"
    private const val SOON = "express-writing-soon"
    /** Under WorkManager's ten minutes. */
    const val LIMIT_MS = 9 * 60_000L

    private fun constraints() = Constraints.Builder()
        .setRequiresCharging(true)
        .setRequiresBatteryNotLow(true)
        .build()

    /** Hourly while charging (kept as is if already scheduled). */
    fun schedule(context: Context) {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PERIODIC,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<ExpressWritingWorker>(1, TimeUnit.HOURS).setConstraints(constraints()).build()
        )
    }

    /** Soon after a paper arrives, once the tablet is charging. */
    fun soon(context: Context) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            SOON,
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<ExpressWritingWorker>().setConstraints(constraints()).build()
        )
    }
}
