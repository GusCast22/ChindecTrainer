@file:OptIn(ExperimentalLayoutApi::class)

package com.chindec.trainer.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.chindec.trainer.AppContainer
import com.chindec.trainer.R
import com.chindec.trainer.ui.components.AppIcons
import com.chindec.trainer.ui.live.LiveScreen
import com.chindec.trainer.ui.progress.ProgressScreen
import com.chindec.trainer.ui.settings.InspectorScreen
import com.chindec.trainer.ui.settings.SettingsScreen
import com.chindec.trainer.ui.train.RoutineEditorScreen
import com.chindec.trainer.ui.train.RunnerScreen
import com.chindec.trainer.ui.train.TrainScreen
import kotlinx.coroutines.launch

object Routes {
    const val TRAIN = "train"
    const val LIVE = "live"
    const val PROGRESS = "progress"
    const val SETTINGS = "settings"
    const val INSPECTOR = "inspector"
    const val ROUTINE = "routine/{id}"
    const val RUN = "run/{id}"
    const val TEST = "test/{gripId}"
}

private data class Tab(val route: String, @StringRes val label: Int, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.TRAIN, R.string.tab_train, AppIcons.Train),
    Tab(Routes.LIVE, R.string.tab_live, AppIcons.Live),
    Tab(Routes.PROGRESS, R.string.tab_progress, AppIcons.Progress),
    Tab(Routes.SETTINGS, R.string.tab_settings, Icons.Filled.Settings),
)

private fun NavHostController.navigateTab(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

@Composable
fun ChindecAppUi(container: AppContainer) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val showBar = tabs.any { it.route == route }
    val scope = rememberCoroutineScope()

    val link by container.force.link.collectAsStateWithLifecycle()
    val profiles by container.profiles.collectAsStateWithLifecycle()
    val active by container.activeProfile.collectAsStateWithLifecycle()
    val chrome = Chrome(link, profiles, active)

    val actions = remember(nav) {
        NavActions(
            back = { nav.popBackStack() },
            openInspector = { if (nav.currentDestination?.route != Routes.INSPECTOR) nav.navigate(Routes.INSPECTOR) },
            openSettings = { nav.navigateTab(Routes.SETTINGS) },
            runRoutine = { id -> nav.navigate("run/$id") },
            testGrip = { id -> nav.navigate("test/$id") },
            editRoutine = { id -> nav.navigate("routine/$id") },
            newRoutine = { nav.navigate("routine/0") },
            selectProfile = { id -> scope.launch { container.settings.update { it.copy(activeProfileId = id) } } },
        )
    }

    CompositionLocalProvider(LocalNav provides actions, LocalChrome provides chrome) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (showBar) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                        tabs.forEach { t ->
                            NavigationBarItem(
                                selected = route == t.route,
                                onClick = { nav.navigateTab(t.route) },
                                icon = { Icon(t.icon, contentDescription = null) },
                                label = { Text(stringResource(t.label)) },
                            )
                        }
                    }
                }
            },
        ) { padding ->
            NavHost(
                nav,
                startDestination = Routes.TRAIN,
                modifier = Modifier.padding(padding).consumeWindowInsets(padding),
            ) {
                composable(Routes.TRAIN) { TrainScreen(container) }
                composable(Routes.LIVE) { LiveScreen(container) }
                composable(Routes.PROGRESS) { ProgressScreen(container) }
                composable(Routes.SETTINGS) { SettingsScreen(container) }
                composable(Routes.INSPECTOR) { InspectorScreen(container, onBack = { nav.popBackStack() }) }
                composable(Routes.ROUTINE, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                    RoutineEditorScreen(container, entry.arguments?.getLong("id") ?: 0L, onBack = { nav.popBackStack() })
                }
                composable(Routes.RUN, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                    RunnerScreen(container, entry.arguments?.getLong("id"), null, onClose = { nav.popBackStack() })
                }
                composable(Routes.TEST, arguments = listOf(navArgument("gripId") { type = NavType.LongType })) { entry ->
                    RunnerScreen(container, null, entry.arguments?.getLong("gripId"), onClose = { nav.popBackStack() })
                }
            }
        }
    }
}
