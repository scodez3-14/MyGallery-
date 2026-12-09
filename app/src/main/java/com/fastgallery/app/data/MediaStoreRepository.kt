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
        context.contentResolver.registerContentObserver(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            true,
            observer
        )
        awaitClose {
            context.contentResolver.unregisterContentObserver(observer)
        }
    }

    private fun buildProjection(): Array<String> = buildList {
        add(MediaStore.Images.Media._ID)
        add(MediaStore.Images.Media.DISPLAY_NAME)
        add(MediaStore.Images.Media.DATE_MODIFIED)
        add(MediaStore.Images.Media.DATE_TAKEN)
        add(MediaStore.Images.Media.WIDTH)
        add(MediaStore.Images.Media.HEIGHT)
        add(MediaStore.Images.Media.SIZE)
        add(MediaStore.Images.Media.MIME_TYPE)
        add(MediaStore.Images.Media.BUCKET_ID)
        add(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            add(MediaStore.Images.Media.RELATIVE_PATH)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            add(MediaStore.Images.Media.IS_FAVORITE)
        }
    }.toTypedArray()

    fun loadPhotosProgressive(): Flow<List<PhotoItem>> = flow {
        val resolver = context.contentResolver
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val projection = buildProjection()
        val sortOrder = "${MediaStore.Images.Media.DATE_MODIFIED} DESC, ${MediaStore.Images.Media._ID} DESC"

        val results = ArrayList<PhotoItem>(256)
        var emittedInitialBatch = false
        val formatter = DateLabelFormatter()

        resolver.query(collection, projection, null, null, sortOrder)?.use { cursor ->
            readCursorRows(
                cursor = cursor,
                collection = collection,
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

    suspend fun loadTrashedPhotos(): List<PhotoItem> = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return@withContext emptyList()

        val resolver = context.contentResolver
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val projection = buildProjection()
        val queryArgs = Bundle().apply {
            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
            putStringArray(
                ContentResolver.QUERY_ARG_SORT_COLUMNS,
                arrayOf(MediaStore.Images.Media.DATE_MODIFIED, MediaStore.Images.Media._ID)
            )
            putInt(
                ContentResolver.QUERY_ARG_SORT_DIRECTION,
                ContentResolver.QUERY_SORT_DIRECTION_DESCENDING
            )
        }

        val results = ArrayList<PhotoItem>(64)
        val formatter = DateLabelFormatter()
        resolver.query(collection, projection, queryArgs, null)?.use { cursor ->
            readCursorRows(
                cursor = cursor,
                collection = collection,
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
        collection: Uri,
        formatter: DateLabelFormatter,
        isTrashed: Boolean,
        onRow: (PhotoItem) -> Unit
    ) {
        val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
        val nameCol = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
        val dateModCol = cursor.getColumnIndex(MediaStore.Images.Media.DATE_MODIFIED)
        val dateTakenCol = cursor.getColumnIndex(MediaStore.Images.Media.DATE_TAKEN)
        val widthCol = cursor.getColumnIndex(MediaStore.Images.Media.WIDTH)
        val heightCol = cursor.getColumnIndex(MediaStore.Images.Media.HEIGHT)
        val sizeCol = cursor.getColumnIndex(MediaStore.Images.Media.SIZE)
        val mimeCol = cursor.getColumnIndex(MediaStore.Images.Media.MIME_TYPE)
        val bucketIdCol = cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_ID)
        val bucketNameCol = cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
        val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            cursor.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
        } else -1
        val favCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            cursor.getColumnIndex(MediaStore.Images.Media.IS_FAVORITE)
        } else -1

        while (cursor.moveToNext()) {
            val id = cursor.getLong(idCol)
            val sizeBytes = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
            if (sizeBytes <= 0L) continue

            val dateModSec = if (dateModCol >= 0) cursor.getLong(dateModCol) else 0L
            val rawTakenMs = if (dateTakenCol >= 0) cursor.getLong(dateTakenCol) else 0L
            val effectiveMs = if (rawTakenMs > 0L) rawTakenMs else dateModSec * 1000L
            val labels = formatter.format(effectiveMs)

            val contentUri = ContentUris.withAppendedId(collection, id)
            val displayName = if (nameCol >= 0) cursor.getString(nameCol) ?: "Image" else "Image"
            val width = if (widthCol >= 0) cursor.getInt(widthCol) else 0
            val height = if (heightCol >= 0) cursor.getInt(heightCol) else 0
            val mimeType = if (mimeCol >= 0) cursor.getString(mimeCol) ?: "image/*" else "image/*"
            val bucketId = if (bucketIdCol >= 0) cursor.getLong(bucketIdCol) else 0L
            val bucketName = if (bucketNameCol >= 0) {
                cursor.getString(bucketNameCol)?.takeIf { it.isNotBlank() } ?: "Other"
            } else "Other"
            val relPath = if (relPathCol >= 0) cursor.getString(relPathCol) ?: "" else ""
            val isFavorite = if (favCol >= 0) cursor.getInt(favCol) == 1 else false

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
                    isTrashed = isTrashed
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
                        stableKey = "h_${currentDayKey}_${first.id}",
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
                        count = 1,
                        latestTimestampMs = photo.dateTakenMs
                    )
                } else {
                    existing.count++
                }
            }
            map.values
                .map {
                    AlbumItem(
                        bucketId = it.bucketId,
                        name = it.name,
                        coverUri = it.coverUri,
                        count = it.count,
                        latestTimestampMs = it.latestTimestampMs
                    )
                }
                .sortedByDescending { it.count }
        }

    private class MutableAlbumBuilder(
        val bucketId: Long,
        val name: String,
        val coverUri: Uri,
        var count: Int,
        val latestTimestampMs: Long
    )
}
