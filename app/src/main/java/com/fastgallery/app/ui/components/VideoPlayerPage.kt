package com.fastgallery.app.ui.components

import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import coil.memory.MemoryCache
import coil.request.ImageRequest
import coil.size.Precision
import com.fastgallery.app.data.formatDuration
import com.fastgallery.app.image.ThumbnailRequest
import com.fastgallery.app.image.thumbnailCacheKey
import com.fastgallery.app.model.PhotoItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
fun VideoPlayerPage(
    photo: PhotoItem,
    gridCellSizePx: Int,
    isCurrentPage: Boolean,
    showChrome: Boolean,
    onTap: () -> Unit,
    onDismissProgress: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val currentPageActive by rememberUpdatedState(isCurrentPage)

    var mediaPlayer by remember(photo.id) { mutableStateOf<MediaPlayer?>(null) }
    var activeSurface by remember(photo.id) { mutableStateOf<Surface?>(null) }
    var isPrepared by remember(photo.id) { mutableStateOf(false) }
    var isPlaying by remember(photo.id) { mutableStateOf(false) }
    var isMuted by remember(photo.id) { mutableStateOf(false) }
    var hasRenderedFrame by remember(photo.id) { mutableStateOf(false) }
    var videoWidth by remember(photo.id) { mutableIntStateOf(photo.width.coerceAtLeast(16)) }
    var videoHeight by remember(photo.id) { mutableIntStateOf(photo.height.coerceAtLeast(9)) }
    var durationMs by remember(photo.id) { mutableLongStateOf(photo.durationMs.coerceAtLeast(0L)) }
    var positionMs by remember(photo.id) { mutableLongStateOf(0L) }
    var isScrubbing by remember(photo.id) { mutableStateOf(false) }
    var dismissDragY by remember(photo.id) { mutableFloatStateOf(0f) }

    val thumbRequest = remember(photo.id, gridCellSizePx) {
        val thumbKey = MemoryCache.Key(thumbnailCacheKey(photo.contentUri, gridCellSizePx))
        ImageRequest.Builder(context)
            .data(ThumbnailRequest(photo.contentUri, gridCellSizePx, isVideo = true))
            .placeholderMemoryCacheKey(thumbKey)
            .memoryCacheKey(thumbKey)
            .size(gridCellSizePx)
            .precision(Precision.INEXACT)
            .allowHardware(true)
            .crossfade(false)
            .build()
    }

    DisposableEffect(photo.id) {
        onDispose {
            runCatching {
                mediaPlayer?.stop()
            }
            runCatching {
                mediaPlayer?.release()
            }
            mediaPlayer = null
            activeSurface?.release()
            activeSurface = null
        }
    }

    // Pause automatically when swiping away from this page; auto-play when entering.
    LaunchedEffect(isCurrentPage, isPrepared) {
        val mp = mediaPlayer ?: return@LaunchedEffect
        if (!isPrepared) return@LaunchedEffect
        if (isCurrentPage) {
            runCatching {
                if (!mp.isPlaying) {
                    mp.start()
                    isPlaying = true
                    hasRenderedFrame = true
                }
            }
        } else {
            runCatching {
                if (mp.isPlaying) {
                    mp.pause()
                }
                isPlaying = false
            }
        }
    }

    // Track playback progress while playing.
    LaunchedEffect(isCurrentPage, isPrepared, isPlaying, isScrubbing) {
        while (isCurrentPage && isPrepared && isPlaying && !isScrubbing) {
            val mp = mediaPlayer
            if (mp != null) {
                runCatching { positionMs = mp.currentPosition.toLong() }
            }
            delay(150L)
        }
    }

    fun togglePlayPause() {
        val mp = mediaPlayer ?: return
        if (!isPrepared) return
        runCatching {
            if (mp.isPlaying) {
                mp.pause()
                isPlaying = false
            } else {
                mp.start()
                isPlaying = true
                hasRenderedFrame = true
            }
        }
    }

    fun toggleMute() {
        val mp = mediaPlayer
        val next = !isMuted
        isMuted = next
        if (mp != null) {
            val vol = if (next) 0f else 1f
            runCatching { mp.setVolume(vol, vol) }
        }
    }

    val dismissScale = (1f - (abs(dismissDragY) / 1400f)).coerceIn(0.75f, 1f)

    BoxWithConstraints(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(photo.id) {
                detectTapGestures(onTap = { onTap() })
            }
            .pointerInput(photo.id) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var isVerticalDismiss = false
                    var touchSlopPassed = false
                    var totalDx = 0f
                    var totalDy = 0f

                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.changes.none { it.pressed }) break
                        val change = event.changes.firstOrNull { it.pressed } ?: continue
                        val delta = change.position - change.previousPosition
                        totalDx += delta.x
                        totalDy += delta.y
                        if (!touchSlopPassed && (abs(totalDx) > 18f || abs(totalDy) > 18f)) {
                            touchSlopPassed = true
                            isVerticalDismiss = abs(totalDy) > abs(totalDx) * 1.25f
                        }
                        if (isVerticalDismiss) {
                            dismissDragY += delta.y
                            onDismissProgress((abs(dismissDragY) / 420f).coerceIn(0f, 1f))
                            change.consume()
                        }
                    }

                    if (isVerticalDismiss) {
                        if (abs(dismissDragY) > 180f) {
                            onDismissProgress(1f)
                            onDismiss()
                        } else {
                            val startY = dismissDragY
                            scope.launch {
                                animate(
                                    initialValue = startY,
                                    targetValue = 0f,
                                    animationSpec = tween(140)
                                ) { v, _ ->
                                    dismissDragY = v
                                    onDismissProgress((abs(v) / 420f).coerceIn(0f, 1f))
                                }
                            }
                        }
                    }
                }
            }
    ) {
        val containerW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val containerH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val videoAspect = (videoWidth.toFloat() / videoHeight.toFloat()).coerceIn(0.2f, 5f)
        val containerAspect = containerW / containerH

        val fittedWidthDp = with(density) {
            if (videoAspect > containerAspect) maxWidth
            else (containerH * videoAspect).toDp()
        }
        val fittedHeightDp = with(density) {
            if (videoAspect > containerAspect) (containerW / videoAspect).toDp()
            else maxHeight
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(width = fittedWidthDp, height = fittedHeightDp)
                .graphicsLayer {
                    scaleX = dismissScale
                    scaleY = dismissScale
                    translationY = dismissDragY
                }
        ) {
            AndroidView(
                factory = { ctx ->
                    TextureView(ctx).apply {
                        surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                            override fun onSurfaceTextureAvailable(
                                surfaceTexture: SurfaceTexture,
                                width: Int,
                                height: Int
                            ) {
                                val surface = Surface(surfaceTexture)
                                activeSurface = surface
                                val mp = MediaPlayer()
                                mediaPlayer = mp
                                runCatching {
                                    mp.setDataSource(ctx, photo.contentUri)
                                    mp.setSurface(surface)
                                    mp.isLooping = true
                                    mp.setOnVideoSizeChangedListener { _, w, h ->
                                        if (w > 0 && h > 0) {
                                            videoWidth = w
                                            videoHeight = h
                                        }
                                    }
                                    mp.setOnPreparedListener { preparedPlayer ->
                                        isPrepared = true
                                        durationMs = preparedPlayer.duration.toLong().coerceAtLeast(0L)
                                        val vol = if (isMuted) 0f else 1f
                                        preparedPlayer.setVolume(vol, vol)
                                        if (currentPageActive) {
                                            preparedPlayer.start()
                                            isPlaying = true
                                            hasRenderedFrame = true
                                        }
                                    }
                                    mp.prepareAsync()
                                }
                            }

                            override fun onSurfaceTextureSizeChanged(
                                surface: SurfaceTexture,
                                width: Int,
                                height: Int
                            ) = Unit

                            override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                                runCatching { mediaPlayer?.stop() }
                                runCatching { mediaPlayer?.release() }
                                mediaPlayer = null
                                activeSurface?.release()
                                activeSurface = null
                                return true
                            }

                            override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {
                                if (!hasRenderedFrame) {
                                    hasRenderedFrame = true
                                }
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            if (!hasRenderedFrame) {
                AsyncImage(
                    model = thumbRequest,
                    contentDescription = photo.displayName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Center Play button when paused
        if (!isPlaying && dismissDragY == 0f) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(Color(0x99000000))
                    .clickable(onClick = ::togglePlayPause)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Play",
                    tint = Color.White,
                    modifier = Modifier.size(36.dp)
                )
            }
        }

        // Seekbar & playback controls tucked above the viewer bottom action row
        if (showChrome && dismissDragY == 0f) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(start = 12.dp, end = 12.dp, bottom = 84.dp)
            ) {
                IconButton(onClick = ::togglePlayPause) {
                    Icon(
                        imageVector = if (isPlaying) GalleryIcons.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Text(
                    text = formatDuration(positionMs),
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )

                val safeMax = durationMs.coerceAtLeast(1L).toFloat()
                Slider(
                    value = positionMs.coerceIn(0L, durationMs.coerceAtLeast(1L)).toFloat(),
                    onValueChange = { value ->
                        isScrubbing = true
                        positionMs = value.toLong()
                    },
                    onValueChangeFinished = {
                        mediaPlayer?.let { mp ->
                            runCatching { mp.seekTo(positionMs.toInt()) }
                        }
                        isScrubbing = false
                    },
                    valueRange = 0f..safeMax,
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = Color(0x4DFFFFFF)
                    ),
                    modifier = Modifier.weight(1f)
                )

                Text(
                    text = formatDuration(durationMs),
                    color = Color(0xCCFFFFFF),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )

                IconButton(onClick = ::toggleMute) {
                    Icon(
                        imageVector = if (isMuted) GalleryIcons.VolumeOff else GalleryIcons.VolumeOn,
                        contentDescription = if (isMuted) "Unmute" else "Mute",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
