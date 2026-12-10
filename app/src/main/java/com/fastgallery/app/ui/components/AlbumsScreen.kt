package com.fastgallery.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.fastgallery.app.data.formatFileSize
import com.fastgallery.app.image.ThumbnailRequest
import com.fastgallery.app.image.thumbnailCacheKey
import com.fastgallery.app.model.AlbumItem

private enum class AlbumSortMode(val label: String) {
    DATE("Date"),
    COUNT("Count"),
    NAME("Name")
}

@Composable
fun AlbumsGridScreen(
    albums: List<AlbumItem>,
    totalMediaCount: Int,
    gridState: LazyGridState,
    contentPadding: PaddingValues,
    onAlbumClick: (AlbumItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    var sortMode by remember { mutableStateOf(AlbumSortMode.DATE) }
    var columns by remember { mutableStateOf(2) }

    val sortedAlbums = remember(albums, sortMode) {
        when (sortMode) {
            AlbumSortMode.DATE -> albums.sortedByDescending { it.latestTimestampMs }
            AlbumSortMode.COUNT -> albums.sortedByDescending { it.count }
            AlbumSortMode.NAME -> albums.sortedBy { it.name.lowercase() }
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val coverSizePx = remember(maxWidth, columns) {
            with(density) { ((maxWidth - 48.dp) / columns).toPx().toInt().coerceIn(220, 640) }
        }

        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(columns),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = contentPadding.calculateTopPadding() + 4.dp,
                bottom = contentPadding.calculateBottomPadding() + 18.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item(key = "albums_toolbar", span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp)
                ) {
                    Text(
                        text = "${columns}× Grid",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { columns = if (columns == 2) 3 else 2 }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    )

                    Text(
                        text = "${sortMode.label}  ⌄",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                sortMode = when (sortMode) {
                                    AlbumSortMode.DATE -> AlbumSortMode.COUNT
                                    AlbumSortMode.COUNT -> AlbumSortMode.NAME
                                    AlbumSortMode.NAME -> AlbumSortMode.DATE
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
            }

            items(
                items = sortedAlbums,
                key = { it.bucketId },
                contentType = { 0 }
            ) { album ->
                AlbumCard(
                    album = album,
                    coverSizePx = coverSizePx,
                    onClick = { onAlbumClick(album) }
                )
            }

            item(key = "albums_footer", span = { GridItemSpan(maxLineSpan) }) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 8.dp)
                ) {
                    Text(
                        text = "$totalMediaCount Images & Videos",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun AlbumCard(
    album: AlbumItem,
    coverSizePx: Int,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val request = remember(album.bucketId, album.coverUri, coverSizePx, album.coverIsVideo) {
        val key = thumbnailCacheKey(album.coverUri, coverSizePx)
        ImageRequest.Builder(context)
            .data(ThumbnailRequest(album.coverUri, coverSizePx, isVideo = album.coverIsVideo))
            .memoryCacheKey(key)
            .diskCacheKey(key)
            .size(coverSizePx)
            .precision(Precision.INEXACT)
            .allowHardware(true)
            .crossfade(false)
            .build()
    }
    val sizeText = remember(album.totalSizeBytes) { formatFileSize(album.totalSizeBytes) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            AsyncImage(
                model = request,
                contentDescription = album.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = album.name,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp)
        )

        Text(
            text = "${album.count} ${if (album.count == 1) "item" else "items"} ($sizeText)",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp)
        )
    }
}
