package pl.kozaps.netwatcher.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.kozaps.netwatcher.R
import pl.kozaps.netwatcher.ui.common.PreviewTheme

/** Settings route: wires [SettingsViewModel] and shows a snackbar after saving. */
@Composable
fun SettingsRoute(
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val savedText = stringResource(R.string.settings_saved)
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { if (it == SettingsEffect.Saved) snackbarHostState.showSnackbar(savedText) }
    }
    SettingsScreen(state = state, onEvent = viewModel::onEvent, modifier = modifier)
}

/** Stateless Settings form. */
@Composable
fun SettingsScreen(state: SettingsUiState, onEvent: (SettingsEvent) -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        NumberField(stringResource(R.string.settings_threshold), state.thresholdText, state.thresholdError) {
            onEvent(SettingsEvent.ThresholdChanged(it))
        }
        NumberField(stringResource(R.string.settings_window), state.windowText, state.windowError) {
            onEvent(SettingsEvent.WindowChanged(it))
        }
        NumberField(stringResource(R.string.settings_interval), state.intervalText, state.intervalError) {
            onEvent(SettingsEvent.IntervalChanged(it))
        }
        if (state.showBatteryWarning) {
            Text(
                stringResource(R.string.settings_battery_warning),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        SwitchRow(stringResource(R.string.settings_notifications), state.notificationsEnabled) {
            onEvent(SettingsEvent.NotificationsChanged(it))
        }
        SwitchRow(stringResource(R.string.settings_battery_not_low), state.requireBatteryNotLow) {
            onEvent(SettingsEvent.BatteryNotLowChanged(it))
        }
        Button(onClick = { onEvent(SettingsEvent.Save) }, enabled = state.canSave, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.settings_save))
        }
    }
}

@Composable
private fun NumberField(label: String, value: String, error: FieldError?, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        isError = error != null,
        supportingText = error?.let {
            {
                Text(
                    stringResource(
                        if (it == FieldError.BELOW_MIN_INTERVAL) R.string.settings_error_interval else R.string.settings_error_positive,
                    ),
                )
            }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = null)
    }
}

private val previewSettingsState = SettingsUiState(
    loaded = true,
    thresholdText = "50",
    windowText = "10",
    intervalText = "5",
)

@PreviewLightDark
@Composable
private fun SettingsScreenPreview() = PreviewTheme {
    SettingsScreen(state = previewSettingsState, onEvent = {})
}

@Preview(name = "Validation errors")
@Composable
private fun SettingsScreenErrorsPreview() = PreviewTheme {
    SettingsScreen(state = previewSettingsState.copy(thresholdText = "", windowText = "0"), onEvent = {})
}

@Preview(name = "Short interval: battery warning")
@Composable
private fun SettingsScreenBatteryWarningPreview() = PreviewTheme {
    SettingsScreen(state = previewSettingsState.copy(intervalText = "1", requireBatteryNotLow = true), onEvent = {})
}

@Preview(name = "Polish", locale = "pl")
@Composable
private fun SettingsScreenPolishPreview() = PreviewTheme {
    SettingsScreen(state = previewSettingsState.copy(intervalText = "2"), onEvent = {})
}
