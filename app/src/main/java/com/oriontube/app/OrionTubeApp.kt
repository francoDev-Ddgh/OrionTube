package com.oriontube.app

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.oriontube.app.navigation.Routes
import com.oriontube.app.ui.home.HomeScreen
import com.oriontube.app.ui.library.LibraryScreen
import com.oriontube.app.ui.search.SearchScreen
import com.oriontube.app.ui.settings.CacheSettingsScreen
import com.oriontube.app.ui.settings.DownloadSettingsScreen
import com.oriontube.app.ui.settings.ModesSettingsScreen
import com.oriontube.app.ui.settings.ReportSettingsScreen
import com.oriontube.app.ui.settings.SettingsScreen
import com.oriontube.app.ui.settings.StreamingSettingsScreen

private data class TopLevelTab(
    val route: String,
    @StringRes val label: Int,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
)

private val tabs = listOf(
    TopLevelTab(Routes.HOME, R.string.tab_home, Icons.Outlined.Home, Icons.Filled.Home),
    TopLevelTab(Routes.LIBRARY, R.string.tab_library, Icons.Outlined.Subscriptions, Icons.Filled.Subscriptions),
    TopLevelTab(Routes.SETTINGS, R.string.tab_settings, Icons.Outlined.Settings, Icons.Filled.Settings),
)

@Composable
fun OrionTubeApp() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    // La barra inferior solo se ve en las 3 pestañas principales.
    val showBottomBar = tabs.any { it.route == currentDestination?.route }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    tabs.forEach { tab ->
                        val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(tab.route) {
                                    // Las pestañas cuelgan de Home: atrás desde una pestaña vuelve a Home.
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.icon,
                                    contentDescription = null,
                                )
                            },
                            label = { Text(stringResource(tab.label)) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            composable(Routes.HOME) {
                HomeScreen(onSearchClick = { navController.navigate(Routes.SEARCH) })
            }
            composable(Routes.LIBRARY) { LibraryScreen() }
            composable(Routes.SETTINGS) {
                SettingsScreen(onNavigate = { route -> navController.navigate(route) })
            }

            composable(Routes.SEARCH) {
                SearchScreen(onBack = { navController.popBackStack() })
            }

            composable(Routes.SETTINGS_STREAMING) {
                StreamingSettingsScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.SETTINGS_DOWNLOAD) {
                DownloadSettingsScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.SETTINGS_CACHE) {
                CacheSettingsScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.SETTINGS_MODES) {
                ModesSettingsScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.SETTINGS_REPORT) {
                ReportSettingsScreen(onBack = { navController.popBackStack() })
            }
        }
    }
}
