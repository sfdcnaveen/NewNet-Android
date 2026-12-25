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
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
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
import com.newnet.android.core.network.TlsAndHttpModels
import java.text.DateFormat
import java.util.Date

@Composable
internal fun TlsWebSection(
    state: ToolsUiState,
    viewModel: ToolsViewModel,
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        TlsInspectorCard(state, viewModel)
        HttpsProbeCard(state, viewModel)
        SavedEndpointsCard(state, viewModel)
    }
}

@Composable
private fun TlsInspectorCard(
    state: ToolsUiState,
    viewModel: ToolsViewModel,
) {
    val scheme = MaterialTheme.colorScheme
    val cert = state.tlsResult
    val isHealthy = cert != null && cert.hostnameValid && cert.daysRemaining > 7
    val statusText = when {
        !state.isOnline -> stringResource(R.string.status_no_internet)
        state.tlsBusy -> "Inspecting handshake…"
        cert == null -> "Certificate & cipher check"
        !cert.hostnameValid -> "Hostname mismatch"
        cert.daysRemaining <= 7 -> "Expiring soon (${cert.daysRemaining}d)"
        else -> "${cert.protocol} · Valid (${cert.daysRemaining}d)"
    }

    ToolHeroCard(
        icon = when {
            cert == null -> Icons.Rounded.Security
            isHealthy -> Icons.Rounded.VerifiedUser
            else -> Icons.Rounded.Warning
        },
        title = stringResource(R.string.tools_section_tls),
        statusText = statusText,
        statusIcon = when {
            cert == null -> null
            isHealthy -> Icons.Rounded.CheckCircle
            else -> Icons.Rounded.Warning
        },
        heroContainer = when {
            !state.isOnline || (cert != null && !isHealthy) -> scheme.errorContainer
            isHealthy -> scheme.primaryContainer
            else -> scheme.primaryContainer
        },
        heroContent = when {
            !state.isOnline || (cert != null && !isHealthy) -> scheme.onErrorContainer
            else -> scheme.onPrimaryContainer
        },
        statusTint = if (cert != null && !isHealthy) scheme.error else scheme.primary,
    ) {
        ToolTargetField(
            value = state.tlsTarget,
            label = stringResource(R.string.tools_tls_label),
            onValueChange = viewModel::setTlsTarget,
            onSubmit = viewModel::inspectTls,
            enabled = state.isOnline && !state.tlsBusy,
        )

        Button(
            onClick = viewModel::inspectTls,
            enabled = state.isOnline && !state.tlsBusy,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            shapes = ButtonDefaults.shapes(),
        ) {
            if (state.tlsBusy) {
                LoadingIndicator(modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                if (state.isOnline) stringResource(R.string.tools_inspect_tls) else stringResource(R.string.status_no_internet),
            )
        }

        if (!state.tlsError.isNullOrBlank()) {
            Text(
                text = state.tlsError,
                style = MaterialTheme.typography.labelMedium,
                color = scheme.error,
            )
        }

        if (cert != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ToolStatusPill(
                    label = cert.protocol,
                    icon = Icons.Rounded.Lock,
                    container = scheme.primaryContainer,
                    content = scheme.onPrimaryContainer,
                )
                ToolStatusPill(
                    label = if (cert.hostnameValid) "Host match" else "Mismatch",
                    icon = if (cert.hostnameValid) Icons.Rounded.VerifiedUser else Icons.Rounded.Warning,
                    container = if (cert.hostnameValid) scheme.secondaryContainer else scheme.errorContainer,
                    content = if (cert.hostnameValid) scheme.onSecondaryContainer else scheme.onErrorContainer,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ToolMetricTile("Days left", "${cert.daysRemaining}", Modifier.weight(1f))
                ToolMetricTile("Chain", "${cert.chainLength}", Modifier.weight(1f))
                ToolMetricTile("Port", "${cert.port}", Modifier.weight(1f))
            }

            val df = DateFormat.getDateInstance(DateFormat.MEDIUM)
            ToolGroupedSurface {
                ToolCopyRow("Subject", cert.subjectCn, copyable = true)
                HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp), color = scheme.outlineVariant.copy(alpha = 0.35f))
                ToolCopyRow("Issuer", cert.issuer)
                HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp), color = scheme.outlineVariant.copy(alpha = 0.35f))
                ToolCopyRow("Expires", df.format(Date(cert.validUntilEpochMs)))
                HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp), color = scheme.outlineVariant.copy(alpha = 0.35f))
                ToolCopyRow("Cipher", cert.cipherSuite)
                if (cert.sanList.isNotEmpty()) {
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp), color = scheme.outlineVariant.copy(alpha = 0.35f))
                    ToolCopyRow("SANs", cert.sanList.take(4).joinToString(", "))
                }
            }
        }
    }
}

@Composable
private fun HttpsProbeCard(
    state: ToolsUiState,
    viewModel: ToolsViewModel,
) {
    val scheme = MaterialTheme.colorScheme
    val res = state.probeResult
    val ok = res != null && res.statusCode in 200..399
    val canSave = TlsAndHttpModels.normalizeHttpsUrl(state.probeUrl) != null &&
        state.savedEndpoints.size < TlsAndHttpModels.MAX_SAVED_ENDPOINTS

    ToolHeroCard(
        icon = Icons.Rounded.Language,
        title = stringResource(R.string.tools_section_https_probe),
        statusText = when {
            !state.isOnline -> stringResource(R.string.status_no_internet)
            state.probeBusy -> "Probing HTTPS…"
            res != null -> "HTTP ${res.statusCode} · ${res.totalMs} ms"
            else -> "Status, TTFB & headers"
        },
        statusIcon = when {
            res == null -> null
            ok -> Icons.Rounded.CheckCircle
            else -> Icons.Rounded.ErrorOutline
        },
        heroContainer = when {
            !state.isOnline || (res != null && !ok) -> scheme.errorContainer
            else -> scheme.secondaryContainer
        },
        heroContent = when {
            !state.isOnline || (res != null && !ok) -> scheme.onErrorContainer
            else -> scheme.onSecondaryContainer
        },
        statusTint = if (res != null && !ok) scheme.error else scheme.primary,
    ) {
        ToolTargetField(
            value = state.probeUrl,
            label = stringResource(R.string.tools_url_label),
            onValueChange = viewModel::setProbeUrl,
            onSubmit = viewModel::runProbe,
            enabled = state.isOnline && !state.probeBusy,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalButton(
                onClick = viewModel::runProbe,
                enabled = state.isOnline && !state.probeBusy,
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp),
                shapes = ButtonDefaults.shapes(),
            ) {
                if (state.probeBusy) {
                    LoadingIndicator(modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    if (state.isOnline) stringResource(R.string.tools_run_probe) else stringResource(R.string.status_no_internet),
                )
            }

            FilledTonalIconButton(
                onClick = viewModel::saveCurrentProbeEndpoint,
                enabled = canSave,
                shapes = IconButtonDefaults.shapes(),
                modifier = Modifier.size(50.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.BookmarkAdd,
                    contentDescription = stringResource(R.string.tools_save_endpoint),
                )
            }
        }

        if (!state.probeError.isNullOrBlank()) {
            Text(
                text = state.probeError,
                style = MaterialTheme.typography.labelMedium,
                color = scheme.error,
            )
        }

        if (res != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ToolMetricTile("HTTP", "${res.statusCode}", Modifier.weight(1f))
                ToolMetricTile("TTFB", "${res.ttfbMs} ms", Modifier.weight(1f))
                ToolMetricTile("Total", "${res.totalMs} ms", Modifier.weight(1f))
                ToolMetricTile("Hops", "${res.redirects}", Modifier.weight(1f))
            }

            ToolGroupedSurface {
                ToolCopyRow("Protocol", res.protocol)
                HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp), color = scheme.outlineVariant.copy(alpha = 0.35f))
                ToolCopyRow("Final URL", res.finalUrl, copyable = true)
                res.keyHeaders.forEach { (k, v) ->
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp), color = scheme.outlineVariant.copy(alpha = 0.35f))
                    ToolCopyRow(k, v)
                }
            }
        }
    }
}

@Composable
private fun SavedEndpointsCard(
    state: ToolsUiState,
    viewModel: ToolsViewModel,
) {
    val scheme = MaterialTheme.colorScheme
    ToolHeroCard(
        icon = Icons.Rounded.Bookmarks,
        title = stringResource(R.string.tools_section_endpoints),
        statusText = if (state.savedEndpoints.isEmpty()) "None saved" else "${state.savedEndpoints.size} saved · manual check",
        heroContainer = scheme.tertiaryContainer,
        heroContent = scheme.onTertiaryContainer,
    ) {
        if (state.savedEndpoints.isEmpty()) {
            Text(
                text = stringResource(R.string.tools_no_endpoints),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
        } else {
            ToolGroupedSurface {
                state.savedEndpoints.forEachIndexed { idx, ep ->
                    val status = state.endpointStatuses[ep.id]
                    val healthy = status != null && status.error == null && (status.statusCode ?: 0) in 200..399
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = when {
                                status == null -> scheme.surfaceContainerHigh
                                healthy -> scheme.primaryContainer
                                else -> scheme.errorContainer
                            },
                            modifier = Modifier.size(36.dp),
                        ) {
                            androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = when {
                                        status == null -> Icons.Rounded.VerifiedUser
                                        healthy -> Icons.Rounded.CheckCircle
                                        else -> Icons.Rounded.ErrorOutline
                                    },
                                    contentDescription = null,
                                    tint = when {
                                        status == null -> scheme.onSurfaceVariant
                                        healthy -> scheme.onPrimaryContainer
                                        else -> scheme.onErrorContainer
                                    },
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ep.label,
                                style = MaterialTheme.typography.titleSmall,
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (status != null) {
                                val detail = if (status.error != null) {
                                    status.error
                                } else {
                                    buildString {
                                        append("${status.statusCode ?: "--"}")
                                        status.latencyMs?.let { append(" · ${it}ms") }
                                        status.certDaysLeft?.let { append(" · TLS ${it}d") }
                                    }
                                }
                                Text(
                                    text = detail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (status.error != null) scheme.error else scheme.onSurfaceVariant,
                                )
                            }
                        }
                        IconButton(
                            onClick = { viewModel.removeEndpoint(ep.id) },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = stringResource(R.string.action_clear),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    if (idx < state.savedEndpoints.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            color = scheme.outlineVariant.copy(alpha = 0.35f),
                        )
                    }
                }
            }

            FilledTonalButton(
                onClick = viewModel::checkAllEndpoints,
                enabled = state.isOnline && !state.checkingEndpoints,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shapes = ButtonDefaults.shapes(),
            ) {
                if (state.checkingEndpoints) {
                    LoadingIndicator(modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    if (state.isOnline) stringResource(R.string.tools_check_all) else stringResource(R.string.status_no_internet),
                )
            }
        }
    }
}
