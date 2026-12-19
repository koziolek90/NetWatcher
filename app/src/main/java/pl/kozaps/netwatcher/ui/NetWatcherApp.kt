package pl.kozaps.netwatcher.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import pl.kozaps.netwatcher.R
import pl.kozaps.netwatcher.ui.history.HistoryRoute
import pl.kozaps.netwatcher.ui.settings.SettingsRoute
import pl.kozaps.netwatcher.ui.status.StatusRoute

private enum class Destination(val route: String, @StringRes val label: Int, @DrawableRes val icon: Int) {
    Status("status", R.string.nav_status, R.drawable.ic_nav_status),
    Settings("settings", R.string.nav_settings, R.drawable.ic_nav_settings),
    History("history", R.string.nav_history, R.drawable.ic_nav_history),
}

/** Root composable: edge-to-edge Scaffold with bottom navigation between the three screens. */
@Composable
fun NetWatcherRoot() {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val backStack by navController.currentBackStackEntryAsState()
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar {
                Destination.entries.forEach { dest ->
                    val selected = backStack?.destination?.hierarchy?.any { it.route == dest.route } == true
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            navController.navigate(dest.route) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(painterResource(dest.icon), contentDescription = null) },
                        label = { Text(stringResource(dest.label)) },
                    )
                }
            }
        },
    ) { padding ->
        NavHost(navController, startDestination = Destination.Status.route, modifier = Modifier.padding(padding)) {
            composable(Destination.Status.route) { StatusRoute() }
            composable(Destination.Settings.route) { SettingsRoute(snackbarHostState) }
            composable(Destination.History.route) { HistoryRoute() }
        }
    }
}
