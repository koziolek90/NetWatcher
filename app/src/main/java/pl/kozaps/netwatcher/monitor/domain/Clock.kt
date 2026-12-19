package pl.kozaps.netwatcher.monitor.domain

/**
 * Source of wall-clock time in epoch milliseconds.
 *
 * Injected everywhere time matters so that cooldown and window logic can be tested with a fake.
 */
fun interface Clock {
    /** Current time in milliseconds since the Unix epoch. */
    fun nowMillis(): Long

    companion object {
        /** Clock backed by [System.currentTimeMillis]. */
        val System: Clock = Clock { java.lang.System.currentTimeMillis() }
    }
}
