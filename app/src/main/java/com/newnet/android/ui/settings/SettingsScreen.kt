package com.newnet.android.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.newnet.android.BuildConfig
import com.newnet.android.core.update.AppUpdateChecker
import com.newnet.android.service.MediaNotificationListenerService
import com.newnet.android.ui.components.SectionHeader
import com.newnet.android.ui.theme.BrandIcons
import com.newnet.android.ui.theme.ThemeMode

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
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val listenerGranted = remember(state) {
        MediaNotificationListenerService.isNotificationAccessEnabled(context)
    }

    LaunchedEffect(state.transient.pendingInstallIntent) {
        val intent = state.transient.pendingInstallIntent ?: return@LaunchedEffect
        runCatching {
            context.startActivity(intent)
        }
        viewModel.onInstallIntentLaunched()
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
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
                            if (state.settings.ytdlpVersion.isNotBlank()) {
                                Text(
                                    text = state.settings.ytdlpVersion,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (state.transient.ytdlpBusy) {
                            LoadingIndicator(modifier = Modifier.size(28.dp))
                        } else {
                            FilledTonalButton(
                                onClick = viewModel::updateYtDlp,
                                shapes = ButtonDefaults.shapes(),
                            ) {
                                Text("Update")
                            }
                        }
                    }
                    if (!state.transient.ytdlpError.isNullOrBlank()) {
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
                            tint = if (state.transient.availableAppUpdate != null) {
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
                                state.transient.appUpdateDownloading -> "Downloading ${(state.transient.appUpdateProgress * 100).toInt()}%"
                                !state.transient.appUpdateStatus.isNullOrBlank() -> state.transient.appUpdateStatus.orEmpty()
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
                            state.transient.appUpdateChecking || state.transient.appUpdateDownloading -> {
                                LoadingIndicator(modifier = Modifier.size(28.dp))
                            }
                            state.transient.availableAppUpdate != null -> {
                                Button(
                                    onClick = {
                                        val update = state.transient.availableAppUpdate
                                        if (update?.apkUrl != null) {
                                            viewModel.downloadAndInstallAppUpdate()
                                        } else if (update != null) {
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(update.releasePageUrl)))
                                            }
                                        }
                                    },
                                    shapes = ButtonDefaults.shapes(),
                                ) {
                                    Text("Update")
                                }
                            }
                            else -> {
                                FilledTonalButton(
                                    onClick = viewModel::checkForAppUpdate,
                                    shapes = ButtonDefaults.shapes(),
                                ) {
                                    Text("Check")
                                }
                            }
                        }
                    }

                    if (state.transient.appUpdateDownloading) {
                        LinearWavyProgressIndicator(
                            progress = { state.transient.appUpdateProgress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    if (!state.transient.appUpdateError.isNullOrBlank()) {
                        Text(
                            text = state.transient.appUpdateError.orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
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
