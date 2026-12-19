package pl.kozaps.netwatcher.monitor.domain

/**
 * A single usage sample: [deltaBytes] transferred in the sampling period ending at [timestampMillis].
 */
data class UsagePoint(val timestampMillis: Long, val deltaBytes: Long)

/**
 * Result of evaluating a sliding window.
 *
 * @property totalBytes sum of the sample deltas inside the window.
 * @property thresholdReached `true` when [totalBytes] is greater than or equal to the threshold.
 */
data class WindowResult(val totalBytes: Long, val thresholdReached: Boolean)

/**
 * Sums usage samples inside a sliding time window and compares the sum against a threshold.
 */
object WindowEvaluator {

    /**
     * Evaluates the window `(nowMillis - windowMillis, nowMillis]`.
     *
     * Samples older than the window start (or exactly on it) and samples in the future relative to
     * [nowMillis] are ignored. Input order does not matter. Negative deltas are treated as zero.
     *
     * @param samples samples in any order.
     * @param nowMillis end of the window (inclusive), epoch milliseconds.
     * @param windowMillis window length in milliseconds, must be `> 0`.
     * @param thresholdBytes threshold in bytes, must be `> 0`.
     */
    fun evaluate(
        samples: List<UsagePoint>,
        nowMillis: Long,
        windowMillis: Long,
        thresholdBytes: Long,
    ): WindowResult {
        require(windowMillis > 0) { "windowMillis must be > 0" }
        require(thresholdBytes > 0) { "thresholdBytes must be > 0" }
        val windowStart = nowMillis - windowMillis
        var total = 0L
        for (sample in samples) {
            if (sample.timestampMillis > windowStart && sample.timestampMillis <= nowMillis) {
                total = saturatingAdd(total, sample.deltaBytes.coerceAtLeast(0L))
            }
        }
        return WindowResult(totalBytes = total, thresholdReached = total >= thresholdBytes)
    }

    private fun saturatingAdd(a: Long, b: Long): Long {
        val r = a + b
        return if (r < a) Long.MAX_VALUE else r
    }
}
