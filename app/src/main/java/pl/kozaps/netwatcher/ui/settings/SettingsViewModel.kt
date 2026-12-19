package pl.kozaps.netwatcher.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pl.kozaps.netwatcher.data.settings.MonitorSettings
import pl.kozaps.netwatcher.data.settings.SettingsRepository
import pl.kozaps.netwatcher.monitor.MonitoringController
import javax.inject.Inject

/** Field-level validation errors. */
enum class FieldError { NOT_POSITIVE, BELOW_MIN_INTERVAL }

/** Editable form state of the Settings screen. Numeric fields are kept as raw text. */
data class SettingsUiState(
    val loaded: Boolean = false,
    val thresholdText: String = "",
    val windowText: String = "",
    val intervalText: String = "",
    val notificationsEnabled: Boolean = true,
    val requireBatteryNotLow: Boolean = false,
) {
    val thresholdError: FieldError? get() = positiveError(thresholdText)
    val windowError: FieldError? get() = positiveError(windowText)
    val intervalError: FieldError? get() = when {
        intervalText.toIntOrNull() == null -> FieldError.NOT_POSITIVE
        intervalText.toInt() < MonitorSettings.MIN_INTERVAL_MINUTES -> FieldError.BELOW_MIN_INTERVAL
        else -> null
    }

    /** `true` when the interval is valid but below the battery-friendly value. */
    val showBatteryWarning: Boolean get() =
        intervalError == null && intervalText.toInt() < MonitorSettings.BATTERY_FRIENDLY_INTERVAL_MINUTES

    val canSave: Boolean get() = loaded && thresholdError == null && windowError == null && intervalError == null

    private fun positiveError(text: String): FieldError? =
        if ((text.toIntOrNull() ?: 0) > 0) null else FieldError.NOT_POSITIVE
}

/** User intents on the Settings screen. */
sealed interface SettingsEvent {
    data class ThresholdChanged(val text: String) : SettingsEvent
    data class WindowChanged(val text: String) : SettingsEvent
    data class IntervalChanged(val text: String) : SettingsEvent
    data class NotificationsChanged(val enabled: Boolean) : SettingsEvent
    data class BatteryNotLowChanged(val enabled: Boolean) : SettingsEvent
    data object Save : SettingsEvent
}

/** One-off effects for the UI. */
sealed interface SettingsEffect {
    data object Saved : SettingsEffect
}

/** Unidirectional state holder for the Settings form. */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: SettingsRepository,
    private val controller: MonitoringController,
) : ViewModel() {

    private val _state = MutableStateFlow(SettingsUiState())
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    private val _effects = Channel<SettingsEffect>(Channel.BUFFERED)
    val effects: Flow<SettingsEffect> = _effects.receiveAsFlow()

    init {
        viewModelScope.launch {
            val s = repository.current()
            _state.value = SettingsUiState(
                loaded = true,
                thresholdText = s.thresholdMb.toString(),
                windowText = s.windowMinutes.toString(),
                intervalText = s.intervalMinutes.toString(),
                notificationsEnabled = s.notificationsEnabled,
                requireBatteryNotLow = s.requireBatteryNotLow,
            )
        }
    }

    /** Handles a [SettingsEvent]. */
    fun onEvent(event: SettingsEvent) {
        when (event) {
            is SettingsEvent.ThresholdChanged -> _state.update { it.copy(thresholdText = event.text.digitsOnly()) }
            is SettingsEvent.WindowChanged -> _state.update { it.copy(windowText = event.text.digitsOnly()) }
            is SettingsEvent.IntervalChanged -> _state.update { it.copy(intervalText = event.text.digitsOnly()) }
            is SettingsEvent.NotificationsChanged -> _state.update { it.copy(notificationsEnabled = event.enabled) }
            is SettingsEvent.BatteryNotLowChanged -> _state.update { it.copy(requireBatteryNotLow = event.enabled) }
            SettingsEvent.Save -> save()
        }
    }

    private fun save() {
        val s = _state.value
        if (!s.canSave) return
        viewModelScope.launch {
            repository.update(
                repository.current().copy(
                    thresholdMb = s.thresholdText.toInt(),
                    windowMinutes = s.windowText.toInt(),
                    intervalMinutes = s.intervalText.toInt(),
                    notificationsEnabled = s.notificationsEnabled,
                    requireBatteryNotLow = s.requireBatteryNotLow,
                ),
            )
            controller.applySettings()
            _effects.send(SettingsEffect.Saved)
        }
    }

    // Max 6 digits keeps values far from Int overflow.
    private fun String.digitsOnly(): String = filter(Char::isDigit).take(6)
}
