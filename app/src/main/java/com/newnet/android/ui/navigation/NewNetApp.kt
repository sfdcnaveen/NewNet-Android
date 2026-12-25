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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Handyman
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Handyman
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.FloatingToolbarDefaults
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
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
import com.newnet.android.BuildConfig
import com.newnet.android.R
import com.newnet.android.core.navigation.TabVisibility
import com.newnet.android.core.navigation.ToolbarScrollVisibility
import com.newnet.android.ui.dns.DnsScreen
import com.newnet.android.ui.dns.DnsViewModel
import com.newnet.android.ui.network.NetworkScreen
import com.newnet.android.ui.network.NetworkViewModel
import com.newnet.android.ui.settings.SettingsScreen
import com.newnet.android.ui.settings.SettingsViewModel
import com.newnet.android.ui.theme.LocalReducedMotion
import com.newnet.android.ui.tools.ToolsScreen
import com.newnet.android.ui.tools.ToolsViewModel
import com.newnet.android.ui.update.AppUpdateViewModel
import com.newnet.android.ui.update.UpdateAvailableDialog

enum class TopDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    NETWORK(TabVisibility.ROUTE_NETWORK, R.string.nav_network, Icons.Rounded.Speed, Icons.Outlined.Speed),
    DNS(TabVisibility.ROUTE_DNS, R.string.nav_dns, Icons.Rounded.Dns, Icons.Outlined.Dns),
    TOOLS(TabVisibility.ROUTE_TOOLS, R.string.nav_tools, Icons.Rounded.Handyman, Icons.Outlined.Handyman),
}

private const val ROUTE_SETTINGS = "settings"

@Composable
fun NewNetApp(
    openSettingsRequest: Boolean,
    onOpenSettingsConsumed: () -> Unit,
    showUpdateDialogRequest: Boolean,
    onShowUpdateDialogConsumed: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val reducedMotion = LocalReducedMotion.current
    val navController = rememberNavController()
    val networkViewModel: NetworkViewModel = viewModel()
    val dnsViewModel: DnsViewModel = viewModel()
    val toolsViewModel: ToolsViewModel = viewModel()
    val settingsViewModel: SettingsViewModel = viewModel()
    val updateViewModel: AppUpdateViewModel = viewModel()
    val updateState by updateViewModel.state.collectAsStateWithLifecycle()

    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: TabVisibility.ROUTE_NETWORK
    val isSettings = currentRoute == ROUTE_SETTINGS
    val topBarScrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    val toolbarVisibility = remember(density) {
        with(density) {
            ToolbarScrollVisibility(
                hideThresholdPx = 18.dp.toPx(),
                showThresholdPx = 8.dp.toPx(),
            )
        }
    }
    var toolbarVisibleByScroll by remember { mutableStateOf(true) }
    val toolbarNestedScroll = remember(toolbarVisibility, reducedMotion) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (reducedMotion || source != NestedScrollSource.UserInput) return Offset.Zero
                val next = toolbarVisibility.onScroll(available.y)
                if (next != toolbarVisibleByScroll) {
                    toolbarVisibleByScroll = next
                }
                return Offset.Zero
            }
        }
    }
    val imeVisible = WindowInsets.ime.getBottom(density) > 0

    // Always restore top bar offset and floating bottom toolbar on route change.
    LaunchedEffect(currentRoute, reducedMotion) {
        toolbarVisibleByScroll = toolbarVisibility.reset()
        topBarScrollBehavior.state.heightOffset = 0f
        topBarScrollBehavior.state.contentOffset = 0f
    }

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
            .let { mod ->
                if (!isSettings && !reducedMotion) mod.nestedScroll(toolbarNestedScroll) else mod
            }
            .nestedScroll(topBarScrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            val title = when (currentRoute) {
                TopDestination.DNS.route -> stringResource(R.string.nav_dns)
                TopDestination.TOOLS.route -> stringResource(R.string.nav_tools)
                ROUTE_SETTINGS -> stringResource(R.string.nav_settings)
                else -> stringResource(R.string.nav_network)
            }
            if (isSettings) {
                TopAppBar(
                    title = { Text(title) },
                    navigationIcon = {
                        IconButton(
                            onClick = { navController.popBackStack() },
                            shapes = IconButtonDefaults.shapes(),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back))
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
                                Icon(Icons.Outlined.Settings, contentDescription = stringResource(R.string.nav_settings))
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
                .padding(top = innerPadding.calculateTopPadding())
                .imePadding(),
        ) {
            NavHost(
                navController = navController,
                startDestination = TabVisibility.ROUTE_NETWORK,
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
                composable(TabVisibility.ROUTE_NETWORK) {
                    NetworkScreen(
                        viewModel = networkViewModel,
                        onRequestNotificationPermission = onRequestNotificationPermission,
                    )
                }
                composable(TabVisibility.ROUTE_DNS) {
                    DnsScreen(viewModel = dnsViewModel)
                }
                composable(TabVisibility.ROUTE_TOOLS) {
                    ToolsScreen(viewModel = toolsViewModel)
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
                            text = stringResource(R.string.update_downloading_percent, (updateState.progress * 100).toInt()),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = !isSettings && !imeVisible && toolbarVisibleByScroll,
                enter = if (reducedMotion) EnterTransition.None else slideInVertically(tween(180)) { it * 2 } + fadeIn(tween(150)),
                exit = if (reducedMotion) ExitTransition.None else slideOutVertically(tween(160)) { it * 2 } + fadeOut(tween(120)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                FloatingNavToolbar(
                    destinations = TopDestination.entries,
                    currentRoute = currentRoute,
                    reducedMotion = reducedMotion,
                    onNavigate = { dest ->
                        toolbarVisibleByScroll = toolbarVisibility.reset()
                        runCatching {
                            navController.navigate(dest.route) {
                                popUpTo(TabVisibility.ROUTE_NETWORK) { saveState = true }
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
                if (BuildConfig.SELF_UPDATE_ENABLED && update.apkUrl != null) {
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
    onNavigate: (TopDestination) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme

    HorizontalFloatingToolbar(
        expanded = true,
        expandedShadowElevation = 3.dp,
        collapsedShadowElevation = 2.dp,
        colors = FloatingToolbarDefaults.standardFloatingToolbarColors(
            toolbarContainerColor = scheme.surfaceContainerHigh,
            toolbarContentColor = scheme.onSurfaceVariant,
        ),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            destinations.forEach { dest ->
                val isSelected = currentRoute == dest.route
                val label = stringResource(dest.labelRes)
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
                            contentDescription = label
                        }
                        .clickable(role = Role.Tab, onClick = onClick),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = if (isSelected) 16.dp else 14.dp),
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
                                    text = label,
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
