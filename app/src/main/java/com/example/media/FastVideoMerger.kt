package com.example.media

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import com.example.data.VideoClip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max

/**
 * Zero-reencode lossless MP4 stream-copy merger using MediaExtractor + MediaMuxer.
 * Merges compatible clips at disk-copy speed (~10-50x faster than re-encoding)
 * while preserving 100% original quality and exact sum file size.
 */
object FastVideoMerger {

    sealed interface Result {
        data class Success(val outputFile: File, val durationMs: Long, val width: Int, val height: Int) : Result
        data class Incompatible(val reason: String) : Result
        data object Cancelled : Result
        data class Error(val message: String) : Result
    }

    private data class TrackProfile(
        val videoIndex: Int,
        val videoFormat: MediaFormat,
        val videoMime: String,
        val width: Int,
        val height: Int,
        val rotation: Int,
        val audioIndex: Int,
        val audioFormat: MediaFormat?,
        val audioMime: String?,
        val sampleRate: Int,
        val channelCount: Int
    )

    suspend fun mergeLossless(
        context: Context,
        clips: List<VideoClip>,
        outputFile: File,
        cancelFlag: AtomicBoolean,
        onProgress: (percent: Int, stageTextFa: String) -> Unit
    ): Result = withContext(Dispatchers.IO) {
        if (clips.isEmpty()) return@withContext Result.Error("کلیپی برای ادغام وجود ندارد")

        onProgress(3, "بررسی سازگاری برای ادغام فوری بدون افت کیفیت…")

        // 1. Validate track compatibility across all input clips
        val profiles = mutableListOf<TrackProfile>()
        for (clip in clips) {
            if (cancelFlag.get()) return@withContext Result.Cancelled
            val profile = readProfile(context, Uri.parse(clip.uriString))
                ?: return@withContext Result.Incompatible("ساختار یکی از ویدیوها قابل خواندن نیست")
            profiles.add(profile)
        }

        val ref = profiles.first()
        for (i in 1 until profiles.size) {
            val p = profiles[i]
            val sameVideo = p.videoMime == ref.videoMime &&
                p.width == ref.width &&
                p.height == ref.height &&
                p.rotation == ref.rotation
            val sameAudioPresence = (p.audioIndex >= 0) == (ref.audioIndex >= 0)
            val sameAudioFormat = if (ref.audioIndex >= 0) {
                p.audioMime == ref.audioMime &&
                    p.sampleRate == ref.sampleRate &&
                    p.channelCount == ref.channelCount
            } else true

            if (!sameVideo || !sameAudioPresence || !sameAudioFormat) {
                return@withContext Result.Incompatible("فرمت یا رزولوشن کلیپ‌ها متفاوت است")
            }
        }

        // Only support MP4-muxable codecs directly
        val supportedVideo = ref.videoMime in setOf(
            MediaFormat.MIMETYPE_VIDEO_AVC,
            MediaFormat.MIMETYPE_VIDEO_HEVC,
            MediaFormat.MIMETYPE_VIDEO_MPEG4
        )
        val supportedAudio = ref.audioMime == null || ref.audioMime in setOf(
            MediaFormat.MIMETYPE_AUDIO_AAC,
            MediaFormat.MIMETYPE_AUDIO_AMR_NB,
            MediaFormat.MIMETYPE_AUDIO_AMR_WB
        )
        if (!supportedVideo || !supportedAudio) {
            return@withContext Result.Incompatible("کدک یکی از فایل‌ها نیاز به تبدیل دارد")
        }

        // 2. Copy compressed samples directly into one MP4 container
        var muxer: MediaMuxer? = null
        val buffer = ByteBuffer.allocateDirect(2 * 1024 * 1024) // 2 MB sample buffer
        val bufferInfo = MediaCodec.BufferInfo()
        var videoOffsetUs = 0L
        var audioOffsetUs = 0L
        val totalExpectedUs = clips.sumOf { it.trimmedDurationMs * 1000L }.coerceAtLeast(1L)

        try {
            if (outputFile.exists()) outputFile.delete()
            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            if (ref.rotation != 0) {
                muxer.setOrientationHint(ref.rotation)
            }
            val muxVideoTrack = muxer.addTrack(ref.videoFormat)
            val muxAudioTrack = if (ref.audioFormat != null) muxer.addTrack(ref.audioFormat) else -1
            muxer.start()

            onProgress(8, "ادغام فوری بدون تغییر کیفیت و حجم…")

            for (idx in clips.indices) {
                if (cancelFlag.get()) {
                    runCatching { muxer.stop() }
                    runCatching { outputFile.delete() }
                    return@withContext Result.Cancelled
                }

                val clip = clips[idx]
                val prof = profiles[idx]
                val startUs = clip.trimStartMs.coerceAtLeast(0L) * 1000L
                val endUs = clip.trimEndMs.coerceAtLeast(clip.trimStartMs + 300L) * 1000L

                val videoMaxPts = copyTrackSamples(
                    context = context,
                    uri = Uri.parse(clip.uriString),
                    sourceTrackIndex = prof.videoIndex,
                    muxer = muxer,
                    muxTrackIndex = muxVideoTrack,
                    startUs = startUs,
                    endUs = endUs,
                    ptsOffsetUs = videoOffsetUs,
                    buffer = buffer,
                    bufferInfo = bufferInfo,
                    cancelFlag = cancelFlag,
                    onSamplePts = { currentAbsoluteUs ->
                        val pct = (8 + ((currentAbsoluteUs * 88) / totalExpectedUs).toInt()).coerceIn(8, 96)
                        onProgress(pct, "ادغام مستقیم کلیپ ${idx + 1} از ${clips.size} (بدون کاهش کیفیت)…")
                    }
                )

                val audioMaxPts = if (prof.audioIndex >= 0 && muxAudioTrack >= 0) {
                    copyTrackSamples(
                        context = context,
                        uri = Uri.parse(clip.uriString),
                        sourceTrackIndex = prof.audioIndex,
                        muxer = muxer,
                        muxTrackIndex = muxAudioTrack,
                        startUs = startUs,
                        endUs = endUs,
                        ptsOffsetUs = max(audioOffsetUs, videoOffsetUs),
                        buffer = buffer,
                        bufferInfo = bufferInfo,
                        cancelFlag = cancelFlag,
                        onSamplePts = null
                    )
                } else 0L

                if (cancelFlag.get()) {
                    runCatching { muxer.stop() }
                    runCatching { outputFile.delete() }
                    return@withContext Result.Cancelled
                }

                val fallbackStepUs = clip.trimmedDurationMs * 1000L
                val frameGapUs = 33_333L // ~1 frame at 30fps so clips never overlap
                videoOffsetUs = max(videoOffsetUs + fallbackStepUs, videoMaxPts + frameGapUs)
                audioOffsetUs = max(audioOffsetUs + fallbackStepUs, audioMaxPts + 21_333L)
            }

            muxer.stop()
            muxer.release()
            muxer = null

            if (!outputFile.exists() || outputFile.length() < 10_000L) {
                return@withContext Result.Incompatible("خروجی remux خالی بود")
            }

            onProgress(100, "ادغام فوری کامل شد!")
            val displayW = if (ref.rotation == 90 || ref.rotation == 270) ref.height else ref.width
            val displayH = if (ref.rotation == 90 || ref.rotation == 270) ref.width else ref.height
            return@withContext Result.Success(
                outputFile = outputFile,
                durationMs = max(videoOffsetUs, audioOffsetUs) / 1000L,
                width = displayW,
                height = displayH
            )
        } catch (e: Exception) {
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { outputFile.delete() }
            return@withContext Result.Incompatible("نیاز به ادغام با موتور Media3: ${e.message ?: ""}")
        }
    }

    private fun copyTrackSamples(
        context: Context,
        uri: Uri,
        sourceTrackIndex: Int,
        muxer: MediaMuxer,
        muxTrackIndex: Int,
        startUs: Long,
        endUs: Long,
        ptsOffsetUs: Long,
        buffer: ByteBuffer,
        bufferInfo: MediaCodec.BufferInfo,
        cancelFlag: AtomicBoolean,
        onSamplePts: ((Long) -> Unit)?
    ): Long {
        val extractor = MediaExtractor()
        var lastWrittenPts = ptsOffsetUs
        var lastProgressEmitMs = 0L
        try {
            extractor.setDataSource(context, uri, null)
            extractor.selectTrack(sourceTrackIndex)
            if (startUs > 0L) {
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            }

            var firstSamplePts = -1L
            while (!cancelFlag.get()) {
                buffer.clear()
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break

                val sampleTimeUs = extractor.sampleTime
                if (sampleTimeUs < 0L) break
                if (endUs > startUs && sampleTimeUs > endUs) break

                if (firstSamplePts < 0L) {
                    firstSamplePts = sampleTimeUs
                }
                val relativePts = (sampleTimeUs - firstSamplePts).coerceAtLeast(0L)
                val targetPts = ptsOffsetUs + relativePts

                // Enforce monotonic PTS inside MP4 container
                val finalPts = if (targetPts <= lastWrittenPts && lastWrittenPts > ptsOffsetUs) {
                    lastWrittenPts + 1_000L
                } else {
                    targetPts
                }

                bufferInfo.offset = 0
                bufferInfo.size = sampleSize
                bufferInfo.presentationTimeUs = finalPts
                bufferInfo.flags = if ((extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                    MediaCodec.BUFFER_FLAG_KEY_FRAME
                } else 0

                muxer.writeSampleData(muxTrackIndex, buffer, bufferInfo)
                lastWrittenPts = finalPts

                if (onSamplePts != null) {
                    val now = System.currentTimeMillis()
                    if (now - lastProgressEmitMs > 180L) {
                        lastProgressEmitMs = now
                        onSamplePts(finalPts)
                    }
                }
                extractor.advance()
            }
        } finally {
            runCatching { extractor.release() }
        }
        return lastWrittenPts
    }

    private fun readProfile(context: Context, uri: Uri): TrackProfile? {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(context, uri, null)
            var videoIdx = -1
            var videoFmt: MediaFormat? = null
            var videoMime = ""
            var width = 0
            var height = 0
            var rotation = 0

            var audioIdx = -1
            var audioFmt: MediaFormat? = null
            var audioMime: String? = null
            var sampleRate = 0
            var channelCount = 0

            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/") && videoIdx < 0) {
                    videoIdx = i
                    videoFmt = fmt
                    videoMime = mime
                    width = fmt.getInteger(MediaFormat.KEY_WIDTH)
                    height = fmt.getInteger(MediaFormat.KEY_HEIGHT)
                    rotation = if (fmt.containsKey(MediaFormat.KEY_ROTATION)) {
                        runCatching { fmt.getInteger(MediaFormat.KEY_ROTATION) }.getOrDefault(0)
                    } else 0
                } else if (mime.startsWith("audio/") && audioIdx < 0) {
                    audioIdx = i
                    audioFmt = fmt
                    audioMime = mime
                    sampleRate = if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        runCatching { fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE) }.getOrDefault(0)
                    } else 0
                    channelCount = if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        runCatching { fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT) }.getOrDefault(0)
                    } else 0
                }
            }

            if (videoIdx < 0 || videoFmt == null) return null
            TrackProfile(
                videoIndex = videoIdx,
                videoFormat = videoFmt,
                videoMime = videoMime,
                width = width,
                height = height,
                rotation = rotation,
                audioIndex = audioIdx,
                audioFormat = audioFmt,
                audioMime = audioMime,
                sampleRate = sampleRate,
                channelCount = channelCount
            )
        } catch (_: Exception) {
            null
        } finally {
            runCatching { extractor.release() }
        }
    }
}
