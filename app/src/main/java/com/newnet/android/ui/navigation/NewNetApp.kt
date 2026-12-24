package com.newnet.android.ui.navigation

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.FloatingToolbarExitDirection
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.newnet.android.core.navigation.TabVisibility
import com.newnet.android.ui.downloads.DownloadsScreen
import com.newnet.android.ui.downloads.DownloadsViewModel
import com.newnet.android.ui.music.MusicScreen
import com.newnet.android.ui.music.MusicViewModel
import com.newnet.android.ui.network.NetworkScreen
import com.newnet.android.ui.network.NetworkViewModel
import com.newnet.android.ui.settings.SettingsScreen
import com.newnet.android.ui.settings.SettingsViewModel
import com.newnet.android.ui.theme.LocalReducedMotion
import com.newnet.android.ui.torrents.TorrentsScreen
import com.newnet.android.ui.torrents.TorrentsViewModel
import com.newnet.android.ui.update.AppUpdateViewModel
import com.newnet.android.ui.update.UpdateAvailableDialog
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
    TORRENTS("torrents", "Torrents", Icons.Rounded.Hub, Icons.Outlined.Hub),
    MUSIC("music", "Music", Icons.Rounded.MusicNote, Icons.Outlined.MusicNote),
    WALLPAPERS("wallpapers", "Wallpapers", Icons.Rounded.Wallpaper, Icons.Outlined.Wallpaper),
}

private const val ROUTE_SETTINGS = "settings"

@Composable
fun NewNetApp(
    enabledTabs: Set<String>,
    tabOrder: List<String>,
    sharedUrl: String?,
    onSharedUrlConsumed: () -> Unit,
    sharedMagnet: String? = null,
    onSharedMagnetConsumed: () -> Unit = {},
    sharedTorrentUri: Uri? = null,
    onSharedTorrentUriConsumed: () -> Unit = {},
    openSettingsRequest: Boolean,
    onOpenSettingsConsumed: () -> Unit,
    showUpdateDialogRequest: Boolean,
    onShowUpdateDialogConsumed: () -> Unit,
    openTabRequest: String? = null,
    onOpenTabConsumed: () -> Unit = {},
    onRequestNotificationPermission: () -> Unit,
) {
    val context = LocalContext.current
    val reducedMotion = LocalReducedMotion.current
    val navController = rememberNavController()
    val musicViewModel: MusicViewModel = viewModel()
    val downloadsViewModel: DownloadsViewModel = viewModel()
    val torrentsViewModel: TorrentsViewModel = viewModel()
    val networkViewModel: NetworkViewModel = viewModel()
    val wallpaperViewModel: WallpaperViewModel = viewModel()
    val settingsViewModel: SettingsViewModel = viewModel()
    val updateViewModel: AppUpdateViewModel = viewModel()
    val updateState by updateViewModel.state.collectAsStateWithLifecycle()

    val visibleDestinations = remember(enabledTabs, tabOrder) {
        val ordered = TabVisibility.orderedEnabled(enabledTabs, tabOrder)
        ordered.mapNotNull { route -> TopDestination.entries.firstOrNull { it.route == route } }
            .ifEmpty { TopDestination.entries }
    }

    val backStack by navController.currentBackStackEntryAsState()
    val initialStartRoute = remember {
        TabVisibility.resolveStartRoute(enabledTabs, hasSharedUrl = !sharedUrl.isNullOrBlank(), order = tabOrder)
    }
    val currentRoute = backStack?.destination?.route ?: initialStartRoute
    val isSettings = currentRoute == ROUTE_SETTINGS

    // If the user disables the currently active tab in Settings, move smoothly to the first enabled tab
    // once back from Settings (never overrides an incoming shared URL targeting Downloads).
    LaunchedEffect(visibleDestinations, currentRoute, sharedUrl) {
        if (!isSettings && sharedUrl.isNullOrBlank() && visibleDestinations.none { it.route == currentRoute }) {
            val fallback = visibleDestinations.first().route
            runCatching {
                navController.navigate(fallback) {
                    popUpTo(0) { inclusive = true }
                    launchSingleTop = true
                }
            }
        }
    }
    val topBarScrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val toolbarScrollBehavior = FloatingToolbarDefaults.exitAlwaysScrollBehavior(
        exitDirection = FloatingToolbarExitDirection.Bottom,
    )
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    // Silent update check on cold start (pops dialog automatically if a newer version exists).
    LaunchedEffect(Unit) {
        updateViewModel.checkOnLaunchIfNeeded(forceShowDialog = false)
    }

    LaunchedEffect(showUpdateDialogRequest) {
        if (showUpdateDialogRequest) {
            updateViewModel.checkOnLaunchIfNeeded(forceShowDialog = true)
            onShowUpdateDialogConsumed()
        }
    }

    LaunchedEffect(updateState.pendingInstallIntent) {
        val intent = updateState.pendingInstallIntent ?: return@LaunchedEffect
        runCatching { context.startActivity(intent) }
        updateViewModel.onInstallIntentLaunched()
    }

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

    LaunchedEffect(sharedMagnet, backStack != null) {
        if (!sharedMagnet.isNullOrBlank() && backStack != null) {
            torrentsViewModel.addMagnetDirect(sharedMagnet)
            runCatching {
                navController.navigate(TopDestination.TORRENTS.route) {
                    popUpTo(initialStartRoute) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
            onSharedMagnetConsumed()
        }
    }

    LaunchedEffect(sharedTorrentUri, backStack != null) {
        if (sharedTorrentUri != null && backStack != null) {
            torrentsViewModel.addTorrentFile(sharedTorrentUri)
            runCatching {
                navController.navigate(TopDestination.TORRENTS.route) {
                    popUpTo(initialStartRoute) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
            onSharedTorrentUriConsumed()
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

    LaunchedEffect(openTabRequest, backStack != null) {
        val target = openTabRequest
        if (!target.isNullOrBlank() && backStack != null) {
            runCatching {
                navController.navigate(target) {
                    popUpTo(initialStartRoute) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
            onOpenTabConsumed()
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(topBarScrollBehavior.nestedScrollConnection)
            .let { mod ->
                if (!isSettings && !reducedMotion) mod.nestedScroll(toolbarScrollBehavior) else mod
            },
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            val title = when (currentRoute) {
                TopDestination.NETWORK.route -> "Network"
                TopDestination.DOWNLOADS.route -> "Downloads"
                TopDestination.TORRENTS.route -> "Torrents"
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
                    scrollBehavior = topBarScrollBehavior,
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
                            BadgedBox(
                                badge = {
                                    if (updateState.availableUpdate != null) {
                                        Badge(containerColor = MaterialTheme.colorScheme.primary)
                                    }
                                },
                            ) {
                                Icon(Icons.Outlined.Settings, contentDescription = "Settings")
                            }
                        }
                    },
                    scrollBehavior = topBarScrollBehavior,
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                )
            }
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()),
        ) {
            NavHost(
                navController = navController,
                startDestination = initialStartRoute,
                modifier = Modifier.fillMaxSize(),
                enterTransition = {
                    if (reducedMotion) EnterTransition.None else fadeIn(animationSpec = tween(140))
                },
                exitTransition = {
                    if (reducedMotion) ExitTransition.None else fadeOut(animationSpec = tween(100))
                },
                popEnterTransition = {
                    if (reducedMotion) EnterTransition.None else fadeIn(animationSpec = tween(140))
                },
                popExitTransition = {
                    if (reducedMotion) ExitTransition.None else fadeOut(animationSpec = tween(100))
                },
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
                composable(TopDestination.TORRENTS.route) {
                    TorrentsScreen(viewModel = torrentsViewModel)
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
                    SettingsScreen(
                        viewModel = settingsViewModel,
                        updateViewModel = updateViewModel,
                    )
                }
            }

            // Subtle non-blocking background update pill when dialog is hidden during download.
            AnimatedVisibility(
                visible = updateState.downloading && !updateState.showDialog,
                enter = slideInVertically { -it } + fadeIn(),
                exit = slideOutVertically { -it } + fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 8.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { updateViewModel.showDialog() },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CircularWavyProgressIndicator(
                            progress = { updateState.progress.coerceIn(0f, 1f) },
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Updating ${(updateState.progress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }

            // Shiori-inspired M3 Expressive floating bottom toolbar overlay (hidden when only 1 tab is enabled).
            AnimatedVisibility(
                visible = !isSettings && !imeVisible && visibleDestinations.size > 1,
                enter = if (reducedMotion) EnterTransition.None else slideInVertically(tween(180)) { it } + fadeIn(tween(150)),
                exit = if (reducedMotion) ExitTransition.None else slideOutVertically(tween(140)) { it } + fadeOut(tween(110)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                FloatingNavToolbar(
                    destinations = visibleDestinations,
                    currentRoute = currentRoute,
                    reducedMotion = reducedMotion,
                    scrollBehavior = if (reducedMotion) null else toolbarScrollBehavior,
                    onNavigate = { dest ->
                        runCatching {
                            navController.navigate(dest.route) {
                                popUpTo(initialStartRoute) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    },
                )
            }
        }
    }

    if (updateState.showDialog && updateState.availableUpdate != null) {
        val update = updateState.availableUpdate!!
        UpdateAvailableDialog(
            update = update,
            downloading = updateState.downloading,
            progress = updateState.progress,
            errorMessage = updateState.error,
            onUpdate = {
                if (update.apkUrl != null) {
                    updateViewModel.downloadAndInstall()
                } else {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(update.releasePageUrl)))
                    }
                }
            },
            onLater = updateViewModel::dismissDialog,
            onSkip = updateViewModel::skipCurrentVersion,
        )
    }
}

@Composable
private fun FloatingNavToolbar(
    destinations: List<TopDestination>,
    currentRoute: String,
    reducedMotion: Boolean,
    scrollBehavior: androidx.compose.material3.FloatingToolbarScrollBehavior?,
    onNavigate: (TopDestination) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme

    HorizontalFloatingToolbar(
        expanded = true,
        scrollBehavior = scrollBehavior,
        expandedShadowElevation = 3.dp,
        collapsedShadowElevation = 2.dp,
        colors = FloatingToolbarDefaults.standardFloatingToolbarColors(
            toolbarContainerColor = scheme.surfaceContainerHigh,
            toolbarContentColor = scheme.onSurfaceVariant,
        ),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            destinations.forEach { dest ->
                val isSelected = currentRoute == dest.route
                val containerColor by animateColorAsState(
                    targetValue = if (isSelected) scheme.primaryContainer else Color.Transparent,
                    animationSpec = tween(durationMillis = if (reducedMotion) 0 else 150),
                    label = "toolbar_pill_bg",
                )
                val contentColor by animateColorAsState(
                    targetValue = if (isSelected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                    animationSpec = tween(durationMillis = if (reducedMotion) 0 else 150),
                    label = "toolbar_pill_fg",
                )
                val onClick = remember(dest.route, isSelected) {
                    {
                        if (!isSelected) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onNavigate(dest)
                        }
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = containerColor,
                    modifier = Modifier
                        .height(48.dp)
                        .clip(CircleShape)
                        .semantics {
                            this.selected = isSelected
                            contentDescription = dest.label
                        }
                        .clickable(role = Role.Tab, onClick = onClick),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = if (isSelected) 13.dp else 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = if (isSelected) dest.selectedIcon else dest.unselectedIcon,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(22.dp),
                        )
                        AnimatedVisibility(
                            visible = isSelected,
                            enter = if (reducedMotion) EnterTransition.None else fadeIn(tween(130)) + expandHorizontally(tween(150)),
                            exit = if (reducedMotion) ExitTransition.None else fadeOut(tween(90)) + shrinkHorizontally(tween(130)),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = dest.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = contentColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
