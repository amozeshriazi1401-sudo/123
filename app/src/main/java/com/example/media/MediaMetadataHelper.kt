package com.example.media

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.CompressSourceInfo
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
        if (uri.scheme == "file") {
            val fileName = uri.path?.let { File(it).nameWithoutExtension }
            if (!fileName.isNullOrBlank()) return fileName
        }
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) c.getString(idx)?.substringBeforeLast('.') else null
                } else null
            }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: fallback
    }

    fun queryFileSizeBytes(context: Context, uri: Uri): Long {
        if (uri.scheme == "file") {
            val path = uri.path
            if (!path.isNullOrBlank()) {
                val len = runCatching { File(path).takeIf { it.exists() }?.length() ?: 0L }.getOrDefault(0L)
                if (len > 0L) return len
            }
        }
        val fromCursor = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0 && !c.isNull(idx)) c.getLong(idx) else 0L
                } else 0L
            }
        }.getOrNull() ?: 0L
        if (fromCursor > 0L) return fromCursor

        return runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                afd.length.coerceAtLeast(0L)
            } ?: 0L
        }.getOrDefault(0L)
    }

    private data class TrackDetails(
        val videoMime: String = "video/avc",
        val fps: Int = 30,
        val hasAudio: Boolean = false,
        val audioBitrateBps: Long = 128_000L
    )

    private fun extractTrackDetails(context: Context, uri: Uri): TrackDetails {
        val extractor = MediaExtractor()
        var videoMime = "video/avc"
        var fps = 30
        var hasAudio = false
        var audioBitrateBps = 128_000L

        try {
            extractor.setDataSource(context, uri, null)
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/")) {
                    videoMime = mime
                    if (fmt.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                        val r = runCatching { fmt.getInteger(MediaFormat.KEY_FRAME_RATE) }.getOrNull()
                            ?: runCatching { fmt.getFloat(MediaFormat.KEY_FRAME_RATE).toInt() }.getOrNull()
                        if (r != null && r in 10..240) fps = r
                    }
                } else if (mime.startsWith("audio/")) {
                    hasAudio = true
                    if (fmt.containsKey(MediaFormat.KEY_BIT_RATE)) {
                        val br = runCatching { fmt.getInteger(MediaFormat.KEY_BIT_RATE).toLong() }.getOrNull()
                        if (br != null && br in 16_000L..512_000L) audioBitrateBps = br
                    }
                }
            }
        } catch (_: Exception) {
            // Keep sensible defaults if extractor cannot read track metadata
        } finally {
            runCatching { extractor.release() }
        }
        return TrackDetails(videoMime, fps, hasAudio, audioBitrateBps)
    }

    suspend fun inspectVideoClip(context: Context, uri: Uri): VideoClip = withContext(Dispatchers.IO) {
        tryTakePersistablePermission(context, uri)
        val displayName = queryDisplayName(context, uri, "کلیپ جدید")
        val fileSizeBytes = queryFileSizeBytes(context, uri)
        var durationMs = 5000L
        var width = 1080
        var height = 1920
        var rotation = 0
        var bitrateBps = 0L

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
            bitrateBps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                ?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        } catch (_: Exception) {
            // Keep sensible defaults
        } finally {
            runCatching { retriever.release() }
        }

        // Compute real bitrate from file size when container omits bitrate tag
        val effectiveBitrate = if (fileSizeBytes > 0L && durationMs > 0L) {
            ((fileSizeBytes * 8.0) / (durationMs / 1000.0)).toLong().coerceAtLeast(100_000L)
        } else {
            bitrateBps.coerceAtLeast(1_500_000L)
        }

        val track = extractTrackDetails(context, uri)
        val displayWidth = if (rotation == 90 || rotation == 270) height else width
        val displayHeight = if (rotation == 90 || rotation == 270) width else height

        VideoClip(
            uriString = uri.toString(),
            displayName = displayName,
            durationMs = durationMs,
            width = displayWidth,
            height = displayHeight,
            rotationDegrees = rotation,
            fileSizeBytes = fileSizeBytes,
            bitrateBps = effectiveBitrate,
            fps = track.fps,
            trimStartMs = 0L,
            trimEndMs = durationMs
        )
    }

    suspend fun inspectVideoForCompression(context: Context, uri: Uri): CompressSourceInfo =
        withContext(Dispatchers.IO) {
            tryTakePersistablePermission(context, uri)
            val displayName = queryDisplayName(context, uri, "ویدیو")
            val fileSizeBytes = queryFileSizeBytes(context, uri)
            var durationMs = 5000L
            var width = 1080
            var height = 1920
            var rotation = 0
            var bitrateBps = 0L

            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()?.coerceAtLeast(500L) ?: 5000L
                width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                    ?.toIntOrNull()?.coerceAtLeast(240) ?: 1080
                height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                    ?.toIntOrNull()?.coerceAtLeast(240) ?: 1920
                rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                    ?.toIntOrNull() ?: 0
                bitrateBps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                    ?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            } catch (_: Exception) {
                // Keep defaults
            } finally {
                runCatching { retriever.release() }
            }

            val track = extractTrackDetails(context, uri)
            val displayWidth = if (rotation == 90 || rotation == 270) height else width
            val displayHeight = if (rotation == 90 || rotation == 270) width else height
            val totalBitrate = if (fileSizeBytes > 0L && durationMs > 0L) {
                ((fileSizeBytes * 8.0) / (durationMs / 1000.0)).toLong().coerceAtLeast(120_000L)
            } else {
                bitrateBps.coerceAtLeast(1_500_000L)
            }

            CompressSourceInfo(
                uriString = uri.toString(),
                displayName = displayName,
                durationMs = durationMs,
                fileSizeBytes = fileSizeBytes,
                width = displayWidth,
                height = displayHeight,
                rotationDegrees = rotation,
                totalBitrateBps = totalBitrate,
                audioBitrateBps = track.audioBitrateBps,
                fps = track.fps,
                videoMime = track.videoMime,
                hasAudio = track.hasAudio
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
