package com.fastgallery.app.ui

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fastgallery.app.data.LockedVaultRepository
import com.fastgallery.app.data.MediaStoreRepository
import com.fastgallery.app.data.PermissionHelper
import com.fastgallery.app.data.PermissionStatus
import com.fastgallery.app.model.AlbumItem
import com.fastgallery.app.model.GalleryTab
import com.fastgallery.app.model.LibrarySection
import com.fastgallery.app.model.PhotoItem
import com.fastgallery.app.model.TimelineEntry
import com.fastgallery.app.model.ViewerMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
data class GalleryUiState(
    val hasPermission: Boolean = false,
    val hasImageAccess: Boolean = false,
    val hasVideoAccess: Boolean = false,
    val isPartialAccess: Boolean = false,
    val needsVideoPermission: Boolean = false,
    val canManageMedia: Boolean = false,
    val isDeviceSecure: Boolean = false,
    val isLoading: Boolean = false,
    val allPhotos: List<PhotoItem> = emptyList(),
    val timelineEntries: List<TimelineEntry> = emptyList(),
    val albums: List<AlbumItem> = emptyList(),
    val selectedAlbum: AlbumItem? = null,
    val albumPhotos: List<PhotoItem> = emptyList(),
    val albumTimelineEntries: List<TimelineEntry> = emptyList(),
    val favoritePhotos: List<PhotoItem> = emptyList(),
    val favoriteEntries: List<TimelineEntry> = emptyList(),
    val trashedPhotos: List<PhotoItem> = emptyList(),
    val trashedEntries: List<TimelineEntry> = emptyList(),
    val lockedPhotos: List<PhotoItem> = emptyList(),
    val lockedEntries: List<TimelineEntry> = emptyList(),
    val selectedLibrarySection: LibrarySection? = null,
    val isVaultUnlocked: Boolean = false,
    val activeTab: GalleryTab = GalleryTab.PHOTOS,
    val gridColumns: Int = 4,
    val viewerStartIndex: Int? = null,
    val cellSizePx: Int = 320
) {
    val activeViewerPhotos: List<PhotoItem>
        get() = when {
            selectedLibrarySection == LibrarySection.FAVORITES -> favoritePhotos
            selectedLibrarySection == LibrarySection.TRASH -> trashedPhotos
            selectedLibrarySection == LibrarySection.LOCKED -> lockedPhotos
            selectedAlbum != null -> albumPhotos
            else -> allPhotos
        }

    val activeViewerMode: ViewerMode
        get() = when (selectedLibrarySection) {
            LibrarySection.TRASH -> ViewerMode.TRASH
            LibrarySection.LOCKED -> ViewerMode.LOCKED
            else -> ViewerMode.NORMAL
        }
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class GalleryViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = MediaStoreRepository(application)
    private val vaultRepository = LockedVaultRepository(application)

    private val initialPerms = PermissionHelper.checkStatus(application)
    private val _uiState = MutableStateFlow(
        GalleryUiState(
            hasPermission = initialPerms.hasMediaAccess,
            hasImageAccess = initialPerms.hasImageAccess,
            hasVideoAccess = initialPerms.hasVideoAccess,
            isPartialAccess = initialPerms.isPartialAccess,
            needsVideoPermission = initialPerms.needsVideoPermission,
            canManageMedia = initialPerms.canManageMedia,
            isDeviceSecure = initialPerms.isDeviceSecure,
            isLoading = initialPerms.hasMediaAccess
        )
    )
    val uiState: StateFlow<GalleryUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null
    private var observerStarted = false

    init {
        if (initialPerms.hasMediaAccess) {
            loadAllLibraryData()
            startMediaObserver()
        }
    }

    fun updatePermissionStatus(status: PermissionStatus) {
        val prev = _uiState.value
        val mediaChanged = prev.hasPermission != status.hasMediaAccess ||
            prev.hasImageAccess != status.hasImageAccess ||
            prev.hasVideoAccess != status.hasVideoAccess ||
            prev.isPartialAccess != status.isPartialAccess
        _uiState.update {
            it.copy(
                hasPermission = status.hasMediaAccess,
                hasImageAccess = status.hasImageAccess,
                hasVideoAccess = status.hasVideoAccess,
                isPartialAccess = status.isPartialAccess,
                needsVideoPermission = status.needsVideoPermission,
                canManageMedia = status.canManageMedia,
                isDeviceSecure = status.isDeviceSecure
            )
        }

        if (status.hasMediaAccess && (mediaChanged || (prev.allPhotos.isEmpty() && loadJob == null))) {
            loadAllLibraryData()
            startMediaObserver()
        }
    }

    private fun startMediaObserver() {
        if (observerStarted) return
        observerStarted = true
        viewModelScope.launch {
            repository.observeMediaChanges()
                .debounce(400L)
                .collect {
                    if (_uiState.value.hasPermission) {
                        loadAllLibraryData()
                    }
                }
        }
    }

    private fun loadAllLibraryData() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = it.allPhotos.isEmpty()) }

            val stateSnapshot = _uiState.value
            val lockedIds = vaultRepository.getLockedIds()
            val legacyLocked = vaultRepository.loadLegacyFileVaultPhotos()
            val trashedList = repository.loadTrashedMedia(
                includeImages = stateSnapshot.hasImageAccess,
                includeVideos = stateSnapshot.hasVideoAccess
            )
            val trashedEntries = repository.buildTimelineEntries(trashedList)

            repository.loadMediaProgressive(
                includeImages = stateSnapshot.hasImageAccess,
                includeVideos = stateSnapshot.hasVideoAccess
            ).collect { rawPhotos ->
                val publicPhotos: List<PhotoItem>
                val lockedFromMedia: List<PhotoItem>
                if (lockedIds.isEmpty()) {
                    publicPhotos = rawPhotos
                    lockedFromMedia = emptyList()
                } else {
                    publicPhotos = withContext(Dispatchers.Default) {
                        rawPhotos.filter { it.id !in lockedIds }
                    }
                    lockedFromMedia = withContext(Dispatchers.Default) {
                        rawPhotos.filter { it.id in lockedIds }.map { it.copy(isLocked = true) }
                    }
                }

                val combinedLocked = if (legacyLocked.isEmpty()) {
                    lockedFromMedia
                } else {
                    (lockedFromMedia + legacyLocked).sortedByDescending { it.dateTakenMs }
                }
                val lockedEntries = repository.buildTimelineEntries(combinedLocked)

                val entries = repository.buildTimelineEntries(publicPhotos)
                val albums = repository.buildAlbums(publicPhotos)
                val favPhotos = withContext(Dispatchers.Default) { publicPhotos.filter { it.isFavorite } }
                val favEntries = repository.buildTimelineEntries(favPhotos)

                val currentAlbum = _uiState.value.selectedAlbum
                val albumPhotos: List<PhotoItem>
                val albumEntries: List<TimelineEntry>
                if (currentAlbum != null) {
                    albumPhotos = withContext(Dispatchers.Default) {
                        publicPhotos.filter { it.bucketId == currentAlbum.bucketId }
                    }
                    albumEntries = repository.buildTimelineEntries(albumPhotos)
                } else {
                    albumPhotos = emptyList()
                    albumEntries = emptyList()
                }

                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        allPhotos = publicPhotos,
                        timelineEntries = entries,
                        albums = albums,
                        albumPhotos = albumPhotos,
                        albumTimelineEntries = albumEntries,
                        favoritePhotos = favPhotos,
                        favoriteEntries = favEntries,
                        trashedPhotos = trashedList,
                        trashedEntries = trashedEntries,
                        lockedPhotos = combinedLocked,
                        lockedEntries = lockedEntries
                    )
                }
            }
        }
    }

    fun selectTab(tab: GalleryTab) {
        _uiState.update {
            it.copy(
                activeTab = tab,
                selectedAlbum = if (tab != GalleryTab.ALBUMS) null else it.selectedAlbum,
                selectedLibrarySection = if (tab != GalleryTab.LIBRARY) null else it.selectedLibrarySection
            )
        }
    }

    fun openAlbum(album: AlbumItem) {
        viewModelScope.launch {
            val filtered = withContext(Dispatchers.Default) {
                _uiState.value.allPhotos.filter { it.bucketId == album.bucketId }
            }
            val entries = repository.buildTimelineEntries(filtered)
            _uiState.update {
                it.copy(
                    selectedAlbum = album,
                    albumPhotos = filtered,
                    albumTimelineEntries = entries
                )
            }
        }
    }

    fun closeAlbum() {
        _uiState.update {
            it.copy(
                selectedAlbum = null,
                albumPhotos = emptyList(),
                albumTimelineEntries = emptyList()
            )
        }
    }

    fun openLibrarySection(section: LibrarySection) {
        _uiState.update { it.copy(selectedLibrarySection = section) }
        if (section == LibrarySection.TRASH) {
            refreshTrash()
        }
    }

    fun closeLibrarySection() {
        _uiState.update {
            it.copy(
                selectedLibrarySection = null,
                isVaultUnlocked = false
            )
        }
    }

    fun onVaultAuthenticated() {
        _uiState.update {
            it.copy(
                isVaultUnlocked = true,
                selectedLibrarySection = LibrarySection.LOCKED
            )
        }
    }

    fun lockVault() {
        _uiState.update { state ->
            val closeLockedViewer = state.selectedLibrarySection == LibrarySection.LOCKED
            state.copy(
                isVaultUnlocked = false,
                selectedLibrarySection = if (closeLockedViewer) null else state.selectedLibrarySection,
                viewerStartIndex = if (closeLockedViewer) null else state.viewerStartIndex
            )
        }
    }

    private fun refreshTrash() {
        viewModelScope.launch {
            val stateSnapshot = _uiState.value
            val trashedList = repository.loadTrashedMedia(
                includeImages = stateSnapshot.hasImageAccess,
                includeVideos = stateSnapshot.hasVideoAccess
            )
            val trashedEntries = repository.buildTimelineEntries(trashedList)
            _uiState.update {
                it.copy(trashedPhotos = trashedList, trashedEntries = trashedEntries)
            }
        }
    }

    fun setGridColumns(columns: Int) {
        val clamped = columns.coerceIn(2, 5)
        if (clamped != _uiState.value.gridColumns) {
            _uiState.update { it.copy(gridColumns = clamped) }
        }
    }

    fun cycleGridColumns() {
        val next = when (_uiState.value.gridColumns) {
            2 -> 3
            3 -> 4
            4 -> 5
            else -> 2
        }
        _uiState.update { it.copy(gridColumns = next) }
    }

    fun updateCellSizePx(sizePx: Int) {
        if (sizePx > 0 && sizePx != _uiState.value.cellSizePx) {
            _uiState.update { it.copy(cellSizePx = sizePx) }
        }
    }

    fun openViewer(flatIndex: Int) {
        _uiState.update { it.copy(viewerStartIndex = flatIndex) }
    }

    fun closeViewer() {
        _uiState.update { it.copy(viewerStartIndex = null) }
    }

    fun onPhotoFavoriteChanged(photoId: Long, isFavorite: Boolean) {
        viewModelScope.launch {
            val current = _uiState.value
            val updatedAll = withContext(Dispatchers.Default) {
                current.allPhotos.map {
                    if (it.id == photoId) it.copy(isFavorite = isFavorite) else it
                }
            }
            applyUpdatedPublicPhotos(updatedAll)
        }
    }

    fun onPhotoMovedToTrash(photoId: Long) {
        viewModelScope.launch {
            val current = _uiState.value
            val target = current.allPhotos.firstOrNull { it.id == photoId }
                ?: current.lockedPhotos.firstOrNull { it.id == photoId }

            vaultRepository.unlockPhotoId(photoId)

            val updatedAll = withContext(Dispatchers.Default) {
                current.allPhotos.filterNot { it.id == photoId }
            }
            applyUpdatedPublicPhotos(updatedAll)

            val updatedLocked = withContext(Dispatchers.Default) {
                current.lockedPhotos.filterNot { it.id == photoId }
            }
            val lockedEntries = repository.buildTimelineEntries(updatedLocked)

            if (target != null) {
                val updatedTrash = listOf(target.copy(isTrashed = true, isLocked = false)) + current.trashedPhotos
                val trashEntries = repository.buildTimelineEntries(updatedTrash)
                _uiState.update { state ->
                    state.copy(
                        trashedPhotos = updatedTrash,
                        trashedEntries = trashEntries,
                        lockedPhotos = updatedLocked,
                        lockedEntries = lockedEntries,
                        viewerStartIndex = if (updatedLocked.isEmpty() && state.selectedLibrarySection == LibrarySection.LOCKED) {
                            null
                        } else {
                            state.viewerStartIndex
                        }
                    )
                }
            }
            refreshTrash()
        }
    }

    fun onPhotoRestoredFromTrash(photoId: Long) {
        viewModelScope.launch {
            val current = _uiState.value
            val updatedTrash = withContext(Dispatchers.Default) {
                current.trashedPhotos.filterNot { it.id == photoId }
            }
            val trashEntries = repository.buildTimelineEntries(updatedTrash)
            _uiState.update { state ->
                state.copy(
                    trashedPhotos = updatedTrash,
                    trashedEntries = trashEntries,
                    viewerStartIndex = if (updatedTrash.isEmpty() && state.selectedLibrarySection == LibrarySection.TRASH) {
                        null
                    } else {
                        state.viewerStartIndex
                    }
                )
            }
            loadAllLibraryData()
        }
    }

    fun onTrashPhotoDeletedForever(photoId: Long) {
        viewModelScope.launch {
            val current = _uiState.value
            val updatedTrash = withContext(Dispatchers.Default) {
                current.trashedPhotos.filterNot { it.id == photoId }
            }
            val trashEntries = repository.buildTimelineEntries(updatedTrash)
            _uiState.update { state ->
                state.copy(
                    trashedPhotos = updatedTrash,
                    trashedEntries = trashEntries,
                    viewerStartIndex = if (updatedTrash.isEmpty() && state.selectedLibrarySection == LibrarySection.TRASH) {
                        null
                    } else {
                        state.viewerStartIndex
                    }
                )
            }
        }
    }

    fun onTrashEmptied() {
        _uiState.update {
            it.copy(
                trashedPhotos = emptyList(),
                trashedEntries = emptyList(),
                viewerStartIndex = if (it.selectedLibrarySection == LibrarySection.TRASH) null else it.viewerStartIndex
            )
        }
    }

    fun lockPhoto(photo: PhotoItem) {
        viewModelScope.launch {
            vaultRepository.lockPhotoId(photo.id)
            val updatedAll = withContext(Dispatchers.Default) {
                _uiState.value.allPhotos.filterNot { it.id == photo.id }
            }
            applyUpdatedPublicPhotos(updatedAll)
            val updatedLocked = (listOf(photo.copy(isLocked = true)) + _uiState.value.lockedPhotos)
                .distinctBy { it.id }
                .sortedByDescending { it.dateTakenMs }
            val lockedEntries = repository.buildTimelineEntries(updatedLocked)
            _uiState.update {
                it.copy(lockedPhotos = updatedLocked, lockedEntries = lockedEntries)
            }
        }
    }

    fun unlockLockedPhoto(photo: PhotoItem, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = if (photo.id < 0L) {
                vaultRepository.unlockLegacyPhotoToMediaStore(photo)
            } else {
                vaultRepository.unlockPhotoId(photo.id)
                true
            }
            if (ok) {
                val updatedLocked = withContext(Dispatchers.Default) {
                    _uiState.value.lockedPhotos.filterNot { it.id == photo.id }
                }
                val lockedEntries = repository.buildTimelineEntries(updatedLocked)
                _uiState.update { state ->
                    state.copy(
                        lockedPhotos = updatedLocked,
                        lockedEntries = lockedEntries,
                        viewerStartIndex = if (updatedLocked.isEmpty() && state.selectedLibrarySection == LibrarySection.LOCKED) {
                            null
                        } else {
                            state.viewerStartIndex
                        }
                    )
                }
                loadAllLibraryData()
            }
            onResult(ok)
        }
    }

    fun deleteLegacyLockedPhotoForever(photoId: Long) {
        viewModelScope.launch {
            vaultRepository.removeLegacyLockedPhoto(photoId)
            val updatedLocked = withContext(Dispatchers.Default) {
                _uiState.value.lockedPhotos.filterNot { it.id == photoId }
            }
            val lockedEntries = repository.buildTimelineEntries(updatedLocked)
            _uiState.update { state ->
                state.copy(
                    lockedPhotos = updatedLocked,
                    lockedEntries = lockedEntries,
                    viewerStartIndex = if (updatedLocked.isEmpty() && state.selectedLibrarySection == LibrarySection.LOCKED) {
                        null
                    } else {
                        state.viewerStartIndex
                    }
                )
            }
        }
    }

    private suspend fun applyUpdatedPublicPhotos(updatedAll: List<PhotoItem>) {
        val updatedEntries = repository.buildTimelineEntries(updatedAll)
        val updatedAlbums = repository.buildAlbums(updatedAll)
        val updatedFavs = withContext(Dispatchers.Default) { updatedAll.filter { it.isFavorite } }
        val updatedFavEntries = repository.buildTimelineEntries(updatedFavs)

        val current = _uiState.value
        val updatedAlbumPhotos = if (current.selectedAlbum != null) {
            withContext(Dispatchers.Default) {
                updatedAll.filter { it.bucketId == current.selectedAlbum.bucketId }
            }
        } else emptyList()
        val updatedAlbumEntries = if (current.selectedAlbum != null) {
            repository.buildTimelineEntries(updatedAlbumPhotos)
        } else emptyList()

        _uiState.update { state ->
            val currentViewerCount = when {
                state.selectedLibrarySection == LibrarySection.FAVORITES -> updatedFavs.size
                state.selectedAlbum != null -> updatedAlbumPhotos.size
                state.selectedLibrarySection == null -> updatedAll.size
                else -> state.activeViewerPhotos.size
            }
            state.copy(
                allPhotos = updatedAll,
                timelineEntries = updatedEntries,
                albums = updatedAlbums,
                albumPhotos = updatedAlbumPhotos,
                albumTimelineEntries = updatedAlbumEntries,
                favoritePhotos = updatedFavs,
                favoriteEntries = updatedFavEntries,
                viewerStartIndex = if (currentViewerCount == 0) null else state.viewerStartIndex
            )
        }
    }
}
