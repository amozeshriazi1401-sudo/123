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
import androidx.media3.effect.FrameDropEffect
import androidx.media3.effect.Presentation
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
import com.example.data.AudioBitratePreset
import com.example.data.CompressConfig
import com.example.data.CompressSourceInfo
import com.example.data.ExportCodec
import com.example.data.ExportConfig
import com.example.data.ExportHistoryItem
import com.example.data.ExportMode
import com.example.data.ExportQuality
import com.example.data.ExportResolution
import com.example.data.TransitionType
import com.example.data.VideoProject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

@UnstableApi
class VideoExportEngine(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var activeTransformer: Transformer? = null
    private var progressRunnable: Runnable? = null
    private var fastMergeJob: Job? = null
    private val cancelFlag = AtomicBoolean(false)

    fun startExport(
        project: VideoProject,
        overrideConfig: ExportConfig? = null,
        onProgress: (percent: Int, stageTextFa: String) -> Unit,
        onSuccess: (item: ExportHistoryItem, outputFile: File, fastMerged: Boolean) -> Unit,
        onError: (messageFa: String) -> Unit
    ) {
        cancel()
        cancelFlag.set(false)

        if (project.clips.isEmpty()) {
            onError("هیچ کلیپی برای خروجی وجود ندارد.")
            return
        }

        val config = overrideConfig ?: project.exportConfig
        val exportDir = File(context.filesDir, "exports").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val outputFile = File(exportDir, "Kadro_$stamp.mp4")

        // FAST PATH: zero-reencode lossless merge when preserving original quality & size
        val shouldTryFastMerge = config.mode == ExportMode.ORIGINAL_FAST && project.canUseLosslessFastMerge
        if (shouldTryFastMerge) {
            fastMergeJob = engineScope.launch {
                val res = FastVideoMerger.mergeLossless(
                    context = context,
                    clips = project.clips,
                    outputFile = outputFile,
                    cancelFlag = cancelFlag,
                    onProgress = { pct, stage ->
                        mainHandler.post { onProgress(pct, stage) }
                    }
                )
                when (res) {
                    is FastVideoMerger.Result.Success -> {
                        val item = ExportHistoryItem(
                            projectTitle = project.title.ifBlank { "ادغام کادرو" },
                            filePath = outputFile.absolutePath,
                            galleryUri = null,
                            resolutionLabel = "${res.width}×${res.height}",
                            codecLabel = "اصلی (سریع)",
                            fps = project.clips.firstOrNull()?.fps ?: 30,
                            durationMs = res.durationMs,
                            fileSizeBytes = outputFile.length()
                        )
                        onSuccess(item, outputFile, true)
                    }
                    FastVideoMerger.Result.Cancelled -> Unit
                    is FastVideoMerger.Result.Incompatible,
                    is FastVideoMerger.Result.Error -> {
                        if (!cancelFlag.get()) {
                            // Seamless fallback to Media3 Transformer with SOURCE-matched bitrate
                            startMedia3Merge(project, config, outputFile, onProgress, onSuccess, onError)
                        }
                    }
                }
            }
            return
        }

        startMedia3Merge(project, config, outputFile, onProgress, onSuccess, onError)
    }

    private fun startMedia3Merge(
        project: VideoProject,
        config: ExportConfig,
        outputFile: File,
        onProgress: (percent: Int, stageTextFa: String) -> Unit,
        onSuccess: (item: ExportHistoryItem, outputFile: File, fastMerged: Boolean) -> Unit,
        onError: (messageFa: String) -> Unit
    ) {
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
        sequences.add(EditedMediaItemSequence.withAudioAndVideoFrom(videoItems))

        project.backgroundAudio?.let { bg ->
            val bgMediaItem = MediaItem.fromUri(Uri.parse(bg.uriString))
            val bgEdited = EditedMediaItem.Builder(bgMediaItem)
                .setEffects(Effects(listOf(VolumeAudioProcessor(bg.volume)), emptyList()))
                .build()
            sequences.add(
                EditedMediaItemSequence.withAudioFrom(listOf(bgEdited))
                    .buildUpon()
                    .setIsLooping(bg.loop)
                    .build()
            )
        }

        val firstClip = project.clips.firstOrNull()
        val keepOriginalDimensions = (config.mode == ExportMode.ORIGINAL_FAST || config.resolution == ExportResolution.ORIGINAL) &&
            project.aspectRatio == com.example.data.AspectRatioPreset.ORIGINAL

        val (targetW, targetH) = if (keepOriginalDimensions) {
            (firstClip?.width ?: 1080) to (firstClip?.height ?: 1920)
        } else {
            VideoEffectsFactory.computeTargetDimensions(
                project.aspectRatio,
                if (config.resolution == ExportResolution.ORIGINAL) ExportResolution.FHD_1080 else config.resolution,
                firstClip
            )
        }

        val globalEffects = mutableListOf<Effect>()
        if (!keepOriginalDimensions) {
            globalEffects.add(
                VideoEffectsFactory.buildPresentationEffect(
                    aspectRatio = project.aspectRatio,
                    resolution = if (config.resolution == ExportResolution.ORIGINAL) ExportResolution.FHD_1080 else config.resolution,
                    fillCrop = project.fillCropFrame,
                    firstClip = firstClip
                )
            )
        }
        if (config.fps > 0) {
            globalEffects.add(FrameDropEffect.createDefaultFrameDropEffect(config.fps.toFloat()))
        }
        VideoEffectsFactory.buildTextOverlayEffect(context, project.textOverlay, targetW)?.let {
            globalEffects.add(it)
        }

        val composition = Composition.Builder(sequences)
            .setEffects(Effects(emptyList(), globalEffects))
            .build()

        val videoMimeType = if (config.codec == ExportCodec.H265) MimeTypes.VIDEO_H265 else MimeTypes.VIDEO_H264

        // CRITICAL FIX: never force 16-50 Mbps when merging compact videos!
        // Match the weighted average source bitrate in ORIGINAL_FAST or SOURCE quality mode.
        val sourceAvgBps = project.weightedAverageSourceBitrateBps
        val targetBitrateBps = if (config.mode == ExportMode.ORIGINAL_FAST || config.quality == ExportQuality.SOURCE) {
            sourceAvgBps.toInt().coerceIn(250_000, 35_000_000)
        } else {
            (config.quality.mbps * 1_000_000f).toInt().coerceIn(250_000, 40_000_000)
        }

        val encoderFactory = DefaultEncoderFactory.Builder(context)
            .setRequestedVideoEncoderSettings(
                VideoEncoderSettings.Builder().setBitrate(targetBitrateBps).build()
            )
            .setEnableFallback(true)
            .build()

        onProgress(3, "آماده‌سازی ادغام هم‌کیفیت با منبع…")

        val transformer = Transformer.Builder(context)
            .setVideoMimeType(videoMimeType)
            .setEncoderFactory(encoderFactory)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    stopPolling()
                    activeTransformer = null
                    val item = ExportHistoryItem(
                        projectTitle = project.title.ifBlank { "خروجی کادرو" },
                        filePath = outputFile.absolutePath,
                        galleryUri = null,
                        resolutionLabel = "${targetW}×${targetH}",
                        codecLabel = if (config.mode == ExportMode.ORIGINAL_FAST) "هم‌کیفیت منبع" else config.codec.label,
                        fps = if (config.fps > 0) config.fps else (firstClip?.fps ?: 30),
                        durationMs = if (exportResult.durationMs > 0) exportResult.durationMs else project.totalDurationMs,
                        fileSizeBytes = outputFile.length()
                    )
                    onSuccess(item, outputFile, false)
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    stopPolling()
                    activeTransformer = null
                    runCatching { outputFile.delete() }
                    val friendlyMsg = when (exportException.errorCode) {
                        ExportException.ERROR_CODE_ENCODER_INIT_FAILED ->
                            "کدک یا رزولوشن انتخابی روی این دستگاه پشتیبانی نشد. لطفاً با H.264 امتحان کنید."
                        ExportException.ERROR_CODE_IO_FILE_NOT_FOUND ->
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
            startPolling(transformer, isCompression = false, startTimeMs = System.currentTimeMillis(), onProgress = { pct, stage, _ ->
                onProgress(pct, stage)
            })
        } catch (e: Exception) {
            stopPolling()
            activeTransformer = null
            onError("امکان شروع خروجی وجود ندارد: ${e.localizedMessage ?: "خطای ناشناخته"}")
        }
    }

    /**
     * Dedicated high-precision Video Compressor engine.
     * Feeds the exact computed targetVideoBps into Media3 VideoEncoderSettings
     * so the real output file size lands right on the predicted estimate.
     */
    fun startCompression(
        source: CompressSourceInfo,
        config: CompressConfig,
        onProgress: (percent: Int, stageTextFa: String, elapsedSec: Int) -> Unit,
        onSuccess: (item: ExportHistoryItem, outputFile: File) -> Unit,
        onError: (messageFa: String) -> Unit
    ) {
        cancel()
        cancelFlag.set(false)

        val exportDir = File(context.filesDir, "exports").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val outputFile = File(exportDir, "Kadro_Compressed_$stamp.mp4")

        val (outW, outH) = config.computeOutputDimensions(source)
        val targetVideoBps = config.calculateTargetVideoBitrateBps(source).toInt().coerceIn(80_000, 35_000_000)
        val removeAudio = !source.hasAudio || config.audioBitrate == AudioBitratePreset.MUTE

        val videoEffects = mutableListOf<Effect>()
        val isResized = outW != source.width || outH != source.height
        if (isResized) {
            videoEffects.add(
                Presentation.createForWidthAndHeight(
                    outW,
                    outH,
                    Presentation.LAYOUT_SCALE_TO_FIT
                )
            )
        }
        if (config.targetFps > 0 && config.targetFps < source.fps) {
            videoEffects.add(FrameDropEffect.createDefaultFrameDropEffect(config.targetFps.toFloat()))
        }

        val mediaItem = MediaItem.fromUri(Uri.parse(source.uriString))
        val edited = EditedMediaItem.Builder(mediaItem)
            .setRemoveAudio(removeAudio)
            .setEffects(Effects(emptyList(), videoEffects))
            .build()

        val videoMime = if (config.codec == ExportCodec.H265) MimeTypes.VIDEO_H265 else MimeTypes.VIDEO_H264

        val encoderFactory = DefaultEncoderFactory.Builder(context)
            .setRequestedVideoEncoderSettings(
                VideoEncoderSettings.Builder()
                    .setBitrate(targetVideoBps)
                    .build()
            )
            .setEnableFallback(true)
            .build()

        val startTime = System.currentTimeMillis()
        onProgress(2, "شروع فشرده‌سازی با بیت‌ریت دقیق…", 0)

        val transformer = Transformer.Builder(context)
            .setVideoMimeType(videoMime)
            .setEncoderFactory(encoderFactory)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    stopPolling()
                    activeTransformer = null
                    val actualSize = outputFile.length()
                    val item = ExportHistoryItem(
                        projectTitle = "${source.displayName} (فشرده)",
                        filePath = outputFile.absolutePath,
                        galleryUri = null,
                        resolutionLabel = "${outW}×${outH}",
                        codecLabel = config.codec.label,
                        fps = if (config.targetFps > 0) config.targetFps else source.fps,
                        durationMs = if (exportResult.durationMs > 0) exportResult.durationMs else source.durationMs,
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
                    val friendly = when (exportException.errorCode) {
                        ExportException.ERROR_CODE_ENCODER_INIT_FAILED ->
                            "این کدک یا رزولوشن روی دستگاه پشتیبانی نشد؛ با H.264 امتحان کنید."
                        else -> "خطا در کاهش حجم ویدیو: ${exportException.localizedMessage ?: "نامشخص"}"
                    }
                    onError(friendly)
                }
            })
            .build()

        activeTransformer = transformer
        try {
            transformer.start(edited, outputFile.absolutePath)
            startPolling(transformer, isCompression = true, startTimeMs = startTime, onProgress = onProgress)
        } catch (e: Exception) {
            stopPolling()
            activeTransformer = null
            onError("امکان شروع فشرده‌سازی نیست: ${e.localizedMessage ?: "خطا"}")
        }
    }

    private fun startPolling(
        transformer: Transformer,
        isCompression: Boolean,
        startTimeMs: Long,
        onProgress: (percent: Int, stageTextFa: String, elapsedSec: Int) -> Unit
    ) {
        val holder = ProgressHolder()
        val runnable = object : Runnable {
            override fun run() {
                if (activeTransformer !== transformer) return
                val state = transformer.getProgress(holder)
                val elapsedSec = ((System.currentTimeMillis() - startTimeMs) / 1000L).toInt()
                if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                    val pct = holder.progress.coerceIn(0, 99)
                    val stage = if (isCompression) {
                        when {
                            pct < 20 -> "تحلیل فریم‌ها و تنظیم بیت‌ریت هدف…"
                            pct < 80 -> "فشرده‌سازی هوشمند ویدیو…"
                            else -> "نهایی‌سازی فایل کم‌حجم…"
                        }
                    } else {
                        when {
                            pct < 20 -> "برش و همگام‌سازی کلیپ‌ها…"
                            pct < 85 -> "ادغام و اعمال افکت‌ها…"
                            else -> "نهایی‌سازی فایل MP4…"
                        }
                    }
                    onProgress(pct, stage, elapsedSec)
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
        cancelFlag.set(true)
        fastMergeJob?.cancel()
        fastMergeJob = null
        stopPolling()
        activeTransformer?.let { runCatching { it.cancel() } }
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
                        FileInputStream(sourceFile).use { input -> input.copyTo(out) }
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
