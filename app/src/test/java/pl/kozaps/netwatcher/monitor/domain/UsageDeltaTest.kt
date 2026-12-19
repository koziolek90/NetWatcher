package pl.kozaps.netwatcher.monitor.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class UsageDeltaTest {
    @Test fun normalIncrease() = assertEquals(500L, UsageDelta.compute(1_000L, 1_500L))

    @Test fun counterResetUsesCurrentAsDelta() = assertEquals(200L, UsageDelta.compute(10_000L, 200L))

    @Test fun counterResetToZero() = assertEquals(0L, UsageDelta.compute(10_000L, 0L))

    @Test fun equalValuesGiveZero() = assertEquals(0L, UsageDelta.compute(4_242L, 4_242L))

    @Test fun largeValues() {
        val previous = Long.MAX_VALUE - 10_000_000_000L
        assertEquals(10_000_000_000L, UsageDelta.compute(previous, Long.MAX_VALUE))
    }

    @Test fun largeValuesAfterReset() =
        assertEquals(5_000_000_000L, UsageDelta.compute(Long.MAX_VALUE, 5_000_000_000L))

    @Test fun neverNegative() {
        assertEquals(0L, UsageDelta.compute(100L, -1L))
        assertEquals(100L, UsageDelta.compute(-5L, 100L))
    }
}
