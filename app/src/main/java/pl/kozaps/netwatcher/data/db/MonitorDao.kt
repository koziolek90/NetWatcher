package pl.kozaps.netwatcher.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** Data access for samples, alerts and the sampler state row. */
@Dao
interface MonitorDao {

    /** Inserts a sample and returns its row id. */
    @Insert
    suspend fun insertSample(sample: SampleEntity): Long

    /** Samples with `timestampMillis > fromExclusiveMillis`, oldest first. */
    @Query("SELECT * FROM samples WHERE timestampMillis > :fromExclusiveMillis ORDER BY timestampMillis ASC")
    suspend fun samplesAfter(fromExclusiveMillis: Long): List<SampleEntity>

    /** Number of stored samples (diagnostics/tests). */
    @Query("SELECT COUNT(*) FROM samples")
    suspend fun sampleCount(): Int

    /** Deletes samples strictly older than [cutoffMillis]; returns the number deleted. */
    @Query("DELETE FROM samples WHERE timestampMillis < :cutoffMillis")
    suspend fun deleteSamplesOlderThan(cutoffMillis: Long): Int

    /** Inserts an alert and returns its row id. */
    @Insert
    suspend fun insertAlert(alert: AlertEntity): Long

    /** Most recent alert, or `null`. */
    @Query("SELECT * FROM alerts ORDER BY timestampMillis DESC LIMIT 1")
    suspend fun latestAlert(): AlertEntity?

    /** Observes the most recent alert. */
    @Query("SELECT * FROM alerts ORDER BY timestampMillis DESC LIMIT 1")
    fun observeLatestAlert(): Flow<AlertEntity?>

    /** Observes all alerts, newest first. */
    @Query("SELECT * FROM alerts ORDER BY timestampMillis DESC")
    fun observeAlerts(): Flow<List<AlertEntity>>

    /** Deletes alerts strictly older than [cutoffMillis]; returns the number deleted. */
    @Query("DELETE FROM alerts WHERE timestampMillis < :cutoffMillis")
    suspend fun deleteAlertsOlderThan(cutoffMillis: Long): Int

    /** Reads the sampler state row, or `null` before the first sample. */
    @Query("SELECT * FROM monitor_state WHERE id = 0")
    suspend fun state(): MonitorStateEntity?

    /** Observes the sampler state row. */
    @Query("SELECT * FROM monitor_state WHERE id = 0")
    fun observeState(): Flow<MonitorStateEntity?>

    /** Inserts or replaces the sampler state row. */
    @Upsert
    suspend fun upsertState(state: MonitorStateEntity)

    /** Clears the counter baseline so the next run starts a fresh baseline (used on Start). */
    @Query("DELETE FROM monitor_state")
    suspend fun clearState()
}
