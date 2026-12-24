package com.newnet.android.ui.torrents

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.newnet.android.core.torrent.TorrentUtils
import com.newnet.android.data.local.TorrentEntity
import com.newnet.android.ui.components.SectionHeader

private enum class TorrentFilter(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    DONE("Done"),
}

@Composable
fun TorrentsScreen(
    viewModel: TorrentsViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val form = state.form
    var filter by remember { mutableStateOf(TorrentFilter.ALL) }
    var confirmDelete by remember { mutableStateOf<TorrentEntity?>(null) }

    val torrentFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.addTorrentFile(uri)
    }

    val activeCount = remember(state.items) {
        state.items.count { it.status in setOf("METADATA", "QUEUED", "CHECKING", "DOWNLOADING", "SEEDING") }
    }
    val doneCount = remember(state.items) {
        state.items.count { it.status == "COMPLETED" }
    }
    val filteredItems = remember(state.items, filter) {
        when (filter) {
            TorrentFilter.ALL -> state.items
            TorrentFilter.ACTIVE -> state.items.filter { it.status in setOf("METADATA", "QUEUED", "CHECKING", "DOWNLOADING", "SEEDING") }
            TorrentFilter.DONE -> state.items.filter { it.status == "COMPLETED" }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "torrent_composer") {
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
                        value = form.magnetInput,
                        onValueChange = viewModel::setMagnetInput,
                        label = { Text("Magnet link") },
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
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        torrentFilePicker.launch(arrayOf("application/x-bittorrent", "*/*"))
                                    },
                                ) {
                                    Icon(Icons.Rounded.FileOpen, contentDescription = "Upload .torrent file")
                                }
                                if (form.magnetInput.isNotEmpty()) {
                                    IconButton(onClick = { viewModel.setMagnetInput("") }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Clear magnet link")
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
                                            val extracted = TorrentUtils.extractFirstMagnetUri(raw) ?: raw.trim()
                                            if (extracted.isNotBlank()) viewModel.setMagnetInput(extracted)
                                        },
                                    ) {
                                        Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste magnet link")
                                    }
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

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        FilterChip(
                            selected = form.sequential,
                            onClick = { viewModel.setSequential(!form.sequential) },
                            label = { Text("Sequential") },
                        )
                        FilterChip(
                            selected = form.autoStopSeeding,
                            onClick = { viewModel.setAutoStopSeeding(!form.autoStopSeeding) },
                            label = { Text("Stop when done") },
                        )
                    }

                    Button(
                        onClick = viewModel::addMagnet,
                        enabled = form.magnetInput.isNotBlank(),
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Add Torrent")
                    }
                }
            }
        }

        if (state.sessionStats.isRunning && state.sessionStats.activeCount > 0) {
            item(key = "session_bar") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${state.sessionStats.activeCount} active",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Text(
                            text = "↓ ${TorrentUtils.formatSpeed(state.sessionStats.downloadRateBps)} · ↑ ${TorrentUtils.formatSpeed(state.sessionStats.uploadRateBps)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }
        }

        if (state.items.isNotEmpty()) {
            item(key = "torrents_header") {
                val hasFinished = state.items.any { it.status == "COMPLETED" || it.status == "ERROR" }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader(
                        title = "Queue",
                        trailing = if (hasFinished) {
                            {
                                IconButton(
                                    onClick = viewModel::clearFinished,
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteSweep,
                                        contentDescription = "Clear finished torrents",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        } else {
                            null
                        },
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TorrentFilter.entries.forEach { f ->
                            val count = when (f) {
                                TorrentFilter.ALL -> state.items.size
                                TorrentFilter.ACTIVE -> activeCount
                                TorrentFilter.DONE -> doneCount
                            }
                            FilterChip(
                                selected = filter == f,
                                onClick = { filter = f },
                                label = { Text("${f.label} · $count") },
                            )
                        }
                    }
                }
            }

            items(filteredItems, key = { it.infoHash }) { item ->
                TorrentItemCard(
                    item = item,
                    onOpen = {
                        viewModel.getOpenTarget(item)?.let { (uri, mime) ->
                            openTorrentMedia(context, uri, mime)
                        }
                    },
                    onTogglePause = { viewModel.togglePause(item.infoHash) },
                    onSaveToDownloads = { viewModel.saveToDownloads(item) },
                    onShare = {
                        viewModel.getOpenTarget(item)?.let { (uri, mime) ->
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = mime
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(send, "Share"))
                        }
                    },
                    onDelete = { confirmDelete = item },
                )
            }
        } else {
            item(key = "empty_torrents") {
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
                                imageVector = Icons.Rounded.Hub,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(14.dp),
                            )
                        }
                        Text(
                            text = "No torrents yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }

    confirmDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            shape = RoundedCornerShape(28.dp),
            title = { Text("Remove torrent?") },
            text = {
                Text(
                    text = target.name,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.removeTorrent(target.infoHash, deleteFiles = true)
                        confirmDelete = null
                    },
                ) {
                    Text("Delete files")
                }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            viewModel.removeTorrent(target.infoHash, deleteFiles = false)
                            confirmDelete = null
                        },
                    ) {
                        Text("Keep files")
                    }
                    TextButton(onClick = { confirmDelete = null }) {
                        Text("Cancel")
                    }
                }
            },
        )
    }
}

@Composable
private fun TorrentItemCard(
    item: TorrentEntity,
    onOpen: () -> Unit,
    onTogglePause: () -> Unit,
    onSaveToDownloads: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    val isActive = item.status in setOf("METADATA", "QUEUED", "CHECKING", "DOWNLOADING", "SEEDING")
    val isCompleted = item.status == "COMPLETED" || item.status == "SEEDING"
    val pct = (item.progress * 100).toInt().coerceIn(0, 100)
    val remaining = (item.totalBytes - item.downloadedBytes).coerceAtLeast(0L)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .clickable(enabled = isCompleted, onClick = onOpen),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val meta = buildString {
                        append(TorrentUtils.stateLabel(item.status))
                        if (item.totalBytes > 0L) {
                            append(" · ")
                            append(TorrentUtils.formatBytes(item.downloadedBytes))
                            append(" / ")
                            append(TorrentUtils.formatBytes(item.totalBytes))
                        }
                        if (item.status == "DOWNLOADING" && item.downloadRateBps > 0L) {
                            append(" · ${TorrentUtils.formatEta(remaining, item.downloadRateBps)}")
                        }
                    }
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (item.status == "ERROR") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                IconButton(onClick = onTogglePause, modifier = Modifier.size(44.dp)) {
                    Icon(
                        imageVector = if (isActive) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isActive) "Pause" else "Resume",
                    )
                }
            }

            if (item.status == "METADATA" || item.status == "CHECKING" || item.status == "QUEUED") {
                LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
            } else if (item.status == "DOWNLOADING" || item.status == "PAUSED") {
                LinearWavyProgressIndicator(
                    progress = { item.progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val statsLine = when (item.status) {
                    "DOWNLOADING" -> "↓ ${TorrentUtils.formatSpeed(item.downloadRateBps)} · ↑ ${TorrentUtils.formatSpeed(item.uploadRateBps)} · ${item.numPeers} peers"
                    "SEEDING" -> "↑ ${TorrentUtils.formatSpeed(item.uploadRateBps)} · ${item.numPeers} peers"
                    "METADATA" -> buildString {
                        if (item.downloadRateBps > 0L || item.uploadRateBps > 0L) {
                            append("↓ ${TorrentUtils.formatSpeed(item.downloadRateBps)} · ↑ ${TorrentUtils.formatSpeed(item.uploadRateBps)} · ")
                        }
                        append("${item.numPeers} peers")
                    }
                    "PAUSED" -> "$pct%"
                    "COMPLETED" -> "100%"
                    else -> ""
                }
                Text(
                    text = statsLine,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isCompleted) {
                        IconButton(onClick = onSaveToDownloads, modifier = Modifier.size(40.dp)) {
                            Icon(Icons.Rounded.SaveAlt, contentDescription = "Save to Downloads", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = onShare, modifier = Modifier.size(40.dp)) {
                            Icon(Icons.Rounded.Share, contentDescription = "Share", modifier = Modifier.size(18.dp))
                        }
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove torrent", modifier = Modifier.size(18.dp))
                    }
                }
            }

            if (item.status == "ERROR" && !item.errorMessage.isNullOrBlank()) {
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

private fun openTorrentMedia(context: Context, uri: Uri, mimeType: String) {
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, mimeType)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching {
        context.startActivity(intent)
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
