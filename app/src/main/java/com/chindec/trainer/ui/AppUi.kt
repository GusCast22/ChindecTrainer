@file:OptIn(ExperimentalLayoutApi::class)

package com.chindec.trainer.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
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
import com.chindec.trainer.ui.progress.RewardsScreen
import com.chindec.trainer.ui.report.SessionScreen
import com.chindec.trainer.ui.settings.InspectorScreen
import com.chindec.trainer.ui.settings.SettingsScreen
import com.chindec.trainer.ui.theme.AppTheme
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
    const val REWARDS = "rewards"
    const val SESSION = "session/{id}"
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

/** Opens a screen once, even on a double tap. */
private fun NavHostController.open(route: String) = navigate(route) { launchSingleTop = true }

/**
 * Closes [entry] only while it is still the current screen: a double tap on back, or a save that
 * finishes after the user already left, must not pop the screen underneath (or leave none at all).
 */
private fun NavHostController.close(entry: NavBackStackEntry) {
    if (currentBackStackEntry?.id == entry.id && previousBackStackEntry != null) popBackStack()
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
    val unseen by container.unseenBadges.collectAsStateWithLifecycle()
    val chrome = Chrome(link, profiles, active)

    val actions = remember(nav) {
        NavActions(
            back = { nav.currentBackStackEntry?.let { nav.close(it) } },
            openInspector = { nav.open(Routes.INSPECTOR) },
            openSettings = { nav.navigateTab(Routes.SETTINGS) },
            runRoutine = { id -> nav.open("run/$id") },
            testGrip = { id -> nav.open("test/$id") },
            editRoutine = { id -> nav.open("routine/$id") },
            newRoutine = { nav.open("routine/0") },
            selectProfile = { id -> scope.launch { container.settings.update { it.copy(activeProfileId = id) } } },
            openRewards = { nav.open(Routes.REWARDS) },
            openSession = { id -> nav.open("session/$id") },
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
                                icon = {
                                    // A dot on Progress while there are badges the user hasn't looked at.
                                    val dot = t.route == Routes.PROGRESS && unseen.isNotEmpty()
                                    Box {
                                        Icon(t.icon, contentDescription = if (dot) stringResource(R.string.new_badges_dot) else null)
                                        if (dot) {
                                            Box(
                                                Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-2).dp).size(8.dp)
                                                    .background(AppTheme.colors.good, CircleShape),
                                            )
                                        }
                                    }
                                },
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
                composable(Routes.INSPECTOR) { entry -> InspectorScreen(container, onBack = { nav.close(entry) }) }
                composable(Routes.REWARDS) { entry -> RewardsScreen(container, onBack = { nav.close(entry) }) }
                composable(Routes.SESSION, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                    SessionScreen(container, entry.arguments?.getLong("id") ?: 0L, onBack = { nav.close(entry) })
                }
                composable(Routes.ROUTINE, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                    RoutineEditorScreen(container, entry.arguments?.getLong("id") ?: 0L, onBack = { nav.close(entry) })
                }
                composable(Routes.RUN, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                    RunnerScreen(container, entry.arguments?.getLong("id"), null, onClose = { nav.close(entry) })
                }
                composable(Routes.TEST, arguments = listOf(navArgument("gripId") { type = NavType.LongType })) { entry ->
                    RunnerScreen(container, null, entry.arguments?.getLong("gripId"), onClose = { nav.close(entry) })
                }
            }
        }
    }
}
