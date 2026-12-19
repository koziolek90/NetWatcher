package pl.kozaps.netwatcher.monitor.worker

import android.content.Context
import android.database.SQLException
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import pl.kozaps.netwatcher.data.settings.MonitorSettings
import pl.kozaps.netwatcher.data.settings.SettingsRepository
import pl.kozaps.netwatcher.monitor.sampling.SampleProcessor
import pl.kozaps.netwatcher.monitor.sampling.SamplingScheduler
import java.io.IOException

/**
 * Short-lived sampling run, used both for the one-time chain and the periodic safety net
 * (distinguished by [KEY_ORIGIN]).
 *
 * The finally block guarantees the chain continues even when sampling throws:
 * - chain run → enqueue the next link (REPLACE), unless this attempt returns `retry()`, in which
 *   case the retried attempt will continue the chain;
 * - safety-net run → re-create the chain only if it was dropped (KEEP).
 * Nothing is scheduled when monitoring was switched off or the work was cancelled.
 */
@HiltWorker
class SampleWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val processor: SampleProcessor,
    private val settingsRepository: SettingsRepository,
    private val scheduler: SamplingScheduler,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val isChain = inputData.getString(KEY_ORIGIN) != ORIGIN_SAFETY_NET
        var settings: MonitorSettings? = null
        var result: Result = Result.failure()
        var retrying = false
        var cancelled = false
        try {
            val s = settingsRepository.current().also { settings = it }
            if (!s.monitoringEnabled) return Result.success()
            processor.sample(s)
            result = Result.success()
        } catch (e: CancellationException) {
            cancelled = true
            throw e
        } catch (e: Exception) {
            // Only the exception type is logged; never any usage data.
            Log.w(TAG, "Sampling failed (${e.javaClass.simpleName}), attempt $runAttemptCount")
            retrying = isRecoverable(e) && runAttemptCount < MAX_RETRY_ATTEMPTS
            result = if (retrying) Result.retry() else Result.failure()
        } finally {
            if (!cancelled && !retrying) continueChain(isChain, settings)
        }
        return result
    }

    /**
     * Settings are re-read here (DataStore serves them from memory) rather than reusing the value
     * read at the start of the run, so a Stop that happened mid-run is respected.
     */
    private suspend fun continueChain(isChain: Boolean, known: MonitorSettings?) {
        if (isStopped) return
        val s = runCatching { settingsRepository.current() }.getOrNull() ?: known ?: return
        if (!s.monitoringEnabled) return
        if (isChain) scheduler.enqueueNextInChain(s) else scheduler.ensureChain(s)
    }

    private fun isRecoverable(e: Exception): Boolean = e is IOException || e is SQLException ||
        e is android.database.sqlite.SQLiteException

    companion object {
        const val KEY_ORIGIN = "origin"
        const val ORIGIN_CHAIN = "chain"
        const val ORIGIN_SAFETY_NET = "safety_net"
        const val MAX_RETRY_ATTEMPTS = 3
        private const val TAG = "SampleWorker"
    }
}
