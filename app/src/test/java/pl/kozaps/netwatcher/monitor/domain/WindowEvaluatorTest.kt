package pl.kozaps.netwatcher.monitor.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WindowEvaluatorTest {
    private val now = 10_000_000L
    private val window = minutesToMillis(10)
    private val threshold = mbToBytes(50)

    @Test fun sumInsideWindow() {
        val samples = listOf(
            UsagePoint(now - 60_000, mbToBytes(20)),
            UsagePoint(now - 300_000, mbToBytes(20)),
            UsagePoint(now, mbToBytes(15)),
        )
        val r = WindowEvaluator.evaluate(samples, now, window, threshold)
        assertEquals(mbToBytes(55), r.totalBytes)
        assertTrue(r.thresholdReached)
    }

    @Test fun samplesOutsideWindowIgnored() {
        val samples = listOf(
            UsagePoint(now - window, mbToBytes(100)), // exactly on the (exclusive) start
            UsagePoint(now - window - 1, mbToBytes(100)),
            UsagePoint(now + 1, mbToBytes(100)), // future
            UsagePoint(now - 1_000, mbToBytes(10)),
        )
        val r = WindowEvaluator.evaluate(samples, now, window, threshold)
        assertEquals(mbToBytes(10), r.totalBytes)
        assertFalse(r.thresholdReached)
    }

    @Test fun exactThresholdIsReached() {
        val r = WindowEvaluator.evaluate(listOf(UsagePoint(now, threshold)), now, window, threshold)
        assertTrue(r.thresholdReached)
        assertFalse(
            WindowEvaluator.evaluate(listOf(UsagePoint(now, threshold - 1)), now, window, threshold)
                .thresholdReached,
        )
    }

    @Test fun emptyInput() {
        val r = WindowEvaluator.evaluate(emptyList(), now, window, threshold)
        assertEquals(0L, r.totalBytes)
        assertFalse(r.thresholdReached)
    }

    @Test fun unsortedInput() {
        val samples = listOf(
            UsagePoint(now - 1_000, mbToBytes(30)),
            UsagePoint(now - window - 5_000, mbToBytes(99)),
            UsagePoint(now - 500_000, mbToBytes(25)),
            UsagePoint(now - 200_000, mbToBytes(1)),
        )
        val r = WindowEvaluator.evaluate(samples, now, window, threshold)
        assertEquals(mbToBytes(56), r.totalBytes)
        assertTrue(r.thresholdReached)
    }

    @Test fun negativeDeltasTreatedAsZero() {
        val r = WindowEvaluator.evaluate(listOf(UsagePoint(now, -5)), now, window, threshold)
        assertEquals(0L, r.totalBytes)
    }
}
