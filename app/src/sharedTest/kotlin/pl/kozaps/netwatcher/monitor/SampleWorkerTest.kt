package pl.kozaps.netwatcher.monitor

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.ListenableWorker.Result
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import pl.kozaps.netwatcher.monitor.domain.mbToBytes
import pl.kozaps.netwatcher.monitor.sampling.CounterReading
import pl.kozaps.netwatcher.monitor.sampling.SamplingScheduler.Companion.CHAIN_WORK_NAME
import pl.kozaps.netwatcher.monitor.worker.SampleWorker
import java.io.IOException
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class SampleWorkerTest {
    private val f = SamplingTestFixture()

    @After fun tearDown() = f.close()

    private fun samples() = runBlocking { f.dao.samplesAfter(Long.MIN_VALUE) }
    private fun alerts() = runBlocking { f.dao.observeAlerts().first() }

    /** Stores a baseline at [bytes] and advances the clock by one interval. */
    private fun baseline(bytes: Long = 0) {
        f.counter.set(bytes)
        assertEquals(Result.success(), f.runWorker())
        f.clock.advanceMinutes(5)
    }

    @Test fun enqueuesNextOneTimeRequest() {
        assertEquals(Result.success(), f.runWorker())
        val next = f.pending(CHAIN_WORK_NAME).single()
        assertEquals(TimeUnit.MINUTES.toMillis(5), next.initialDelayMillis)
        assertEquals(null, next.periodicityInfo)
    }

    @Test fun nextRequestUsesConfiguredInterval() {
        f.updateSettings { it.copy(intervalMinutes = 2) }
        f.runWorker()
        assertEquals(TimeUnit.MINUTES.toMillis(2), f.pending(CHAIN_WORK_NAME).single().initialDelayMillis)
    }

    @Test fun idempotentWhenRunTwiceWithSameReading() {
        baseline()
        f.counter.set(mbToBytes(60))
        f.runWorker()
        f.runWorker() // duplicate run, same reading, same instant
        assertEquals(1, samples().size)
        assertEquals(mbToBytes(60), samples().single().deltaRxTxBytes)
        assertEquals(1, alerts().size)
        assertEquals(1, f.notifier.calls.size)
        assertEquals(1, f.pending(CHAIN_WORK_NAME).size)
    }

    @Test fun counterResetNeverProducesNegativeDelta() {
        baseline(mbToBytes(500))
        f.counter.set(mbToBytes(3)) // reboot
        f.runWorker()
        assertEquals(mbToBytes(3), samples().single().deltaRxTxBytes)
    }

    @Test fun alertsOnlyOverThresholdAndOutsideCooldown() {
        baseline()
        f.counter.set(mbToBytes(40))
        f.runWorker()
        assertTrue("under threshold", f.notifier.calls.isEmpty())

        f.clock.advanceMinutes(5)
        f.counter.set(mbToBytes(50)) // window: 40 + 10 = 50 MB == threshold
        f.wifi = true
        f.runWorker()
        assertEquals(1, f.notifier.calls.size)
        assertEquals(mbToBytes(50), f.notifier.calls.single().totalBytes)
        assertEquals(true, f.notifier.calls.single().wifiActive)
        assertEquals(10, alerts().single().windowMinutes)
        assertEquals(true, alerts().single().wifiActive)

        f.clock.advanceMinutes(5)
        f.counter.set(mbToBytes(150)) // over threshold again, but within 30 min cooldown
        f.runWorker()
        assertEquals(1, f.notifier.calls.size)

        f.clock.advanceMinutes(30)
        f.counter.set(mbToBytes(250)) // cooldown elapsed (35 min since alert)
        f.runWorker()
        assertEquals(2, f.notifier.calls.size)
        assertEquals(2, alerts().size)
    }

    @Test fun oldSamplesOutsideWindowDoNotAlert() {
        baseline()
        f.counter.set(mbToBytes(30))
        f.runWorker()
        f.clock.advanceMinutes(11)
        f.counter.set(mbToBytes(60))
        f.runWorker()
        assertTrue(f.notifier.calls.isEmpty())
    }

    @Test fun noAlertWhenNotificationsDisabled() {
        f.updateSettings { it.copy(notificationsEnabled = false) }
        baseline()
        f.counter.set(mbToBytes(100))
        f.runWorker()
        assertTrue(f.notifier.calls.isEmpty())
        assertTrue(alerts().isEmpty())
    }

    @Test fun safetyNetRestartsDroppedChainOnly() {
        f.runWorker(SampleWorker.ORIGIN_SAFETY_NET)
        val id = f.pending(CHAIN_WORK_NAME).single().id
        f.runWorker(SampleWorker.ORIGIN_SAFETY_NET)
        assertEquals("existing chain is kept", id, f.pending(CHAIN_WORK_NAME).single().id)
    }

    @Test fun counterUnavailableSkipsEvaluationButContinuesChain() {
        f.counter.reading = CounterReading.Unavailable
        assertEquals(Result.success(), f.runWorker())
        assertTrue(samples().isEmpty())
        assertEquals(false, runBlocking { f.dao.state() }?.counterAvailable)
        assertEquals(1, f.pending(CHAIN_WORK_NAME).size)
    }

    @Test fun nonRecoverableFailureStillEnqueuesNext() {
        f.counter.error = IllegalStateException("boom")
        assertEquals(Result.failure(), f.runWorker())
        assertEquals(1, f.pending(CHAIN_WORK_NAME).size)
    }

    @Test fun recoverableFailureRetriesWithoutForkingChain() {
        f.counter.error = IOException("io")
        assertEquals(Result.retry(), f.runWorker(attempt = 0))
        assertTrue("retry attempt continues the chain", f.pending(CHAIN_WORK_NAME).isEmpty())
        assertEquals(Result.failure(), f.runWorker(attempt = SampleWorker.MAX_RETRY_ATTEMPTS))
        assertEquals(1, f.pending(CHAIN_WORK_NAME).size)
    }

    @Test fun stopDuringRunDoesNotResurrectChain() {
        // Simulates Stop landing while the worker is mid-run: the processor sees monitoring
        // enabled, but by the time the chain would continue the setting is off.
        f.counter.error = null
        val settingsAtStart = runBlocking { f.settings.current() }
        assertTrue(settingsAtStart.monitoringEnabled)
        f.onSample = { runBlocking { f.settings.setMonitoringEnabled(false) } }
        assertEquals(Result.success(), f.runWorker())
        assertTrue(f.pending(CHAIN_WORK_NAME).isEmpty())
    }

    @Test fun monitoringDisabledDoesNotReschedule() {
        runBlocking { f.settings.setMonitoringEnabled(false) }
        assertEquals(Result.success(), f.runWorker())
        assertTrue(f.pending(CHAIN_WORK_NAME).isEmpty())
        assertTrue(samples().isEmpty())
    }

    @Test fun retentionRunsAtMostOncePerDay() {
        baseline()
        runBlocking {
            f.dao.insertSample(
                pl.kozaps.netwatcher.data.db.SampleEntity(
                    timestampMillis = f.clock.now - TimeUnit.DAYS.toMillis(8),
                    deltaRxTxBytes = 1,
                    wifiActive = false,
                ),
            )
        }
        f.runWorker()
        assertEquals("cleanup not due yet (baseline just ran it)", 2, samples().size)
        f.clock.now += TimeUnit.DAYS.toMillis(1)
        f.counter.set(1)
        f.runWorker()
        assertTrue(samples().none { it.deltaRxTxBytes == 1L && it.timestampMillis < f.clock.now - TimeUnit.DAYS.toMillis(7) })
    }

    /** End-to-end through WorkManager: the running chain link replaces itself with the next one. */
    @Test fun chainContinuesWhenRunByWorkManager() {
        val settings = runBlocking { f.settings.current() }
        f.scheduler.start(settings)
        val first = f.pending(CHAIN_WORK_NAME).single().id

        f.testDriver.setInitialDelayMet(first)
        val second = awaitNextLink(after = first)
        assertEquals(androidx.work.WorkInfo.State.ENQUEUED, second.state)
        assertEquals(TimeUnit.MINUTES.toMillis(5), second.initialDelayMillis)

        f.counter.set(mbToBytes(70))
        f.clock.advanceMinutes(5)
        f.testDriver.setInitialDelayMet(second.id)
        awaitNextLink(after = second.id)
        assertEquals(1, f.notifier.calls.size)
    }

    /** Waits (bounded) until the chain's only pending link is a new ENQUEUED request. */
    private fun awaitNextLink(after: java.util.UUID): androidx.work.WorkInfo {
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            val pending = f.pending(CHAIN_WORK_NAME)
            val next = pending.singleOrNull()
            if (next != null && next.id != after && next.state == androidx.work.WorkInfo.State.ENQUEUED) return next
            Thread.sleep(20)
        }
        throw AssertionError("chain did not continue: " + f.uniqueWork(CHAIN_WORK_NAME).map { it.id to it.state })
    }
}
