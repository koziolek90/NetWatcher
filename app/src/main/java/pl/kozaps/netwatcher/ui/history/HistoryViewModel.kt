package pl.kozaps.netwatcher.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import pl.kozaps.netwatcher.data.db.AlertEntity
import pl.kozaps.netwatcher.data.db.MonitorDao
import javax.inject.Inject

/** State of the History screen. */
data class HistoryUiState(val loading: Boolean = true, val alerts: List<AlertEntity> = emptyList())

/** Exposes stored alerts (last 7 days, newest first). */
@HiltViewModel
class HistoryViewModel @Inject constructor(dao: MonitorDao) : ViewModel() {
    val state: StateFlow<HistoryUiState> = dao.observeAlerts()
        .map { HistoryUiState(loading = false, alerts = it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryUiState())
}
