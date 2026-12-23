package com.newnet.android.ui.downloads

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.GifBox
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.newnet.android.core.download.AudioQualityPreset
import com.newnet.android.core.download.DownloadFormat
import com.newnet.android.core.download.DownloadStatusFormatter
import com.newnet.android.core.download.MediaInfoParser
import com.newnet.android.core.download.MediaInfoSummary
import com.newnet.android.core.download.SealDownloadOptions
import com.newnet.android.core.download.SubtitleFormat
import com.newnet.android.core.download.TrimRange
import com.newnet.android.core.download.UrlValidator
import com.newnet.android.core.download.VideoCodecPreset
import com.newnet.android.core.download.VideoResolution
import com.newnet.android.data.local.CommandTemplateEntity
import com.newnet.android.data.local.DownloadEntity
import com.newnet.android.ui.components.SectionHeader

private enum class QueueFilter(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    SAVED("Saved"),
}

@Composable
fun DownloadsScreen(
    viewModel: DownloadsViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val form = state.form
    var queueFilter by remember { mutableStateOf(QueueFilter.ALL) }

    val activeCount = remember(state.items) {
        state.items.count { it.status == "RUNNING" || it.status == "QUEUED" }
    }
    val savedCount = remember(state.items) {
        state.items.count { it.status == "COMPLETED" }
    }
    val filteredItems = remember(state.items, queueFilter) {
        when (queueFilter) {
            QueueFilter.ALL -> state.items
            QueueFilter.ACTIVE -> state.items.filter { it.status == "RUNNING" || it.status == "QUEUED" }
            QueueFilter.SAVED -> state.items.filter { it.status == "COMPLETED" }
        }
    }

    val hasCustomOptions = remember(form.options) {
        form.options.downloadSubtitles ||
            form.options.sponsorBlockEnabled ||
            form.options.downloadPlaylist ||
            form.options.splitByChapters ||
            form.options.mergeToMkv ||
            form.options.useDownloadArchive ||
            form.options.forceIpv4 ||
            form.options.rateLimitKbps != null ||
            form.options.formatIdOverride.isNotBlank() ||
            form.options.customArgs.isNotBlank()
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "composer") {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
                elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedTextField(
                        value = form.urlInput,
                        onValueChange = viewModel::setUrl,
                        label = { Text("HTTPS URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        isError = form.errorMessage != null,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Link,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        trailingIcon = {
                            if (form.urlInput.isNotEmpty()) {
                                IconButton(onClick = { viewModel.setUrl("") }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear URL")
                                }
                            } else {
                                IconButton(
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        val primary = cm?.primaryClip
                                        val raw = if (primary != null && primary.itemCount > 0) {
                                            primary.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                        } else {
                                            ""
                                        }
                                        val extracted = UrlValidator.extractFirstHttpsUrl(raw) ?: raw.trim()
                                        if (extracted.isNotBlank()) {
                                            viewModel.setUrl(extracted)
                                        }
                                    },
                                ) {
                                    Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste URL")
                                }
                            }
                        },
                    )

                    if (form.errorMessage != null) {
                        Text(
                            text = form.errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    } else if (form.infoMessage != null) {
                        Text(
                            text = form.infoMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }

                    // Seal-style horizontal format selector
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DownloadFormat.entries.forEach { format ->
                            FilterChip(
                                selected = form.selectedFormat == format,
                                onClick = { viewModel.setFormat(format) },
                                label = { Text(format.label) },
                            )
                        }
                    }

                    // Compact trim preset strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TrimPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = form.trimPreset == preset,
                                onClick = { viewModel.setTrimPreset(preset) },
                                label = { Text(preset.label) },
                            )
                        }
                    }

                    AnimatedVisibility(visible = form.trimPreset == TrimPreset.CUSTOM) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            OutlinedTextField(
                                value = form.customStart,
                                onValueChange = viewModel::setCustomStart,
                                label = { Text("Start") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(16.dp),
                            )
                            OutlinedTextField(
                                value = form.customEnd,
                                onValueChange = viewModel::setCustomEnd,
                                label = { Text("End") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(16.dp),
                            )
                        }
                    }

                    // Concise tappable summary pills of active Seal options
                    val badges = buildList {
                        if (form.selectedFormat == DownloadFormat.VIDEO) {
                            add(form.options.resolution.label)
                            if (form.options.mergeToMkv) add("MKV")
                        } else if (form.selectedFormat in setOf(
                                DownloadFormat.AUDIO_MP3,
                                DownloadFormat.AUDIO_M4A,
                                DownloadFormat.AUDIO_OPUS,
                            )
                        ) {
                            add(form.options.audioQuality.label)
                        }
                        if (form.options.downloadSubtitles) add("Subs")
                        if (form.options.sponsorBlockEnabled) add("SponsorBlock")
                        if (form.options.downloadPlaylist) add("Playlist")
                        if (form.options.splitByChapters) add("Chapters")
                        if (form.options.formatIdOverride.isNotBlank()) add("fmt:${form.options.formatIdOverride}")
                        if (form.options.customArgs.isNotBlank()) add("Custom")
                    }
                    if (badges.isNotEmpty()) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { viewModel.setOptionsSheetVisible(true) },
                        ) {
                            Text(
                                text = badges.joinToString(" · "),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }

                    // Material 3 Expressive connected button group: Info | Options | Download (icon-only)
                    val scheme = MaterialTheme.colorScheme
                    val tonalGroupColors = ToggleButtonDefaults.toggleButtonColors(
                        containerColor = scheme.surfaceContainerHighest,
                        contentColor = scheme.onSurface,
                        checkedContainerColor = scheme.secondaryContainer,
                        checkedContentColor = scheme.onSecondaryContainer,
                    )
                    val primaryDownloadColors = ToggleButtonDefaults.toggleButtonColors(
                        containerColor = scheme.primary,
                        contentColor = scheme.onPrimary,
                        checkedContainerColor = scheme.primary,
                        checkedContentColor = scheme.onPrimary,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ToggleButton(
                            checked = form.isFetchingInfo,
                            onCheckedChange = { viewModel.fetchMediaInfo() },
                            enabled = form.urlInput.isNotBlank() && !form.isFetchingInfo,
                            shapes = ButtonGroupDefaults.connectedLeadingButtonShapes(),
                            colors = tonalGroupColors,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                        ) {
                            if (form.isFetchingInfo) {
                                LoadingIndicator(modifier = Modifier.size(20.dp))
                            } else {
                                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Info", maxLines = 1)
                        }

                        ToggleButton(
                            checked = form.showOptionsSheet || hasCustomOptions,
                            onCheckedChange = { viewModel.setOptionsSheetVisible(true) },
                            shapes = ButtonGroupDefaults.connectedMiddleButtonShapes(),
                            colors = tonalGroupColors,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                        ) {
                            BadgedBox(
                                badge = {
                                    if (hasCustomOptions) {
                                        Badge(containerColor = scheme.primary)
                                    }
                                },
                            ) {
                                Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Options", maxLines = 1)
                        }

                        ToggleButton(
                            checked = true,
                            onCheckedChange = { viewModel.startDownload() },
                            enabled = form.urlInput.isNotBlank(),
                            shapes = ButtonGroupDefaults.connectedTrailingButtonShapes(),
                            colors = primaryDownloadColors,
                            modifier = Modifier
                                .width(68.dp)
                                .height(48.dp)
                                .semantics { contentDescription = "Download" },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
            }
        }

        if (form.fetchedInfo != null) {
            item(key = "fetched_preview") {
                MediaPreviewCard(
                    summary = form.fetchedInfo,
                    selectedFormat = form.selectedFormat,
                    selectedFormatId = form.options.formatIdOverride,
                    onSelectFormatId = viewModel::selectFormatId,
                )
            }
        }

        if (state.items.isNotEmpty()) {
            item(key = "history_header") {
                val hasFinished = state.items.any { it.status in setOf("COMPLETED", "FAILED", "CANCELLED") }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader(
                        title = "History",
                        trailing = if (hasFinished) {
                            {
                                IconButton(
                                    onClick = viewModel::clearFinished,
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteSweep,
                                        contentDescription = "Clear finished downloads",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        } else {
                            null
                        },
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        QueueFilter.entries.forEach { filter ->
                            val count = when (filter) {
                                QueueFilter.ALL -> state.items.size
                                QueueFilter.ACTIVE -> activeCount
                                QueueFilter.SAVED -> savedCount
                            }
                            FilterChip(
                                selected = queueFilter == filter,
                                onClick = { queueFilter = filter },
                                label = { Text("${filter.label} · $count") },
                            )
                        }
                    }
                }
            }

            if (filteredItems.isEmpty()) {
                item(key = "empty_filtered") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = when (queueFilter) {
                                QueueFilter.ACTIVE -> "No active downloads"
                                QueueFilter.SAVED -> "No saved downloads"
                                QueueFilter.ALL -> "No downloads yet"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(filteredItems, key = { it.id }) { item ->
                    DownloadItemCard(
                        item = item,
                        onOpen = {
                            if (item.status == "COMPLETED" && !item.outputUri.isNullOrBlank()) {
                                val uri = Uri.parse(item.outputUri)
                                val mime = context.contentResolver.getType(uri) ?: mediaMimeType(item.format)
                                openWithDefaultOrChooser(context, uri, mime)
                            }
                        },
                        onCancel = { viewModel.cancel(item.id) },
                        onRetry = { viewModel.retry(item.id) },
                        onDelete = { viewModel.delete(item.id) },
                        onShare = { uri ->
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = mediaMimeType(item.format)
                                putExtra(Intent.EXTRA_STREAM, Uri.parse(uri))
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(send, "Share"))
                        },
                        onSetRingtone = { uri ->
                            if (!Settings.System.canWrite(context)) {
                                val intent = Intent(
                                    Settings.ACTION_MANAGE_WRITE_SETTINGS,
                                    Uri.parse("package:${context.packageName}"),
                                )
                                context.startActivity(intent)
                            } else {
                                viewModel.setAsRingtone(uri)
                            }
                        },
                    )
                }
            }
        } else {
            item(key = "empty_history") {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp, horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.size(56.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DownloadForOffline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(14.dp),
                            )
                        }
                        Text(
                            text = "No downloads yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }

    if (form.showOptionsSheet) {
        DownloadOptionsSheet(
            options = form.options,
            templates = state.templates,
            onDismiss = { viewModel.setOptionsSheetVisible(false) },
            onResolution = viewModel::setResolution,
            onCodec = viewModel::setCodecPreset,
            onAudioQuality = viewModel::setAudioQuality,
            onSubtitleFormat = viewModel::setSubtitleFormat,
            onUpdateOptions = viewModel::updateOptions,
            onToggleSponsorCategory = viewModel::toggleSponsorBlockCategory,
            onApplyTemplate = viewModel::applyTemplate,
            onAddTemplate = { viewModel.setTemplateDialogVisible(true) },
            onDeleteTemplate = viewModel::deleteTemplate,
        )
    }

    if (form.showTemplateDialog) {
        SaveTemplateDialog(
            initialArgs = form.options.customArgs,
            onDismiss = { viewModel.setTemplateDialogVisible(false) },
            onSave = viewModel::saveTemplate,
        )
    }

    if (form.showInstallYtDlpDialog) {
        InstallYtDlpDialog(
            installing = form.isInstallingYtDlp,
            progress = form.installYtDlpProgress,
            errorMessage = form.installYtDlpError,
            onInstall = viewModel::installYtDlpAndContinue,
            onDismiss = viewModel::dismissInstallYtDlpDialog,
        )
    }
}

@Composable
private fun InstallYtDlpDialog(
    installing: Boolean,
    progress: Float,
    errorMessage: String?,
    onInstall: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!installing) onDismiss() },
        shape = RoundedCornerShape(28.dp),
        icon = {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(12.dp),
                )
            }
        },
        title = { Text("Install yt-dlp", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Download yt-dlp (~3 MB) to enable media downloads.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (installing) {
                    LinearWavyProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = "Installing ${(progress * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onInstall, enabled = !installing) {
                Text(if (installing) "Installing…" else "Install")
            }
        },
        dismissButton = {
            if (!installing) {
                TextButton(onClick = onDismiss) { Text("Not now") }
            }
        },
    )
}

@Composable
private fun MediaPreviewCard(
    summary: MediaInfoSummary,
    selectedFormat: DownloadFormat,
    selectedFormatId: String,
    onSelectFormatId: (String) -> Unit,
) {
    val formats = remember(summary, selectedFormat) {
        when (selectedFormat) {
            DownloadFormat.VIDEO -> MediaInfoParser.pickVideoFormats(summary)
            DownloadFormat.AUDIO_MP3,
            DownloadFormat.AUDIO_M4A,
            DownloadFormat.AUDIO_OPUS,
            -> MediaInfoParser.pickAudioFormats(summary)
            else -> emptyList()
        }
    }

    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center,
            ) {
                if (!summary.thumbnail.isNullOrBlank()) {
                    AsyncImage(
                        model = summary.thumbnail,
                        contentDescription = summary.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else if (summary.isPlaylist) {
                    Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, contentDescription = null, modifier = Modifier.size(40.dp))
                } else {
                    Icon(Icons.Rounded.VideoFile, contentDescription = null, modifier = Modifier.size(40.dp))
                }

                val badgeText = when {
                    summary.isPlaylist && summary.itemCount > 0 -> "${summary.itemCount} items"
                    summary.duration != null && summary.duration > 0 -> TrimRange.formatTimestamp(summary.duration.toInt())
                    else -> null
                }
                if (badgeText != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.Black.copy(alpha = 0.72f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp),
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = summary.title.ifBlank { "Untitled" },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (summary.displayAuthor.isNotBlank()) {
                    Text(
                        text = summary.displayAuthor,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (formats.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        formats.forEach { fmt ->
                            val label = buildString {
                                if (fmt.height != null && fmt.height > 0) append("${fmt.height.toInt()}p")
                                else if (fmt.abr != null && fmt.abr > 0) append("${fmt.abr.toInt()}k")
                                else append(fmt.formatId)
                                if (!fmt.ext.isNullOrBlank()) append(" ${fmt.ext}")
                                val sz = MediaInfoParser.formatSize(fmt.sizeBytes)
                                if (sz.isNotEmpty()) append(" · $sz")
                            }
                            FilterChip(
                                selected = selectedFormatId == fmt.formatId,
                                onClick = { onSelectFormatId(fmt.formatId) },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadOptionsSheet(
    options: SealDownloadOptions,
    templates: List<CommandTemplateEntity>,
    onDismiss: () -> Unit,
    onResolution: (VideoResolution) -> Unit,
    onCodec: (VideoCodecPreset) -> Unit,
    onAudioQuality: (AudioQualityPreset) -> Unit,
    onSubtitleFormat: (SubtitleFormat) -> Unit,
    onUpdateOptions: ((SealDownloadOptions) -> SealDownloadOptions) -> Unit,
    onToggleSponsorCategory: (String) -> Unit,
    onApplyTemplate: (String) -> Unit,
    onAddTemplate: () -> Unit,
    onDeleteTemplate: (Long) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Download Options", style = MaterialTheme.typography.headlineSmall)

            SectionHeader(title = "Video")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VideoResolution.entries.forEach { res ->
                    FilterChip(
                        selected = options.resolution == res,
                        onClick = { onResolution(res) },
                        label = { Text(res.label) },
                    )
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VideoCodecPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = options.videoCodecPreset == preset,
                        onClick = { onCodec(preset) },
                        label = { Text(preset.label) },
                    )
                }
                FilterChip(
                    selected = options.mergeToMkv,
                    onClick = { onUpdateOptions { it.copy(mergeToMkv = !it.mergeToMkv) } },
                    label = { Text("MKV") },
                )
            }

            SectionHeader(title = "Audio Quality")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AudioQualityPreset.entries.forEach { q ->
                    FilterChip(
                        selected = options.audioQuality == q,
                        onClick = { onAudioQuality(q) },
                        label = { Text(q.label) },
                    )
                }
            }

            HorizontalDivider()
            SectionHeader(title = "Embedding")
            OptionSwitchRow("Embed Metadata", options.embedMetadata) { v -> onUpdateOptions { it.copy(embedMetadata = v) } }
            OptionSwitchRow("Embed Thumbnail", options.embedThumbnail) { v -> onUpdateOptions { it.copy(embedThumbnail = v) } }
            OptionSwitchRow("Embed Chapters", options.embedChapters) { v -> onUpdateOptions { it.copy(embedChapters = v) } }
            OptionSwitchRow("Split by Chapters", options.splitByChapters) { v -> onUpdateOptions { it.copy(splitByChapters = v) } }
            OptionSwitchRow("Save Thumbnail File", options.saveThumbnailFile) { v -> onUpdateOptions { it.copy(saveThumbnailFile = v) } }

            HorizontalDivider()
            SectionHeader(title = "Subtitles")
            OptionSwitchRow("Download Subtitles", options.downloadSubtitles) { v -> onUpdateOptions { it.copy(downloadSubtitles = v) } }
            if (options.downloadSubtitles) {
                OptionSwitchRow("Embed in Video", options.embedSubtitles) { v -> onUpdateOptions { it.copy(embedSubtitles = v) } }
                OptionSwitchRow("Auto Subtitles", options.includeAutoSubtitles) { v -> onUpdateOptions { it.copy(includeAutoSubtitles = v) } }
                OutlinedTextField(
                    value = options.subtitleLanguage,
                    onValueChange = { lang -> onUpdateOptions { it.copy(subtitleLanguage = lang) } },
                    label = { Text("Languages (e.g. en,hi)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SubtitleFormat.entries.forEach { sf ->
                        FilterChip(
                            selected = options.subtitleFormat == sf,
                            onClick = { onSubtitleFormat(sf) },
                            label = { Text(sf.label) },
                        )
                    }
                }
            }

            HorizontalDivider()
            SectionHeader(title = "SponsorBlock")
            OptionSwitchRow("Remove Segments", options.sponsorBlockEnabled) { v -> onUpdateOptions { it.copy(sponsorBlockEnabled = v) } }
            if (options.sponsorBlockEnabled) {
                val activeSet = options.sponsorBlockCategories.split(",").map { it.trim() }.toSet()
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SealDownloadOptions.SPONSORBLOCK_ALL_CATEGORIES.forEach { (key, label) ->
                        FilterChip(
                            selected = key in activeSet,
                            onClick = { onToggleSponsorCategory(key) },
                            label = { Text(label) },
                        )
                    }
                }
            }

            HorizontalDivider()
            SectionHeader(title = "Advanced")
            OptionSwitchRow("Download Playlist", options.downloadPlaylist) { v -> onUpdateOptions { it.copy(downloadPlaylist = v) } }
            OptionSwitchRow("Download Archive", options.useDownloadArchive) { v -> onUpdateOptions { it.copy(useDownloadArchive = v) } }
            OptionSwitchRow("Restrict Filenames", options.restrictFilenames) { v -> onUpdateOptions { it.copy(restrictFilenames = v) } }
            OptionSwitchRow("Force IPv4", options.forceIpv4) { v -> onUpdateOptions { it.copy(forceIpv4 = v) } }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Concurrent Fragments", style = MaterialTheme.typography.bodyLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1, 4, 8).forEach { count ->
                        FilterChip(
                            selected = options.concurrentFragments == count,
                            onClick = { onUpdateOptions { it.copy(concurrentFragments = count) } },
                            label = { Text("${count}x") },
                        )
                    }
                }
            }
            OutlinedTextField(
                value = options.rateLimitKbps?.toString().orEmpty(),
                onValueChange = { raw ->
                    onUpdateOptions { it.copy(rateLimitKbps = raw.filter { ch -> ch.isDigit() }.toIntOrNull()) }
                },
                label = { Text("Rate Limit (KB/s)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
            )

            HorizontalDivider()
            SectionHeader(
                title = "Command Templates",
                trailing = {
                    IconButton(onClick = onAddTemplate) {
                        Icon(Icons.Rounded.Add, contentDescription = "Save template")
                    }
                },
            )
            OutlinedTextField(
                value = options.customArgs,
                onValueChange = { raw -> onUpdateOptions { it.copy(customArgs = raw) } },
                label = { Text("Custom yt-dlp args") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
            )
            templates.forEach { tpl ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tpl.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = tpl.args,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        TextButton(onClick = { onApplyTemplate(tpl.args) }) { Text("Use") }
                        IconButton(onClick = { onDeleteTemplate(tpl.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete template")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OptionSwitchRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SaveTemplateDialog(
    initialArgs: String,
    onDismiss: () -> Unit,
    onSave: (name: String, args: String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var args by remember { mutableStateOf(initialArgs) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = { Text("Save Template") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                OutlinedTextField(value = args, onValueChange = { args = it }, label = { Text("yt-dlp arguments") }, maxLines = 3)
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name, args) }, enabled = name.isNotBlank() && args.isNotBlank()) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun DownloadItemCard(
    item: DownloadEntity,
    onOpen: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit,
    onShare: (String) -> Unit,
    onSetRingtone: (String) -> Unit,
) {
    val format = runCatching { DownloadFormat.valueOf(item.format) }.getOrDefault(DownloadFormat.VIDEO)
    val icon = when (format) {
        DownloadFormat.VIDEO -> Icons.Rounded.VideoFile
        DownloadFormat.AUDIO_MP3,
        DownloadFormat.AUDIO_M4A,
        DownloadFormat.AUDIO_OPUS,
        -> Icons.Rounded.AudioFile
        DownloadFormat.GIF -> Icons.Rounded.GifBox
        DownloadFormat.RINGTONE -> Icons.Rounded.NotificationsActive
    }
    val trim = TrimRange(item.trimStartSec, item.trimEndSec)
    val canOpen = item.status == "COMPLETED" && !item.outputUri.isNullOrBlank()

    val resolvedThumb = remember(item.thumbnailUrl, item.url) {
        item.thumbnailUrl?.takeIf { it.isNotBlank() } ?: DownloadStatusFormatter.instantThumbnailUrl(item.url)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .clickable(enabled = canOpen, onClick = onOpen),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Seal-style 16:9 rounded thumbnail with subtle format badge
                Box(
                    modifier = Modifier
                        .size(width = 92.dp, height = 54.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!resolvedThumb.isNullOrBlank()) {
                        AsyncImage(
                            model = resolvedThumb,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        if (canOpen) {
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.55f),
                                modifier = Modifier.size(28.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Play",
                                    tint = Color.White,
                                    modifier = Modifier.padding(5.dp),
                                )
                            }
                        }
                    } else {
                        Icon(
                            imageVector = icon,
                            contentDescription = format.label,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color.Black.copy(alpha = 0.72f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp),
                    ) {
                        Text(
                            text = format.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val meta = buildString {
                        if (trim.isActive) append("${trim.displayLabel()} · ")
                        append(
                            when (item.status) {
                                "QUEUED" -> "Queued"
                                "RUNNING" -> {
                                    val raw = item.speedText
                                    if (raw.contains('[') || raw.contains("webpage", ignoreCase = true) || raw.contains("player", ignoreCase = true)) {
                                        DownloadStatusFormatter.formatProgressStatus(item.progress * 100f, -1L, raw)
                                    } else {
                                        raw.ifBlank {
                                            val pct = (item.progress * 100).toInt()
                                            if (pct > 0) "Downloading · $pct%" else "Preparing…"
                                        }
                                    }
                                }
                                "COMPLETED" -> "Saved"
                                "FAILED" -> "Failed"
                                "CANCELLED" -> "Cancelled"
                                else -> item.status
                            },
                        )
                    }
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (item.status == "FAILED") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (item.status != "RUNNING" && item.status != "QUEUED") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        when (item.status) {
                            "FAILED", "CANCELLED" -> {
                                IconButton(onClick = onRetry, modifier = Modifier.size(48.dp)) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = "Retry download")
                                }
                                IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete")
                                }
                            }
                            "COMPLETED" -> {
                                if (format == DownloadFormat.RINGTONE && !item.outputUri.isNullOrBlank()) {
                                    IconButton(onClick = { onSetRingtone(item.outputUri) }, modifier = Modifier.size(48.dp)) {
                                        Icon(Icons.Rounded.NotificationsActive, contentDescription = "Set as ringtone")
                                    }
                                }
                                if (!item.outputUri.isNullOrBlank()) {
                                    IconButton(onClick = { onShare(item.outputUri) }, modifier = Modifier.size(48.dp)) {
                                        Icon(Icons.Rounded.Share, contentDescription = "Share")
                                    }
                                }
                                IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete")
                                }
                            }
                        }
                    }
                }
            }

            if (item.status == "RUNNING" || item.status == "QUEUED") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (item.progress > 0f) {
                        LinearWavyProgressIndicator(
                            progress = { item.progress.coerceIn(0f, 1f) },
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        LinearWavyProgressIndicator(modifier = Modifier.weight(1f))
                    }
                    IconButton(onClick = onCancel, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cancel download", modifier = Modifier.size(20.dp))
                    }
                }
            }

            if (item.status == "FAILED" && !item.errorMessage.isNullOrBlank()) {
                Text(
                    text = item.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun mediaMimeType(formatName: String): String {
    return when (runCatching { DownloadFormat.valueOf(formatName) }.getOrNull()) {
        DownloadFormat.VIDEO -> "video/mp4"
        DownloadFormat.AUDIO_MP3 -> "audio/mpeg"
        DownloadFormat.AUDIO_M4A, DownloadFormat.RINGTONE -> "audio/mp4"
        DownloadFormat.AUDIO_OPUS -> "audio/opus"
        DownloadFormat.GIF -> "image/gif"
        null -> "*/*"
    }
}

/**
 * Opens a downloaded file using Android's default player app if set,
 * or displays the system app chooser when no default handler is configured.
 */
private fun openWithDefaultOrChooser(context: Context, uri: Uri, mimeType: String) {
    val viewIntent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, mimeType)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching {
        context.startActivity(viewIntent)
    }.onFailure {
        runCatching {
            val fallback = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "*/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(fallback, "Open with"))
        }
    }
}
