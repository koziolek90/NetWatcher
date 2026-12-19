package pl.kozaps.netwatcher.monitor.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertPolicyTest {
    private class FakeClock(var now: Long) : Clock {
        override fun nowMillis() = now
    }

    private val clock = FakeClock(1_000_000_000L)
    private val policy = AlertPolicy(clock)

    @Test fun noPreviousAlertAllowsAlert() = assertTrue(policy.canAlert(null))

    @Test fun cooldownActive() {
        val last = clock.now
        clock.now += AlertPolicy.DEFAULT_COOLDOWN_MILLIS - 1
        assertFalse(policy.canAlert(last))
    }

    @Test fun cooldownExpired() {
        val last = clock.now
        clock.now += AlertPolicy.DEFAULT_COOLDOWN_MILLIS
        assertTrue(policy.canAlert(last))
        clock.now += 1
        assertTrue(policy.canAlert(last))
    }

    @Test fun lastAlertInFutureBlocks() {
        assertFalse(policy.canAlert(clock.now + 60_000))
    }

    @Test fun customCooldown() {
        val p = AlertPolicy(clock, cooldownMillis = 1_000)
        val last = clock.now
        clock.now += 999
        assertFalse(p.canAlert(last))
        clock.now += 1
        assertTrue(p.canAlert(last))
    }
}
