package com.fastgallery.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.imageLoader
import coil.memory.MemoryCache
import coil.request.Disposable
import coil.request.ImageRequest
import coil.size.Precision
import com.fastgallery.app.image.ThumbnailRequest
import com.fastgallery.app.image.thumbnailCacheKey
import com.fastgallery.app.model.PhotoItem
import com.fastgallery.app.model.TimelineEntry
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@Composable
fun PhotoTimelineGrid(
    entries: List<TimelineEntry>,
    gridState: LazyGridState,
    columns: Int,
    contentPadding: PaddingValues,
    onCellSizeComputed: (Int) -> Unit,
    onColumnsPinchChange: (Int) -> Unit,
    onPhotoClick: (flatIndex: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val currentColumns by rememberUpdatedState(columns)

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val gapDp = 2.dp
        val totalGapPx = with(density) { (gapDp * (columns - 1)).toPx() }
        val containerWidthPx = with(density) { maxWidth.toPx() }
        val cellSizePx = remember(containerWidthPx, columns) {
            ((containerWidthPx - totalGapPx) / columns).toInt().coerceIn(128, 720)
        }

        LaunchedEffect(cellSizePx) {
            onCellSizeComputed(cellSizePx)
        }

        // Predictive pre-warmer: decodes upcoming thumbnails into memory cache before they enter viewport.
        PredictiveThumbnailPreloader(
            gridState = gridState,
            entries = entries,
            columns = columns,
            cellSizePx = cellSizePx
        )

        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(columns),
            contentPadding = contentPadding,
            horizontalArrangement = Arrangement.spacedBy(gapDp),
            verticalArrangement = Arrangement.spacedBy(gapDp),
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var zoomAccum = 1f
                        var handledPinch = false
                        do {
                            val event = awaitPointerEvent()
                            val pressedCount = event.changes.count { it.pressed }
                            if (pressedCount >= 2) {
                                val zoomChange = event.calculateZoom()
                                if (zoomChange != 1f) {
                                    zoomAccum *= zoomChange
                                    if (!handledPinch) {
                                        if (zoomAccum >= 1.24f && currentColumns > 2) {
                                            handledPinch = true
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onColumnsPinchChange(currentColumns - 1)
                                        } else if (zoomAccum <= 0.80f && currentColumns < 5) {
                                            handledPinch = true
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onColumnsPinchChange(currentColumns + 1)
                                        }
                                    }
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
        ) {
            items(
                items = entries,
                key = { it.stableKey },
                span = { entry ->
                    if (entry is TimelineEntry.Header) GridItemSpan(maxLineSpan) else GridItemSpan(1)
                },
                contentType = { entry ->
                    if (entry is TimelineEntry.Header) 0 else 1
                }
            ) { entry ->
                when (entry) {
                    is TimelineEntry.Header -> {
                        DateSectionHeader(
                            title = entry.title,
                            count = entry.count
                        )
                    }
                    is TimelineEntry.Photo -> {
                        PhotoGridCell(
                            photo = entry.photo,
                            cellSizePx = cellSizePx,
                            onClick = { onPhotoClick(entry.flatIndex) }
                        )
                    }
                }
            }
        }

        GridFastScroller(
            gridState = gridState,
            entries = entries,
            contentPadding = contentPadding
        )
    }
}

@Composable
private fun DateSectionHeader(
    title: String,
    count: Int
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 10.dp)
    ) {
        Text(
            text = title,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium
        )
        Text(
            text = count.toString(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
            fontWeight = FontWeight.Normal
        )
    }
}

@Composable
private fun PhotoGridCell(
    photo: PhotoItem,
    cellSizePx: Int,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val request = remember(photo.id, cellSizePx, photo.isVideo) {
        val key = thumbnailCacheKey(photo.contentUri, cellSizePx)
        ImageRequest.Builder(context)
            .data(ThumbnailRequest(photo.contentUri, cellSizePx, isVideo = photo.isVideo))
            .memoryCacheKey(key)
            .diskCacheKey(key)
            .size(cellSizePx)
            .precision(Precision.INEXACT)
            .allowHardware(true)
            .crossfade(false)
            .build()
    }

    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(2.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    ) {
        AsyncImage(
            model = request,
            contentDescription = photo.displayName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        if (photo.isVideo) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0x99000000))
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Video",
                    tint = Color.White,
                    modifier = Modifier.size(12.dp)
                )
                if (photo.durationLabel.isNotEmpty()) {
                    Text(
                        text = photo.durationLabel,
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun PredictiveThumbnailPreloader(
    gridState: LazyGridState,
    entries: List<TimelineEntry>,
    columns: Int,
    cellSizePx: Int
) {
    val context = LocalContext.current
    val imageLoader = context.imageLoader
    val activePreloads = remember { HashMap<Long, Disposable>(64) }

    DisposableEffect(Unit) {
        onDispose {
            activePreloads.values.forEach { it.dispose() }
            activePreloads.clear()
        }
    }

    LaunchedEffect(gridState, entries, columns, cellSizePx) {
        if (entries.isEmpty()) return@LaunchedEffect

        var previousFirst = gridState.firstVisibleItemIndex
        var direction = 1
        val lookAheadCount = (columns * 8).coerceIn(18, 48)

        snapshotFlow {
            val info = gridState.layoutInfo
            val first = info.visibleItemsInfo.firstOrNull()?.index ?: 0
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            first to last
        }
            .distinctUntilChanged()
            .map { (first, last) ->
                if (first > previousFirst) direction = 1
                else if (first < previousFirst) direction = -1
                previousFirst = first
                Triple(first, last, direction)
            }
            .collect { (first, last, dir) ->
                val rangeStart: Int
                val rangeEnd: Int
                if (dir >= 0) {
                    rangeStart = (last + 1).coerceAtMost(entries.lastIndex)
                    rangeEnd = (last + lookAheadCount).coerceAtMost(entries.lastIndex)
                } else {
                    rangeStart = (first - lookAheadCount).coerceAtLeast(0)
                    rangeEnd = (first - 1).coerceAtLeast(0)
                }

                if (rangeStart <= rangeEnd) {
                    val memCache = imageLoader.memoryCache
                    val neededIds = HashSet<Long>(lookAheadCount)

                    for (idx in rangeStart..rangeEnd) {
                        val entry = entries[idx] as? TimelineEntry.Photo ?: continue
                        val photo = entry.photo
                        neededIds.add(photo.id)

                        val key = thumbnailCacheKey(photo.contentUri, cellSizePx)
                        if (memCache?.get(MemoryCache.Key(key)) != null) continue
                        if (activePreloads.containsKey(photo.id)) continue

                        val req = ImageRequest.Builder(context)
                            .data(ThumbnailRequest(photo.contentUri, cellSizePx, isVideo = photo.isVideo))
                            .memoryCacheKey(key)
                            .diskCacheKey(key)
                            .size(cellSizePx)
                            .precision(Precision.INEXACT)
                            .allowHardware(true)
                            .build()
                        activePreloads[photo.id] = imageLoader.enqueue(req)
                    }

                    // Cancel preloads that scrolled behind or reversed out of window
                    val iterator = activePreloads.entries.iterator()
                    while (iterator.hasNext()) {
                        val item = iterator.next()
                        if (item.key !in neededIds) {
                            item.value.dispose()
                            iterator.remove()
                        }
                    }
                }
            }
    }
}
