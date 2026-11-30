package com.streakforces.app.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.streakforces.app.R
import com.streakforces.app.di.AppContainer
import com.streakforces.app.ui.detail.HabitDetailRoute
import com.streakforces.app.ui.detail.HabitDetailViewModel
import com.streakforces.app.ui.edit.AddHabitRoute
import com.streakforces.app.ui.edit.AddHabitViewModel
import com.streakforces.app.ui.settings.ArchivedHabitsRoute
import com.streakforces.app.ui.settings.ArchivedHabitsViewModel
import com.streakforces.app.ui.settings.SettingsRoute
import com.streakforces.app.ui.settings.SettingsViewModel
import com.streakforces.app.ui.stats.StatsRoute
import com.streakforces.app.ui.stats.StatsViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.streakforces.app.ui.today.TodayRoute
import com.streakforces.app.ui.today.TodayViewModel
import kotlinx.serialization.Serializable
import kotlin.reflect.KClass

@Serializable
data object TodayRoute

@Serializable
data object StatsRoute

@Serializable
data object SettingsRoute

/** Full-screen form for a new habit (no bottom bar). */
@Serializable
data object AddHabitRoute

/** The same form, for editing an existing habit (no bottom bar). */
@Serializable
data class EditHabitRoute(val habitId: Long)

/** A habit's detail screen: numbers, calendar, badges and slips (full screen, no bottom bar). */
@Serializable
data class HabitDetailRoute(val habitId: Long)

/** Settings → Archived habits (full screen, no bottom bar). */
@Serializable
data object ArchivedHabitsRoute

/** Full screens that hide the bottom bar. */
private val fullScreenRoutes =
    listOf(AddHabitRoute::class, EditHabitRoute::class, HabitDetailRoute::class, ArchivedHabitsRoute::class)

/** The three tabs in the bottom bar. */
private enum class TopLevelDestination(
    val route: Any,
    val routeClass: KClass<*>,
    @param:StringRes val label: Int,
) {
    Today(TodayRoute, TodayRoute::class, R.string.nav_today),
    Stats(StatsRoute, StatsRoute::class, R.string.nav_stats),
    Settings(SettingsRoute, SettingsRoute::class, R.string.nav_settings),
}

@Composable
private fun TopLevelDestination.icon(selected: Boolean): Painter = when (this) {
    TopLevelDestination.Today ->
        rememberVectorPainter(if (selected) Icons.Filled.CheckCircle else Icons.Outlined.CheckCircle)
    TopLevelDestination.Stats -> painterResource(R.drawable.ic_stats)
    TopLevelDestination.Settings ->
        rememberVectorPainter(if (selected) Icons.Filled.Settings else Icons.Outlined.Settings)
}

@Composable
fun StreakforcesNavHost(
    container: AppContainer,
    modifier: Modifier = Modifier,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val showBottomBar = fullScreenRoutes.none { currentDestination?.hasRoute(it) == true }

    Scaffold(
        modifier = modifier,
        bottomBar = {
            if (showBottomBar) NavigationBar {
                TopLevelDestination.entries.forEach { destination ->
                    val selected = currentDestination?.hierarchy
                        ?.any { it.hasRoute(destination.routeClass) } == true
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            navController.navigate(destination.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(painter = destination.icon(selected), contentDescription = null) },
                        label = { Text(stringResource(destination.label)) },
                    )
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = TodayRoute,
            modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            composable<TodayRoute> {
                TodayRoute(
                    viewModel = viewModel(factory = TodayViewModel.factory(container)),
                    onAddHabit = { navController.navigate(AddHabitRoute) { launchSingleTop = true } },
                    onEditHabit = { id -> navController.navigate(EditHabitRoute(id)) { launchSingleTop = true } },
                    onOpenHabit = { id -> navController.navigate(HabitDetailRoute(id)) { launchSingleTop = true } },
                )
            }
            composable<HabitDetailRoute> { entry ->
                val route = entry.toRoute<HabitDetailRoute>()
                HabitDetailRoute(
                    viewModel = viewModel(factory = HabitDetailViewModel.factory(container, route.habitId)),
                    onBack = { navController.popBackStack(route, inclusive = true) },
                    onEdit = { id -> navController.navigate(EditHabitRoute(id)) { launchSingleTop = true } },
                )
            }
            composable<EditHabitRoute> { entry ->
                val route = entry.toRoute<EditHabitRoute>()
                AddHabitRoute(
                    viewModel = viewModel(factory = AddHabitViewModel.factory(container, route.habitId)),
                    onClose = { navController.popBackStack(route, inclusive = true) },
                )
            }
            composable<AddHabitRoute> {
                AddHabitRoute(
                    viewModel = viewModel(factory = AddHabitViewModel.factory(container)),
                    onClose = { navController.popBackStack(AddHabitRoute, inclusive = true) },
                )
            }
            composable<StatsRoute> {
                StatsRoute(
                    viewModel = viewModel(factory = StatsViewModel.factory(container)),
                    onOpenHabit = { id -> navController.navigate(HabitDetailRoute(id)) { launchSingleTop = true } },
                )
            }
            composable<SettingsRoute> {
                SettingsRoute(
                    viewModel = viewModel(factory = SettingsViewModel.factory(container)),
                    onOpenArchived = { navController.navigate(ArchivedHabitsRoute) { launchSingleTop = true } },
                )
            }
            composable<ArchivedHabitsRoute> {
                ArchivedHabitsRoute(
                    viewModel = viewModel(factory = ArchivedHabitsViewModel.factory(container)),
                    onBack = { navController.popBackStack(ArchivedHabitsRoute, inclusive = true) },
                )
            }
        }
    }
}
