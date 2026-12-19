package pl.kozaps.netwatcher.ui.status

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.kozaps.netwatcher.R
import pl.kozaps.netwatcher.data.db.AlertEntity
import pl.kozaps.netwatcher.ui.common.PREVIEW_NOW_MILLIS
import pl.kozaps.netwatcher.ui.common.PreviewTheme
import pl.kozaps.netwatcher.ui.common.formatDateTime
import pl.kozaps.netwatcher.ui.common.formatMb

/** Status screen route: wires [StatusViewModel] and the notification permission request. */
@Composable
fun StatusRoute(modifier: Modifier = Modifier, viewModel: StatusViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var notificationsAllowed by remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        notificationsAllowed = NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
    // Monitoring starts regardless of the answer; a denial only means alerts go to History.
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationsAllowed = granted
        viewModel.onEvent(StatusEvent.SetMonitoring(true))
    }
    StatusScreen(
        state = state,
        notificationsAllowed = notificationsAllowed,
        modifier = modifier,
        onToggle = { enabled ->
            if (enabled && !notificationsAllowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                viewModel.onEvent(StatusEvent.SetMonitoring(enabled))
            }
        },
        onOpenNotificationSettings = {
            context.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
            )
        },
    )
}

/** Stateless Status screen. */
@Composable
fun StatusScreen(
    state: StatusUiState,
    notificationsAllowed: Boolean,
    onToggle: (Boolean) -> Unit,
    onOpenNotificationSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Card(Modifier.fillMaxWidth()) {
            Row(
                Modifier
                    .toggleable(
                        value = state.monitoringEnabled,
                        enabled = !state.loading,
                        role = Role.Switch,
                        onValueChange = onToggle,
                    )
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.status_monitoring), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(if (state.monitoringEnabled) R.string.status_monitoring_on else R.string.status_monitoring_off),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Switch(checked = state.monitoringEnabled, onCheckedChange = null, enabled = !state.loading)
            }
        }

        if (!state.counterAvailable) {
            WarningCard(stringResource(R.string.status_counter_unavailable))
        }
        if (state.monitoringEnabled && !notificationsAllowed) {
            WarningCard(stringResource(R.string.status_notifications_denied)) {
                TextButton(onClick = onOpenNotificationSettings) { Text(stringResource(R.string.status_open_settings)) }
            }
        }

        val never = stringResource(R.string.status_never)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                InfoRow(stringResource(R.string.status_last_sample), state.lastSampleMillis?.let(::formatDateTime) ?: never)
                InfoRow(
                    stringResource(R.string.status_window_total, state.windowMinutes),
                    state.windowTotalBytes?.let { stringResource(R.string.status_mb_value, formatMb(it)) } ?: never,
                )
                InfoRow(
                    stringResource(R.string.status_next_run),
                    state.nextRunMillis?.let(::formatDateTime) ?: stringResource(R.string.status_unknown),
                )
                InfoRow(
                    stringResource(R.string.status_last_alert),
                    state.lastAlert?.let {
                        stringResource(R.string.status_last_alert_value, formatDateTime(it.timestampMillis), formatMb(it.totalBytes))
                    } ?: never,
                )
            }
        }
        Text(
            stringResource(R.string.status_not_realtime, state.intervalMinutes),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun WarningCard(text: String, action: @Composable (() -> Unit)? = null) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(text, style = MaterialTheme.typography.bodyMedium)
            action?.invoke()
        }
    }
}

private val previewActiveState = StatusUiState(
    loading = false,
    monitoringEnabled = true,
    lastSampleMillis = PREVIEW_NOW_MILLIS - 2 * 60_000L,
    windowTotalBytes = 23_400_000L,
    nextRunMillis = PREVIEW_NOW_MILLIS + 3 * 60_000L,
    lastAlert = AlertEntity(
        id = 1,
        timestampMillis = PREVIEW_NOW_MILLIS - 3 * 60 * 60_000L,
        totalBytes = 61_200_000L,
        windowMinutes = 10,
        wifiActive = false,
    ),
)

@PreviewLightDark
@Composable
private fun StatusScreenMonitoringPreview() = PreviewTheme {
    StatusScreen(state = previewActiveState, notificationsAllowed = true, onToggle = {}, onOpenNotificationSettings = {})
}

@Preview(name = "Monitoring off")
@Composable
private fun StatusScreenOffPreview() = PreviewTheme {
    StatusScreen(
        state = StatusUiState(loading = false),
        notificationsAllowed = true,
        onToggle = {},
        onOpenNotificationSettings = {},
    )
}

@Preview(name = "Warnings: counter unavailable, notifications blocked")
@Composable
private fun StatusScreenWarningsPreview() = PreviewTheme {
    StatusScreen(
        state = previewActiveState.copy(counterAvailable = false, windowTotalBytes = null, lastAlert = null),
        notificationsAllowed = false,
        onToggle = {},
        onOpenNotificationSettings = {},
    )
}

@Preview(name = "Polish", locale = "pl")
@Composable
private fun StatusScreenPolishPreview() = PreviewTheme {
    StatusScreen(state = previewActiveState, notificationsAllowed = false, onToggle = {}, onOpenNotificationSettings = {})
}
