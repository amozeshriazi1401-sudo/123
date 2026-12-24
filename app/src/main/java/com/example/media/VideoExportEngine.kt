package com.example.media

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.example.data.ExportCodec
import com.example.data.ExportConfig
import com.example.data.ExportHistoryItem
import com.example.data.TransitionType
import com.example.data.VideoProject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@UnstableApi
class VideoExportEngine(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var activeTransformer: Transformer? = null
    private var progressRunnable: Runnable? = null

    fun startExport(
        project: VideoProject,
        overrideConfig: ExportConfig? = null,
        onProgress: (percent: Int, stageTextFa: String) -> Unit,
        onSuccess: (item: ExportHistoryItem, outputFile: File) -> Unit,
        onError: (messageFa: String) -> Unit
    ) {
        cancel()
        if (project.clips.isEmpty()) {
            onError("هیچ کلیپی برای خروجی وجود ندارد.")
            return
        }

        val config = overrideConfig ?: project.exportConfig
        val exportDir = File(context.filesDir, "exports").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val outputFile = File(exportDir, "Kadro_$stamp.mp4")

        val videoItems = mutableListOf<EditedMediaItem>()
        for (i in project.clips.indices) {
            val clip = project.clips[i]
            val incoming = if (i > 0) project.clips[i - 1].transitionAfter else TransitionType.CUT
            val incomingDur = if (i > 0) project.clips[i - 1].transitionDurationMs else 600L

            val mediaItem = MediaItem.Builder()
                .setUri(Uri.parse(clip.uriString))
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(clip.trimStartMs.coerceAtLeast(0L))
                        .setEndPositionMs(clip.trimEndMs.coerceAtLeast(clip.trimStartMs + 300L))
                        .build()
                )
                .build()

            val clipVideoEffects = VideoEffectsFactory.buildClipVideoEffects(
                clip = clip,
                includeTransitions = project.clips.size > 1,
                incomingTransition = incoming,
                incomingDurationMs = incomingDur
            ).toMutableList()

            val audioProcessors = mutableListOf<androidx.media3.common.audio.AudioProcessor>()
            if (!clip.isMuted && abs(clip.volume - 1f) > 0.02f) {
                audioProcessors.add(VolumeAudioProcessor(clip.volume))
            }

            val builder = EditedMediaItem.Builder(mediaItem)
                .setRemoveAudio(clip.isMuted)
                .setDurationUs(clip.trimmedDurationMs * 1000L)

            if (abs(clip.speed - 1f) > 0.02f) {
                val speedPair = Effects.createExperimentalSpeedChangingEffect(
                    ConstantSpeedProvider(clip.speed)
                )
                clipVideoEffects.add(speedPair.second)
                audioProcessors.add(speedPair.first)
            }

            builder.setEffects(Effects(audioProcessors, clipVideoEffects))
            videoItems.add(builder.build())
        }

        val sequences = mutableListOf<EditedMediaItemSequence>()
        val mainVideoSequence = EditedMediaItemSequence.withAudioAndVideoFrom(videoItems)
        sequences.add(mainVideoSequence)

        // Optional looping background music sequence
        project.backgroundAudio?.let { bg ->
            val bgMediaItem = MediaItem.fromUri(Uri.parse(bg.uriString))
            val bgProcessors = listOf(VolumeAudioProcessor(bg.volume))
            val bgEdited = EditedMediaItem.Builder(bgMediaItem)
                .setEffects(Effects(bgProcessors, emptyList()))
                .build()
            val bgSeq = EditedMediaItemSequence.withAudioFrom(listOf(bgEdited))
                .buildUpon()
                .setIsLooping(bg.loop)
                .build()
            sequences.add(bgSeq)
        }

        val (targetW, targetH) = VideoEffectsFactory.computeTargetDimensions(
            project.aspectRatio,
            config.resolution,
            project.clips.firstOrNull()
        )

        val globalEffects = mutableListOf<Effect>(
            VideoEffectsFactory.buildPresentationEffect(
                aspectRatio = project.aspectRatio,
                resolution = config.resolution,
                fillCrop = project.fillCropFrame,
                firstClip = project.clips.firstOrNull()
            )
        )
        VideoEffectsFactory.buildTextOverlayEffect(context, project.textOverlay, targetW)?.let {
            globalEffects.add(it)
        }

        val composition = Composition.Builder(sequences)
            .setEffects(Effects(emptyList(), globalEffects))
            .build()

        val videoMimeType = if (config.codec == ExportCodec.H265) {
            MimeTypes.VIDEO_H265
        } else {
            MimeTypes.VIDEO_H264
        }

        val targetBitrate = config.quality.mbps * 1_000_000
        val encoderSettings = VideoEncoderSettings.Builder()
            .setBitrate(targetBitrate)
            .build()

        val encoderFactory = DefaultEncoderFactory.Builder(context)
            .setRequestedVideoEncoderSettings(encoderSettings)
            .setEnableFallback(true)
            .build()

        onProgress(2, "آماده‌سازی موتور رندر و افکت‌ها…")

        val transformer = Transformer.Builder(context)
            .setVideoMimeType(videoMimeType)
            .setEncoderFactory(encoderFactory)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    stopPolling()
                    activeTransformer = null
                    val actualSize = outputFile.length()
                    val actualDuration = if (exportResult.durationMs > 0) {
                        exportResult.durationMs
                    } else {
                        project.totalDurationMs
                    }
                    val item = ExportHistoryItem(
                        projectTitle = project.title.ifBlank { "خروجی کادرو" },
                        filePath = outputFile.absolutePath,
                        galleryUri = null,
                        resolutionLabel = "${targetW}×${targetH}",
                        codecLabel = config.codec.label,
                        fps = config.fps,
                        durationMs = actualDuration,
                        fileSizeBytes = actualSize
                    )
                    onSuccess(item, outputFile)
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    stopPolling()
                    activeTransformer = null
                    runCatching { outputFile.delete() }
                    val friendlyMsg = when {
                        exportException.errorCode == ExportException.ERROR_CODE_ENCODER_INIT_FAILED ->
                            "کدک یا رزولوشن انتخابی روی این دستگاه پشتیبانی نشد. لطفاً با 1080p H.264 امتحان کنید."
                        exportException.errorCode == ExportException.ERROR_CODE_IO_FILE_NOT_FOUND ->
                            "دسترسی به یکی از ویدیوهای منبع ممکن نیست."
                        else -> "خطا در رندر ویدیو: ${exportException.localizedMessage ?: "نامشخص"}"
                    }
                    onError(friendlyMsg)
                }
            })
            .build()

        activeTransformer = transformer
        try {
            transformer.start(composition, outputFile.absolutePath)
            startPolling(transformer, onProgress)
        } catch (e: Exception) {
            stopPolling()
            activeTransformer = null
            onError("امکان شروع خروجی وجود ندارد: ${e.localizedMessage ?: "خطای ناشناخته"}")
        }
    }

    private fun startPolling(
        transformer: Transformer,
        onProgress: (percent: Int, stageTextFa: String) -> Unit
    ) {
        val holder = ProgressHolder()
        val runnable = object : Runnable {
            override fun run() {
                if (activeTransformer !== transformer) return
                val state = transformer.getProgress(holder)
                if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                    val pct = holder.progress.coerceIn(0, 99)
                    val stage = when {
                        pct < 15 -> "برش و همگام‌سازی کلیپ‌ها…"
                        pct < 55 -> "اعمال افکت‌های سینمایی و رنگ‌بندی…"
                        pct < 88 -> "ادغام و کدگذاری با کیفیت بالا…"
                        else -> "نهایی‌سازی فایل MP4…"
                    }
                    onProgress(pct, stage)
                }
                if (state != Transformer.PROGRESS_STATE_NOT_STARTED) {
                    mainHandler.postDelayed(this, 250)
                }
            }
        }
        progressRunnable = runnable
        mainHandler.postDelayed(runnable, 200)
    }

    private fun stopPolling() {
        progressRunnable?.let { mainHandler.removeCallbacks(it) }
        progressRunnable = null
    }

    fun cancel() {
        stopPolling()
        activeTransformer?.let {
            runCatching { it.cancel() }
        }
        activeTransformer = null
    }

    companion object {
        suspend fun saveVideoToGallery(context: Context, sourceFile: File, title: String): Uri? =
            withContext(Dispatchers.IO) {
                if (!sourceFile.exists()) return@withContext null
                val safeName = title.replace(Regex("[^\\w\\u0600-\\u06FF-]"), "_").ifBlank { "Kadro" }
                val fileName = "${safeName}_${System.currentTimeMillis()}.mp4"

                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Kadro")
                        put(MediaStore.Video.Media.IS_PENDING, 1)
                    }
                }

                val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                }

                val targetUri = resolver.insert(collection, values) ?: return@withContext null
                return@withContext try {
                    resolver.openOutputStream(targetUri)?.use { out ->
                        FileInputStream(sourceFile).use { input ->
                            input.copyTo(out)
                        }
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        values.clear()
                        values.put(MediaStore.Video.Media.IS_PENDING, 0)
                        resolver.update(targetUri, values, null, null)
                    }
                    targetUri
                } catch (_: Exception) {
                    resolver.delete(targetUri, null, null)
                    null
                }
            }

        fun shareVideo(context: Context, filePath: String, title: String) {
            val file = File(filePath)
            if (!file.exists()) return
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "video/mp4"
                putExtra(Intent.EXTRA_STREAM, contentUri)
                putExtra(Intent.EXTRA_TITLE, title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "اشتراک‌گذاری ویدیو"))
        }
    }
}
