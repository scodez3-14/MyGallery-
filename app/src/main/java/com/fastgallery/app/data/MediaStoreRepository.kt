package com.fastgallery.app.data

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import com.fastgallery.app.model.AlbumItem
import com.fastgallery.app.model.PhotoItem
import com.fastgallery.app.model.TimelineEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class DateLabelFormatter {
    private val cal = Calendar.getInstance()
    private val nowYear = cal.get(Calendar.YEAR)
    private val nowDayOfYear = cal.get(Calendar.DAY_OF_YEAR)

    private val yesterdayYear: Int
    private val yesterdayDayOfYear: Int

    init {
        cal.add(Calendar.DAY_OF_YEAR, -1)
        yesterdayYear = cal.get(Calendar.YEAR)
        yesterdayDayOfYear = cal.get(Calendar.DAY_OF_YEAR)
    }

    private val sameYearFmt = SimpleDateFormat("EEE, MMM d", Locale.getDefault())
    private val otherYearFmt = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
    private val monthFmt = SimpleDateFormat("MMM yyyy", Locale.getDefault())
    private val reusableDate = Date()

    private val dayLabelCache = HashMap<Long, String>(128)
    private val monthLabelCache = HashMap<Long, String>(128)

    data class Labels(
        val dayKey: Long,
        val dayLabel: String,
        val monthLabel: String
    )

    fun format(timestampMs: Long): Labels {
        cal.timeInMillis = timestampMs
        val year = cal.get(Calendar.YEAR)
        val dayOfYear = cal.get(Calendar.DAY_OF_YEAR)
        val dayKey = year * 1000L + dayOfYear

        var dayLabel = dayLabelCache[dayKey]
        if (dayLabel == null) {
            dayLabel = when {
                year == nowYear && dayOfYear == nowDayOfYear -> "Today"
                year == yesterdayYear && dayOfYear == yesterdayDayOfYear -> "Yesterday"
                year == nowYear -> {
                    reusableDate.time = timestampMs
                    sameYearFmt.format(reusableDate)
                }
                else -> {
                    reusableDate.time = timestampMs
                    otherYearFmt.format(reusableDate)
                }
            }
            dayLabelCache[dayKey] = dayLabel
        }

        var monthLabel = monthLabelCache[dayKey]
        if (monthLabel == null) {
            reusableDate.time = timestampMs
            monthLabel = monthFmt.format(reusableDate)
            monthLabelCache[dayKey] = monthLabel
        }

        return Labels(dayKey = dayKey, dayLabel = dayLabel, monthLabel = monthLabel)
    }
}

class MediaStoreRepository(private val context: Context) {

    fun observeMediaChanges(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }

            override fun onChange(selfChange: Boolean, uri: Uri?) {
                trySend(Unit)
            }
        }
        val resolver = context.contentResolver
        resolver.registerContentObserver(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            true,
            observer
        )
        resolver.registerContentObserver(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            true,
            observer
        )
        awaitClose {
            resolver.unregisterContentObserver(observer)
        }
    }

    private fun buildProjection(): Array<String> = buildList {
        add(MediaStore.Files.FileColumns._ID)
        add(MediaStore.Files.FileColumns.MEDIA_TYPE)
        add(MediaStore.MediaColumns.DISPLAY_NAME)
        add(MediaStore.MediaColumns.DATE_MODIFIED)
        add(MediaStore.MediaColumns.DATE_TAKEN)
        add(MediaStore.MediaColumns.WIDTH)
        add(MediaStore.MediaColumns.HEIGHT)
        add(MediaStore.MediaColumns.SIZE)
        add(MediaStore.MediaColumns.MIME_TYPE)
        add(MediaStore.MediaColumns.BUCKET_ID)
        add(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
        add(MediaStore.Video.VideoColumns.DURATION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            add(MediaStore.MediaColumns.RELATIVE_PATH)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            add(MediaStore.MediaColumns.IS_FAVORITE)
        }
    }.toTypedArray()

    private fun buildMediaTypeSelection(includeImages: Boolean, includeVideos: Boolean): String {
        return when {
            includeImages && includeVideos ->
                "${MediaStore.Files.FileColumns.MEDIA_TYPE} IN (${MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE}, ${MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO})"
            includeImages ->
                "${MediaStore.Files.FileColumns.MEDIA_TYPE} = ${MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE}"
            includeVideos ->
                "${MediaStore.Files.FileColumns.MEDIA_TYPE} = ${MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO}"
            else ->
                "1 = 0"
        }
    }

    fun loadMediaProgressive(
        includeImages: Boolean,
        includeVideos: Boolean
    ): Flow<List<PhotoItem>> = flow {
        if (!includeImages && !includeVideos) {
            emit(emptyList())
            return@flow
        }

        val resolver = context.contentResolver
        val filesUri = MediaStore.Files.getContentUri("external")
        val projection = buildProjection()
        val selection = buildMediaTypeSelection(includeImages, includeVideos)
        val sortOrder = "${MediaStore.MediaColumns.DATE_MODIFIED} DESC, ${MediaStore.MediaColumns._ID} DESC"

        val results = ArrayList<PhotoItem>(256)
        var emittedInitialBatch = false
        val formatter = DateLabelFormatter()

        resolver.query(filesUri, projection, selection, null, sortOrder)?.use { cursor ->
            readCursorRows(
                cursor = cursor,
                formatter = formatter,
                isTrashed = false
            ) { item ->
                results.add(item)
                if (!emittedInitialBatch && results.size == 120) {
                    emittedInitialBatch = true
                    emit(results.toList())
                }
            }
        }

        emit(results.toList())
    }.flowOn(Dispatchers.IO)

    suspend fun loadTrashedMedia(
        includeImages: Boolean,
        includeVideos: Boolean
    ): List<PhotoItem> = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return@withContext emptyList()
        if (!includeImages && !includeVideos) return@withContext emptyList()

        val resolver = context.contentResolver
        val filesUri = MediaStore.Files.getContentUri("external")
        val projection = buildProjection()
        val selection = buildMediaTypeSelection(includeImages, includeVideos)

        val queryArgs = Bundle().apply {
            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
            putStringArray(
                ContentResolver.QUERY_ARG_SORT_COLUMNS,
                arrayOf(MediaStore.MediaColumns.DATE_MODIFIED, MediaStore.MediaColumns._ID)
            )
            putInt(
                ContentResolver.QUERY_ARG_SORT_DIRECTION,
                ContentResolver.QUERY_SORT_DIRECTION_DESCENDING
            )
        }

        val results = ArrayList<PhotoItem>(64)
        val formatter = DateLabelFormatter()
        resolver.query(filesUri, projection, queryArgs, null)?.use { cursor ->
            readCursorRows(
                cursor = cursor,
                formatter = formatter,
                isTrashed = true
            ) { item ->
                results.add(item)
            }
        }
        results
    }

    private inline fun readCursorRows(
        cursor: Cursor,
        formatter: DateLabelFormatter,
        isTrashed: Boolean,
        onRow: (PhotoItem) -> Unit
    ) {
        val idCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
        val mediaTypeCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.MEDIA_TYPE)
        val nameCol = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
        val dateModCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
        val dateTakenCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_TAKEN)
        val widthCol = cursor.getColumnIndex(MediaStore.MediaColumns.WIDTH)
        val heightCol = cursor.getColumnIndex(MediaStore.MediaColumns.HEIGHT)
        val sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
        val mimeCol = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
        val bucketIdCol = cursor.getColumnIndex(MediaStore.MediaColumns.BUCKET_ID)
        val bucketNameCol = cursor.getColumnIndex(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
        val durationCol = cursor.getColumnIndex(MediaStore.Video.VideoColumns.DURATION)
        val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
        } else -1
        val favCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            cursor.getColumnIndex(MediaStore.MediaColumns.IS_FAVORITE)
        } else -1

        while (cursor.moveToNext()) {
            val id = cursor.getLong(idCol)
            val sizeBytes = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
            if (sizeBytes <= 0L) continue

            val mediaType = if (mediaTypeCol >= 0) {
                cursor.getInt(mediaTypeCol)
            } else {
                MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE
            }
            val isVideo = mediaType == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO

            val dateModSec = if (dateModCol >= 0) cursor.getLong(dateModCol) else 0L
            val rawTakenMs = if (dateTakenCol >= 0) cursor.getLong(dateTakenCol) else 0L
            val effectiveMs = if (rawTakenMs > 0L) rawTakenMs else dateModSec * 1000L
            val labels = formatter.format(effectiveMs)

            val baseUri = if (isVideo) {
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            } else {
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }
            val contentUri = ContentUris.withAppendedId(baseUri, id)
            val displayName = if (nameCol >= 0) {
                cursor.getString(nameCol) ?: if (isVideo) "Video" else "Image"
            } else if (isVideo) "Video" else "Image"

            val width = if (widthCol >= 0) cursor.getInt(widthCol) else 0
            val height = if (heightCol >= 0) cursor.getInt(heightCol) else 0
            val mimeType = if (mimeCol >= 0) {
                cursor.getString(mimeCol) ?: if (isVideo) "video/*" else "image/*"
            } else if (isVideo) "video/*" else "image/*"

            val bucketId = if (bucketIdCol >= 0) cursor.getLong(bucketIdCol) else 0L
            val bucketName = if (bucketNameCol >= 0) {
                cursor.getString(bucketNameCol)?.takeIf { it.isNotBlank() } ?: "Other"
            } else "Other"
            val relPath = if (relPathCol >= 0) cursor.getString(relPathCol) ?: "" else ""
            val isFavorite = if (favCol >= 0) cursor.getInt(favCol) == 1 else false

            val durationMs = if (isVideo && durationCol >= 0) cursor.getLong(durationCol).coerceAtLeast(0L) else 0L
            val durationLabel = if (isVideo && durationMs > 0L) formatDuration(durationMs) else ""

            onRow(
                PhotoItem(
                    id = id,
                    contentUri = contentUri,
                    displayName = displayName,
                    dateModifiedSec = dateModSec,
                    dateTakenMs = effectiveMs,
                    width = width,
                    height = height,
                    sizeBytes = sizeBytes,
                    mimeType = mimeType,
                    bucketId = bucketId,
                    bucketName = bucketName,
                    relativePath = relPath,
                    dayKey = labels.dayKey,
                    dayLabel = labels.dayLabel,
                    monthLabel = labels.monthLabel,
                    isFavorite = isFavorite,
                    isTrashed = isTrashed,
                    isVideo = isVideo,
                    durationMs = durationMs,
                    durationLabel = durationLabel
                )
            )
        }
    }

    suspend fun buildTimelineEntries(photos: List<PhotoItem>): List<TimelineEntry> =
        withContext(Dispatchers.Default) {
            if (photos.isEmpty()) return@withContext emptyList()

            val entries = ArrayList<TimelineEntry>(photos.size + 64)
            var i = 0
            while (i < photos.size) {
                val first = photos[i]
                val currentDayKey = first.dayKey
                var groupEnd = i + 1
                while (groupEnd < photos.size && photos[groupEnd].dayKey == currentDayKey) {
                    groupEnd++
                }
                val groupCount = groupEnd - i
                entries.add(
                    TimelineEntry.Header(
                        stableKey = "h_${currentDayKey}_${first.id}_${first.isVideo}",
                        title = first.dayLabel,
                        count = groupCount,
                        monthLabel = first.monthLabel
                    )
                )
                for (idx in i until groupEnd) {
                    entries.add(TimelineEntry.Photo(photo = photos[idx], flatIndex = idx))
                }
                i = groupEnd
            }
            entries
        }

    suspend fun buildAlbums(photos: List<PhotoItem>): List<AlbumItem> =
        withContext(Dispatchers.Default) {
            if (photos.isEmpty()) return@withContext emptyList()

            val map = LinkedHashMap<Long, MutableAlbumBuilder>()
            for (photo in photos) {
                val existing = map[photo.bucketId]
                if (existing == null) {
                    map[photo.bucketId] = MutableAlbumBuilder(
                        bucketId = photo.bucketId,
                        name = photo.bucketName,
                        coverUri = photo.contentUri,
                        coverIsVideo = photo.isVideo,
                        count = 1,
                        totalSizeBytes = photo.sizeBytes,
                        latestTimestampMs = photo.dateTakenMs,
                        oldestTimestampMs = photo.dateTakenMs
                    )
                } else {
                    existing.count++
                    existing.totalSizeBytes += photo.sizeBytes
                    if (photo.dateTakenMs > existing.latestTimestampMs) {
                        existing.latestTimestampMs = photo.dateTakenMs
                    }
                    if (photo.dateTakenMs < existing.oldestTimestampMs) {
                        existing.oldestTimestampMs = photo.dateTakenMs
                    }
                }
            }
            map.values
                .map {
                    AlbumItem(
                        bucketId = it.bucketId,
                        name = it.name,
                        coverUri = it.coverUri,
                        coverIsVideo = it.coverIsVideo,
                        count = it.count,
                        totalSizeBytes = it.totalSizeBytes,
                        latestTimestampMs = it.latestTimestampMs,
                        oldestTimestampMs = it.oldestTimestampMs
                    )
                }
                .sortedByDescending { it.latestTimestampMs }
        }

    private class MutableAlbumBuilder(
        val bucketId: Long,
        val name: String,
        val coverUri: Uri,
        val coverIsVideo: Boolean,
        var count: Int,
        var totalSizeBytes: Long,
        var latestTimestampMs: Long,
        var oldestTimestampMs: Long
    )
}

fun formatDuration(durationMs: Long): String {
    val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}
