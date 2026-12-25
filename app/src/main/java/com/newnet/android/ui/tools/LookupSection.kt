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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.newnet.android.R

@Composable
internal fun LookupSection(
    state: ToolsUiState,
    viewModel: ToolsViewModel,
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        RdapCard(state, viewModel)
        SubnetCalculatorCard(state, viewModel)
    }
}

@Composable
private fun RdapCard(
    state: ToolsUiState,
    viewModel: ToolsViewModel,
) {
    val scheme = MaterialTheme.colorScheme
    val res = state.rdapResult

    ToolHeroCard(
        icon = Icons.Rounded.Public,
        title = stringResource(R.string.tools_section_rdap),
        statusText = when {
            !state.isOnline -> stringResource(R.string.status_no_internet)
            state.rdapBusy -> "Querying RDAP…"
            res != null -> if (res.isIp) "IP record" else "Domain record"
            else -> "HTTPS registration lookup"
        },
        statusIcon = if (res != null) Icons.Rounded.CheckCircle else null,
        heroContainer = if (!state.isOnline) scheme.errorContainer else scheme.primaryContainer,
        heroContent = if (!state.isOnline) scheme.onErrorContainer else scheme.onPrimaryContainer,
    ) {
        ToolTargetField(
            value = state.rdapQuery,
            label = stringResource(R.string.tools_rdap_label),
            onValueChange = viewModel::setRdapQuery,
            onSubmit = viewModel::runRdapLookup,
            enabled = state.isOnline && !state.rdapBusy,
        )

        Button(
            onClick = viewModel::runRdapLookup,
            enabled = state.isOnline && !state.rdapBusy,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            shapes = ButtonDefaults.shapes(),
        ) {
            if (state.rdapBusy) {
                LoadingIndicator(modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                if (state.isOnline) stringResource(R.string.tools_run_rdap) else stringResource(R.string.status_no_internet),
            )
        }

        if (!state.rdapError.isNullOrBlank()) {
            Text(
                text = state.rdapError,
                style = MaterialTheme.typography.labelMedium,
                color = scheme.error,
            )
        }

        if (res != null) {
            val rows = buildList {
                res.name?.let { add(Triple("Name", it, true)) }
                res.handle?.let { add(Triple("Handle", it, false)) }
                res.registrarOrOrg?.let { add(Triple(if (res.isIp) "Org" else "Registrar", it, false)) }
                res.country?.let { add(Triple("Country", it, false)) }
                res.range?.let { add(Triple("Range", it, true)) }
                res.createdDate?.let { add(Triple("Created", it, false)) }
                res.expiryDate?.let { add(Triple("Expires", it, false)) }
                res.updatedDate?.let { add(Triple("Updated", it, false)) }
                if (res.status.isNotEmpty()) add(Triple("Status", res.status.take(3).joinToString(", "), false))
                if (res.nameservers.isNotEmpty()) add(Triple("NS", res.nameservers.take(4).joinToString(", "), false))
            }
            if (rows.isNotEmpty()) {
                ToolGroupedSurface {
                    rows.forEachIndexed { idx, (k, v, copy) ->
                        ToolCopyRow(k, v, copyable = copy)
                        if (idx < rows.lastIndex) {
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
private fun SubnetCalculatorCard(
    state: ToolsUiState,
    viewModel: ToolsViewModel,
) {
    val scheme = MaterialTheme.colorScheme
    val info = state.subnetResult

    ToolHeroCard(
        icon = Icons.Rounded.Calculate,
        title = stringResource(R.string.tools_section_subnet),
        statusText = if (info != null) info.inputCidr else "Invalid CIDR",
        statusIcon = if (info != null) Icons.Rounded.VerifiedUser else null,
        heroContainer = scheme.secondaryContainer,
        heroContent = scheme.onSecondaryContainer,
    ) {
        ToolTargetField(
            value = state.subnetInput,
            label = stringResource(R.string.tools_subnet_label),
            onValueChange = viewModel::setSubnetInput,
            onSubmit = {},
            enabled = true,
            keyboardType = KeyboardType.Ascii,
        )

        if (info == null) {
            Text(
                text = stringResource(R.string.tools_subnet_invalid),
                style = MaterialTheme.typography.labelMedium,
                color = scheme.error,
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ToolStatusPill(
                    label = "Offline",
                    icon = Icons.Rounded.CheckCircle,
                    container = scheme.primaryContainer,
                    content = scheme.onPrimaryContainer,
                )
                ToolStatusPill(
                    label = info.ipClass,
                    icon = Icons.Rounded.Lan,
                    container = scheme.secondaryContainer,
                    content = scheme.onSecondaryContainer,
                )
                ToolStatusPill(
                    label = info.scope,
                    icon = Icons.Rounded.Public,
                    container = scheme.surfaceContainerHigh,
                    content = scheme.onSurface,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ToolMetricTile("Prefix", "/${info.prefixLength}", Modifier.weight(1f))
                ToolMetricTile("Usable", "${info.usableHosts}", Modifier.weight(1f))
                ToolMetricTile("Total", "${info.totalAddresses}", Modifier.weight(1f))
            }

            ToolGroupedSurface {
                ToolCopyRow("Network", info.networkAddress, copyable = true)
                HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp), color = scheme.outlineVariant.copy(alpha = 0.35f))
                ToolCopyRow("Broadcast", info.broadcastAddress, copyable = true)
                HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp), color = scheme.outlineVariant.copy(alpha = 0.35f))
                ToolCopyRow("Mask", info.subnetMask, copyable = true)
                HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp), color = scheme.outlineVariant.copy(alpha = 0.35f))
                ToolCopyRow("Wildcard", info.wildcardMask)
                HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp), color = scheme.outlineVariant.copy(alpha = 0.35f))
                ToolCopyRow("Range", "${info.firstUsableHost} – ${info.lastUsableHost}", copyable = true)
            }
        }
    }
}
