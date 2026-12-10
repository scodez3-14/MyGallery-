package com.fastgallery.app.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.BitmapDrawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import android.util.Size
import coil.ImageLoader
import coil.decode.DataSource
import coil.disk.DiskCache
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.key.Keyer
import coil.memory.MemoryCache
import coil.request.Options
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class ThumbnailRequest(
    val uri: Uri,
    val sizePx: Int,
    val isVideo: Boolean = false
)

fun thumbnailCacheKey(uri: Uri, sizePx: Int): String = "thumb:$uri:$sizePx"

object GalleryImageLoader {

    @OptIn(ExperimentalCoroutinesApi::class)
    fun create(context: Context): ImageLoader {
        val decodeDispatcher = Dispatchers.IO.limitedParallelism(4)

        return ImageLoader.Builder(context)
            .memoryCache {
                MemoryCache.Builder(context)
                    .maxSizePercent(0.30)
                    .strongReferencesEnabled(true)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(context.cacheDir, "thumb_cache"))
                    .maxSizeBytes(256L * 1024L * 1024L)
                    .build()
            }
            .fetcherDispatcher(decodeDispatcher)
            .decoderDispatcher(decodeDispatcher)
            .allowHardware(true)
            .crossfade(false)
            .respectCacheHeaders(false)
            .components {
                add(ThumbnailKeyer())
                add(ThumbnailFetcher.Factory(context.applicationContext))
            }
            .build()
    }
}

private class ThumbnailKeyer : Keyer<ThumbnailRequest> {
    override fun key(data: ThumbnailRequest, options: Options): String {
        return thumbnailCacheKey(data.uri, data.sizePx)
    }
}

private class ThumbnailFetcher(
    private val context: Context,
    private val data: ThumbnailRequest,
    private val options: Options
) : Fetcher {

    override suspend fun fetch(): FetchResult {
        currentCoroutineContext().ensureActive()
        val targetPx = data.sizePx.coerceIn(64, 1024)

        val bitmap = loadFastThumbnail(targetPx)
            ?: if (data.isVideo) decodeVideoFrame(targetPx) else decodeDownsampled(targetPx)
            ?: error("Unable to decode thumbnail for ${data.uri}")

        return DrawableResult(
            drawable = BitmapDrawable(context.resources, bitmap),
            isSampled = true,
            dataSource = DataSource.DISK
        )
    }

    private suspend fun loadFastThumbnail(targetPx: Int): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        if (data.uri.scheme == "file") return null

        val signal = CancellationSignal()
        val job = currentCoroutineContext()[Job]
        val handle = job?.invokeOnCompletion { cause ->
            if (cause != null) signal.cancel()
        }

        return try {
            context.contentResolver.loadThumbnail(
                data.uri,
                Size(targetPx, targetPx),
                signal
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            currentCoroutineContext().ensureActive()
            null
        } finally {
            handle?.dispose()
        }
    }

    private suspend fun decodeVideoFrame(targetPx: Int): Bitmap? {
        currentCoroutineContext().ensureActive()
        val retriever = MediaMetadataRetriever()
        return try {
            if (data.uri.scheme == "file" && data.uri.path != null) {
                retriever.setDataSource(data.uri.path)
            } else {
                retriever.setDataSource(context, data.uri)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    -1L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    targetPx,
                    targetPx
                )
            } else {
                retriever.getFrameAtTime(-1L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private suspend fun decodeDownsampled(targetPx: Int): Bitmap? {
        currentCoroutineContext().ensureActive()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return try {
                val source = if (data.uri.scheme == "file" && data.uri.path != null) {
                    ImageDecoder.createSource(File(data.uri.path!!))
                } else {
                    ImageDecoder.createSource(context.contentResolver, data.uri)
                }
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    val srcW = info.size.width.coerceAtLeast(1)
                    val srcH = info.size.height.coerceAtLeast(1)
                    val scale = targetPx.toFloat() / min(srcW, srcH).toFloat()
                    if (scale < 1f) {
                        val outW = (srcW * scale).roundToInt().coerceAtLeast(1)
                        val outH = (srcH * scale).roundToInt().coerceAtLeast(1)
                        decoder.setTargetSize(outW, outH)
                    }
                    decoder.allocator = if (options.config == Bitmap.Config.HARDWARE) {
                        ImageDecoder.ALLOCATOR_HARDWARE
                    } else {
                        ImageDecoder.ALLOCATOR_SOFTWARE
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
        }

        return try {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(data.uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            val minDim = min(bounds.outWidth, bounds.outHeight)
            while (minDim / (sampleSize * 2) >= targetPx) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = max(1, sampleSize)
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            resolver.openInputStream(data.uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
    }

    class Factory(private val context: Context) : Fetcher.Factory<ThumbnailRequest> {
        override fun create(
            data: ThumbnailRequest,
            options: Options,
            imageLoader: ImageLoader
        ): Fetcher = ThumbnailFetcher(context, data, options)
    }
}
