package com.fastgallery.app.ui.components

import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.memory.MemoryCache
import coil.request.ImageRequest
import coil.size.Precision
import com.fastgallery.app.data.formatFileSize
import com.fastgallery.app.image.thumbnailCacheKey
import com.fastgallery.app.model.PhotoItem
import com.fastgallery.app.model.ViewerMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun PhotoViewerScreen(
    photos: List<PhotoItem>,
    initialIndex: Int,
    gridCellSizePx: Int,
    viewerMode: ViewerMode,
    canManageMedia: Boolean,
    onClose: () -> Unit,
    onPhotoFavoriteChanged: (Long, Boolean) -> Unit,
    onPhotoMovedToTrash: (Long) -> Unit,
    onPhotoRestoredFromTrash: (Long) -> Unit,
    onTrashPhotoDeletedForever: (Long) -> Unit,
    onLockPhoto: (PhotoItem) -> Unit,
    onUnlockLockedPhoto: (PhotoItem, (Boolean) -> Unit) -> Unit,
    onDeleteLegacyLockedPhotoForever: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    if (photos.isEmpty()) {
        LaunchedEffect(Unit) { onClose() }
        return
    }

    val safeInitial = initialIndex.coerceIn(0, photos.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeInitial, pageCount = { photos.size })
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var showChrome by remember { mutableStateOf(true) }
    var showInfoSheet by remember { mutableStateOf(false) }
    var dismissProgress by remember { mutableFloatStateOf(0f) }

    var pendingTrashId by remember { mutableStateOf<Long?>(null) }
    var pendingRestoreId by remember { mutableStateOf<Long?>(null) }
    var pendingPermDeleteId by remember { mutableStateOf<Long?>(null) }
    var pendingFavoriteAction by remember { mutableStateOf<Pair<Long, Boolean>?>(null) }

    val trashLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val id = pendingTrashId
        pendingTrashId = null
        if (result.resultCode == Activity.RESULT_OK && id != null) {
            onPhotoMovedToTrash(id)
            Toast.makeText(context, "Moved to Bin", Toast.LENGTH_SHORT).show()
        }
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val id = pendingRestoreId
        pendingRestoreId = null
        if (result.resultCode == Activity.RESULT_OK && id != null) {
            onPhotoRestoredFromTrash(id)
            Toast.makeText(context, "Restored", Toast.LENGTH_SHORT).show()
        }
    }

    val deleteForeverLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val permId = pendingPermDeleteId
        pendingPermDeleteId = null
        if (permId != null && result.resultCode == Activity.RESULT_OK) {
            onTrashPhotoDeletedForever(permId)
            Toast.makeText(context, "Deleted permanently", Toast.LENGTH_SHORT).show()
        }
    }

    val favoriteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val favAction = pendingFavoriteAction
        pendingFavoriteAction = null
        if (result.resultCode == Activity.RESULT_OK && favAction != null) {
            onPhotoFavoriteChanged(favAction.first, favAction.second)
        }
    }

    BackHandler {
        if (showInfoSheet) {
            showInfoSheet = false
        } else {
            onClose()
        }
    }

    val currentPhoto = photos[pagerState.currentPage.coerceIn(0, photos.lastIndex)]
    val formattedDate = remember(currentPhoto.dateTakenMs) {
        SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(currentPhoto.dateTakenMs))
    }
    val formattedTime = remember(currentPhoto.dateTakenMs) {
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(currentPhoto.dateTakenMs))
    }

    val backdropAlpha = (1f - dismissProgress * 0.85f).coerceIn(0.15f, 1f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = backdropAlpha))
    ) {
        HorizontalPager(
            state = pagerState,
            beyondBoundsPageCount = 1,
            key = { index -> photos[index].id },
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val photo = photos[page]
            if (photo.isVideo) {
                VideoPlayerPage(
                    photo = photo,
                    gridCellSizePx = gridCellSizePx,
                    isCurrentPage = pagerState.currentPage == page,
                    showChrome = showChrome,
                    onTap = { showChrome = !showChrome },
                    onDismissProgress = { progress -> dismissProgress = progress },
                    onDismiss = onClose
                )
            } else {
                ZoomablePhotoPage(
                    photo = photo,
                    gridCellSizePx = gridCellSizePx,
                    onTap = { showChrome = !showChrome },
                    onDismissProgress = { progress -> dismissProgress = progress },
                    onDismiss = onClose
                )
            }
        }

        // ReFra-style Top Bar Chrome (circular back, centered date/time, joined lock+info pill)
        AnimatedVisibility(
            visible = showChrome && dismissProgress < 0.05f,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(180)),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            0f to Color(0x9906070A),
                            1f to Color.Transparent
                        )
                    )
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color(0x881A1C20),
                    modifier = Modifier.size(44.dp)
                ) {
                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp)
                ) {
                    Text(
                        text = formattedDate,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = formattedTime,
                        color = Color(0xCCFFFFFF),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = Color(0x881A1C20)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (viewerMode == ViewerMode.NORMAL) {
                            IconButton(
                                onClick = {
                                    onLockPhoto(currentPhoto)
                                    Toast.makeText(context, "Moved to Locked", Toast.LENGTH_SHORT).show()
                                }
                            ) {
                                Icon(
                                    imageVector = GalleryIcons.Lock,
                                    contentDescription = "Move to Locked",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        IconButton(onClick = { showInfoSheet = true }) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = "Details",
                                tint = Color.White,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }
            }
        }

        // ReFra-style Centered Floating Dark Action Pill
        AnimatedVisibility(
            visible = showChrome && dismissProgress < 0.05f,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(180)),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(bottom = 16.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xCC141519)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                    when (viewerMode) {
                        ViewerMode.NORMAL -> {
                            ViewerActionIconButton(
                                icon = if (currentPhoto.isFavorite) {
                                    Icons.Rounded.Favorite
                                } else {
                                    Icons.Rounded.FavoriteBorder
                                },
                                contentDescription = "Favorite",
                                tint = if (currentPhoto.isFavorite) Color(0xFFF43F5E) else Color.White,
                                onClick = {
                                    val targetPhoto = currentPhoto
                                    val nextFav = !targetPhoto.isFavorite
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                        if (canManageMedia) {
                                            scope.launch {
                                                val updated = withContext(Dispatchers.IO) {
                                                    runCatching {
                                                        val values = ContentValues().apply {
                                                            put(MediaStore.MediaColumns.IS_FAVORITE, if (nextFav) 1 else 0)
                                                        }
                                                        context.contentResolver.update(targetPhoto.contentUri, values, null, null)
                                                    }.getOrDefault(0)
                                                }
                                                if (updated > 0) {
                                                    onPhotoFavoriteChanged(targetPhoto.id, nextFav)
                                                }
                                            }
                                        } else {
                                            pendingFavoriteAction = targetPhoto.id to nextFav
                                            val pendingIntent = MediaStore.createFavoriteRequest(
                                                context.contentResolver,
                                                listOf(targetPhoto.contentUri),
                                                nextFav
                                            )
                                            favoriteLauncher.launch(
                                                IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                                            )
                                        }
                                    } else {
                                        onPhotoFavoriteChanged(targetPhoto.id, nextFav)
                                    }
                                }
                            )

                            ViewerActionIconButton(
                                icon = Icons.Rounded.Edit,
                                contentDescription = "Edit",
                                tint = Color.White,
                                onClick = {
                                    Toast.makeText(context, "Editor coming soon", Toast.LENGTH_SHORT).show()
                                }
                            )

                            ViewerActionIconButton(
                                icon = Icons.Rounded.Share,
                                contentDescription = "Share",
                                tint = Color.White,
                                onClick = {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = currentPhoto.mimeType
                                        putExtra(Intent.EXTRA_STREAM, currentPhoto.contentUri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share photo"))
                                }
                            )

                            ViewerActionIconButton(
                                icon = Icons.Rounded.Delete,
                                contentDescription = "Move to Bin",
                                tint = Color(0xFFFCA5A5),
                                onClick = {
                                    val targetPhoto = currentPhoto
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                        if (canManageMedia) {
                                            scope.launch {
                                                val updated = withContext(Dispatchers.IO) {
                                                    runCatching {
                                                        val values = ContentValues().apply {
                                                            put(MediaStore.MediaColumns.IS_TRASHED, 1)
                                                        }
                                                        context.contentResolver.update(targetPhoto.contentUri, values, null, null)
                                                    }.getOrDefault(0)
                                                }
                                                if (updated > 0) {
                                                    onPhotoMovedToTrash(targetPhoto.id)
                                                    Toast.makeText(context, "Moved to Bin", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        } else {
                                            pendingTrashId = targetPhoto.id
                                            val pendingIntent = MediaStore.createTrashRequest(
                                                context.contentResolver,
                                                listOf(targetPhoto.contentUri),
                                                true
                                            )
                                            trashLauncher.launch(
                                                IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                                            )
                                        }
                                    } else {
                                        Toast.makeText(
                                            context,
                                            "Bin requires Android 11+",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            )
                        }

                        ViewerMode.TRASH -> {
                            ViewerActionIconButton(
                                icon = GalleryIcons.Restore,
                                contentDescription = "Restore",
                                tint = MaterialTheme.colorScheme.primary,
                                onClick = {
                                    val targetPhoto = currentPhoto
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                        if (canManageMedia) {
                                            scope.launch {
                                                val updated = withContext(Dispatchers.IO) {
                                                    runCatching {
                                                        val values = ContentValues().apply {
                                                            put(MediaStore.MediaColumns.IS_TRASHED, 0)
                                                        }
                                                        context.contentResolver.update(targetPhoto.contentUri, values, null, null)
                                                    }.getOrDefault(0)
                                                }
                                                if (updated > 0) {
                                                    onPhotoRestoredFromTrash(targetPhoto.id)
                                                    Toast.makeText(context, "Restored", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        } else {
                                            pendingRestoreId = targetPhoto.id
                                            val pendingIntent = MediaStore.createTrashRequest(
                                                context.contentResolver,
                                                listOf(targetPhoto.contentUri),
                                                false
                                            )
                                            restoreLauncher.launch(
                                                IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                                            )
                                        }
                                    }
                                }
                            )

                            ViewerActionIconButton(
                                icon = Icons.Rounded.Delete,
                                contentDescription = "Delete Forever",
                                tint = Color(0xFFFCA5A5),
                                onClick = {
                                    val targetPhoto = currentPhoto
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                        if (canManageMedia) {
                                            scope.launch {
                                                val deleted = withContext(Dispatchers.IO) {
                                                    runCatching {
                                                        context.contentResolver.delete(targetPhoto.contentUri, null, null)
                                                    }.getOrDefault(0)
                                                }
                                                if (deleted > 0) {
                                                    onTrashPhotoDeletedForever(targetPhoto.id)
                                                    Toast.makeText(context, "Deleted permanently", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        } else {
                                            pendingPermDeleteId = targetPhoto.id
                                            val pendingIntent = MediaStore.createDeleteRequest(
                                                context.contentResolver,
                                                listOf(targetPhoto.contentUri)
                                            )
                                            deleteForeverLauncher.launch(
                                                IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                                            )
                                        }
                                    }
                                }
                            )
                        }

                        ViewerMode.LOCKED -> {
                            ViewerActionIconButton(
                                icon = GalleryIcons.Unlock,
                                contentDescription = "Unlock",
                                tint = MaterialTheme.colorScheme.primary,
                                onClick = {
                                    onUnlockLockedPhoto(currentPhoto) { ok ->
                                        Toast.makeText(
                                            context,
                                            if (ok) "Restored to Photos" else "Unable to unlock",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            )

                            ViewerActionIconButton(
                                icon = Icons.Rounded.Delete,
                                contentDescription = "Move to Bin",
                                tint = Color(0xFFFCA5A5),
                                onClick = {
                                    val targetPhoto = currentPhoto
                                    if (targetPhoto.id < 0L) {
                                        onDeleteLegacyLockedPhotoForever(targetPhoto.id)
                                        Toast.makeText(context, "Deleted permanently", Toast.LENGTH_SHORT).show()
                                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                        if (canManageMedia) {
                                            scope.launch {
                                                val updated = withContext(Dispatchers.IO) {
                                                    runCatching {
                                                        val values = ContentValues().apply {
                                                            put(MediaStore.MediaColumns.IS_TRASHED, 1)
                                                        }
                                                        context.contentResolver.update(targetPhoto.contentUri, values, null, null)
                                                    }.getOrDefault(0)
                                                }
                                                if (updated > 0) {
                                                    onPhotoMovedToTrash(targetPhoto.id)
                                                    Toast.makeText(context, "Moved to Bin", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        } else {
                                            pendingTrashId = targetPhoto.id
                                            val pendingIntent = MediaStore.createTrashRequest(
                                                context.contentResolver,
                                                listOf(targetPhoto.contentUri),
                                                true
                                            )
                                            trashLauncher.launch(
                                                IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                                            )
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
        }

        if (showInfoSheet) {
            ModalBottomSheet(
                onDismissRequest = { showInfoSheet = false }
            ) {
                PhotoDetailsContent(photo = currentPhoto)
            }
        }
    }
}

@Composable
private fun ZoomablePhotoPage(
    photo: PhotoItem,
    gridCellSizePx: Int,
    onTap: () -> Unit,
    onDismissProgress: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val config = LocalConfiguration.current
    val scope = rememberCoroutineScope()

    val maxScreenPx = remember(config.screenWidthDp, config.screenHeightDp) {
        val w = with(density) { config.screenWidthDp.dp.toPx() }
        val h = with(density) { config.screenHeightDp.dp.toPx() }
        maxOf(w, h).toInt().coerceIn(1080, 2560)
    }

    val request = remember(photo.id, maxScreenPx, gridCellSizePx) {
        val thumbKey = MemoryCache.Key(thumbnailCacheKey(photo.contentUri, gridCellSizePx))
        ImageRequest.Builder(context)
            .data(photo.contentUri)
            .placeholderMemoryCacheKey(thumbKey)
            .size(maxScreenPx)
            .precision(Precision.INEXACT)
            .allowHardware(true)
            .crossfade(false)
            .build()
    }

    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var scale by remember(photo.id) { mutableFloatStateOf(1f) }
    var offsetX by remember(photo.id) { mutableFloatStateOf(0f) }
    var offsetY by remember(photo.id) { mutableFloatStateOf(0f) }
    var dismissDragY by remember(photo.id) { mutableFloatStateOf(0f) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
            .pointerInput(photo.id) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = { tapOffset ->
                        scope.launch {
                            val startScale = scale
                            val startX = offsetX
                            val startY = offsetY
                            val targetScale: Float
                            val targetX: Float
                            val targetY: Float
                            if (startScale > 1.2f) {
                                targetScale = 1f
                                targetX = 0f
                                targetY = 0f
                            } else {
                                targetScale = 2.6f
                                val centerX = containerSize.width / 2f
                                val centerY = containerSize.height / 2f
                                targetX = ((centerX - tapOffset.x) * (targetScale - 1f))
                                    .coerceIn(-centerX * (targetScale - 1f), centerX * (targetScale - 1f))
                                targetY = ((centerY - tapOffset.y) * (targetScale - 1f))
                                    .coerceIn(-centerY * (targetScale - 1f), centerY * (targetScale - 1f))
                            }
                            animate(
                                initialValue = 0f,
                                targetValue = 1f,
                                animationSpec = spring(stiffness = Spring.StiffnessMedium)
                            ) { fraction, _ ->
                                scale = startScale + (targetScale - startScale) * fraction
                                offsetX = startX + (targetX - startX) * fraction
                                offsetY = startY + (targetY - startY) * fraction
                            }
                        }
                    }
                )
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
                        val pressed = event.changes.count { it.pressed }
                        if (pressed == 0) break

                        if (pressed >= 2) {
                            isVerticalDismiss = false
                            dismissDragY = 0f
                            onDismissProgress(0f)

                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            val newScale = (scale * zoom).coerceIn(1f, 5f)
                            val maxPanX = (containerSize.width * (newScale - 1f)) / 2f
                            val maxPanY = (containerSize.height * (newScale - 1f)) / 2f
                            scale = newScale
                            offsetX = (offsetX + pan.x).coerceIn(-maxPanX, maxPanX)
                            offsetY = (offsetY + pan.y).coerceIn(-maxPanY, maxPanY)
                            event.changes.forEach { it.consume() }
                        } else {
                            val change = event.changes.firstOrNull { it.pressed } ?: continue
                            val delta = change.position - change.previousPosition
                            if (scale > 1.03f) {
                                val maxPanX = (containerSize.width * (scale - 1f)) / 2f
                                val maxPanY = (containerSize.height * (scale - 1f)) / 2f
                                val atHorizontalEdge = (offsetX >= maxPanX - 1f && delta.x > 0f) ||
                                    (offsetX <= -maxPanX + 1f && delta.x < 0f)

                                if (!atHorizontalEdge || abs(delta.y) > abs(delta.x)) {
                                    offsetX = (offsetX + delta.x).coerceIn(-maxPanX, maxPanX)
                                    offsetY = (offsetY + delta.y).coerceIn(-maxPanY, maxPanY)
                                    change.consume()
                                }
                            } else {
                                // At 1x scale: allow HorizontalPager to handle horizontal swipes cleanly;
                                // capture vertical drag for swipe-to-dismiss.
                                totalDx += delta.x
                                totalDy += delta.y
                                if (!touchSlopPassed && (abs(totalDx) > 18f || abs(totalDy) > 18f)) {
                                    touchSlopPassed = true
                                    isVerticalDismiss = abs(totalDy) > abs(totalDx) * 1.25f
                                }
                                if (isVerticalDismiss) {
                                    dismissDragY += delta.y
                                    val progress = (abs(dismissDragY) / 420f).coerceIn(0f, 1f)
                                    onDismissProgress(progress)
                                    change.consume()
                                }
                            }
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
                    } else if (scale < 1.02f && (scale != 1f || offsetX != 0f || offsetY != 0f)) {
                        val s0 = scale
                        val x0 = offsetX
                        val y0 = offsetY
                        scope.launch {
                            animate(
                                initialValue = 0f,
                                targetValue = 1f,
                                animationSpec = tween(120)
                            ) { f, _ ->
                                scale = s0 + (1f - s0) * f
                                offsetX = x0 * (1f - f)
                                offsetY = y0 * (1f - f)
                            }
                        }
                    }
                }
            }
    ) {
        val dismissScale = (1f - (abs(dismissDragY) / 1400f)).coerceIn(0.75f, 1f)

        AsyncImage(
            model = request,
            contentDescription = photo.displayName,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale * dismissScale
                    scaleY = scale * dismissScale
                    translationX = offsetX
                    translationY = offsetY + dismissDragY
                }
        )
    }
}

@Composable
private fun ViewerActionIconButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(46.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun PhotoDetailsContent(photo: PhotoItem) {
    val dateStr = remember(photo.dateTakenMs) {
        SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault())
            .format(Date(photo.dateTakenMs))
    }
    val sizeStr = remember(photo.sizeBytes) { formatFileSize(photo.sizeBytes) }
    val dimsStr = remember(photo.width, photo.height, sizeStr) {
        if (photo.width > 0 && photo.height > 0) {
            val mp = (photo.width.toLong() * photo.height.toLong()) / 1_000_000.0
            String.format(Locale.US, "%d × %d • %.1f MP • %s", photo.width, photo.height, mp, sizeStr)
        } else {
            sizeStr
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 28.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceColorAtElevation(2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text(
                    text = dateStr,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Normal
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = photo.bucketName,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceColorAtElevation(2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.padding(16.dp)
            ) {
                InfoBoxRow(
                    icon = GalleryIcons.Photos,
                    label = "Label",
                    value = photo.displayName
                )
                InfoBoxRow(
                    icon = Icons.Rounded.Info,
                    label = "Path",
                    value = photo.relativePath.ifBlank { photo.bucketName }
                )
                InfoBoxRow(
                    icon = GalleryIcons.Library,
                    label = "Dimensions",
                    value = dimsStr
                )
                if (photo.isVideo && photo.durationLabel.isNotEmpty()) {
                    InfoBoxRow(
                        icon = Icons.Rounded.PlayArrow,
                        label = "Duration",
                        value = photo.durationLabel
                    )
                }
            }
        }
    }
}

@Composable
private fun InfoBoxRow(
    icon: ImageVector,
    label: String,
    value: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(19.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = value,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp
            )
        }
    }
}
