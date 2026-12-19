package pl.kozaps.netwatcher.ui.status

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import pl.kozaps.netwatcher.data.db.AlertEntity
import pl.kozaps.netwatcher.data.db.MonitorDao
import pl.kozaps.netwatcher.data.settings.SettingsRepository
import pl.kozaps.netwatcher.monitor.MonitoringController
import pl.kozaps.netwatcher.monitor.sampling.SamplingScheduler

/** Immutable state of the Status screen. */
data class StatusUiState(
    val loading: Boolean = true,
    val monitoringEnabled: Boolean = false,
    val counterAvailable: Boolean = true,
    val lastSampleMillis: Long? = null,
    val windowTotalBytes: Long? = null,
    val windowMinutes: Int = 10,
    val intervalMinutes: Int = 5,
    val nextRunMillis: Long? = null,
    val lastAlert: AlertEntity? = null,
)

/** User intents on the Status screen. */
sealed interface StatusEvent {
    /** The Start/Stop switch was toggled. */
    data class SetMonitoring(val enabled: Boolean) : StatusEvent
}

/** Unidirectional state holder for the Status screen. */
@HiltViewModel
class StatusViewModel @javax.inject.Inject constructor(
    settingsRepository: SettingsRepository,
    dao: MonitorDao,
    scheduler: SamplingScheduler,
    private val controller: MonitoringController,
) : ViewModel() {

    val state: StateFlow<StatusUiState> = combine(
        settingsRepository.settings,
        dao.observeState(),
        dao.observeLatestAlert(),
        scheduler.observeNextRunMillis(),
    ) { settings, monitor, alert, nextRun ->
        StatusUiState(
            loading = false,
            monitoringEnabled = settings.monitoringEnabled,
            counterAvailable = monitor?.counterAvailable ?: true,
            lastSampleMillis = monitor?.lastSampleMillis?.takeIf { it > 0 },
            windowTotalBytes = monitor?.lastWindowTotalBytes?.takeIf { monitor.lastSampleMillis > 0 },
            windowMinutes = settings.windowMinutes,
            intervalMinutes = settings.intervalMinutes,
            nextRunMillis = if (settings.monitoringEnabled) nextRun else null,
            lastAlert = alert,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatusUiState())

    /** Handles a [StatusEvent]. */
    fun onEvent(event: StatusEvent) {
        when (event) {
            is StatusEvent.SetMonitoring -> viewModelScope.launch {
                if (event.enabled) controller.start() else controller.stop()
            }
        }
    }
}
