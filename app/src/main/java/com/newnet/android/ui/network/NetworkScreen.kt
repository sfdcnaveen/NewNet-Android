package com.newnet.android.ui.network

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
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.newnet.android.core.network.KeepAwakeTimer
import com.newnet.android.core.network.SpeedFormatter
import com.newnet.android.data.network.SpeedTestPhase

@Composable
fun NetworkScreen(
    viewModel: NetworkViewModel,
    onRequestNotificationPermission: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val test = state.speedTest
    val isRunning = test.phase == SpeedTestPhase.PING ||
        test.phase == SpeedTestPhase.DOWNLOAD ||
        test.phase == SpeedTestPhase.UPLOAD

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
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = when (test.phase) {
                            SpeedTestPhase.IDLE -> "Speed Test"
                            SpeedTestPhase.PING -> "Ping"
                            SpeedTestPhase.DOWNLOAD -> "Download"
                            SpeedTestPhase.UPLOAD -> "Upload"
                            SpeedTestPhase.DONE -> "Complete"
                            SpeedTestPhase.ERROR -> "Error"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                            val unit = when {
                                isRunning && test.phase == SpeedTestPhase.PING -> "ms"
                                else -> "Mbps"
                            }
                            Text(
                                text = headline,
                                style = MaterialTheme.typography.displaySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = unit,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                            label = if (test.jitterMs > 0) "Ping · ±${test.jitterMs}ms" else "Ping",
                            value = SpeedFormatter.formatLatencyMs(test.pingMs),
                            modifier = Modifier.weight(1f),
                        )
                        MetricColumn(
                            icon = Icons.Rounded.ArrowDownward,
                            label = "Down · Mbps",
                            value = if (test.downloadMbps > 0) "${SpeedFormatter.formatMbps(test.downloadMbps)}" else "--",
                            modifier = Modifier.weight(1f),
                        )
                        MetricColumn(
                            icon = Icons.Rounded.ArrowUpward,
                            label = "Up · Mbps",
                            value = if (test.uploadMbps > 0) "${SpeedFormatter.formatMbps(test.uploadMbps)}" else "--",
                            modifier = Modifier.weight(1f),
                        )
                    }

                    if (test.phase == SpeedTestPhase.ERROR && !test.errorMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = test.errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    if (isRunning) {
                        FilledTonalButton(
                            onClick = viewModel::toggleSpeedTest,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            shapes = ButtonDefaults.shapes(),
                        ) {
                            Text("Stop")
                        }
                    } else {
                        Button(
                            onClick = viewModel::toggleSpeedTest,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            shapes = ButtonDefaults.shapes(),
                        ) {
                            Text("Start")
                        }
                    }
                }
            }
        }

        item(key = "utilities") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column {
                    UtilityToggleRow(
                        icon = Icons.Rounded.Speed,
                        title = "Live Speed",
                        status = if (state.liveTraffic.isRunning) {
                            "↓ ${SpeedFormatter.formatBytesPerSec(state.liveTraffic.downloadBytesPerSec)} · ↑ ${SpeedFormatter.formatBytesPerSec(state.liveTraffic.uploadBytesPerSec)}"
                        } else {
                            "Off"
                        },
                        checked = state.liveSpeedEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled) onRequestNotificationPermission()
                            viewModel.setLiveSpeedEnabled(enabled)
                        },
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    )
                    val awakeStatus = if (state.keepAwakeEnabled) {
                        KeepAwakeTimer.formatRemaining(state.keepAwakeRuntime.remainingSeconds)
                    } else {
                        "Off"
                    }
                    UtilityToggleRow(
                        icon = Icons.Rounded.Coffee,
                        title = "Keep Awake",
                        status = awakeStatus,
                        checked = state.keepAwakeEnabled,
                        onCheckedChange = viewModel::setKeepAwakeEnabled,
                    )
                    // macOS NewNet-style timer pills (become additive +15m/+30m/+1h/+2h while timed)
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
