package pl.kozaps.netwatcher.monitor.domain

/**
 * Decides whether a new alert may be raised, enforcing a cooldown after the previous alert so that
 * one burst of traffic (spanning several sampling runs) produces a single notification.
 *
 * @param clock time source.
 * @param cooldownMillis minimum time between two alerts. Defaults to [DEFAULT_COOLDOWN_MILLIS].
 */
class AlertPolicy(
    private val clock: Clock,
    private val cooldownMillis: Long = DEFAULT_COOLDOWN_MILLIS,
) {
    init {
        require(cooldownMillis >= 0) { "cooldownMillis must be >= 0" }
    }

    /**
     * @param lastAlertMillis timestamp of the previous alert, or `null` if there was none.
     * @return `true` if no previous alert exists or the cooldown has fully elapsed.
     */
    fun canAlert(lastAlertMillis: Long?): Boolean {
        if (lastAlertMillis == null) return true
        val now = clock.nowMillis()
        // A timestamp in the future (clock change) is treated as "cooldown elapsed" only once
        // the clock catches up; otherwise users could be spammed after a backwards clock jump.
        return now - lastAlertMillis >= cooldownMillis
    }

    companion object {
        /** 30 minutes. */
        const val DEFAULT_COOLDOWN_MILLIS: Long = 30 * 60 * 1000L
    }
}
