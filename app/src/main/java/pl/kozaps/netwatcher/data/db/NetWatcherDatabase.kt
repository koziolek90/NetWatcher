package pl.kozaps.netwatcher.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

/** Room database for samples, alerts and sampler state. */
@Database(
    entities = [SampleEntity::class, AlertEntity::class, MonitorStateEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class NetWatcherDatabase : RoomDatabase() {
    /** DAO for all monitoring tables. */
    abstract fun monitorDao(): MonitorDao

    companion object {
        const val NAME = "netwatcher.db"
    }
}
