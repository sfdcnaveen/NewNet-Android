package com.newnet.android.ui.music

import android.content.Intent
import android.graphics.Bitmap
import android.provider.Settings
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.palette.graphics.Palette
import coil3.compose.AsyncImage
import com.newnet.android.core.download.TrimRange
import com.newnet.android.core.network.SpeedFormatter
import com.newnet.android.core.scrobble.ProviderScrobbleState
import com.newnet.android.data.local.ScrobbleEntity
import com.newnet.android.ui.components.SectionHeader
import com.newnet.android.ui.theme.BrandIcons
import com.newnet.android.ui.theme.LocalReducedMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun MusicScreen(
    viewModel: MusicViewModel,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermission()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (!state.notificationAccessGranted) {
            item(key = "permission_banner") {
                ElevatedCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Text(
                            text = "Notification Access",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = {
                                context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                            },
                            shapes = ButtonDefaults.shapes(),
                        ) {
                            Text("Enable")
                        }
                    }
                }
            }
        }

        item(key = "now_playing") {
            NowPlayingCard(
                uiState = state,
                onPrevious = viewModel::skipPrevious,
                onPlayPause = viewModel::togglePlayPause,
                onNext = viewModel::skipNext,
                onOpenSettings = onOpenSettings,
            )
        }

        item(key = "recent_header") {
            SectionHeader(
                title = "Recent Scrobbles",
                trailing = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (state.pendingQueueCount > 0) {
                            Text(
                                text = "${state.pendingQueueCount} queued",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (state.recentScrobbles.isNotEmpty()) {
                            IconButton(
                                onClick = viewModel::clearRecentScrobbles,
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteSweep,
                                    contentDescription = "Clear recent scrobbles",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                },
            )
        }

        if (state.recentScrobbles.isEmpty()) {
            item(key = "recent_empty") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "No scrobbles yet",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            item(key = "recent_list") {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        state.recentScrobbles.forEachIndexed { index, scrobble ->
                            RecentScrobbleRow(scrobble = scrobble)
                            if (index < state.recentScrobbles.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NowPlayingCard(
    uiState: MusicUiState,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val progress = uiState.playback.progress
    val bitmap = uiState.playback.artworkBitmap
    val artworkUrl = uiState.playback.artworkUrl
    val fallbackGlow = MaterialTheme.colorScheme.primary

    var glowColor by remember(bitmap) { mutableStateOf(fallbackGlow) }
    LaunchedEffect(bitmap, fallbackGlow) {
        glowColor = if (bitmap != null) {
            extractSubtleGlowColor(bitmap, fallbackGlow)
        } else {
            fallbackGlow
        }
    }

    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Top bar inside card: subtle status label + integrated outline->fill provider symbols
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = when {
                        progress == null -> "Now Playing"
                        progress.isPlaying -> "Playing"
                        else -> "Paused"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ProviderStatusBadge(
                        name = "Last.fm",
                        state = progress?.lastFmState ?: if (uiState.credentialsStatus.lastFmConnected) {
                            ProviderScrobbleState.PENDING
                        } else {
                            ProviderScrobbleState.DISCONNECTED
                        },
                        outlinedIcon = BrandIcons.LastFmOutlined,
                        filledIcon = BrandIcons.LastFmFilled,
                        activeTint = BrandIcons.LastFmAccent,
                    )
                    ProviderStatusBadge(
                        name = "ListenBrainz",
                        state = progress?.listenBrainzState ?: if (uiState.credentialsStatus.listenBrainzConnected) {
                            ProviderScrobbleState.PENDING
                        } else {
                            ProviderScrobbleState.DISCONNECTED
                        },
                        outlinedIcon = BrandIcons.ListenBrainzOutlined,
                        filledIcon = BrandIcons.ListenBrainzFilled,
                        activeTint = Color.Unspecified,
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Tight, subtle album-art glow strictly centered around the artwork itself
            Box(
                modifier = Modifier.size(216.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (progress != null && (bitmap != null || artworkUrl != null)) {
                    Canvas(modifier = Modifier.size(216.dp)) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    glowColor.copy(alpha = 0.28f),
                                    glowColor.copy(alpha = 0.08f),
                                    Color.Transparent,
                                ),
                                radius = size.minDimension * 0.50f,
                            ),
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(164.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        bitmap != null -> Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = progress?.track?.title ?: "Album art",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        artworkUrl != null -> AsyncImage(
                            model = artworkUrl,
                            contentDescription = progress?.track?.title ?: "Album art",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        else -> Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(56.dp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Text area kept completely free of any color glow wash
            Text(
                text = progress?.track?.title ?: "Nothing playing",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = progress?.track?.artist ?: "Start playback in any music app",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!progress?.track?.album.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = progress.track.album,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            val durationMs = progress?.track?.durationMs ?: 0L
            val positionMs = progress?.positionMs ?: 0L
            val fraction = if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f

            LinearWavyProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth(),
                amplitude = { if (progress?.isPlaying == true) 1f else 0f },
            )
            if (durationMs > 0L) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = TrimRange.formatTimestamp((positionMs / 1000L).toInt()),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = TrimRange.formatTimestamp((durationMs / 1000L).toInt()),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onPrevious,
                    enabled = progress != null,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "Previous track",
                        modifier = Modifier.size(28.dp),
                    )
                }
                FilledIconButton(
                    onClick = if (progress != null) onPlayPause else onOpenSettings,
                    modifier = Modifier.size(width = 76.dp, height = 60.dp),
                    shapes = IconButtonDefaults.shapes(),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Icon(
                        imageVector = if (progress?.isPlaying == true) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = when {
                            progress == null -> "Open settings"
                            progress.isPlaying -> "Pause"
                            else -> "Play"
                        },
                        modifier = Modifier.size(32.dp),
                    )
                }
                IconButton(
                    onClick = onNext,
                    enabled = progress != null,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Next track",
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ProviderStatusBadge(
    name: String,
    state: ProviderScrobbleState,
    outlinedIcon: ImageVector,
    filledIcon: ImageVector,
    activeTint: Color,
) {
    val reducedMotion = LocalReducedMotion.current
    val isFilled = state == ProviderScrobbleState.SCROBBLED
    val statusText = when (state) {
        ProviderScrobbleState.SCROBBLED -> "Scrobbled"
        ProviderScrobbleState.PENDING -> "Pending"
        ProviderScrobbleState.FAILED -> "Retry queued"
        ProviderScrobbleState.DISCONNECTED -> "Not connected"
    }
    val tint = when {
        isFilled && activeTint != Color.Unspecified -> activeTint
        isFilled -> Color.Unspecified
        state == ProviderScrobbleState.FAILED -> MaterialTheme.colorScheme.error
        state == ProviderScrobbleState.DISCONNECTED -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
    }

    Crossfade(
        targetState = isFilled,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 280),
        label = "provider_icon_$name",
        modifier = Modifier
            .size(24.dp)
            .semantics {
                contentDescription = name
                stateDescription = statusText
            },
    ) { scrobbled ->
        Icon(
            imageVector = if (scrobbled) filledIcon else outlinedIcon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun RecentScrobbleRow(scrobble: ScrobbleEntity) {
    val relativeTime = remember(scrobble.timestampEpochMs) {
        SpeedFormatter.formatRelativeTime(scrobble.timestampEpochMs, System.currentTimeMillis())
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            if (!scrobble.artworkUrl.isNullOrBlank()) {
                AsyncImage(
                    model = scrobble.artworkUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = scrobble.title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = scrobble.artist,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = relativeTime,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private suspend fun extractSubtleGlowColor(bitmap: Bitmap, fallback: Color): Color {
    return withContext(Dispatchers.Default) {
        runCatching {
            val palette = Palette.from(bitmap)
                .maximumColorCount(8)
                .generate()
            val colorInt = palette.getVibrantColor(
                palette.getMutedColor(
                    palette.getDominantColor(0),
                ),
            )
            if (colorInt != 0) Color(colorInt) else fallback
        }.getOrDefault(fallback)
    }
}
