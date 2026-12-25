package com.newnet.android.ui.dns

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.newnet.android.R
import com.newnet.android.core.network.DnsBenchmarkResult
import com.newnet.android.core.network.DnsHijackReport
import com.newnet.android.core.network.DnsLookupResult
import com.newnet.android.core.network.DnsModels
import com.newnet.android.core.network.DnsRecordType
import com.newnet.android.core.network.DnsResolverPreset
import com.newnet.android.core.network.HijackStatus
import com.newnet.android.ui.components.SectionHeader
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun DnsScreen(
    viewModel: DnsViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    var privateDnsStatus by remember { mutableStateOf(readPrivateDnsStatus(context)) }

    // Refresh Private DNS status whenever the user returns from Android Settings.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                privateDnsStatus = readPrivateDnsStatus(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = if (imeVisible) 24.dp else 112.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "benchmark_header") {
            SectionHeader(title = stringResource(R.string.dns_section_benchmark))
        }

        item(key = "benchmark_card") {
            DnsBenchmarkCard(
                privateDnsStatus = privateDnsStatus,
                isOnline = state.isOnline,
                busy = state.benchmarking,
                results = state.benchmarkResults,
                onRun = viewModel::runBenchmark,
                onReset = viewModel::resetBenchmark,
                onOpenPrivateDnsSettings = { openPrivateDnsSettings(context) },
                onApplyPrivateDns = { hostname ->
                    copyToClipboard(context, "Private DNS", hostname)
                    Toast.makeText(
                        context,
                        context.getString(R.string.dns_copied_toast, hostname),
                        Toast.LENGTH_LONG,
                    ).show()
                    openPrivateDnsSettings(context)
                },
            )
        }

        item(key = "lookup_header") {
            SectionHeader(title = stringResource(R.string.dns_section_lookup))
        }

        item(key = "lookup_card") {
            DnsLookupCard(
                state = state,
                onDomainChange = viewModel::setLookupDomain,
                onTypeChange = viewModel::setLookupType,
                onResolverChange = viewModel::setLookupResolver,
                onRun = viewModel::runLookup,
                onCopyValue = { value ->
                    copyToClipboard(context, "DNS Record", value)
                    Toast.makeText(context, context.getString(R.string.dns_record_copied), Toast.LENGTH_SHORT).show()
                },
            )
        }

        item(key = "hijack_header") {
            SectionHeader(title = stringResource(R.string.dns_section_hijack))
        }

        item(key = "hijack_card") {
            DnsHijackCard(
                isOnline = state.isOnline,
                domain = state.hijackDomain,
                busy = state.hijackBusy,
                report = state.hijackReport,
                error = state.hijackError,
                onDomainChange = viewModel::setHijackDomain,
                onRun = viewModel::runHijackCheck,
            )
        }
    }
}

@Composable
private fun DnsBenchmarkCard(
    privateDnsStatus: String,
    isOnline: Boolean,
    busy: Boolean,
    results: List<DnsBenchmarkResult>,
    onRun: () -> Unit,
    onReset: () -> Unit,
    onOpenPrivateDnsSettings: () -> Unit,
    onApplyPrivateDns: (String) -> Unit,
) {
    val fastest = results.firstOrNull { it.latencyMs != null }?.latencyMs
    val slowest = results.lastOrNull { it.latencyMs != null }?.latencyMs?.coerceAtLeast(1L) ?: 1L

    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.dns_private_dns_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = privateDnsStatus,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = onOpenPrivateDnsSettings,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = stringResource(R.string.dns_open_settings),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            if (results.isNotEmpty()) {
                results.forEachIndexed { index, item ->
                    val hostname = item.resolver.privateDnsHostname
                    val isActive = hostname != null && privateDnsStatus.equals(hostname, ignoreCase = true)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = item.resolver.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    if (index == 0 && item.latencyMs != null && item.latencyMs == fastest) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                        ) {
                                            Text(
                                                text = stringResource(R.string.dns_fastest),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = item.latencyMs?.let { "$it ms" } ?: (item.error ?: "--"),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (item.latencyMs != null) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.error
                                    },
                                )
                            }
                            if (item.latencyMs != null) {
                                val ratio = (item.latencyMs.toFloat() / slowest.toFloat()).coerceIn(0.08f, 1f)
                                LinearWavyProgressIndicator(
                                    progress = { ratio },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }

                        if (hostname != null) {
                            if (isActive) {
                                FilledIconButton(
                                    onClick = { onApplyPrivateDns(hostname) },
                                    shapes = IconButtonDefaults.shapes(),
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = stringResource(R.string.dns_active_private),
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            } else {
                                FilledTonalIconButton(
                                    onClick = { onApplyPrivateDns(hostname) },
                                    shapes = IconButtonDefaults.shapes(),
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = stringResource(R.string.dns_use_private),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        } else {
                            Spacer(modifier = Modifier.size(48.dp))
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = onRun,
                    enabled = isOnline && !busy,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shapes = ButtonDefaults.shapes(),
                ) {
                    if (busy) {
                        LoadingIndicator(modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(
                        when {
                            !isOnline -> stringResource(R.string.status_no_internet)
                            busy -> stringResource(R.string.dns_testing)
                            else -> stringResource(R.string.dns_test_resolvers)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                FilledTonalButton(
                    onClick = onReset,
                    enabled = results.isNotEmpty() && !busy,
                    modifier = Modifier.height(48.dp),
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.action_reset), maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun DnsLookupCard(
    state: DnsUiState,
    onDomainChange: (String) -> Unit,
    onTypeChange: (DnsRecordType) -> Unit,
    onResolverChange: (DnsResolverPreset) -> Unit,
    onRun: () -> Unit,
    onCopyValue: (String) -> Unit,
) {
    val bringIntoView = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()

    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoView),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            DomainInputField(
                value = state.lookupDomain,
                onValueChange = onDomainChange,
                onSubmit = onRun,
                onFocused = {
                    scope.launch {
                        delay(180L)
                        bringIntoView.bringIntoView()
                    }
                },
                enabled = state.isOnline && !state.lookupBusy,
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                DnsRecordType.entries.forEach { type ->
                    FilterChip(
                        selected = state.lookupType == type,
                        onClick = { onTypeChange(type) },
                        label = { Text("${type.label} · ${type.shortMeaning}") },
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                DnsModels.JSON_CAPABLE_RESOLVERS.forEach { resolver ->
                    FilterChip(
                        selected = state.lookupResolver.id == resolver.id,
                        onClick = { onResolverChange(resolver) },
                        label = { Text(resolver.name) },
                    )
                }
            }

            FilledTonalButton(
                onClick = onRun,
                enabled = state.isOnline && !state.lookupBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shapes = ButtonDefaults.shapes(),
            ) {
                if (state.lookupBusy) {
                    LoadingIndicator(modifier = Modifier.size(22.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    if (state.isOnline) stringResource(R.string.dns_lookup) else stringResource(R.string.status_no_internet),
                )
            }

            if (!state.lookupError.isNullOrBlank()) {
                Text(
                    text = state.lookupError,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            state.lookupResult?.let { result ->
                DnsLookupResultsBlock(result, onCopyValue)
            }
        }
    }
}

@Composable
private fun DnsLookupResultsBlock(
    result: DnsLookupResult,
    onCopyValue: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "${result.resolverName} · ${result.latencyMs} ms",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (result.dnssecAuthenticated) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "DNSSEC",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        if (result.records.isEmpty()) {
            Text(
                text = stringResource(R.string.dns_no_records),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            result.records.forEach { rec ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onCopyValue(rec.data) },
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = DnsModels.typeDisplayForLabel(rec.typeLabel),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = "TTL ${rec.ttlSec}s",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = rec.data,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = { onCopyValue(rec.data) },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = stringResource(R.string.action_copy),
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DnsHijackCard(
    isOnline: Boolean,
    domain: String,
    busy: Boolean,
    report: DnsHijackReport?,
    error: String?,
    onDomainChange: (String) -> Unit,
    onRun: () -> Unit,
) {
    val bringIntoView = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()

    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoView),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            DomainInputField(
                value = domain,
                onValueChange = onDomainChange,
                onSubmit = onRun,
                onFocused = {
                    scope.launch {
                        delay(180L)
                        bringIntoView.bringIntoView()
                    }
                },
                enabled = isOnline && !busy,
            )

            FilledTonalButton(
                onClick = onRun,
                enabled = isOnline && !busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shapes = ButtonDefaults.shapes(),
            ) {
                if (busy) {
                    LoadingIndicator(modifier = Modifier.size(22.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    if (isOnline) stringResource(R.string.dns_check_hijack) else stringResource(R.string.status_no_internet),
                )
            }

            if (!error.isNullOrBlank()) {
                Text(
                    text = error,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            report?.let { r ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                val (icon, tint) = when (r.status) {
                    HijackStatus.CLEAN -> Icons.Rounded.CheckCircle to MaterialTheme.colorScheme.primary
                    HijackStatus.INTERCEPTED -> Icons.Rounded.Warning to MaterialTheme.colorScheme.error
                    HijackStatus.DIFFERENT_IPS, HijackStatus.UNKNOWN -> Icons.Rounded.Info to MaterialTheme.colorScheme.onSurfaceVariant
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                    Text(
                        text = r.status.label,
                        style = MaterialTheme.typography.titleSmall,
                        color = tint,
                    )
                }
                Text(
                    text = "System: ${r.systemIps.ifEmpty { listOf("--") }.joinToString(", ")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "DoH: ${r.dohIps.ifEmpty { listOf("--") }.joinToString(", ")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun DomainInputField(
    value: String,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onFocused: () -> Unit,
    enabled: Boolean,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val submitAndDismiss = {
        keyboardController?.hide()
        focusManager.clearFocus()
        if (enabled) onSubmit()
    }

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(R.string.dns_domain_label)) },
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .onFocusEvent { if (it.isFocused) onFocused() },
        shape = RoundedCornerShape(16.dp),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Uri,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(
            onDone = { submitAndDismiss() },
            onSearch = { submitAndDismiss() },
            onGo = { submitAndDismiss() },
        ),
        trailingIcon = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (value.isNotEmpty()) {
                    IconButton(onClick = { onValueChange("") }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.action_clear),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                IconButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val pasted = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                        val normalized = DnsModels.normalizeDomain(pasted) ?: pasted.trim()
                        if (normalized.isNotEmpty()) onValueChange(normalized)
                    },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentPaste,
                        contentDescription = stringResource(R.string.action_paste),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        },
    )
}

private fun readPrivateDnsStatus(context: Context): String {
    return runCatching {
        val resolver = context.contentResolver
        when (Settings.Global.getString(resolver, "private_dns_mode")?.lowercase()) {
            "hostname" -> Settings.Global.getString(resolver, "private_dns_specifier")?.takeIf { it.isNotBlank() } ?: "Custom"
            "off" -> "Off"
            "opportunistic", null, "" -> "Automatic"
            else -> "Automatic"
        }
    }.getOrDefault("Unavailable")
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun openPrivateDnsSettings(context: Context) {
    val intents = listOf(
        Intent(Settings.ACTION_WIRELESS_SETTINGS),
        Intent(Settings.ACTION_SETTINGS),
    )
    for (intent in intents) {
        val ok = runCatching {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }.isSuccess
        if (ok) return
    }
}
