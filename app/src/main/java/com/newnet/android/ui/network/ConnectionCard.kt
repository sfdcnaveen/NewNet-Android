package com.newnet.android.ui.network

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.SettingsEthernet
import androidx.compose.material.icons.rounded.SignalWifi4Bar
import androidx.compose.material.icons.rounded.SignalWifiOff
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.newnet.android.R
import com.newnet.android.core.network.ConnectionInfo
import com.newnet.android.core.network.ConnectionInfoFormatter
import com.newnet.android.core.network.ConnectivityEvent
import com.newnet.android.core.network.PortalStatus
import com.newnet.android.core.network.PublicIpHistoryEntry
import com.newnet.android.core.network.SpeedFormatter
import com.newnet.android.ui.theme.LocalReducedMotion

@Composable
fun ConnectionExpressiveCard(
    info: ConnectionInfo,
    portalStatus: PortalStatus,
    portalBusy: Boolean,
    publicIpBusy: Boolean,
    error: String?,
    ipHistory: List<PublicIpHistoryEntry>,
    connectivityEvents: List<ConnectivityEvent>,
    onRefresh: () -> Unit,
    onCheckPortal: () -> Unit,
    onClearIpHistory: () -> Unit,
    onClearEvents: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val reducedMotion = LocalReducedMotion.current
    var showIpHistory by rememberSaveable { mutableStateOf(false) }
    var showEvents by rememberSaveable { mutableStateOf(false) }

    val transportIcon = when {
        !info.isConnected && !info.isCaptivePortal -> Icons.Rounded.SignalWifiOff
        info.transport == "Wi-Fi" -> Icons.Rounded.SignalWifi4Bar
        info.transport == "Cellular" -> Icons.Rounded.CellTower
        info.transport == "Ethernet" -> Icons.Rounded.SettingsEthernet
        info.transport == "VPN" -> Icons.Rounded.VpnKey
        else -> Icons.Rounded.Public
    }
    val heroContainer = when {
        info.isCaptivePortal || portalStatus == PortalStatus.CAPTIVE_PORTAL -> scheme.tertiaryContainer
        info.isConnected -> scheme.primaryContainer
        else -> scheme.errorContainer
    }
    val heroContent = when {
        info.isCaptivePortal || portalStatus == PortalStatus.CAPTIVE_PORTAL -> scheme.onTertiaryContainer
        info.isConnected -> scheme.onPrimaryContainer
        else -> scheme.onErrorContainer
    }
    val statusText = when {
        info.isCaptivePortal || portalStatus == PortalStatus.CAPTIVE_PORTAL -> "Login portal"
        info.isConnected -> "Connected"
        else -> "Offline"
    }
    val statusIcon = when {
        info.isCaptivePortal || portalStatus == PortalStatus.CAPTIVE_PORTAL -> Icons.Rounded.Warning
        info.isConnected -> Icons.Rounded.CheckCircle
        else -> Icons.Rounded.ErrorOutline
    }

    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = scheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Hero connection banner
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = scheme.surfaceContainer,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = heroContainer,
                        modifier = Modifier.size(52.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = transportIcon,
                                contentDescription = info.transport,
                                tint = heroContent,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = info.transport,
                            style = MaterialTheme.typography.titleLarge,
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = statusIcon,
                                contentDescription = null,
                                tint = heroContent.takeIf { !info.isConnected || info.isCaptivePortal } ?: scheme.primary,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.labelMedium,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }

                    FilledTonalIconButton(
                        onClick = onRefresh,
                        enabled = !publicIpBusy,
                        shapes = IconButtonDefaults.shapes(),
                        modifier = Modifier.size(48.dp),
                    ) {
                        if (publicIpBusy) {
                            LoadingIndicator(modifier = Modifier.size(22.dp))
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.action_refresh),
                            )
                        }
                    }
                }
            }

            // Expressive capability pill badges
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ConnectionInfoFormatter.formatWifiStandard(info.wifiStandard)?.let { std ->
                    StatusPill(label = std, icon = Icons.Rounded.SignalWifi4Bar, container = scheme.primaryContainer, content = scheme.onPrimaryContainer)
                }
                ConnectionInfoFormatter.formatFrequencyBand(info.frequencyMhz)?.let { band ->
                    StatusPill(label = band, icon = Icons.Rounded.Router, container = scheme.secondaryContainer, content = scheme.onSecondaryContainer)
                }
                if (info.isConnected || info.isCaptivePortal) {
                    StatusPill(
                        label = if (info.isMetered) "Metered" else "Unmetered",
                        icon = Icons.Rounded.Speed,
                        container = scheme.surfaceContainerHigh,
                        content = scheme.onSurface,
                    )
                }
                if (info.isVpnActive) {
                    StatusPill(
                        label = "VPN",
                        icon = Icons.Rounded.Lock,
                        container = scheme.tertiaryContainer,
                        content = scheme.onTertiaryContainer,
                    )
                }
                if (portalStatus == PortalStatus.REAL_INTERNET) {
                    StatusPill(
                        label = portalStatus.label,
                        icon = Icons.Rounded.VerifiedUser,
                        container = scheme.primaryContainer,
                        content = scheme.onPrimaryContainer,
                    )
                }
            }

            // Highlighted metric tiles (Wi-Fi link/signal/band or estimated capacity)
            val isWifiMetrics = info.signalDbm != null || info.linkSpeedMbps != null
            val hasCapacity = info.downstreamBandwidthKbps != null || info.upstreamBandwidthKbps != null
            if (isWifiMetrics || hasCapacity) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (isWifiMetrics) {
                        info.linkSpeedMbps?.let { speed ->
                            ConnectionTile(
                                label = "Link",
                                value = "$speed Mbps",
                                modifier = Modifier.weight(1f),
                            )
                        }
                        info.signalDbm?.let { rssi ->
                            val quality = ConnectionInfoFormatter.formatSignalQuality(rssi)
                            ConnectionTile(
                                label = quality ?: "Signal",
                                value = "$rssi dBm",
                                modifier = Modifier.weight(1f),
                            )
                        }
                    } else if (hasCapacity) {
                        ConnectionInfoFormatter.formatBandwidthKbps(info.downstreamBandwidthKbps)?.let { down ->
                            ConnectionTile(
                                label = "Est. Down",
                                value = down,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        ConnectionInfoFormatter.formatBandwidthKbps(info.upstreamBandwidthKbps)?.let { up ->
                            ConnectionTile(
                                label = "Est. Up",
                                value = up,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            // Tap-to-copy detail rows
            val copyValue: (String, String) -> Unit = { label, value ->
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText(label, value))
                Toast.makeText(context, context.getString(R.string.dns_record_copied), Toast.LENGTH_SHORT).show()
            }

            val detailRows = buildList {
                info.publicIp?.let { ip ->
                    val edge = listOfNotNull(info.edgePop, info.countryCode).joinToString(" · ")
                    add(Triple(context.getString(R.string.conn_public_ip), if (edge.isNotEmpty()) "$ip ($edge)" else ip, ip))
                }
                info.localIpv4?.let { ip ->
                    val cidr = info.ipv4PrefixLength?.let { "/$it" }.orEmpty()
                    add(Triple(context.getString(R.string.conn_local_ipv4), "$ip$cidr", ip))
                }
                ConnectionInfoFormatter.computeSubnetMask(info.ipv4PrefixLength)?.let { mask ->
                    add(Triple(context.getString(R.string.conn_subnet_mask), mask, mask))
                }
                info.gateway?.let { gw ->
                    add(Triple(context.getString(R.string.conn_gateway), gw, gw))
                }
                info.localIpv6?.let { ip6 ->
                    add(Triple(context.getString(R.string.conn_local_ipv6), ip6, ip6))
                }
                info.ipv6LinkLocal?.let { ll ->
                    add(Triple(context.getString(R.string.conn_ipv6_link_local), ll, ll))
                }
                if (info.dnsServers.isNotEmpty()) {
                    val joined = info.dnsServers.joinToString(", ")
                    add(Triple(context.getString(R.string.conn_dns), joined, joined))
                }
            }

            if (detailRows.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = scheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        detailRows.forEachIndexed { idx, (label, display, copyText) ->
                            CopyableDetailRow(
                                label = label,
                                value = display,
                                onCopy = { copyValue(label, copyText) },
                            )
                            if (idx < detailRows.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    color = scheme.outlineVariant.copy(alpha = 0.4f),
                                )
                            }
                        }
                    }
                }
            }

            // On-demand captive portal check button
            FilledTonalButton(
                onClick = onCheckPortal,
                enabled = !portalBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shapes = ButtonDefaults.shapes(),
            ) {
                if (portalBusy) {
                    LoadingIndicator(modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.conn_checking_portal))
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Language,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        when (portalStatus) {
                            PortalStatus.UNKNOWN -> stringResource(R.string.conn_check_portal)
                            else -> portalStatus.label
                        },
                    )
                }
            }

            if (!error.isNullOrBlank()) {
                Text(
                    text = error,
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.error,
                )
            }

            // Integrated IP History (inside Connection card)
            if (ipHistory.isNotEmpty()) {
                InlineHistorySection(
                    icon = Icons.Rounded.History,
                    title = stringResource(R.string.network_section_ip_history),
                    count = ipHistory.size,
                    expanded = showIpHistory,
                    reducedMotion = reducedMotion,
                    onToggle = { showIpHistory = !showIpHistory },
                    onClear = onClearIpHistory,
                ) {
                    ipHistory.take(10).forEachIndexed { idx, entry ->
                        val edge = listOfNotNull(entry.edgePop, entry.countryCode, entry.transport.takeIf { it.isNotBlank() })
                            .joinToString(" · ")
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { copyValue("Public IP", entry.ip) }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.ip,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = scheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (edge.isNotEmpty()) {
                                    Text(
                                        text = edge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = scheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Text(
                                text = SpeedFormatter.formatRelativeTime(entry.timestampEpochMs, System.currentTimeMillis()),
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        if (idx < ipHistory.take(10).lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                color = scheme.outlineVariant.copy(alpha = 0.35f),
                            )
                        }
                    }
                }
            }

            // Integrated Connectivity Events (inside Connection card)
            if (connectivityEvents.isNotEmpty()) {
                InlineHistorySection(
                    icon = Icons.Rounded.Timeline,
                    title = stringResource(R.string.network_section_events),
                    count = connectivityEvents.size,
                    expanded = showEvents,
                    reducedMotion = reducedMotion,
                    onToggle = { showEvents = !showEvents },
                    onClear = onClearEvents,
                ) {
                    connectivityEvents.take(10).forEachIndexed { idx, event ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = when {
                                    event.isVpnActive -> Icons.Rounded.Lock
                                    event.isOnline -> Icons.Rounded.CheckCircle
                                    else -> Icons.Rounded.ErrorOutline
                                },
                                contentDescription = null,
                                tint = if (event.isOnline) scheme.primary else scheme.error,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = event.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurface,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = SpeedFormatter.formatRelativeTime(event.timestampEpochMs, System.currentTimeMillis()),
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        if (idx < connectivityEvents.take(10).lastIndex) {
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

@Composable
internal fun InlineHistorySection(
    icon: ImageVector,
    title: String,
    count: Int,
    expanded: Boolean,
    reducedMotion: Boolean,
    onToggle: () -> Unit,
    onClear: () -> Unit,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = scheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(onClick = onToggle)
                    .padding(start = 14.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.onSurface,
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = scheme.primaryContainer,
                ) {
                    Text(
                        text = "$count",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                if (expanded) {
                    IconButton(
                        onClick = onClear,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = stringResource(R.string.action_clear_history),
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(end = 10.dp)
                        .size(20.dp),
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = if (reducedMotion) EnterTransition.None else expandVertically() + fadeIn(),
                exit = if (reducedMotion) ExitTransition.None else shrinkVertically() + fadeOut(),
            ) {
                Column {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        color = scheme.outlineVariant.copy(alpha = 0.4f),
                    )
                    content()
                }
            }
        }
    }
}

@Composable
private fun StatusPill(
    label: String,
    icon: ImageVector,
    container: Color,
    content: Color,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = container,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = content,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ConnectionTile(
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
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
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
private fun CopyableDetailRow(
    label: String,
    value: String,
    onCopy: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onCopy)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.Rounded.ContentCopy,
            contentDescription = stringResource(R.string.action_copy),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
    }
}
