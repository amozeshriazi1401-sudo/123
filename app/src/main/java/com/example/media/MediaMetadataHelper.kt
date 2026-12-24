package com.example.media

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.VideoClip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

object MediaMetadataHelper {

    private val thumbnailCache = ConcurrentHashMap<String, Bitmap>()

    fun tryTakePersistablePermission(context: Context, uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
    }

    fun queryDisplayName(context: Context, uri: Uri, fallback: String = "ویدیو"): String {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) c.getString(idx)?.substringBeforeLast('.') else null
                } else null
            }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: fallback
    }

    suspend fun inspectVideoClip(context: Context, uri: Uri): VideoClip = withContext(Dispatchers.IO) {
        tryTakePersistablePermission(context, uri)
        val displayName = queryDisplayName(context, uri, "کلیپ جدید")
        var durationMs = 5000L
        var width = 1080
        var height = 1920
        var rotation = 0

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.coerceAtLeast(300L) ?: 5000L
            width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull()?.coerceAtLeast(240) ?: 1080
            height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull()?.coerceAtLeast(240) ?: 1920
            rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0
        } catch (_: Exception) {
            // Keep sensible defaults if metadata extraction is restricted for a URI
        } finally {
            runCatching { retriever.release() }
        }

        val displayWidth = if (rotation == 90 || rotation == 270) height else width
        val displayHeight = if (rotation == 90 || rotation == 270) width else height

        VideoClip(
            uriString = uri.toString(),
            displayName = displayName,
            durationMs = durationMs,
            width = displayWidth,
            height = displayHeight,
            rotationDegrees = rotation,
            trimStartMs = 0L,
            trimEndMs = durationMs
        )
    }

    suspend fun loadThumbnail(
        context: Context,
        uriString: String,
        timeUs: Long = 500_000L,
        maxSizePx: Int = 240
    ): Bitmap? = withContext(Dispatchers.IO) {
        val cacheKey = "$uriString#$timeUs#$maxSizePx"
        thumbnailCache[cacheKey]?.let { return@withContext it }

        val uri = Uri.parse(uriString)
        val retriever = MediaMetadataRetriever()
        val bitmap = try {
            retriever.setDataSource(context, uri)
            val raw = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(0L)
            raw?.let { scaleDown(it, maxSizePx) }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }

        if (bitmap != null) {
            if (thumbnailCache.size > 60) {
                thumbnailCache.clear()
            }
            thumbnailCache[cacheKey] = bitmap
        }
        bitmap
    }

    suspend fun loadLocalVideoThumbnail(
        filePath: String,
        maxSizePx: Int = 280
    ): Bitmap? = withContext(Dispatchers.IO) {
        val cacheKey = "file:$filePath#$maxSizePx"
        thumbnailCache[cacheKey]?.let { return@withContext it }

        val file = File(filePath)
        if (!file.exists()) return@withContext null

        val retriever = MediaMetadataRetriever()
        val bitmap = try {
            retriever.setDataSource(file.absolutePath)
            val raw = retriever.getFrameAtTime(300_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(0L)
            raw?.let { scaleDown(it, maxSizePx) }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }

        if (bitmap != null) {
            thumbnailCache[cacheKey] = bitmap
        }
        bitmap
    }

    private fun scaleDown(src: Bitmap, maxSize: Int): Bitmap {
        val w = src.width
        val h = src.height
        if (w <= maxSize && h <= maxSize) return src
        val ratio = minOf(maxSize.toFloat() / w, maxSize.toFloat() / h)
        val targetW = (w * ratio).toInt().coerceAtLeast(1)
        val targetH = (h * ratio).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(src, targetW, targetH, true)
        if (scaled != src) src.recycle()
        return scaled
    }
}
