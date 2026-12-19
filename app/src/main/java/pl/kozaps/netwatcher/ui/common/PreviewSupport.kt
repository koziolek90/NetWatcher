package pl.kozaps.netwatcher.ui.common

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import pl.kozaps.netwatcher.ui.theme.NetWatcherTheme

/**
 * Wraps preview content in the app theme on a themed surface. Dynamic color is off so previews
 * look the same on every machine.
 */
@Composable
internal fun PreviewTheme(content: @Composable () -> Unit) {
    NetWatcherTheme(dynamicColor = false) {
        Surface(content = content)
    }
}

/** Fixed timestamp for preview data (2026-12-15 10:30 UTC), so previews do not change over time. */
internal const val PREVIEW_NOW_MILLIS = 1_797_330_600_000L
