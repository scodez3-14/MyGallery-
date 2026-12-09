package com.fastgallery.app.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.fastgallery.app.model.PhotoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File

class LockedVaultRepository(private val context: Context) {

    private val mutex = Mutex()
    private val vaultDir: File by lazy {
        File(context.filesDir, "locked_vault").apply { mkdirs() }
    }
    private val lockedIdsFile: File by lazy {
        File(vaultDir, "locked_ids.json")
    }
    private val legacyIndexFile: File by lazy {
        File(vaultDir, "index.json")
    }

    suspend fun getLockedIds(): Set<Long> = withContext(Dispatchers.IO) {
        mutex.withLock {
            readLockedIdsLocked()
        }
    }

    suspend fun lockPhotoId(photoId: Long) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val ids = readLockedIdsLocked()
            if (ids.add(photoId)) {
                writeLockedIdsLocked(ids)
            }
        }
    }

    suspend fun unlockPhotoId(photoId: Long) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val ids = readLockedIdsLocked()
            if (ids.remove(photoId)) {
                writeLockedIdsLocked(ids)
            }
        }
    }

    suspend fun loadLegacyFileVaultPhotos(): List<PhotoItem> = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!legacyIndexFile.exists()) return@withContext emptyList()
            val array = readJsonArray(legacyIndexFile)
            val formatter = DateLabelFormatter()
            val list = ArrayList<PhotoItem>(array.length())

            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val fileName = obj.optString("fileName")
                val file = File(vaultDir, fileName)
                if (!file.exists()) continue

                val id = obj.optLong("id")
                val dateTakenMs = obj.optLong("dateTakenMs")
                val labels = formatter.format(dateTakenMs)
                list.add(
                    PhotoItem(
                        id = id,
                        contentUri = Uri.fromFile(file),
                        displayName = obj.optString("displayName", "Locked photo"),
                        dateModifiedSec = dateTakenMs / 1000L,
                        dateTakenMs = dateTakenMs,
                        width = obj.optInt("width"),
                        height = obj.optInt("height"),
                        sizeBytes = file.length(),
                        mimeType = obj.optString("mimeType", "image/jpeg"),
                        bucketId = -1L,
                        bucketName = "Locked",
                        relativePath = obj.optString("relativePath", ""),
                        dayKey = labels.dayKey,
                        dayLabel = labels.dayLabel,
                        monthLabel = labels.monthLabel,
                        isFavorite = false,
                        isTrashed = false,
                        isLocked = true
                    )
                )
            }
            list.sortedByDescending { it.dateTakenMs }
        }
    }

    suspend fun removeLegacyLockedPhoto(vaultPhotoId: Long) = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!legacyIndexFile.exists()) return@withContext
            val array = readJsonArray(legacyIndexFile)
            val updated = JSONArray()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                if (obj.optLong("id") == vaultPhotoId) {
                    val fileName = obj.optString("fileName")
                    File(vaultDir, fileName).delete()
                } else {
                    updated.put(obj)
                }
            }
            legacyIndexFile.writeText(updated.toString())
        }
    }

    suspend fun unlockLegacyPhotoToMediaStore(photo: PhotoItem): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            val srcPath = photo.contentUri.path ?: return@withLock false
            val srcFile = File(srcPath)
            if (!srcFile.exists()) return@withLock false

            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, photo.displayName)
                put(MediaStore.Images.Media.MIME_TYPE, photo.mimeType)
                put(MediaStore.Images.Media.DATE_TAKEN, photo.dateTakenMs)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val targetPath = photo.relativePath.takeIf { it.isNotBlank() }
                        ?: "${Environment.DIRECTORY_PICTURES}/Restored"
                    put(MediaStore.Images.Media.RELATIVE_PATH, targetPath)
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }

            val insertedUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@withLock false

            val success = try {
                resolver.openOutputStream(insertedUri)?.use { output ->
                    srcFile.inputStream().use { input ->
                        input.copyTo(output, bufferSize = 32 * 1024)
                    }
                } != null
            } catch (_: Throwable) {
                false
            }

            if (!success) {
                resolver.delete(insertedUri, null, null)
                return@withLock false
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val doneValues = ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
                resolver.update(insertedUri, doneValues, null, null)
            }

            val array = readJsonArray(legacyIndexFile)
            val updated = JSONArray()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                if (obj.optLong("id") == photo.id) {
                    val fileName = obj.optString("fileName")
                    File(vaultDir, fileName).delete()
                } else {
                    updated.put(obj)
                }
            }
            legacyIndexFile.writeText(updated.toString())
            true
        }
    }

    private fun readLockedIdsLocked(): MutableSet<Long> {
        val array = readJsonArray(lockedIdsFile)
        val set = HashSet<Long>(array.length())
        for (i in 0 until array.length()) {
            set.add(array.optLong(i))
        }
        return set
    }

    private fun writeLockedIdsLocked(ids: Set<Long>) {
        val array = JSONArray()
        for (id in ids) {
            array.put(id)
        }
        lockedIdsFile.writeText(array.toString())
    }

    private fun readJsonArray(file: File): JSONArray {
        if (!file.exists()) return JSONArray()
        return try {
            val raw = file.readText()
            if (raw.isBlank()) JSONArray() else JSONArray(raw)
        } catch (_: Throwable) {
            JSONArray()
        }
    }
}
