package com.newnet.android.ui.wallpapers

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import com.newnet.android.core.wallpaper.WallpaperItem
import com.newnet.android.core.wallpaper.WallpaperUrlBuilder

@Composable
fun WallpapersScreen(
    viewModel: WallpaperViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val gridState = rememberLazyGridState()

    val shouldLoadMore by remember {
        derivedStateOf {
            val total = gridState.layoutInfo.totalItemsCount
            val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && lastVisible >= total - 6
        }
    }

    LaunchedEffect(shouldLoadMore, state.hasMore, state.isLoadingMore) {
        if (shouldLoadMore && state.hasMore && !state.isLoadingMore) {
            viewModel.loadMore()
        }
    }

    LaunchedEffect(state.pendingSystemIntent) {
        val intent = state.pendingSystemIntent ?: return@LaunchedEffect
        runCatching {
            context.startActivity(intent)
        }.onFailure {
            runCatching {
                context.startActivity(Intent.createChooser(intent, "Set wallpaper"))
            }
        }
        viewModel.onSystemIntentLaunched()
    }

    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = viewModel::refresh,
        modifier = modifier.fillMaxSize(),
    ) {
        when {
            state.isLoading && state.photos.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ContainedLoadingIndicator()
                }
            }

            state.errorMessage != null && state.photos.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = state.errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = viewModel::loadInitial,
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text("Retry")
                    }
                }
            }

            else -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    state = gridState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 112.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    itemsIndexed(
                        items = state.photos,
                        key = { _, item -> item.id },
                    ) { _, item ->
                        WallpaperGridTile(
                            item = item,
                            onClick = { viewModel.openPreview(item) },
                        )
                    }

                    if (state.isLoadingMore) {
                        item(span = { GridItemSpan(2) }) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                LoadingIndicator(modifier = Modifier.size(36.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    state.selectedPhoto?.let { selected ->
        val initialIndex = remember(selected.id, state.photos) {
            state.photos.indexOfFirst { it.id == selected.id }.coerceAtLeast(0)
        }
        WallpaperPreviewDialog(
            photos = state.photos.ifEmpty { listOf(selected) },
            initialIndex = initialIndex,
            hasMore = state.hasMore,
            isBusy = state.isBusy,
            statusMessage = state.actionStatus,
            onDismiss = viewModel::closePreview,
            onLoadMore = viewModel::loadMore,
            onPageChanged = viewModel::clearActionStatus,
            onSetWallpaper = viewModel::setWithSystemWallpaperPicker,
            onSave = viewModel::saveToGallery,
        )
    }
}

@Composable
private fun WallpaperGridTile(
    item: WallpaperItem,
    onClick: () -> Unit,
) {
    val thumbUrl = remember(item.src) {
        WallpaperUrlBuilder.buildResponsiveUrl(item.src, width = 640) ?: item.src
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.75f)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(onClick = onClick)
            .semantics {
                contentDescription = item.title?.takeIf { it.isNotBlank() } ?: "Wallpaper"
            },
    ) {
        AsyncImage(
            model = thumbUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/**
 * Gallery-style full-screen swipeable preview with pinch/double-tap zoom that hands the
 * untouched original image straight to Android's native wallpaper setter.
 */
@Composable
private fun WallpaperPreviewDialog(
    photos: List<WallpaperItem>,
    initialIndex: Int,
    hasMore: Boolean,
    isBusy: Boolean,
    statusMessage: String?,
    onDismiss: () -> Unit,
    onLoadMore: () -> Unit,
    onPageChanged: () -> Unit,
    onSetWallpaper: (WallpaperItem) -> Unit,
    onSave: (WallpaperItem) -> Unit,
) {
    if (photos.isEmpty()) return
    val context = LocalContext.current
    val safeInitial = initialIndex.coerceIn(0, (photos.size - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(
        initialPage = safeInitial,
        pageCount = { photos.size },
    )
    val safePage = pagerState.currentPage.coerceIn(0, (photos.size - 1).coerceAtLeast(0))
    val currentItem = photos.getOrNull(safePage) ?: return
    var activePageZoomed by remember { mutableStateOf(false) }

    // Only react once the swipe settles — prevents state/list churn during rapid flings.
    LaunchedEffect(pagerState.settledPage) {
        activePageZoomed = false
        onPageChanged()
        if (hasMore && pagerState.settledPage >= photos.size - 3) {
            onLoadMore()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 1,
                userScrollEnabled = !activePageZoomed,
                key = { idx -> photos.getOrNull(idx)?.let { "${it.id}_$idx" } ?: "page_$idx" },
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val pageItem = photos.getOrNull(page) ?: return@HorizontalPager
                val previewUrl = remember(pageItem.src) {
                    WallpaperUrlBuilder.buildResponsiveUrl(pageItem.src, width = 1080) ?: pageItem.src
                }
                val imageRequest = remember(previewUrl, context) {
                    ImageRequest.Builder(context)
                        .data(previewUrl)
                        .size(1080, 1920)
                        .precision(Precision.INEXACT)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .crossfade(false)
                        .build()
                }
                var scale by remember(pageItem.id) { mutableFloatStateOf(1f) }
                var offset by remember(pageItem.id) { mutableStateOf(Offset.Zero) }

                // Reset zoom cleanly only after the pager settles on another photo.
                LaunchedEffect(pagerState.settledPage) {
                    if (pagerState.settledPage != page && scale != 1f) {
                        scale = 1f
                        offset = Offset.Zero
                    }
                }

                AsyncImage(
                    model = imageRequest,
                    contentDescription = pageItem.title ?: "Wallpaper preview",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(pageItem.id) {
                            detectTapGestures(
                                onDoubleTap = {
                                    if (scale > 1.01f) {
                                        scale = 1f
                                        offset = Offset.Zero
                                        activePageZoomed = false
                                    } else {
                                        scale = 2.5f
                                        activePageZoomed = true
                                    }
                                },
                            )
                        }
                        .pointerInput(pageItem.id) {
                            // Only intercept 2-finger pinch or panning when zoomed in;
                            // 1-finger horizontal drags at 1x pass straight to HorizontalPager.
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                var gestureHandled = false
                                do {
                                    val event = awaitPointerEvent()
                                    val pressedCount = event.changes.count { it.pressed }
                                    if (pressedCount >= 2 || scale > 1.01f) {
                                        gestureHandled = true
                                        val zoom = event.calculateZoom()
                                        val pan = event.calculatePan()
                                        if (zoom.isFinite() && pan.x.isFinite() && pan.y.isFinite()) {
                                            val nextScale = (scale * zoom).coerceIn(1f, 3.5f)
                                            scale = nextScale
                                            if (nextScale > 1.01f) {
                                                val maxX = (size.width * (nextScale - 1f)) / 2f
                                                val maxY = (size.height * (nextScale - 1f)) / 2f
                                                offset = Offset(
                                                    x = (offset.x + pan.x).coerceIn(-maxX, maxX),
                                                    y = (offset.y + pan.y).coerceIn(-maxY, maxY),
                                                )
                                            } else {
                                                offset = Offset.Zero
                                            }
                                        }
                                        event.changes.forEach { it.consume() }
                                    }
                                } while (event.changes.any { it.pressed })
                                if (gestureHandled) {
                                    activePageZoomed = scale > 1.01f
                                }
                            }
                        }
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        },
                )
            }

            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.Black.copy(alpha = 0.50f),
                ) {
                    Text(
                        text = "${safePage + 1} / ${photos.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }

                IconButton(
                    onClick = onDismiss,
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = Color.Black.copy(alpha = 0.50f),
                        contentColor = Color.White,
                    ),
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val exifText = currentItem.exif?.summaryLabel().orEmpty()
                AnimatedVisibility(visible = !statusMessage.isNullOrBlank() || exifText.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (!statusMessage.isNullOrBlank()) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            Color.Black.copy(alpha = 0.55f)
                        },
                    ) {
                        Text(
                            text = statusMessage?.takeIf { it.isNotBlank() } ?: exifText,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (!statusMessage.isNullOrBlank()) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                Color.White.copy(alpha = 0.92f)
                            },
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.96f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = { onSetWallpaper(currentItem) },
                            enabled = !isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp),
                            shapes = ButtonDefaults.shapes(),
                        ) {
                            if (isBusy) {
                                LoadingIndicator(
                                    modifier = Modifier.size(22.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Wallpaper,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Set Wallpaper")
                            }
                        }

                        FilledTonalIconButton(
                            onClick = { onSave(currentItem) },
                            enabled = !isBusy,
                            shapes = IconButtonDefaults.shapes(),
                            modifier = Modifier.size(50.dp),
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = "Save to gallery")
                        }
                    }
                }
            }
        }
    }
}
