package com.newnet.android.ui.network

import android.content.Intent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.newnet.android.R
import com.newnet.android.core.network.ConnectionInfoFormatter
import com.newnet.android.core.network.KeepAwakeTimer
import com.newnet.android.core.network.SpeedFormatter
import com.newnet.android.data.network.SpeedTestPhase
import com.newnet.android.ui.components.SectionHeader
import com.newnet.android.ui.theme.LocalReducedMotion

@Composable
fun NetworkScreen(
    viewModel: NetworkViewModel,
    onRequestNotificationPermission: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val reducedMotion = LocalReducedMotion.current
    var showSpeedHistory by rememberSaveable { mutableStateOf(false) }

    val test = state.speedTest
    val isRunning = test.phase == SpeedTestPhase.PING ||
        test.phase == SpeedTestPhase.DOWNLOAD ||
        test.phase == SpeedTestPhase.UPLOAD
    val hasResult = test.downloadMbps > 0.0 || test.uploadMbps > 0.0

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "speed_test_card") {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.elevatedCardColors(
                    containerColor = scheme.surfaceContainerLow,
                ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = when {
                            !state.isOnline && !isRunning -> stringResource(R.string.status_no_internet)
                            test.phase == SpeedTestPhase.IDLE -> stringResource(R.string.speed_test)
                            test.phase == SpeedTestPhase.PING -> stringResource(R.string.speed_test_ping)
                            test.phase == SpeedTestPhase.DOWNLOAD -> stringResource(R.string.speed_test_download)
                            test.phase == SpeedTestPhase.UPLOAD -> stringResource(R.string.speed_test_upload)
                            test.phase == SpeedTestPhase.DONE -> stringResource(R.string.speed_test_complete)
                            test.phase == SpeedTestPhase.ERROR -> stringResource(R.string.speed_test_error)
                            else -> stringResource(R.string.speed_test)
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurfaceVariant,
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    Box(
                        modifier = Modifier.size(168.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularWavyProgressIndicator(
                            progress = { if (test.phase == SpeedTestPhase.DONE) 1f else test.progress.coerceIn(0f, 1f) },
                            modifier = Modifier.size(168.dp),
                            amplitude = { if (isRunning) 1f else 0f },
                        )
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            val headline = when {
                                isRunning && test.phase == SpeedTestPhase.PING -> "${test.pingMs.takeIf { it > 0 } ?: "…"}"
                                isRunning -> SpeedFormatter.formatMbps(test.liveMbps)
                                test.downloadMbps > 0 -> SpeedFormatter.formatMbps(test.downloadMbps)
                                else -> "0.0"
                            }
                            val unit = if (isRunning && test.phase == SpeedTestPhase.PING) "ms" else "Mbps"
                            Text(
                                text = headline,
                                style = MaterialTheme.typography.displaySmall,
                                color = scheme.onSurface,
                            )
                            Text(
                                text = unit,
                                style = MaterialTheme.typography.labelLarge,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MetricColumn(
                            icon = Icons.Rounded.Timer,
                            label = if (test.jitterMs > 0) {
                                stringResource(R.string.speed_test_ping_jitter, test.jitterMs)
                            } else {
                                stringResource(R.string.speed_test_ping)
                            },
                            value = SpeedFormatter.formatLatencyMs(test.pingMs),
                            modifier = Modifier.weight(1f),
                        )
                        MetricColumn(
                            icon = Icons.Rounded.ArrowDownward,
                            label = if (test.loadedDownloadPingMs > 0) {
                                stringResource(R.string.speed_test_down_loaded_ping, test.loadedDownloadPingMs)
                            } else {
                                stringResource(R.string.speed_test_down_label)
                            },
                            value = if (test.downloadMbps > 0) SpeedFormatter.formatMbps(test.downloadMbps) else "--",
                            modifier = Modifier.weight(1f),
                        )
                        MetricColumn(
                            icon = Icons.Rounded.ArrowUpward,
                            label = if (test.loadedUploadPingMs > 0) {
                                stringResource(R.string.speed_test_up_loaded_ping, test.loadedUploadPingMs)
                            } else {
                                stringResource(R.string.speed_test_up_label)
                            },
                            value = if (test.uploadMbps > 0) SpeedFormatter.formatMbps(test.uploadMbps) else "--",
                            modifier = Modifier.weight(1f),
                        )
                    }

                    if (state.isOnline && test.phase == SpeedTestPhase.ERROR && !test.errorMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = test.errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.error,
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (isRunning) {
                            FilledTonalButton(
                                onClick = viewModel::toggleSpeedTest,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp),
                                shapes = ButtonDefaults.shapes(),
                            ) {
                                Text(stringResource(R.string.stop_test))
                            }
                        } else {
                            Button(
                                onClick = viewModel::toggleSpeedTest,
                                enabled = state.isOnline,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp),
                                shapes = ButtonDefaults.shapes(),
                            ) {
                                Text(
                                    if (state.isOnline) {
                                        stringResource(R.string.run_test)
                                    } else {
                                        stringResource(R.string.status_no_internet)
                                    },
                                )
                            }
                        }

                        if (!isRunning && hasResult) {
                            FilledTonalIconButton(
                                onClick = {
                                    val text = ConnectionInfoFormatter.formatSpeedTestShareText(
                                        downloadMbps = test.downloadMbps,
                                        uploadMbps = test.uploadMbps,
                                        pingMs = test.pingMs,
                                        jitterMs = test.jitterMs,
                                        loadedDownloadPingMs = test.loadedDownloadPingMs,
                                        loadedUploadPingMs = test.loadedUploadPingMs,
                                        transport = state.connectionInfo.transport,
                                        edgePop = state.connectionInfo.edgePop,
                                    )
                                    val send = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, text)
                                    }
                                    runCatching {
                                        context.startActivity(Intent.createChooser(send, context.getString(R.string.action_share)))
                                    }
                                },
                                shapes = IconButtonDefaults.shapes(),
                                modifier = Modifier.size(52.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = stringResource(R.string.action_share),
                                )
                            }
                        }
                    }

                    // Integrated Speed Test History directly under the Start button
                    if (state.speedTestHistory.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(14.dp))
                        InlineHistorySection(
                            icon = Icons.Rounded.History,
                            title = stringResource(R.string.network_section_history),
                            count = state.speedTestHistory.size,
                            expanded = showSpeedHistory,
                            reducedMotion = reducedMotion,
                            onToggle = { showSpeedHistory = !showSpeedHistory },
                            onClear = viewModel::clearSpeedTestHistory,
                        ) {
                            val entries = state.speedTestHistory.take(10)
                            entries.forEachIndexed { idx, entry ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "↓ ${SpeedFormatter.formatMbps(entry.downloadMbps)}  ·  ↑ ${SpeedFormatter.formatMbps(entry.uploadMbps)} Mbps",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = scheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = buildString {
                                                append("${entry.pingMs} ms")
                                                if (entry.loadedDownloadPingMs > 0L) append(" · ↓${entry.loadedDownloadPingMs}ms")
                                                if (entry.loadedUploadPingMs > 0L) append(" · ↑${entry.loadedUploadPingMs}ms")
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = scheme.onSurfaceVariant,
                                        )
                                    }
                                    Text(
                                        text = SpeedFormatter.formatRelativeTime(entry.timestampEpochMs, System.currentTimeMillis()),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = scheme.onSurfaceVariant,
                                    )
                                }
                                if (idx < entries.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 14.dp),
                                        color = scheme.outlineVariant.copy(alpha = 0.35f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "utilities") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = scheme.surfaceContainerLow,
            ) {
                Column {
                    UtilityToggleRow(
                        icon = Icons.Rounded.Speed,
                        title = stringResource(R.string.live_speed),
                        status = if (state.liveTraffic.isRunning) {
                            "↓ ${SpeedFormatter.formatBytesPerSec(state.liveTraffic.downloadBytesPerSec)} · ↑ ${SpeedFormatter.formatBytesPerSec(state.liveTraffic.uploadBytesPerSec)}"
                        } else {
                            stringResource(R.string.status_off)
                        },
                        checked = state.liveSpeedEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled) onRequestNotificationPermission()
                            viewModel.setLiveSpeedEnabled(enabled)
                        },
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = scheme.outlineVariant.copy(alpha = 0.45f),
                    )
                    val awakeStatus = if (state.keepAwakeEnabled) {
                        KeepAwakeTimer.formatRemaining(state.keepAwakeRuntime.remainingSeconds)
                    } else {
                        stringResource(R.string.status_off)
                    }
                    UtilityToggleRow(
                        icon = Icons.Rounded.Coffee,
                        title = stringResource(R.string.keep_awake),
                        status = awakeStatus,
                        checked = state.keepAwakeEnabled,
                        onCheckedChange = viewModel::setKeepAwakeEnabled,
                    )
                    val isTimedActive = state.keepAwakeEnabled && state.keepAwakeRuntime.remainingSeconds != null
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        KeepAwakeTimer.PRESET_MINUTES.forEach { mins ->
                            val isIndefiniteActive = state.keepAwakeEnabled &&
                                state.keepAwakeRuntime.remainingSeconds == null &&
                                mins == 0
                            FilterChip(
                                selected = isIndefiniteActive,
                                onClick = { viewModel.selectKeepAwakePreset(mins) },
                                label = { Text(KeepAwakeTimer.presetLabel(mins, isTimedActive)) },
                            )
                        }
                    }
                }
            }
        }

        item(key = "connection_header") {
            SectionHeader(title = stringResource(R.string.network_section_connection))
        }

        item(key = "connection_card") {
            ConnectionExpressiveCard(
                info = state.connectionInfo,
                portalStatus = state.portalStatus,
                portalBusy = state.portalBusy,
                publicIpBusy = state.publicIpBusy,
                error = state.publicIpError,
                ipHistory = state.publicIpHistory,
                connectivityEvents = state.connectivityEvents,
                onRefresh = viewModel::refreshConnectionInfo,
                onCheckPortal = viewModel::checkCaptivePortal,
                onClearIpHistory = viewModel::clearPublicIpHistory,
                onClearEvents = viewModel::clearConnectivityEvents,
            )
        }
    }
}

@Composable
private fun MetricColumn(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun UtilityToggleRow(
    icon: ImageVector,
    title: String,
    status: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = status,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.semantics { contentDescription = title },
        )
    }
}
