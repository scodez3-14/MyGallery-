package com.fastgallery.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fastgallery.app.model.LibrarySection
import com.fastgallery.app.model.PhotoItem

@Composable
fun LibraryScreen(
    favoritePhotos: List<PhotoItem>,
    trashedPhotos: List<PhotoItem>,
    lockedCount: Int,
    canManageMedia: Boolean,
    isPartialAccess: Boolean,
    onOpenSection: (LibrarySection) -> Unit,
    onOpenPermissions: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 10.dp,
            bottom = contentPadding.calculateBottomPadding() + 16.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize()
    ) {
        item(key = "row1") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                LibraryTileCard(
                    title = "Favorites",
                    subtitle = "${favoritePhotos.size} ${if (favoritePhotos.size == 1) "item" else "items"}",
                    icon = Icons.Rounded.Favorite,
                    badgeBg = MaterialTheme.colorScheme.primaryContainer,
                    badgeTint = MaterialTheme.colorScheme.onPrimaryContainer,
                    onClick = { onOpenSection(LibrarySection.FAVORITES) },
                    modifier = Modifier.weight(1f)
                )

                LibraryTileCard(
                    title = "Bin",
                    subtitle = "${trashedPhotos.size} ${if (trashedPhotos.size == 1) "item" else "items"}",
                    icon = Icons.Rounded.Delete,
                    badgeBg = MaterialTheme.colorScheme.secondaryContainer,
                    badgeTint = MaterialTheme.colorScheme.onSecondaryContainer,
                    onClick = { onOpenSection(LibrarySection.TRASH) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item(key = "row2") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                LibraryTileCard(
                    title = "Locked",
                    subtitle = if (lockedCount == 0) {
                        "Device lock"
                    } else {
                        "$lockedCount ${if (lockedCount == 1) "item" else "items"}"
                    },
                    icon = GalleryIcons.Lock,
                    badgeBg = MaterialTheme.colorScheme.tertiaryContainer,
                    badgeTint = MaterialTheme.colorScheme.onTertiaryContainer,
                    onClick = { onOpenSection(LibrarySection.LOCKED) },
                    modifier = Modifier.weight(1f)
                )

                LibraryTileCard(
                    title = "Permissions",
                    subtitle = when {
                        isPartialAccess -> "Limited access"
                        canManageMedia -> "Full management"
                        else -> "Manage access"
                    },
                    icon = Icons.Rounded.Check,
                    badgeBg = MaterialTheme.colorScheme.surfaceVariant,
                    badgeTint = MaterialTheme.colorScheme.onSurfaceVariant,
                    onClick = onOpenPermissions,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun LibraryTileCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    badgeBg: Color,
    badgeTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(20.dp)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceColorAtElevation(2.dp),
        modifier = modifier
            .clip(shape)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(badgeBg)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = badgeTint,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = title,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = subtitle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp
            )
        }
    }
}
