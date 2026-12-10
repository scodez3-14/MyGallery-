package com.fastgallery.app.ui.components

import android.app.Activity
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fastgallery.app.model.AlbumItem
import com.fastgallery.app.model.GalleryTab
import com.fastgallery.app.model.LibrarySection
import com.fastgallery.app.model.PhotoItem
import com.fastgallery.app.ui.GalleryUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryRootScreen(
    state: GalleryUiState,
    onRequestPermission: () -> Unit,
    onSelectTab: (GalleryTab) -> Unit,
    onOpenAlbum: (AlbumItem) -> Unit,
    onCloseAlbum: () -> Unit,
    onOpenLibrarySection: (LibrarySection) -> Unit,
    onCloseLibrarySection: () -> Unit,
    onAuthenticateVault: () -> Unit,
    onCycleColumns: () -> Unit,
    onPinchColumns: (Int) -> Unit,
    onCellSizeComputed: (Int) -> Unit,
    onOpenViewer: (Int) -> Unit,
    onCloseViewer: () -> Unit,
    onPhotoFavoriteChanged: (Long, Boolean) -> Unit,
    onPhotoMovedToTrash: (Long) -> Unit,
    onPhotoRestoredFromTrash: (Long) -> Unit,
    onTrashPhotoDeletedForever: (Long) -> Unit,
    onTrashEmptied: () -> Unit,
    onLockPhoto: (PhotoItem) -> Unit,
    onUnlockLockedPhoto: (PhotoItem, (Boolean) -> Unit) -> Unit,
    onDeleteLegacyLockedPhotoForever: (Long) -> Unit
) {
    if (!state.hasPermission) {
        PermissionOnboardingScreen(
            hasMediaAccess = state.hasPermission,
            hasVideoAccess = state.hasVideoAccess,
            isPartialAccess = state.isPartialAccess,
            canManageMedia = state.canManageMedia,
            isDeviceSecure = state.isDeviceSecure,
            onRequestMediaPermission = onRequestPermission
        )
        return
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showPermissionsSheet by remember { mutableStateOf(false) }
    val photosGridState = rememberLazyGridState()
    val albumsGridState = rememberLazyGridState()
    val albumPhotosGridState = rememberLazyGridState()
    val libraryPhotosGridState = rememberLazyGridState()

    val emptyTrashLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            onTrashEmptied()
            Toast.makeText(context, "Bin emptied", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(state.selectedAlbum?.bucketId) {
        if (state.selectedAlbum != null) {
            albumPhotosGridState.scrollToItem(0)
        }
    }

    LaunchedEffect(state.selectedLibrarySection) {
        if (state.selectedLibrarySection != null) {
            libraryPhotosGridState.scrollToItem(0)
        }
    }

    if (state.viewerStartIndex == null) {
        if (state.selectedAlbum != null) {
            BackHandler { onCloseAlbum() }
        } else if (state.selectedLibrarySection != null) {
            BackHandler { onCloseLibrarySection() }
        }
    }

    val inSubScreen = state.selectedAlbum != null || state.selectedLibrarySection != null
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val topBarHeight = 58.dp
    val bottomBarSpace = if (!inSubScreen) 84.dp else 16.dp

    val hasAccessBanner = state.isPartialAccess || state.needsVideoPermission
    val gridContentPadding = PaddingValues(
        top = statusTop + topBarHeight + if (hasAccessBanner) 40.dp else 0.dp,
        bottom = navBottom + bottomBarSpace
    )

    val surfaceBg = MaterialTheme.colorScheme.surface

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(surfaceBg)
    ) {
        when {
            state.isLoading && state.allPhotos.isEmpty() -> {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize()
                ) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            state.selectedAlbum != null -> {
                if (state.albumTimelineEntries.isEmpty()) {
                    EmptyGalleryState(message = "No photos in ${state.selectedAlbum.name}")
                } else {
                    PhotoTimelineGrid(
                        entries = state.albumTimelineEntries,
                        gridState = albumPhotosGridState,
                        columns = state.gridColumns,
                        contentPadding = gridContentPadding,
                        onCellSizeComputed = onCellSizeComputed,
                        onColumnsPinchChange = onPinchColumns,
                        onPhotoClick = onOpenViewer
                    )
                }
            }

            state.selectedLibrarySection == LibrarySection.FAVORITES -> {
                if (state.favoriteEntries.isEmpty()) {
                    EmptyGalleryState(message = "No favorites yet")
                } else {
                    PhotoTimelineGrid(
                        entries = state.favoriteEntries,
                        gridState = libraryPhotosGridState,
                        columns = state.gridColumns,
                        contentPadding = gridContentPadding,
                        onCellSizeComputed = onCellSizeComputed,
                        onColumnsPinchChange = onPinchColumns,
                        onPhotoClick = onOpenViewer
                    )
                }
            }

            state.selectedLibrarySection == LibrarySection.TRASH -> {
                if (state.trashedEntries.isEmpty()) {
                    EmptyGalleryState(message = "Bin is empty")
                } else {
                    PhotoTimelineGrid(
                        entries = state.trashedEntries,
                        gridState = libraryPhotosGridState,
                        columns = state.gridColumns,
                        contentPadding = gridContentPadding,
                        onCellSizeComputed = onCellSizeComputed,
                        onColumnsPinchChange = onPinchColumns,
                        onPhotoClick = onOpenViewer
                    )
                }
            }

            state.selectedLibrarySection == LibrarySection.LOCKED -> {
                if (!state.isVaultUnlocked) {
                    EmptyGalleryState(message = "Locked")
                } else if (state.lockedEntries.isEmpty()) {
                    EmptyGalleryState(message = "No locked photos")
                } else {
                    PhotoTimelineGrid(
                        entries = state.lockedEntries,
                        gridState = libraryPhotosGridState,
                        columns = state.gridColumns,
                        contentPadding = gridContentPadding,
                        onCellSizeComputed = onCellSizeComputed,
                        onColumnsPinchChange = onPinchColumns,
                        onPhotoClick = onOpenViewer
                    )
                }
            }

            state.activeTab == GalleryTab.PHOTOS -> {
                if (state.timelineEntries.isEmpty()) {
                    EmptyGalleryState(message = "No photos found")
                } else {
                    PhotoTimelineGrid(
                        entries = state.timelineEntries,
                        gridState = photosGridState,
                        columns = state.gridColumns,
                        contentPadding = gridContentPadding,
                        onCellSizeComputed = onCellSizeComputed,
                        onColumnsPinchChange = onPinchColumns,
                        onPhotoClick = onOpenViewer
                    )
                }
            }

            state.activeTab == GalleryTab.ALBUMS -> {
                if (state.albums.isEmpty()) {
                    EmptyGalleryState(message = "No albums found")
                } else {
                    AlbumsGridScreen(
                        albums = state.albums,
                        gridState = albumsGridState,
                        contentPadding = gridContentPadding,
                        onAlbumClick = onOpenAlbum
                    )
                }
            }

            state.activeTab == GalleryTab.LIBRARY -> {
                LibraryScreen(
                    favoritePhotos = state.favoritePhotos,
                    trashedPhotos = state.trashedPhotos,
                    lockedCount = state.lockedPhotos.size,
                    canManageMedia = state.canManageMedia,
                    isPartialAccess = state.isPartialAccess,
                    onOpenSection = { section ->
                        if (section == LibrarySection.LOCKED) {
                            onAuthenticateVault()
                        } else {
                            onOpenLibrarySection(section)
                        }
                    },
                    onOpenPermissions = { showPermissionsSheet = true },
                    contentPadding = gridContentPadding
                )
            }
        }

        // Clean Native Material 3 Top Header
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        0f to surfaceBg.copy(alpha = 0.96f),
                        0.75f to surfaceBg.copy(alpha = 0.86f),
                        1f to Color.Transparent
                    )
                )
                .windowInsetsPadding(WindowInsets.statusBars)
        ) {
            TopHeaderBar(
                state = state,
                onBackClick = {
                    when {
                        state.selectedAlbum != null -> onCloseAlbum()
                        state.selectedLibrarySection != null -> onCloseLibrarySection()
                    }
                },
                onCycleColumns = onCycleColumns,
                onEmptyBin = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && state.trashedPhotos.isNotEmpty()) {
                        if (state.canManageMedia) {
                            val uris = state.trashedPhotos.map { it.contentUri }
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    uris.forEach { uri ->
                                        runCatching { context.contentResolver.delete(uri, null, null) }
                                    }
                                }
                                onTrashEmptied()
                                Toast.makeText(context, "Bin emptied", Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            val pendingIntent = MediaStore.createDeleteRequest(
                                context.contentResolver,
                                state.trashedPhotos.map { it.contentUri }
                            )
                            emptyTrashLauncher.launch(
                                IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                            )
                        }
                    }
                },
                modifier = Modifier.height(topBarHeight)
            )

            if (state.isPartialAccess) {
                AccessBanner(
                    message = "Showing selected media",
                    actionLabel = "Manage",
                    onAction = onRequestPermission
                )
            } else if (state.needsVideoPermission) {
                AccessBanner(
                    message = "Video access not granted",
                    actionLabel = "Allow",
                    onAction = onRequestPermission
                )
            }
        }

        // ReFra-style Material You Floating Navigation Bar
        if (!inSubScreen) {
            FloatingMaterialNavBar(
                activeTab = state.activeTab,
                onSelectTab = onSelectTab,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(bottom = 14.dp)
            )
        }

        // Full-Screen Photo Viewer
        AnimatedVisibility(
            visible = state.viewerStartIndex != null,
            enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.94f, animationSpec = tween(180)),
            exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.94f, animationSpec = tween(160))
        ) {
            val startIdx = state.viewerStartIndex ?: 0
            PhotoViewerScreen(
                photos = state.activeViewerPhotos,
                initialIndex = startIdx,
                gridCellSizePx = state.cellSizePx,
                viewerMode = state.activeViewerMode,
                canManageMedia = state.canManageMedia,
                onClose = onCloseViewer,
                onPhotoFavoriteChanged = onPhotoFavoriteChanged,
                onPhotoMovedToTrash = onPhotoMovedToTrash,
                onPhotoRestoredFromTrash = onPhotoRestoredFromTrash,
                onTrashPhotoDeletedForever = onTrashPhotoDeletedForever,
                onLockPhoto = onLockPhoto,
                onUnlockLockedPhoto = onUnlockLockedPhoto,
                onDeleteLegacyLockedPhotoForever = onDeleteLegacyLockedPhotoForever
            )
        }

        if (showPermissionsSheet) {
            ModalBottomSheet(
                onDismissRequest = { showPermissionsSheet = false }
            ) {
                PermissionsSheetContent(
                    hasMediaAccess = state.hasPermission,
                    hasVideoAccess = state.hasVideoAccess,
                    isPartialAccess = state.isPartialAccess,
                    canManageMedia = state.canManageMedia,
                    isDeviceSecure = state.isDeviceSecure,
                    onRequestMediaPermission = onRequestPermission
                )
            }
        }
    }
}

@Composable
private fun TopHeaderBar(
    state: GalleryUiState,
    onBackClick: () -> Unit,
    onCycleColumns: () -> Unit,
    onEmptyBin: () -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedAlbum = state.selectedAlbum
    val selectedSection = state.selectedLibrarySection
    val showBack = selectedAlbum != null || selectedSection != null

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
    ) {
        if (showBack) {
            IconButton(onClick = onBackClick) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
        } else {
            Spacer(modifier = Modifier.width(6.dp))
        }

        val title = when {
            selectedAlbum != null -> selectedAlbum.name
            selectedSection == LibrarySection.FAVORITES -> "Favorites"
            selectedSection == LibrarySection.TRASH -> "Bin"
            selectedSection == LibrarySection.LOCKED -> "Locked"
            state.activeTab == GalleryTab.PHOTOS -> "Photos"
            state.activeTab == GalleryTab.ALBUMS -> "Albums"
            else -> "Library"
        }

        Text(
            text = title,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 22.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        if (selectedSection == LibrarySection.TRASH && state.trashedPhotos.isNotEmpty()) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onEmptyBin)
            ) {
                Text(
                    text = "Empty",
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
        }

        val showDensityPill = selectedAlbum != null ||
            selectedSection != null ||
            state.activeTab == GalleryTab.PHOTOS
        if (showDensityPill) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceColorAtElevation(4.dp),
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onCycleColumns)
            ) {
                Text(
                    text = "${state.gridColumns}×",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }
    }
}

@Composable
private fun AccessBanner(
    message: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceColorAtElevation(2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Text(
                text = message,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp
            )
            Text(
                text = actionLabel,
                color = MaterialTheme.colorScheme.primary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun FloatingMaterialNavBar(
    activeTab: GalleryTab,
    onSelectTab: (GalleryTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceColorAtElevation(6.dp),
        shadowElevation = 6.dp,
        modifier = modifier
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(6.dp)
        ) {
            NavPillIconItem(
                icon = GalleryIcons.Photos,
                contentDescription = "Photos",
                selected = activeTab == GalleryTab.PHOTOS,
                onClick = { onSelectTab(GalleryTab.PHOTOS) }
            )
            NavPillIconItem(
                icon = GalleryIcons.Albums,
                contentDescription = "Albums",
                selected = activeTab == GalleryTab.ALBUMS,
                onClick = { onSelectTab(GalleryTab.ALBUMS) }
            )
            NavPillIconItem(
                icon = GalleryIcons.Library,
                contentDescription = "Library",
                selected = activeTab == GalleryTab.LIBRARY,
                onClick = { onSelectTab(GalleryTab.LIBRARY) }
            )
        }
    }
}

@Composable
private fun NavPillIconItem(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .clip(CircleShape)
            .background(
                if (selected) MaterialTheme.colorScheme.secondaryContainer
                else Color.Transparent
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (selected) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun EmptyGalleryState(message: String) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.fillMaxSize()
    ) {
        Text(
            text = message,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 15.sp,
            fontWeight = FontWeight.Normal
        )
    }
}
