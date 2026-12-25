package com.newnet.android.ui.tools

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.NetworkPing
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.SignalWifiOff
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.newnet.android.R
import com.newnet.android.core.network.PingMethod
import com.newnet.android.core.network.PingModels
import java.util.Locale

@Composable
internal fun ProbeSection(
    state: ToolsUiState,
    viewModel: ToolsViewModel,
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PingCard(state, viewModel)
        TracerouteCard(state, viewModel)
    }
}

@Composable
private fun PingCard(
    state: ToolsUiState,
    viewModel: ToolsViewModel,
) {
    val scheme = MaterialTheme.colorScheme
    val summary = PingModels.summarize(state.pingSamples)
    val hasLoss = summary.sent > 0 && summary.lossPercent > 0

    val statusText = when {
        !state.isOnline && !state.pingRunning -> stringResource(R.string.status_no_internet)
        state.pingRunning -> "Pinging (${state.pingSamples.size}/6)…"
        summary.sent > 0 -> "${summary.received}/${summary.sent} replies · ${summary.lossPercent}% loss"
        else -> "Ready · ${state.pingMethod.label}"
    }
    val heroContainer = when {
        !state.isOnline && !state.pingRunning -> scheme.errorContainer
        hasLoss && !state.pingRunning -> scheme.tertiaryContainer
        else -> scheme.primaryContainer
    }
    val heroContent = when {
        !state.isOnline && !state.pingRunning -> scheme.onErrorContainer
        hasLoss && !state.pingRunning -> scheme.onTertiaryContainer
        else -> scheme.onPrimaryContainer
    }

    ToolHeroCard(
        icon = if (!state.isOnline && !state.pingRunning) Icons.Rounded.SignalWifiOff else Icons.Rounded.NetworkPing,
        title = stringResource(R.string.tools_section_ping),
        statusText = statusText,
        statusIcon = when {
            !state.isOnline && !state.pingRunning -> Icons.Rounded.ErrorOutline
            summary.sent > 0 && !hasLoss -> Icons.Rounded.CheckCircle
            else -> null
        },
        heroContainer = heroContainer,
        heroContent = heroContent,
        statusTint = if (!state.isOnline) scheme.error else scheme.primary,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ToolStatusPill(
                label = state.pingMethod.label,
                icon = Icons.Rounded.Speed,
                container = scheme.secondaryContainer,
                content = scheme.onSecondaryContainer,
            )
            listOf("1.1.1.1", "8.8.8.8", "cloudflare.com").forEach { preset ->
                FilterChip(
                    selected = state.pingHost == preset,
                    onClick = { viewModel.setPingHost(preset) },
                    enabled = !state.pingRunning,
                    label = { Text(preset) },
                )
            }
        }

        ToolTargetField(
            value = state.pingHost,
            label = stringResource(R.string.tools_host_label),
            onValueChange = viewModel::setPingHost,
            onSubmit = viewModel::togglePing,
            enabled = state.isOnline && !state.pingRunning,
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PingMethod.entries.forEach { method ->
                FilterChip(
                    selected = state.pingMethod == method,
                    onClick = { viewModel.setPingMethod(method) },
                    enabled = !state.pingRunning,
                    label = { Text(method.label) },
                )
            }
        }

        if (state.pingRunning) {
            LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
            FilledTonalButton(
                onClick = viewModel::togglePing,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(stringResource(R.string.stop_test))
            }
        } else {
            Button(
                onClick = viewModel::togglePing,
                enabled = state.isOnline,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(
                    if (state.isOnline) stringResource(R.string.tools_run_ping) else stringResource(R.string.status_no_internet),
                )
            }
        }

        if (!state.pingError.isNullOrBlank()) {
            Text(
                text = state.pingError,
                style = MaterialTheme.typography.labelMedium,
                color = scheme.error,
            )
        }

        if (state.pingSamples.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ToolMetricTile("Min", summary.minMs.fmtMs(), Modifier.weight(1f))
                ToolMetricTile("Avg", summary.avgMs.fmtMs(), Modifier.weight(1f))
                ToolMetricTile("Max", summary.maxMs.fmtMs(), Modifier.weight(1f))
                ToolMetricTile("Loss", "${summary.lossPercent}%", Modifier.weight(1f))
            }

            ToolGroupedSurface {
                state.pingSamples.forEachIndexed { idx, sample ->
                    val ok = sample.latencyMs != null
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (ok) scheme.primaryContainer else scheme.errorContainer,
                        ) {
                            Text(
                                text = "#${sample.seq}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (ok) scheme.onPrimaryContainer else scheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                        Text(
                            text = sample.host,
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurface,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = sample.latencyMs?.let { "${String.format(Locale.US, "%.1f", it)} ms" }
                                ?: (sample.error ?: "Timeout"),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (ok) scheme.onSurface else scheme.error,
                        )
                    }
                    if (idx < state.pingSamples.lastIndex) {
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

@Composable
private fun TracerouteCard(
    state: ToolsUiState,
    viewModel: ToolsViewModel,
) {
    val scheme = MaterialTheme.colorScheme
    val statusText = when {
        !state.isOnline && !state.traceRunning -> stringResource(R.string.status_no_internet)
        state.traceRunning -> "Tracing hop ${state.traceHops.size + 1}…"
        state.traceHops.isNotEmpty() -> "${state.traceHops.size} hops recorded"
        else -> "Up to 20 hops"
    }

    ToolHeroCard(
        icon = Icons.Rounded.Route,
        title = stringResource(R.string.tools_section_traceroute),
        statusText = statusText,
        heroContainer = if (!state.isOnline && !state.traceRunning) scheme.errorContainer else scheme.secondaryContainer,
        heroContent = if (!state.isOnline && !state.traceRunning) scheme.onErrorContainer else scheme.onSecondaryContainer,
    ) {
        ToolTargetField(
            value = state.traceHost,
            label = stringResource(R.string.tools_host_label),
            onValueChange = viewModel::setTraceHost,
            onSubmit = viewModel::toggleTrace,
            enabled = state.isOnline && !state.traceRunning,
        )

        if (state.traceRunning) {
            LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
            FilledTonalButton(
                onClick = viewModel::toggleTrace,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shapes = ButtonDefaults.shapes(),
            ) {
                LoadingIndicator(modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.stop_test))
            }
        } else {
            FilledTonalButton(
                onClick = viewModel::toggleTrace,
                enabled = state.isOnline,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shapes = ButtonDefaults.shapes(),
            ) {
                Text(
                    if (state.isOnline) stringResource(R.string.tools_run_trace) else stringResource(R.string.status_no_internet),
                )
            }
        }

        if (!state.traceError.isNullOrBlank()) {
            Text(
                text = state.traceError,
                style = MaterialTheme.typography.labelMedium,
                color = scheme.error,
            )
        }

        if (state.traceHops.isNotEmpty()) {
            ToolGroupedSurface {
                state.traceHops.forEachIndexed { idx, hop ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (hop.timedOut) scheme.surfaceContainerHigh else scheme.secondaryContainer,
                        ) {
                            Text(
                                text = "${hop.hop}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (hop.timedOut) scheme.onSurfaceVariant else scheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                        Icon(
                            imageVector = if (hop.timedOut) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = if (hop.timedOut) scheme.onSurfaceVariant else scheme.primary,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = hop.address ?: "* * *",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (hop.timedOut) scheme.onSurfaceVariant else scheme.onSurface,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = hop.rttMs?.let { "${String.format(Locale.US, "%.1f", it)} ms" } ?: "--",
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    if (idx < state.traceHops.lastIndex) {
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

private fun Double?.fmtMs(): String =
    this?.let { String.format(Locale.US, "%.1f", it) } ?: "--"
