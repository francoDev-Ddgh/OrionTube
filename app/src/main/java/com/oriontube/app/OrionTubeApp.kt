package com.oriontube.app

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.outlined.Download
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.oriontube.app.navigation.Routes
import com.oriontube.app.navigation.bottomTabForRoute
import com.oriontube.app.player.PlayerController
import com.oriontube.app.ui.home.HomeScreen
import com.oriontube.app.ui.downloads.DownloadsScreen
import com.oriontube.app.ui.channel.ChannelScreen
import com.oriontube.app.ui.library.LibraryScreen
import com.oriontube.app.ui.components.OfflineBanner
import com.oriontube.app.ui.components.rememberOnline
import com.oriontube.app.ui.playlist.PlaylistScreen
import com.oriontube.app.ui.player.MiniPlayerHeight
import com.oriontube.app.ui.player.PlayerHost
import com.oriontube.app.ui.search.SearchScreen
import com.oriontube.app.ui.settings.AccountSettingsScreen
import com.oriontube.app.ui.settings.CacheSettingsScreen
import com.oriontube.app.ui.settings.DownloadSettingsScreen
import com.oriontube.app.ui.settings.ModesSettingsScreen
import com.oriontube.app.ui.settings.PersonalizationSettingsScreen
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
    TopLevelTab(Routes.DOWNLOADS, R.string.tab_downloads, Icons.Outlined.Download, Icons.Filled.Download),
    TopLevelTab(Routes.SETTINGS, R.string.tab_settings, Icons.Outlined.Settings, Icons.Filled.Settings),
)

private val NavigationBarHeight = 80.dp

@Composable
fun OrionTubeApp(player: PlayerController) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    // Búsqueda mantiene la navegación principal y pertenece a Inicio.
    val selectedTab = bottomTabForRoute(currentDestination?.route)
    val showBottomBar = selectedTab != null

    // El mini reproductor se apoya sobre la barra inferior (o sobre el borde si no hay barra).
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val playerBottomInset = if (showBottomBar) NavigationBarHeight + navBarBottom else navBarBottom
    val online = rememberOnline()

    // Deja espacio al final del contenido cuando hay mini reproductor.
    val miniPadding by animateDpAsState(
        targetValue = if (player.current != null) MiniPlayerHeight else 0.dp,
        label = "miniPlayerPadding",
    )

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            bottomBar = {
                if (showBottomBar) {
                    NavigationBar {
                        tabs.forEach { tab ->
                            val selected = selectedTab == tab.route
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
                    .consumeWindowInsets(innerPadding)
                    .padding(bottom = miniPadding),
            ) {
                composable(Routes.HOME) {
                    HomeScreen(
                        onSearchClick = { navController.navigate(Routes.SEARCH) },
                        onVideoClick = { player.open(it) },
                    )
                }
                composable(Routes.LIBRARY) {
                    LibraryScreen(
                        onVideoClick = { player.open(it) },
                        onPlaylistClick = { id -> navController.navigate(Routes.playlist(id)) },
                    )
                }
                composable(Routes.DOWNLOADS) {
                    DownloadsScreen(onPlay = { item, path -> player.openLocal(item, path) })
                }
                composable(Routes.SETTINGS) {
                    SettingsScreen(onNavigate = { route -> navController.navigate(route) })
                }

                composable(Routes.CHANNEL) { entry ->
                    val url = entry.arguments?.getString("channelUrl").orEmpty()
                    ChannelScreen(url = url, onBack = { navController.popBackStack() }, onVideoClick = { player.open(it) })
                }

                composable(Routes.SEARCH) {
                    SearchScreen(onBack = { navController.popBackStack() }, onVideoClick = { player.open(it) })
                }

                composable(Routes.PLAYLIST) { entry ->
                    val id = entry.arguments?.getString("playlistId")?.toLongOrNull() ?: 0L
                    PlaylistScreen(
                        playlistId = id,
                        onBack = { navController.popBackStack() },
                        onPlay = { items, index ->
                            if (items.isNotEmpty() && index in items.indices) player.open(items[index], items)
                        },
                    )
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
                    ModesSettingsScreen(onBack = { navController.popBackStack() }, controller = player)
                }
                composable(Routes.SETTINGS_PERSONALIZATION) {
                    PersonalizationSettingsScreen(onBack = { navController.popBackStack() })
                }
                composable(Routes.SETTINGS_ACCOUNT) {
                    AccountSettingsScreen(onBack = { navController.popBackStack() })
                }
                composable(Routes.SETTINGS_REPORT) {
                    ReportSettingsScreen(onBack = { navController.popBackStack() })
                }
            }
        }

        if (!online) {
            OfflineBanner(Modifier.align(Alignment.TopCenter))
        }

        // Va después del Scaffold: se dibuja encima y su botón Atrás tiene prioridad.
        PlayerHost(controller = player, bottomInset = playerBottomInset, onChannelClick = { url ->
            player.minimize()
            navController.navigate("channel/${Uri.encode(url)}")
        })
    }
}
