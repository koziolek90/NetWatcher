package pl.kozaps.netwatcher.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.kozaps.netwatcher.R
import pl.kozaps.netwatcher.data.db.AlertEntity
import pl.kozaps.netwatcher.ui.common.PREVIEW_NOW_MILLIS
import pl.kozaps.netwatcher.ui.common.PreviewTheme
import pl.kozaps.netwatcher.ui.common.formatDateTime
import pl.kozaps.netwatcher.ui.common.formatMb

/** History route. */
@Composable
fun HistoryRoute(modifier: Modifier = Modifier, viewModel: HistoryViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    HistoryScreen(state, modifier)
}

/** Stateless list of alerts. */
@Composable
fun HistoryScreen(state: HistoryUiState, modifier: Modifier = Modifier) {
    if (!state.loading && state.alerts.isEmpty()) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.history_empty), style = MaterialTheme.typography.bodyLarge)
        }
        return
    }
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 8.dp), verticalArrangement = Arrangement.Top) {
        items(state.alerts, key = { it.id }) { alert ->
            ListItem(
                headlineContent = {
                    Text(stringResource(R.string.history_item_total, formatMb(alert.totalBytes), alert.windowMinutes))
                },
                supportingContent = { Text(formatDateTime(alert.timestampMillis)) },
                trailingContent = {
                    Text(stringResource(if (alert.wifiActive) R.string.history_wifi_on else R.string.history_wifi_off))
                },
            )
            HorizontalDivider()
        }
    }
}

private val previewAlerts = listOf(
    AlertEntity(id = 3, timestampMillis = PREVIEW_NOW_MILLIS - 45 * 60_000L, totalBytes = 87_500_000L, windowMinutes = 10, wifiActive = false),
    AlertEntity(id = 2, timestampMillis = PREVIEW_NOW_MILLIS - 26 * 60 * 60_000L, totalBytes = 52_100_000L, windowMinutes = 10, wifiActive = true),
    AlertEntity(id = 1, timestampMillis = PREVIEW_NOW_MILLIS - 3 * 24 * 60 * 60_000L, totalBytes = 140_300_000L, windowMinutes = 15, wifiActive = false),
)

@PreviewLightDark
@Composable
private fun HistoryScreenPreview() = PreviewTheme {
    HistoryScreen(state = HistoryUiState(loading = false, alerts = previewAlerts))
}

@Preview(name = "Empty")
@Composable
private fun HistoryScreenEmptyPreview() = PreviewTheme {
    HistoryScreen(state = HistoryUiState(loading = false))
}

@Preview(name = "Polish", locale = "pl")
@Composable
private fun HistoryScreenPolishPreview() = PreviewTheme {
    HistoryScreen(state = HistoryUiState(loading = false, alerts = previewAlerts))
}
