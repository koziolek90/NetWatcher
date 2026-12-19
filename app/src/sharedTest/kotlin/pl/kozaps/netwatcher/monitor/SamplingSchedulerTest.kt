package pl.kozaps.netwatcher.monitor

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.WorkInfo
import org.junit.After
import org.junit.Before
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import pl.kozaps.netwatcher.data.settings.MonitorSettings
import pl.kozaps.netwatcher.monitor.sampling.SamplingScheduler
import pl.kozaps.netwatcher.monitor.sampling.SamplingScheduler.Companion.CHAIN_WORK_NAME
import pl.kozaps.netwatcher.monitor.sampling.SamplingScheduler.Companion.SAFETY_NET_WORK_NAME
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class SamplingSchedulerTest {
    private val f = SamplingTestFixture()
    private val settings = MonitorSettings(monitoringEnabled = true, intervalMinutes = 7)

    @Before fun setUp() {
        // The test WorkManager executes the (delay-free) safety-net immediately; with monitoring
        // off in the settings store that run is a no-op, so these tests observe only the scheduler.
        kotlinx.coroutines.runBlocking { f.settings.setMonitoringEnabled(false) }
    }

    @After fun tearDown() = f.close()

    @Test fun uniqueWorkNames() {
        assertEquals("sampling-chain", CHAIN_WORK_NAME)
        assertEquals("sampling-safety-net", SAFETY_NET_WORK_NAME)
    }

    @Test fun startEnqueuesChainAndSafetyNet() {
        f.scheduler.start(settings)

        val chain = f.pending(CHAIN_WORK_NAME).single()
        assertEquals(WorkInfo.State.ENQUEUED, chain.state)
        assertEquals(TimeUnit.MINUTES.toMillis(7), chain.initialDelayMillis)
        assertEquals(null, chain.periodicityInfo)
        assertEquals(false, chain.constraints.requiresBatteryNotLow())
        assertEquals(androidx.work.NetworkType.NOT_REQUIRED, chain.constraints.requiredNetworkType)

        val net = f.pending(SAFETY_NET_WORK_NAME).single()
        assertEquals(TimeUnit.MINUTES.toMillis(15), assertNotNull(net.periodicityInfo).let { net.periodicityInfo!!.repeatIntervalMillis })
        assertTrue(chain.tags.contains(SamplingScheduler.TAG))
    }

    @Test fun startReplacesChainButKeepsSafetyNet() {
        f.scheduler.start(settings)
        val chain1 = f.pending(CHAIN_WORK_NAME).single().id
        val net1 = f.pending(SAFETY_NET_WORK_NAME).single().id

        f.scheduler.start(settings)
        val chain2 = f.pending(CHAIN_WORK_NAME).single().id
        val net2 = f.pending(SAFETY_NET_WORK_NAME).single().id

        assertNotEquals("chain uses REPLACE", chain1, chain2)
        assertEquals("safety net uses KEEP", net1, net2)
    }

    @Test fun ensureChainKeepsExistingChain() {
        f.scheduler.start(settings)
        val id = f.pending(CHAIN_WORK_NAME).single().id
        f.scheduler.ensureChain(settings)
        assertEquals(id, f.pending(CHAIN_WORK_NAME).single().id)
    }

    @Test fun batteryConstraintFollowsSetting() {
        f.scheduler.start(settings.copy(requireBatteryNotLow = true))
        assertTrue(f.pending(CHAIN_WORK_NAME).single().constraints.requiresBatteryNotLow())
        assertTrue(f.pending(SAFETY_NET_WORK_NAME).single().constraints.requiresBatteryNotLow())
    }

    @Test fun restartAppliesNewConstraintsToSafetyNet() {
        f.scheduler.start(settings)
        f.scheduler.restart(settings.copy(requireBatteryNotLow = true))
        assertTrue(f.pending(SAFETY_NET_WORK_NAME).single().constraints.requiresBatteryNotLow())
    }

    @Test fun stopCancelsBoth() {
        f.scheduler.start(settings)
        f.scheduler.stop()
        assertTrue(f.pending(CHAIN_WORK_NAME).isEmpty())
        assertTrue(f.pending(SAFETY_NET_WORK_NAME).isEmpty())
    }
}
