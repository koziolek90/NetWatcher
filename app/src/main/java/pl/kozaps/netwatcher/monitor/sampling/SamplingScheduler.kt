package pl.kozaps.netwatcher.monitor.sampling

import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequest
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import pl.kozaps.netwatcher.data.settings.MonitorSettings
import pl.kozaps.netwatcher.monitor.worker.SampleWorker
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Owns all WorkManager scheduling for sampling:
 *
 * 1. **Chain** ([CHAIN_WORK_NAME]): a one-time request with `initialDelay = intervalMinutes`.
 *    [start] enqueues it with [ExistingWorkPolicy.REPLACE]; each finished [SampleWorker] run
 *    enqueues the next link via [enqueueNextInChain] (also REPLACE).
 * 2. **Safety net** ([SAFETY_NET_WORK_NAME]): a 15-minute periodic request enqueued with
 *    [ExistingPeriodicWorkPolicy.KEEP]. It samples and calls [ensureChain], which re-creates the
 *    chain with [ExistingWorkPolicy.KEEP] only if no chain link is pending.
 *
 * No network constraint is set; `requiresBatteryNotLow` follows the user setting. Both requests are
 * persisted by WorkManager and survive reboots without a BOOT_COMPLETED receiver.
 */
@Singleton
class SamplingScheduler @Inject constructor(
    private val workManager: WorkManager,
) {

    /** Enqueues the chain (REPLACE) and the safety net (KEEP). */
    fun start(settings: MonitorSettings) {
        workManager.enqueueUniqueWork(CHAIN_WORK_NAME, ExistingWorkPolicy.REPLACE, chainRequest(settings))
        workManager.enqueueUniquePeriodicWork(
            SAFETY_NET_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            safetyNetRequest(settings),
        )
    }

    /** Cancels both unique works. */
    fun stop() {
        workManager.cancelUniqueWork(CHAIN_WORK_NAME)
        workManager.cancelUniqueWork(SAFETY_NET_WORK_NAME)
    }

    /**
     * Re-applies changed settings (interval, constraints). Cancel and enqueue operations are
     * executed by WorkManager in order, so KEEP on the safety net sees the cancelled work and
     * enqueues a fresh request with the new constraints.
     */
    fun restart(settings: MonitorSettings) {
        stop()
        start(settings)
    }

    /**
     * Called at the end of a chain run: enqueues the next link with REPLACE. The caller's own
     * (finished) work item is the one replaced, so this must be the worker's last action.
     */
    fun enqueueNextInChain(settings: MonitorSettings) {
        workManager.enqueueUniqueWork(CHAIN_WORK_NAME, ExistingWorkPolicy.REPLACE, chainRequest(settings))
    }

    /** Called by the safety net: restarts the chain only if it was dropped (KEEP). */
    fun ensureChain(settings: MonitorSettings) {
        workManager.enqueueUniqueWork(CHAIN_WORK_NAME, ExistingWorkPolicy.KEEP, chainRequest(settings))
    }

    /** Next expected run of the chain in epoch millis, or `null` when nothing is scheduled. */
    fun observeNextRunMillis(): Flow<Long?> =
        workManager.getWorkInfosForUniqueWorkFlow(CHAIN_WORK_NAME).map { infos ->
            infos.firstOrNull { it.state == WorkInfo.State.ENQUEUED }
                ?.nextScheduleTimeMillis
                ?.takeIf { it != Long.MAX_VALUE }
        }

    internal fun chainRequest(settings: MonitorSettings): OneTimeWorkRequest =
        OneTimeWorkRequestBuilder<SampleWorker>()
            .setInitialDelay(settings.intervalMinutes.toLong(), TimeUnit.MINUTES)
            .setConstraints(constraints(settings))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
            .setInputData(workDataOf(SampleWorker.KEY_ORIGIN to SampleWorker.ORIGIN_CHAIN))
            .addTag(TAG)
            .build()

    internal fun safetyNetRequest(settings: MonitorSettings): PeriodicWorkRequest =
        PeriodicWorkRequestBuilder<SampleWorker>(SAFETY_NET_INTERVAL_MINUTES, TimeUnit.MINUTES)
            .setConstraints(constraints(settings))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
            .setInputData(workDataOf(SampleWorker.KEY_ORIGIN to SampleWorker.ORIGIN_SAFETY_NET))
            .addTag(TAG)
            .build()

    private fun constraints(settings: MonitorSettings): Constraints =
        Constraints.Builder()
            // Deliberately no setRequiredNetworkType: we must sample regardless of network.
            .setRequiresBatteryNotLow(settings.requireBatteryNotLow)
            .build()

    companion object {
        const val CHAIN_WORK_NAME = "sampling-chain"
        const val SAFETY_NET_WORK_NAME = "sampling-safety-net"
        const val TAG = "sampling"
        const val SAFETY_NET_INTERVAL_MINUTES = 15L
        const val BACKOFF_SECONDS = 30L
    }
}
