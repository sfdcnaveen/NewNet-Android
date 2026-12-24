package com.newnet.android.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.newnet.android.BuildConfig
import com.newnet.android.core.navigation.TabVisibility
import com.newnet.android.core.update.AppUpdateChecker
import com.newnet.android.service.MediaNotificationListenerService
import com.newnet.android.ui.components.SectionHeader
import com.newnet.android.ui.theme.BrandIcons
import com.newnet.android.ui.theme.ThemeMode
import com.newnet.android.ui.update.AppUpdateViewModel

/**
 * Minimal Settings screen:
 * - No explanatory paragraphs or filler helper text.
 * - Saved credentials and identifiers stay hidden behind compact status rows.
 * - Provider options (Last.fm, ListenBrainz, Notification Access) appear ONLY when Scrobbling is on.
 * - Errors appear only when an error actually occurs.
 */
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    updateViewModel: AppUpdateViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val updateState by updateViewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val listenerGranted = remember(state) {
        MediaNotificationListenerService.isNotificationAccessEnabled(context)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "scrobble_section_header") {
            SectionHeader(title = "Scrobbling")
        }

        item(key = "scrobble_card") {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Scrobbling", style = MaterialTheme.typography.titleMedium)
                        Switch(
                            checked = state.settings.scrobblingEnabled,
                            onCheckedChange = viewModel::setScrobblingEnabled,
                            modifier = Modifier.semantics { contentDescription = "Scrobbling" },
                        )
                    }

                    AnimatedVisibility(visible = state.settings.scrobblingEnabled) {
                        Column {
                            DividerInset()
                            ProviderStatusRow(
                                icon = if (state.credentials.lastFmConnected) BrandIcons.LastFmFilled else BrandIcons.LastFmOutlined,
                                iconTint = if (state.credentials.lastFmConnected) BrandIcons.LastFmAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                title = "Last.fm",
                                connected = state.credentials.lastFmConnected,
                                hasError = state.credentials.lastFmHasError,
                                onConnectOrChange = viewModel::openLastFmDialog,
                                onDisconnect = viewModel::disconnectLastFm,
                                onRetry = viewModel::retryScrobbles,
                            )
                            DividerInset()

                            ProviderStatusRow(
                                icon = if (state.credentials.listenBrainzConnected) BrandIcons.ListenBrainzFilled else BrandIcons.ListenBrainzOutlined,
                                iconTint = if (state.credentials.listenBrainzConnected) Color.Unspecified else MaterialTheme.colorScheme.onSurfaceVariant,
                                title = "ListenBrainz",
                                connected = state.credentials.listenBrainzConnected,
                                hasError = state.credentials.listenBrainzHasError,
                                onConnectOrChange = viewModel::openListenBrainzDialog,
                                onDisconnect = viewModel::disconnectListenBrainz,
                                onRetry = viewModel::retryScrobbles,
                            )
                            DividerInset()

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.NotificationsActive,
                                    contentDescription = null,
                                    tint = if (listenerGranted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Notification Access", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = if (listenerGranted) "Granted" else "Off",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                                    },
                                ) {
                                    Text(if (listenerGranted) "Manage" else "Enable")
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "downloads_section_header") {
            SectionHeader(title = "Downloads")
        }

        item(key = "ytdlp_card") {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdateAlt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("yt-dlp", style = MaterialTheme.typography.titleSmall)
                            val ytdlpInstalled = remember(state.settings.ytdlpVersion, state.transient.ytdlpBusy) {
                                com.newnet.android.data.repository.YtDlpInitializer.isInstalled(context)
                            }
                            val sub = when {
                                !state.isOnline -> "No internet"
                                state.settings.ytdlpVersion.isNotBlank() && ytdlpInstalled -> state.settings.ytdlpVersion
                                !ytdlpInstalled -> "Not installed"
                                else -> null
                            }
                            if (sub != null) {
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (state.transient.ytdlpBusy) {
                            LoadingIndicator(modifier = Modifier.size(28.dp))
                        } else {
                            val ytdlpInstalled = remember(state.settings.ytdlpVersion, state.transient.ytdlpBusy) {
                                com.newnet.android.data.repository.YtDlpInitializer.isInstalled(context)
                            }
                            FilledTonalButton(
                                onClick = viewModel::updateYtDlp,
                                enabled = state.isOnline,
                                shapes = ButtonDefaults.shapes(),
                            ) {
                                Text(if (ytdlpInstalled) "Update" else "Install")
                            }
                        }
                    }
                    if (state.isOnline && !state.transient.ytdlpError.isNullOrBlank()) {
                        Text(
                            text = state.transient.ytdlpError.orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
            }
        }

        item(key = "appearance_header") {
            SectionHeader(title = "Appearance")
        }

        item(key = "appearance_card") {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // M3 Expressive Connected Button Group (replaces deprecated SegmentedButtonRow)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                    ) {
                        ThemeMode.entries.forEachIndexed { index, mode ->
                            val shapes = when (index) {
                                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                ThemeMode.entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                            }
                            ToggleButton(
                                checked = state.settings.themeMode == mode,
                                onCheckedChange = { if (it) viewModel.setThemeMode(mode) },
                                shapes = shapes,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    when (mode) {
                                        ThemeMode.SYSTEM -> "System"
                                        ThemeMode.LIGHT -> "Light"
                                        ThemeMode.DARK -> "Dark"
                                    },
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Dynamic Color", style = MaterialTheme.typography.titleSmall)
                            Switch(
                                checked = state.settings.dynamicColor,
                                onCheckedChange = viewModel::setDynamicColor,
                                modifier = Modifier.semantics { contentDescription = "Dynamic Color" },
                            )
                        }
                    }
                }
            }
        }

        item(key = "tabs_header") {
            SectionHeader(title = "Tabs")
        }

        item(key = "tabs_card") {
            DraggableTabsCard(
                tabOrder = state.settings.tabOrder,
                enabledTabs = state.settings.enabledTabs,
                onToggleTab = viewModel::toggleTab,
                onReorder = viewModel::setTabOrder,
                onMoveUp = viewModel::moveTabUp,
                onMoveDown = viewModel::moveTabDown,
            )
        }

        item(key = "keep_awake_header") {
            SectionHeader(title = "Keep Awake")
        }

        item(key = "keep_awake_card") {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Coffee,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Disable when locked",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = state.settings.keepAwakeDisableOnLock,
                        onCheckedChange = viewModel::setKeepAwakeDisableOnLock,
                        modifier = Modifier.semantics { contentDescription = "Disable Keep Awake when locked" },
                    )
                }
            }
        }

        item(key = "updates_header") {
            SectionHeader(title = "Updates")
        }

        item(key = "updates_card") {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            tint = if (updateState.availableUpdate != null) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = AppUpdateChecker.normalizeVersionLabel(BuildConfig.VERSION_NAME),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            val subtitle = when {
                                !updateState.isOnline && !updateState.downloading -> "No internet"
                                updateState.downloading -> "Downloading ${(updateState.progress * 100).toInt()}%"
                                !updateState.status.isNullOrBlank() -> updateState.status.orEmpty()
                                else -> null
                            }
                            if (subtitle != null) {
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        when {
                            updateState.checking || updateState.downloading -> {
                                LoadingIndicator(modifier = Modifier.size(28.dp))
                            }
                            updateState.availableUpdate != null -> {
                                Button(
                                    onClick = updateViewModel::showDialog,
                                    enabled = updateState.isOnline,
                                    shapes = ButtonDefaults.shapes(),
                                ) {
                                    Text("Update")
                                }
                            }
                            else -> {
                                FilledTonalButton(
                                    onClick = updateViewModel::checkManually,
                                    enabled = updateState.isOnline,
                                    shapes = ButtonDefaults.shapes(),
                                ) {
                                    Text("Check")
                                }
                            }
                        }
                    }

                    if (updateState.downloading) {
                        LinearWavyProgressIndicator(
                            progress = { updateState.progress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    if (updateState.isOnline && !updateState.error.isNullOrBlank()) {
                        Text(
                            text = updateState.error.orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }

        item(key = "about_header") {
            SectionHeader(title = "About")
        }

        item(key = "about_card") {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FilledTonalButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse("https://naveenkumarpasupuleti.vercel.app")),
                                )
                            }
                        },
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Website", maxLines = 1)
                    }

                    FilledTonalButton(
                        onClick = {
                            val mailUri = Uri.parse(
                                "mailto:naveenkumarpasupuleti@duck.com?subject=${Uri.encode("NewNet-Android feedback")}",
                            )
                            val emailIntent = Intent(Intent.ACTION_SENDTO, mailUri).apply {
                                putExtra(Intent.EXTRA_EMAIL, arrayOf("naveenkumarpasupuleti@duck.com"))
                                putExtra(Intent.EXTRA_SUBJECT, "NewNet-Android feedback")
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(emailIntent, "Feedback"))
                            }
                        },
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Feedback", maxLines = 1)
                    }
                }
            }
        }
    }

    LaunchedEffect(state.transient.lastFmAuthUrlToOpen) {
        val url = state.transient.lastFmAuthUrlToOpen ?: return@LaunchedEffect
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
        viewModel.onLastFmAuthUrlOpened()
    }

    if (state.transient.showLastFmDialog) {
        LastFmConnectDialog(
            busy = state.transient.lastFmBusy,
            awaitingApproval = state.transient.lastFmAwaitingApproval,
            error = state.transient.lastFmError,
            onDismiss = viewModel::dismissLastFmDialog,
            onAuthorize = viewModel::startLastFmAuth,
            onConfirm = viewModel::confirmLastFmAuth,
        )
    }

    if (state.transient.showListenBrainzDialog) {
        ListenBrainzConnectDialog(
            busy = state.transient.listenBrainzBusy,
            error = state.transient.listenBrainzError,
            onDismiss = viewModel::dismissListenBrainzDialog,
            onConnect = viewModel::connectListenBrainz,
        )
    }
}

@Composable
private fun DraggableTabsCard(
    tabOrder: List<String>,
    enabledTabs: Set<String>,
    onToggleTab: (String) -> Unit,
    onReorder: (List<String>) -> Unit,
    onMoveUp: (String) -> Unit,
    onMoveDown: (String) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val metaByRoute = remember {
        mapOf(
            TabVisibility.ROUTE_NETWORK to ("Network" to Icons.Rounded.Speed),
            TabVisibility.ROUTE_DOWNLOADS to ("Downloads" to Icons.Rounded.Download),
            TabVisibility.ROUTE_TORRENTS to ("Torrents" to Icons.Rounded.Hub),
            TabVisibility.ROUTE_MUSIC to ("Music" to Icons.Rounded.MusicNote),
            TabVisibility.ROUTE_WALLPAPERS to ("Wallpapers" to Icons.Rounded.Wallpaper),
        )
    }

    var localOrder by remember(tabOrder) { mutableStateOf(TabVisibility.sanitizeOrder(tabOrder)) }
    var draggingRoute by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var rowHeightPx by remember { mutableIntStateOf(160) }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(localOrder.size) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { startOffset ->
                            if (rowHeightPx <= 0 || localOrder.isEmpty()) return@detectDragGesturesAfterLongPress
                            val idx = (startOffset.y / rowHeightPx).toInt()
                                .coerceIn(0, localOrder.lastIndex)
                            draggingRoute = localOrder[idx]
                            dragOffsetY = 0f
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        },
                        onDragEnd = {
                            val finalOrder = localOrder
                            draggingRoute = null
                            dragOffsetY = 0f
                            onReorder(finalOrder)
                        },
                        onDragCancel = {
                            draggingRoute = null
                            dragOffsetY = 0f
                            localOrder = TabVisibility.sanitizeOrder(tabOrder)
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val activeRoute = draggingRoute ?: return@detectDragGesturesAfterLongPress
                            dragOffsetY += dragAmount.y
                            val currentIdx = localOrder.indexOf(activeRoute)
                            if (currentIdx < 0 || rowHeightPx <= 0) return@detectDragGesturesAfterLongPress
                            val threshold = rowHeightPx * 0.55f
                            if (dragOffsetY > threshold && currentIdx < localOrder.lastIndex) {
                                val next = localOrder.toMutableList()
                                next[currentIdx] = next[currentIdx + 1]
                                next[currentIdx + 1] = activeRoute
                                localOrder = next
                                dragOffsetY -= rowHeightPx
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            } else if (dragOffsetY < -threshold && currentIdx > 0) {
                                val next = localOrder.toMutableList()
                                next[currentIdx] = next[currentIdx - 1]
                                next[currentIdx - 1] = activeRoute
                                localOrder = next
                                dragOffsetY += rowHeightPx
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                    )
                },
        ) {
            localOrder.forEachIndexed { index, route ->
                val meta = metaByRoute[route]
                if (meta != null) key(route) {
                    val (label, icon) = meta
                    val isEnabled = route in enabledTabs
                    val canToggle = TabVisibility.canDisable(enabledTabs, route)
                    val isDragging = draggingRoute == route

                    Surface(
                        color = if (isDragging) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent,
                        shape = if (isDragging) RoundedCornerShape(18.dp) else RoundedCornerShape(0.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(if (isDragging) 1f else 0f)
                            .onSizeChanged { size ->
                                if (size.height > 0 && draggingRoute == null) {
                                    rowHeightPx = size.height
                                }
                            }
                            .graphicsLayer {
                                translationY = if (isDragging) dragOffsetY else 0f
                                val scale = if (isDragging) 1.02f else 1f
                                scaleX = scale
                                scaleY = scale
                                shadowElevation = if (isDragging) 12f else 0f
                            }
                            .semantics {
                                customActions = buildList {
                                    if (index > 0) {
                                        add(CustomAccessibilityAction("Move $label up") {
                                            onMoveUp(route)
                                            true
                                        })
                                    }
                                    if (index < localOrder.lastIndex) {
                                        add(CustomAccessibilityAction("Move $label down") {
                                            onMoveDown(route)
                                            true
                                        })
                                    }
                                }
                            },
                    ) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DragHandle,
                                    contentDescription = "Reorder $label",
                                    tint = if (isDragging) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                    },
                                    modifier = Modifier.size(22.dp),
                                )
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (isEnabled) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.weight(1f),
                                )
                                Switch(
                                    checked = isEnabled,
                                    enabled = canToggle,
                                    onCheckedChange = { onToggleTab(route) },
                                    modifier = Modifier.semantics { contentDescription = "$label tab" },
                                )
                            }
                            if (index < localOrder.lastIndex && !isDragging) {
                                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProviderStatusRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    connected: Boolean,
    hasError: Boolean,
    onConnectOrChange: () -> Unit,
    onDisconnect: () -> Unit,
    onRetry: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(22.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = when {
                    connected && hasError -> "Error"
                    connected -> "Connected"
                    else -> "Not connected"
                },
                style = MaterialTheme.typography.labelMedium,
                color = if (hasError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (connected) {
            if (hasError) {
                TextButton(onClick = onRetry) { Text("Retry") }
            }
            TextButton(onClick = onConnectOrChange) { Text("Change") }
            TextButton(onClick = onDisconnect) { Text("Disconnect") }
        } else {
            FilledTonalButton(
                onClick = onConnectOrChange,
                shapes = ButtonDefaults.shapes(),
            ) { Text("Connect") }
        }
    }
}

@Composable
private fun DividerInset() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
    )
}

@Composable
private fun LastFmConnectDialog(
    busy: Boolean,
    awaitingApproval: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onAuthorize: (apiKey: String, apiSecret: String) -> Unit,
    onConfirm: () -> Unit,
) {
    var apiKey by remember { mutableStateOf("") }
    var apiSecret by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Last.fm") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!awaitingApproval) {
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text("API Key") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                    )
                    OutlinedTextField(
                        value = apiSecret,
                        onValueChange = { apiSecret = it },
                        label = { Text("API Secret") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                    )
                } else {
                    Text(
                        text = "Approve in browser, then tap Confirm.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!error.isNullOrBlank()) {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (awaitingApproval) onConfirm() else onAuthorize(apiKey, apiSecret)
                },
                enabled = !busy,
            ) {
                if (busy) {
                    LoadingIndicator(modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(if (awaitingApproval) "Confirm" else "Authorize")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel") }
        },
    )
}

@Composable
private fun ListenBrainzConnectDialog(
    busy: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onConnect: (token: String) -> Unit,
) {
    var token by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ListenBrainz") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text("User Token") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                )
                if (!error.isNullOrBlank()) {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConnect(token) },
                enabled = !busy,
            ) {
                if (busy) {
                    LoadingIndicator(modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel") }
        },
    )
}
