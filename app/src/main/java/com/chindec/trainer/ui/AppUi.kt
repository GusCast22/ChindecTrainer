package com.chindec.trainer.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.chindec.trainer.AppContainer
import com.chindec.trainer.ui.history.HistoryScreen
import com.chindec.trainer.ui.settings.InspectorScreen
import com.chindec.trainer.ui.settings.SettingsScreen
import com.chindec.trainer.ui.test.TestScreen
import com.chindec.trainer.ui.train.RoutineEditorScreen
import com.chindec.trainer.ui.train.RoutinesScreen
import com.chindec.trainer.ui.train.RunnerScreen

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("test", "Test", Icons.Filled.Star),
    Tab("train", "Train", Icons.Filled.PlayArrow),
    Tab("history", "History", Icons.Filled.DateRange),
    Tab("settings", "Settings", Icons.Filled.Settings),
)

@Composable
fun ChindecAppUi(container: AppContainer) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val showBar = tabs.any { it.route == route }
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBar) {
                NavigationBar {
                    tabs.forEach { t ->
                        NavigationBarItem(
                            selected = route == t.route,
                            onClick = {
                                nav.navigate(t.route) {
                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(t.icon, contentDescription = null) },
                            label = { Text(t.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(nav, startDestination = "test", modifier = Modifier.padding(padding)) {
            composable("test") { TestScreen(container) }
            composable("train") {
                RoutinesScreen(
                    container,
                    onEdit = { id -> nav.navigate("routine/$id") },
                    onRun = { id -> nav.navigate("run/$id") },
                )
            }
            composable("history") { HistoryScreen(container) }
            composable("settings") { SettingsScreen(container, onOpenInspector = { nav.navigate("inspector") }) }
            composable("inspector") { InspectorScreen(container, onBack = { nav.popBackStack() }) }
            composable("routine/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                RoutineEditorScreen(container, entry.arguments?.getLong("id") ?: 0L, onBack = { nav.popBackStack() })
            }
            composable("run/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                RunnerScreen(container, entry.arguments?.getLong("id") ?: 0L, onExit = { nav.popBackStack() })
            }
        }
    }
}
