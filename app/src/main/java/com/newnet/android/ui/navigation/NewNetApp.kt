package com.newnet.android.ui.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.newnet.android.ui.downloads.DownloadsScreen
import com.newnet.android.ui.downloads.DownloadsViewModel
import com.newnet.android.ui.music.MusicScreen
import com.newnet.android.ui.music.MusicViewModel
import com.newnet.android.ui.network.NetworkScreen
import com.newnet.android.ui.network.NetworkViewModel
import com.newnet.android.ui.settings.SettingsScreen
import com.newnet.android.ui.settings.SettingsViewModel
import com.newnet.android.ui.wallpapers.WallpaperViewModel
import com.newnet.android.ui.wallpapers.WallpapersScreen

enum class TopDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    NETWORK("network", "Network", Icons.Rounded.Speed, Icons.Outlined.Speed),
    DOWNLOADS("downloads", "Downloads", Icons.Rounded.Download, Icons.Outlined.Download),
    MUSIC("music", "Music", Icons.Rounded.MusicNote, Icons.Outlined.MusicNote),
    WALLPAPERS("wallpapers", "Wallpapers", Icons.Rounded.Wallpaper, Icons.Outlined.Wallpaper),
}

private const val ROUTE_SETTINGS = "settings"

@Composable
fun NewNetApp(
    sharedUrl: String?,
    onSharedUrlConsumed: () -> Unit,
    openSettingsRequest: Boolean,
    onOpenSettingsConsumed: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
) {
    val navController = rememberNavController()
    val musicViewModel: MusicViewModel = viewModel()
    val downloadsViewModel: DownloadsViewModel = viewModel()
    val networkViewModel: NetworkViewModel = viewModel()
    val wallpaperViewModel: WallpaperViewModel = viewModel()
    val settingsViewModel: SettingsViewModel = viewModel()

    val backStack by navController.currentBackStackEntryAsState()
    val initialStartRoute = remember {
        if (!sharedUrl.isNullOrBlank()) TopDestination.DOWNLOADS.route else TopDestination.MUSIC.route
    }
    val currentRoute = backStack?.destination?.route ?: initialStartRoute
    val isSettings = currentRoute == ROUTE_SETTINGS
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    // Wait until the NavHost has composed its backStack (graph is guaranteed ready) before navigating.
    LaunchedEffect(sharedUrl, backStack != null) {
        if (!sharedUrl.isNullOrBlank()) {
            downloadsViewModel.setUrl(sharedUrl)
            if (backStack != null) {
                if (navController.currentDestination?.route != TopDestination.DOWNLOADS.route) {
                    runCatching {
                        navController.navigate(TopDestination.DOWNLOADS.route) {
                            popUpTo(initialStartRoute) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                }
                onSharedUrlConsumed()
            }
        }
    }

    LaunchedEffect(openSettingsRequest, backStack != null) {
        if (openSettingsRequest && backStack != null) {
            runCatching {
                navController.navigate(ROUTE_SETTINGS) { launchSingleTop = true }
            }
            onOpenSettingsConsumed()
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            val title = when (currentRoute) {
                TopDestination.NETWORK.route -> "Network"
                TopDestination.DOWNLOADS.route -> "Downloads"
                TopDestination.MUSIC.route -> "Music"
                TopDestination.WALLPAPERS.route -> "Wallpapers"
                ROUTE_SETTINGS -> "Settings"
                else -> "NewNet"
            }
            if (isSettings) {
                TopAppBar(
                    title = { Text(title) },
                    navigationIcon = {
                        IconButton(
                            onClick = { navController.popBackStack() },
                            shapes = IconButtonDefaults.shapes(),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    },
                    scrollBehavior = scrollBehavior,
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                )
            } else {
                MediumFlexibleTopAppBar(
                    title = { Text(title) },
                    actions = {
                        IconButton(
                            onClick = { navController.navigate(ROUTE_SETTINGS) },
                            shapes = IconButtonDefaults.shapes(),
                        ) {
                            Icon(Icons.Outlined.Settings, contentDescription = "Settings")
                        }
                    },
                    scrollBehavior = scrollBehavior,
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                )
            }
        },
        bottomBar = {
            if (!isSettings) {
                ShortNavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    TopDestination.entries.forEach { dest ->
                        val selected = currentRoute == dest.route
                        ShortNavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(dest.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                    contentDescription = null,
                                )
                            },
                            label = { Text(dest.label) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = initialStartRoute,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            composable(TopDestination.NETWORK.route) {
                NetworkScreen(
                    viewModel = networkViewModel,
                    onRequestNotificationPermission = onRequestNotificationPermission,
                )
            }
            composable(TopDestination.DOWNLOADS.route) {
                DownloadsScreen(viewModel = downloadsViewModel)
            }
            composable(TopDestination.MUSIC.route) {
                MusicScreen(
                    viewModel = musicViewModel,
                    onOpenSettings = { navController.navigate(ROUTE_SETTINGS) },
                )
            }
            composable(TopDestination.WALLPAPERS.route) {
                WallpapersScreen(viewModel = wallpaperViewModel)
            }
            composable(ROUTE_SETTINGS) {
                SettingsScreen(viewModel = settingsViewModel)
            }
        }
    }
}
