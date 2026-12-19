package pl.kozaps.netwatcher.monitor.domain

/**
 * Computes the number of bytes transferred between two readings of a monotonic byte counter
 * (for example the device-wide cellular rx + tx counter, which resets on reboot).
 */
object UsageDelta {

    /**
     * Returns the non-negative delta between [previous] and [current].
     *
     * - `current >= previous`: normal increase, returns `current - previous`.
     * - `current < previous`: the counter was reset (typically a reboot), so everything counted
     *   since the reset, i.e. [current], is the delta.
     * - Negative inputs (which a valid counter never produces) are clamped so the result is never
     *   negative.
     *
     * @param previous the earlier counter reading in bytes.
     * @param current the later counter reading in bytes.
     * @return bytes transferred between the two readings, always `>= 0`.
     */
    fun compute(previous: Long, current: Long): Long {
        val safeCurrent = current.coerceAtLeast(0L)
        val safePrevious = previous.coerceAtLeast(0L)
        return if (safeCurrent >= safePrevious) safeCurrent - safePrevious else safeCurrent
    }
}
