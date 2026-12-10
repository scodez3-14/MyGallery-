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
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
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
import com.fastgallery.app.data.formatAlbumDateRange
import com.fastgallery.app.model.AlbumItem
import com.fastgallery.app.model.GalleryTab
import com.fastgallery.app.model.LibrarySection
import com.fastgallery.app.model.PhotoItem
import com.fastgallery.app.model.ViewerMode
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
            hasImageAccess = state.hasImageAccess,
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
    var showSearch by remember { mutableStateOf(false) }
    var searchViewerPhotos by remember { mutableStateOf<List<PhotoItem>?>(null) }
    var searchViewerIndex by remember { mutableStateOf<Int?>(null) }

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

    if (state.viewerStartIndex == null && searchViewerIndex == null && !showSearch) {
        if (state.selectedAlbum != null) {
            BackHandler { onCloseAlbum() }
        } else if (state.selectedLibrarySection != null) {
            BackHandler { onCloseLibrarySection() }
        }
    }

    val inSubScreen = state.selectedAlbum != null || state.selectedLibrarySection != null
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val hasAccessBanner = state.isPartialAccess || state.needsVideoPermission
    val topBarHeight = when {
        state.selectedAlbum != null -> 114.dp
        inSubScreen -> 72.dp
        else -> 72.dp
    }
    val bottomBarSpace = if (!inSubScreen) 92.dp else 16.dp

    val gridContentPadding = PaddingValues(
        top = statusTop + topBarHeight + if (hasAccessBanner && !inSubScreen) 40.dp else 0.dp,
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
                    EmptyGalleryState(message = "No media in ${state.selectedAlbum.name}")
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
                    EmptyGalleryState(message = "No locked items")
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
                    EmptyGalleryState(message = "No photos or videos found")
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
                        totalMediaCount = state.allPhotos.size,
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

        // Top Header Layer (ReFra Search Pill + Heart + Settings on main tabs, or Album/Section header)
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        0f to surfaceBg.copy(alpha = 0.96f),
                        0.78f to surfaceBg.copy(alpha = 0.88f),
                        1f to Color.Transparent
                    )
                )
                .windowInsetsPadding(WindowInsets.statusBars)
        ) {
            if (!inSubScreen) {
                ReFraSearchTopBar(
                    onSearchClick = { showSearch = true },
                    onFavoritesClick = {
                        onSelectTab(GalleryTab.LIBRARY)
                        onOpenLibrarySection(LibrarySection.FAVORITES)
                    },
                    onSettingsClick = { showPermissionsSheet = true }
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
            } else {
                SubScreenHeader(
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
                    }
                )
            }
        }

        // ReFra-style Wide Floating Bottom Pill Navigation Bar
        if (!inSubScreen && !showSearch) {
            FloatingReFraNavBar(
                activeTab = state.activeTab,
                onSelectTab = onSelectTab,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 24.dp, vertical = 14.dp)
            )
        }

        // Search Overlay
        AnimatedVisibility(
            visible = showSearch,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(140))
        ) {
            SearchOverlayScreen(
                allPhotos = state.allPhotos,
                gridColumns = state.gridColumns,
                onClose = { showSearch = false },
                onCellSizeComputed = onCellSizeComputed,
                onPinchColumns = onPinchColumns,
                onOpenFilteredPhoto = { list, idx ->
                    searchViewerPhotos = list
                    searchViewerIndex = idx
                }
            )
        }

        // Full-Screen Media Viewer (either main/album/library or search)
        val activeSearchIdx = searchViewerIndex
        val activeSearchList = searchViewerPhotos
        val viewerVisible = state.viewerStartIndex != null || (activeSearchIdx != null && activeSearchList != null)

        AnimatedVisibility(
            visible = viewerVisible,
            enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.94f, animationSpec = tween(180)),
            exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.94f, animationSpec = tween(160))
        ) {
            val photosForViewer = activeSearchList ?: state.activeViewerPhotos
            val startIdx = activeSearchIdx ?: (state.viewerStartIndex ?: 0)
            val mode = if (activeSearchList != null) ViewerMode.NORMAL else state.activeViewerMode

            PhotoViewerScreen(
                photos = photosForViewer,
                initialIndex = startIdx,
                gridCellSizePx = state.cellSizePx,
                viewerMode = mode,
                canManageMedia = state.canManageMedia,
                onClose = {
                    if (activeSearchList != null) {
                        searchViewerIndex = null
                        searchViewerPhotos = null
                    } else {
                        onCloseViewer()
                    }
                },
                onPhotoFavoriteChanged = { id, fav ->
                    onPhotoFavoriteChanged(id, fav)
                    searchViewerPhotos = searchViewerPhotos?.map {
                        if (it.id == id) it.copy(isFavorite = fav) else it
                    }
                },
                onPhotoMovedToTrash = { id ->
                    onPhotoMovedToTrash(id)
                    searchViewerPhotos = searchViewerPhotos?.filterNot { it.id == id }
                    if (searchViewerPhotos?.isEmpty() == true) {
                        searchViewerIndex = null
                        searchViewerPhotos = null
                    }
                },
                onPhotoRestoredFromTrash = onPhotoRestoredFromTrash,
                onTrashPhotoDeletedForever = onTrashPhotoDeletedForever,
                onLockPhoto = { item ->
                    onLockPhoto(item)
                    searchViewerPhotos = searchViewerPhotos?.filterNot { it.id == item.id }
                    if (searchViewerPhotos?.isEmpty() == true) {
                        searchViewerIndex = null
                        searchViewerPhotos = null
                    }
                },
                onUnlockLockedPhoto = onUnlockLockedPhoto,
                onDeleteLegacyLockedPhotoForever = onDeleteLegacyLockedPhotoForever
            )
        }

        if (showPermissionsSheet) {
            ModalBottomSheet(
                onDismissRequest = { showPermissionsSheet = false }
            ) {
                PermissionsSheetContent(
                    hasImageAccess = state.hasImageAccess,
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
private fun ReFraSearchTopBar(
    onSearchClick: () -> Unit,
    onFavoritesClick: () -> Unit,
    onSettingsClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceColorAtElevation(4.dp).copy(alpha = 0.92f),
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .clip(CircleShape)
                .clickable(onClick = onSearchClick)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 18.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Search",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "Search",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 15.sp
                )
            }
        }

        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable(onClick = onFavoritesClick)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Favorite,
                    contentDescription = "Favorites",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.tertiaryContainer,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onSettingsClick)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "Permissions",
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun SubScreenHeader(
    state: GalleryUiState,
    onBackClick: () -> Unit,
    onCycleColumns: () -> Unit,
    onEmptyBin: () -> Unit
) {
    val selectedAlbum = state.selectedAlbum
    val selectedSection = state.selectedLibrarySection

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceColorAtElevation(4.dp),
                modifier = Modifier.size(44.dp)
            ) {
                IconButton(onClick = onBackClick) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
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
                }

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

        Spacer(modifier = Modifier.height(10.dp))

        val title = when {
            selectedAlbum != null -> selectedAlbum.name
            selectedSection == LibrarySection.FAVORITES -> "Favorites"
            selectedSection == LibrarySection.TRASH -> "Bin"
            selectedSection == LibrarySection.LOCKED -> "Locked"
            else -> ""
        }

        Text(
            text = title,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 26.sp,
            fontWeight = FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        if (selectedAlbum != null) {
            val range = remember(selectedAlbum.oldestTimestampMs, selectedAlbum.latestTimestampMs) {
                formatAlbumDateRange(selectedAlbum.oldestTimestampMs, selectedAlbum.latestTimestampMs)
            }
            if (range.isNotEmpty()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = range,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    letterSpacing = 0.8.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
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
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceColorAtElevation(3.dp),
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
private fun FloatingReFraNavBar(
    activeTab: GalleryTab,
    onSelectTab: (GalleryTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceColorAtElevation(6.dp).copy(alpha = 0.94f),
        shadowElevation = 6.dp,
        modifier = modifier.height(62.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxSize()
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
            .size(width = 60.dp, height = 34.dp)
            .clip(CircleShape)
            .background(
                if (selected) MaterialTheme.colorScheme.secondaryContainer
                else Color.Transparent
            )
            .clickable(onClick = onClick)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (selected) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(21.dp)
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
