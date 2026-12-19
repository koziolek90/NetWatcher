package pl.kozaps.netwatcher.monitor.sampling

import androidx.room.withTransaction
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import pl.kozaps.netwatcher.data.db.AlertEntity
import pl.kozaps.netwatcher.data.db.MonitorStateEntity
import pl.kozaps.netwatcher.data.db.NetWatcherDatabase
import pl.kozaps.netwatcher.data.db.SampleEntity
import pl.kozaps.netwatcher.data.settings.MonitorSettings
import pl.kozaps.netwatcher.monitor.domain.AlertPolicy
import pl.kozaps.netwatcher.monitor.domain.Clock
import pl.kozaps.netwatcher.monitor.domain.UsageDelta
import pl.kozaps.netwatcher.monitor.domain.UsagePoint
import pl.kozaps.netwatcher.monitor.domain.WindowEvaluator
import pl.kozaps.netwatcher.monitor.domain.mbToBytes
import pl.kozaps.netwatcher.monitor.domain.minutesToMillis
import pl.kozaps.netwatcher.notify.AlertNotifier
import javax.inject.Inject
import javax.inject.Singleton

/** What a single sampling run did. */
sealed interface SampleOutcome {
    /** The cellular counter is not supported on this device; nothing was evaluated. */
    data object CounterUnavailable : SampleOutcome

    /** First reading: stored as the baseline, no delta yet. */
    data object BaselineStored : SampleOutcome

    /**
     * A run that evaluated the window.
     *
     * @property sampleWritten `false` when the run was a near-duplicate (zero delta < 30 s after
     * the previous sample) and nothing was written.
     */
    data class Evaluated(
        val deltaBytes: Long,
        val windowTotalBytes: Long,
        val sampleWritten: Boolean,
        val alertRaised: Boolean,
    ) : SampleOutcome
}

/**
 * The body of one sampling run (steps 1–7 of the worker). Serialized by a process-wide [Mutex] and
 * a single Room transaction, so concurrent or duplicate runs (chain + safety net) can never
 * double-count a delta or raise two alerts.
 */
@Singleton
class SampleProcessor @Inject constructor(
    private val database: NetWatcherDatabase,
    private val counter: CellularCounter,
    private val wifiState: WifiStateProvider,
    private val notifier: AlertNotifier,
    private val clock: Clock,
) {
    private val mutex = Mutex()
    private val dao = database.monitorDao()

    /** Performs one sample with the given [settings]. Database writes happen in one transaction. */
    suspend fun sample(settings: MonitorSettings): SampleOutcome = mutex.withLock {
        val reading = counter.read()
        val now = clock.nowMillis()
        if (reading !is CounterReading.Available) {
            markCounterUnavailable(now)
            return@withLock SampleOutcome.CounterUnavailable
        }
        val wifiActive = wifiState.isWifiActive()
        var alertTotal: Long? = null

        val outcome = database.withTransaction {
            val previous = dao.state()
            if (previous == null || !previous.counterAvailable && previous.lastSampleMillis == 0L) {
                dao.upsertState(
                    MonitorStateEntity(
                        lastCounterBytes = reading.totalBytes,
                        lastSampleMillis = now,
                        lastWindowTotalBytes = 0,
                        lastCleanupMillis = previous?.lastCleanupMillis ?: now,
                        counterAvailable = true,
                    ),
                )
                return@withTransaction SampleOutcome.BaselineStored
            }

            val delta = UsageDelta.compute(previous.lastCounterBytes, reading.totalBytes)
            val isDuplicate = delta == 0L && now - previous.lastSampleMillis in 0 until DUPLICATE_WINDOW_MILLIS
            if (!isDuplicate) {
                dao.insertSample(SampleEntity(timestampMillis = now, deltaRxTxBytes = delta, wifiActive = wifiActive))
            }

            val windowMillis = minutesToMillis(settings.windowMinutes)
            val result = WindowEvaluator.evaluate(
                samples = dao.samplesAfter(now - windowMillis).map { UsagePoint(it.timestampMillis, it.deltaRxTxBytes) },
                nowMillis = now,
                windowMillis = windowMillis,
                thresholdBytes = mbToBytes(settings.thresholdMb),
            )

            val alert = result.thresholdReached &&
                settings.notificationsEnabled &&
                AlertPolicy(clock).canAlert(dao.latestAlert()?.timestampMillis)
            if (alert) {
                dao.insertAlert(
                    AlertEntity(
                        timestampMillis = now,
                        totalBytes = result.totalBytes,
                        windowMinutes = settings.windowMinutes,
                        wifiActive = wifiActive,
                    ),
                )
                alertTotal = result.totalBytes
            }

            var lastCleanup = previous.lastCleanupMillis
            if (now - lastCleanup >= CLEANUP_INTERVAL_MILLIS || now < lastCleanup) {
                val cutoff = now - RETENTION_MILLIS
                dao.deleteSamplesOlderThan(cutoff)
                dao.deleteAlertsOlderThan(cutoff)
                lastCleanup = now
            }

            dao.upsertState(
                previous.copy(
                    lastCounterBytes = if (isDuplicate) previous.lastCounterBytes else reading.totalBytes,
                    lastSampleMillis = if (isDuplicate) previous.lastSampleMillis else now,
                    lastWindowTotalBytes = result.totalBytes,
                    lastCleanupMillis = lastCleanup,
                    counterAvailable = true,
                ),
            )
            SampleOutcome.Evaluated(
                deltaBytes = delta,
                windowTotalBytes = result.totalBytes,
                sampleWritten = !isDuplicate,
                alertRaised = alert,
            )
        }

        // Post outside the transaction; the AlertEntity is already committed, so a retry of this
        // run cannot produce a second alert (cooldown).
        alertTotal?.let { notifier.notifyHighUsage(it, settings.windowMinutes, wifiActive) }
        outcome
    }

    private suspend fun markCounterUnavailable(now: Long) {
        val previous = dao.state()
        dao.upsertState(
            previous?.copy(counterAvailable = false)
                ?: MonitorStateEntity(
                    lastCounterBytes = 0,
                    lastSampleMillis = 0,
                    lastWindowTotalBytes = 0,
                    lastCleanupMillis = now,
                    counterAvailable = false,
                ),
        )
    }

    companion object {
        /** A zero delta this soon after the previous sample is treated as a duplicate run. */
        const val DUPLICATE_WINDOW_MILLIS = 30_000L
        const val CLEANUP_INTERVAL_MILLIS = 24 * 60 * 60 * 1000L
        const val RETENTION_MILLIS = 7 * 24 * 60 * 60 * 1000L
    }
}
