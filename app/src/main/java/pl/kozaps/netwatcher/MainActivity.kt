package pl.kozaps.netwatcher

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dagger.hilt.android.AndroidEntryPoint
import pl.kozaps.netwatcher.ui.NetWatcherRoot
import pl.kozaps.netwatcher.ui.theme.NetWatcherTheme

/** Single activity hosting the Compose UI. */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            NetWatcherTheme {
                NetWatcherRoot()
            }
        }
    }
}
