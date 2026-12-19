package pl.kozaps.netwatcher.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * User-configurable monitoring settings.
 *
 * @property monitoringEnabled whether sampling is scheduled.
 * @property thresholdMb alert threshold in (decimal) megabytes, `> 0`.
 * @property windowMinutes sliding window length, `>= 1`.
 * @property intervalMinutes delay between chained sampling runs, `>= 1`.
 * @property notificationsEnabled whether alerts are raised.
 * @property requireBatteryNotLow whether sampling work requires the battery-not-low constraint.
 */
data class MonitorSettings(
    val monitoringEnabled: Boolean = false,
    val thresholdMb: Int = DEFAULT_THRESHOLD_MB,
    val windowMinutes: Int = DEFAULT_WINDOW_MINUTES,
    val intervalMinutes: Int = DEFAULT_INTERVAL_MINUTES,
    val notificationsEnabled: Boolean = true,
    val requireBatteryNotLow: Boolean = false,
) {
    companion object {
        const val DEFAULT_THRESHOLD_MB = 50
        const val DEFAULT_WINDOW_MINUTES = 10
        const val DEFAULT_INTERVAL_MINUTES = 5
        const val MIN_INTERVAL_MINUTES = 1
        const val MIN_WINDOW_MINUTES = 1

        /** Intervals below this value show a battery warning in Settings. */
        const val BATTERY_FRIENDLY_INTERVAL_MINUTES = 5
    }
}

/** Reads and writes [MonitorSettings] in a Preferences DataStore. Values are clamped on read. */
@Singleton
class SettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    /** Observes the current settings. */
    val settings: Flow<MonitorSettings> = dataStore.data
        .map { it.toSettings() }
        .distinctUntilChanged()

    /** Returns the current settings snapshot. */
    suspend fun current(): MonitorSettings = settings.first()

    /** Persists whether monitoring is enabled. */
    suspend fun setMonitoringEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.MONITORING] = enabled }
    }

    /** Persists all user-editable settings (monitoring on/off is not touched). */
    suspend fun update(settings: MonitorSettings) {
        dataStore.edit {
            it[Keys.THRESHOLD_MB] = settings.thresholdMb.coerceAtLeast(1)
            it[Keys.WINDOW_MINUTES] = settings.windowMinutes.coerceAtLeast(MonitorSettings.MIN_WINDOW_MINUTES)
            it[Keys.INTERVAL_MINUTES] = settings.intervalMinutes.coerceAtLeast(MonitorSettings.MIN_INTERVAL_MINUTES)
            it[Keys.NOTIFICATIONS] = settings.notificationsEnabled
            it[Keys.BATTERY_NOT_LOW] = settings.requireBatteryNotLow
        }
    }

    private fun Preferences.toSettings(): MonitorSettings = MonitorSettings(
        monitoringEnabled = this[Keys.MONITORING] ?: false,
        thresholdMb = (this[Keys.THRESHOLD_MB] ?: MonitorSettings.DEFAULT_THRESHOLD_MB).coerceAtLeast(1),
        windowMinutes = (this[Keys.WINDOW_MINUTES] ?: MonitorSettings.DEFAULT_WINDOW_MINUTES)
            .coerceAtLeast(MonitorSettings.MIN_WINDOW_MINUTES),
        intervalMinutes = (this[Keys.INTERVAL_MINUTES] ?: MonitorSettings.DEFAULT_INTERVAL_MINUTES)
            .coerceAtLeast(MonitorSettings.MIN_INTERVAL_MINUTES),
        notificationsEnabled = this[Keys.NOTIFICATIONS] ?: true,
        requireBatteryNotLow = this[Keys.BATTERY_NOT_LOW] ?: false,
    )

    private object Keys {
        val MONITORING = booleanPreferencesKey("monitoring_enabled")
        val THRESHOLD_MB = intPreferencesKey("threshold_mb")
        val WINDOW_MINUTES = intPreferencesKey("window_minutes")
        val INTERVAL_MINUTES = intPreferencesKey("interval_minutes")
        val NOTIFICATIONS = booleanPreferencesKey("notifications_enabled")
        val BATTERY_NOT_LOW = booleanPreferencesKey("require_battery_not_low")
    }
}
