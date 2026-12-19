package pl.kozaps.netwatcher.monitor.sampling

import android.net.TrafficStats
import javax.inject.Inject

/** A reading of the device-wide cellular byte counter. */
sealed interface CounterReading {
    /** Total cellular rx + tx bytes since boot. */
    data class Available(val totalBytes: Long) : CounterReading

    /** The device does not expose cellular statistics ([TrafficStats.UNSUPPORTED]). */
    data object Unavailable : CounterReading
}

/** Reads the cumulative cellular traffic counter. */
fun interface CellularCounter {
    /** Returns the current counter value or [CounterReading.Unavailable]. Cheap and non-blocking. */
    fun read(): CounterReading
}

/**
 * [CellularCounter] backed by [TrafficStats.getMobileRxBytes] + [TrafficStats.getMobileTxBytes].
 * These are device-wide counters (all apps) that reset on reboot.
 */
class TrafficStatsCellularCounter @Inject constructor() : CellularCounter {
    override fun read(): CounterReading {
        val rx = TrafficStats.getMobileRxBytes()
        val tx = TrafficStats.getMobileTxBytes()
        if (rx == TrafficStats.UNSUPPORTED.toLong() || tx == TrafficStats.UNSUPPORTED.toLong()) {
            return CounterReading.Unavailable
        }
        return CounterReading.Available(rx + tx)
    }
}
