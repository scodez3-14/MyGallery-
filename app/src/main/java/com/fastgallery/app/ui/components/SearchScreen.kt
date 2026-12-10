package com.fastgallery.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.fastgallery.app.image.ThumbnailRequest
import com.fastgallery.app.image.thumbnailCacheKey
import com.fastgallery.app.model.PhotoItem
import com.fastgallery.app.model.TimelineEntry

@Composable
fun SearchOverlayScreen(
    allPhotos: List<PhotoItem>,
    gridColumns: Int,
    onClose: () -> Unit,
    onCellSizeComputed: (Int) -> Unit,
    onPinchColumns: (Int) -> Unit,
    onOpenFilteredPhoto: (filteredList: List<PhotoItem>, index: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var query by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf<String?>(null) }
    val focusRequester = remember { FocusRequester() }
    val gridState = rememberLazyGridState()

    BackHandler {
        if (activeFilter != null || query.isNotEmpty()) {
            query = ""
            activeFilter = null
        } else {
            onClose()
        }
    }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    val filteredPhotos = remember(allPhotos, query, activeFilter) {
        val q = query.trim().lowercase()
        when {
            activeFilter == "Videos" -> allPhotos.filter { it.isVideo }
            activeFilter == "Images" -> allPhotos.filter { !it.isVideo }
            activeFilter == "Favorites" -> allPhotos.filter { it.isFavorite }
            activeFilter == "Screenshots" -> allPhotos.filter {
                it.bucketName.contains("screenshot", ignoreCase = true)
            }
            q.isNotEmpty() -> allPhotos.filter {
                it.displayName.contains(q, ignoreCase = true) ||
                    it.bucketName.contains(q, ignoreCase = true) ||
                    it.mimeType.contains(q, ignoreCase = true)
            }
            else -> emptyList()
        }
    }

    val filteredEntries = remember(filteredPhotos) {
        filteredPhotos.mapIndexed { idx, photo ->
            TimelineEntry.Photo(photo = photo, flatIndex = idx)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        // ReFra-style Search Input Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceColorAtElevation(4.dp),
                modifier = Modifier.size(44.dp)
            ) {
                IconButton(
                    onClick = {
                        if (activeFilter != null || query.isNotEmpty()) {
                            query = ""
                            activeFilter = null
                        } else {
                            onClose()
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier.weight(1f)
            ) {
                if (query.isEmpty() && activeFilter == null) {
                    Text(
                        text = "Search images & videos",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 17.sp
                    )
                }
                BasicTextField(
                    value = activeFilter ?: query,
                    onValueChange = {
                        activeFilter = null
                        query = it
                    },
                    singleLine = true,
                    textStyle = TextStyle(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 17.sp
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                )
            }

            if (query.isNotEmpty() || activeFilter != null) {
                IconButton(
                    onClick = {
                        query = ""
                        activeFilter = null
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (query.isBlank() && activeFilter == null) {
            val imageCover = remember(allPhotos) { allPhotos.firstOrNull { !it.isVideo } }
            val videoCover = remember(allPhotos) { allPhotos.firstOrNull { it.isVideo } }
            val imageCount = remember(allPhotos) { allPhotos.count { !it.isVideo } }
            val videoCount = remember(allPhotos) { allPhotos.count { it.isVideo } }

            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item(key = "suggestions") {
                    Column {
                        Text(
                            text = "Suggestions",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(start = 4.dp, bottom = 10.dp)
                        )

                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceColorAtElevation(2.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column {
                                SuggestionRow(
                                    icon = GalleryIcons.Photos,
                                    label = "Screenshots",
                                    onClick = { activeFilter = "Screenshots" }
                                )
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                                SuggestionRow(
                                    icon = Icons.Rounded.PlayArrow,
                                    label = "Videos",
                                    onClick = { activeFilter = "Videos" }
                                )
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                                SuggestionRow(
                                    icon = Icons.Rounded.Favorite,
                                    label = "Favorites",
                                    onClick = { activeFilter = "Favorites" }
                                )
                            }
                        }
                    }
                }

                item(key = "media_types") {
                    Column {
                        Text(
                            text = "Media Types",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(start = 4.dp, bottom = 10.dp)
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            MediaTypeCoverCard(
                                title = "Images",
                                count = imageCount,
                                cover = imageCover,
                                onClick = { activeFilter = "Images" },
                                modifier = Modifier.weight(1f)
                            )
                            MediaTypeCoverCard(
                                title = "Videos",
                                count = videoCount,
                                cover = videoCover,
                                onClick = { activeFilter = "Videos" },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        } else if (filteredEntries.isEmpty()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                Text(
                    text = "No matching photos or videos",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 14.sp
                )
            }
        } else {
            PhotoTimelineGrid(
                entries = filteredEntries,
                gridState = gridState,
                columns = gridColumns,
                contentPadding = PaddingValues(bottom = 16.dp),
                onCellSizeComputed = onCellSizeComputed,
                onColumnsPinchChange = onPinchColumns,
                onPhotoClick = { idx -> onOpenFilteredPhoto(filteredPhotos, idx) }
            )
        }
    }
}

@Composable
private fun SuggestionRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 15.sp,
            fontWeight = FontWeight.Normal
        )
    }
}

@Composable
private fun MediaTypeCoverCard(
    title: String,
    count: Int,
    cover: PhotoItem?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(18.dp)

    Box(
        modifier = modifier
            .aspectRatio(0.76f)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
    ) {
        if (cover != null) {
            val request = remember(cover.id) {
                val sizePx = 400
                val key = thumbnailCacheKey(cover.contentUri, sizePx)
                ImageRequest.Builder(context)
                    .data(ThumbnailRequest(cover.contentUri, sizePx, isVideo = cover.isVideo))
                    .memoryCacheKey(key)
                    .diskCacheKey(key)
                    .size(sizePx)
                    .precision(Precision.INEXACT)
                    .allowHardware(true)
                    .crossfade(false)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.5f to Color.Transparent,
                        1.0f to Color(0xCC000000)
                    )
                )
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 14.dp)
        ) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "$count items",
                color = Color(0xCCFFFFFF),
                fontSize = 12.sp
            )
        }
    }
}
