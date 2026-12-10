package com.fastgallery.app.model

import android.net.Uri
import androidx.compose.runtime.Immutable

@Immutable
data class PhotoItem(
    val id: Long,
    val contentUri: Uri,
    val displayName: String,
    val dateModifiedSec: Long,
    val dateTakenMs: Long,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val mimeType: String,
    val bucketId: Long,
    val bucketName: String,
    val relativePath: String,
    val dayKey: Long,
    val dayLabel: String,
    val monthLabel: String,
    val isFavorite: Boolean = false,
    val isTrashed: Boolean = false,
    val isLocked: Boolean = false,
    val isVideo: Boolean = false,
    val durationMs: Long = 0L,
    val durationLabel: String = ""
)

@Immutable
data class AlbumItem(
    val bucketId: Long,
    val name: String,
    val coverUri: Uri,
    val coverIsVideo: Boolean = false,
    val count: Int,
    val totalSizeBytes: Long = 0L,
    val latestTimestampMs: Long,
    val oldestTimestampMs: Long = latestTimestampMs
)

@Immutable
sealed interface TimelineEntry {
    val stableKey: String
    val monthLabel: String

    @Immutable
    data class Header(
        override val stableKey: String,
        val title: String,
        val count: Int,
        override val monthLabel: String
    ) : TimelineEntry

    @Immutable
    data class Photo(
        val photo: PhotoItem,
        val flatIndex: Int
    ) : TimelineEntry {
        override val stableKey: String get() = "p_${photo.id}"
        override val monthLabel: String get() = photo.monthLabel
    }
}

enum class GalleryTab {
    PHOTOS,
    ALBUMS,
    LIBRARY
}

enum class LibrarySection {
    FAVORITES,
    TRASH,
    LOCKED
}

enum class ViewerMode {
    NORMAL,
    TRASH,
    LOCKED
}
