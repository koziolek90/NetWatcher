package pl.kozaps.netwatcher.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One sampling result: cellular bytes (rx + tx) transferred since the previous sample.
 *
 * @property wifiActive informational only: whether the active network was Wi-Fi at check time.
 */
@Entity(tableName = "samples", indices = [Index("timestampMillis")])
data class SampleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMillis: Long,
    val deltaRxTxBytes: Long,
    val wifiActive: Boolean,
)

/**
 * A raised high-usage alert.
 *
 * @property wifiActive whether Wi-Fi was the active network when the alert was raised
 * (shown in History).
 */
@Entity(tableName = "alerts", indices = [Index("timestampMillis")])
data class AlertEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMillis: Long,
    val totalBytes: Long,
    val windowMinutes: Int,
    @ColumnInfo(defaultValue = "0") val wifiActive: Boolean,
)

/**
 * Single-row table holding the sampler's bookkeeping. Kept in Room (not DataStore) so it can be
 * updated in the same transaction as the sample insert, which makes duplicate runs idempotent.
 *
 * @property lastCounterBytes last cellular counter reading (rx + tx) since boot.
 * @property lastSampleMillis when [lastCounterBytes] was read.
 * @property lastWindowTotalBytes window sum computed by the last run (for the Status screen).
 * @property lastCleanupMillis when retention cleanup last ran.
 * @property counterAvailable whether the last run could read the cellular counter.
 */
@Entity(tableName = "monitor_state")
data class MonitorStateEntity(
    @PrimaryKey val id: Int = SINGLETON_ID,
    val lastCounterBytes: Long,
    val lastSampleMillis: Long,
    val lastWindowTotalBytes: Long,
    val lastCleanupMillis: Long,
    val counterAvailable: Boolean,
) {
    companion object {
        const val SINGLETON_ID = 0
    }
}
