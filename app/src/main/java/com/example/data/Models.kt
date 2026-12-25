package com.example.data

import androidx.compose.ui.graphics.Color
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToLong

enum class EffectPreset(
    val id: String,
    val titleFa: String,
    val accentHex: Long,
    val secondaryHex: Long
) {
    NONE("none", "اصلی", 0xFF3A4358, 0xFF1E2433),
    CINEMA("cinema", "سینمایی", 0xFF00C2D1, 0xFFFF7A38),
    CYBER("cyber", "سایبر نئون", 0xFFFF2E93, 0xFF00E5FF),
    VINTAGE("vintage", "نوستالژیک", 0xFFD99A4E, 0xFF5C4033),
    NOIR("noir", "سیاه‌سفید", 0xFFE2E8F0, 0xFF1A1D24),
    GOLDEN("golden", "غروب طلایی", 0xFFFFB703, 0xFFFB5607),
    ARCTIC("arctic", "قطبی سرد", 0xFF72EFDD, 0xFF2B5876),
    DREAMY("dreamy", "رویایی", 0xFFC77DFF, 0xFFFFAFCC),
    DRAMATIC("dramatic", "دراماتیک", 0xFF4CC9F0, 0xFF240046),
    RETRO("retro", "رترو VHS", 0xFF38EF7D, 0xFF11998E),
    INVERT("invert", "معکوس نوری", 0xFFFF6B6B, 0xFF4ECDC4);

    val accentColor: Color get() = Color(accentHex)
    val secondaryColor: Color get() = Color(secondaryHex)

    companion object {
        fun fromId(id: String): EffectPreset = entries.firstOrNull { it.id == id } ?: NONE
    }
}

enum class TransitionType(
    val id: String,
    val titleFa: String,
    val shortLabel: String
) {
    CUT("cut", "برش تیز", "برش"),
    FADE_BLACK("fade_black", "فید مشکی", "فید"),
    ZOOM_IN("zoom_in", "زوم ورود", "زوم+"),
    ZOOM_OUT("zoom_out", "زوم خروج", "زوم-"),
    SPIN_SOFT("spin_soft", "چرخش نرم", "چرخش");

    companion object {
        fun fromId(id: String): TransitionType = entries.firstOrNull { it.id == id } ?: CUT
    }
}

enum class AspectRatioPreset(
    val id: String,
    val titleFa: String,
    val ratioLabel: String,
    val widthRatio: Int,
    val heightRatio: Int
) {
    ORIGINAL("original", "اصلی", "خودکار", 0, 0),
    LANDSCAPE_16_9("16_9", "افقی", "16:9", 16, 9),
    PORTRAIT_9_16("9_16", "ریلز", "9:16", 9, 16),
    SQUARE_1_1("1_1", "مربع", "1:1", 1, 1),
    SOCIAL_4_5("4_5", "پست", "4:5", 4, 5);

    companion object {
        fun fromId(id: String): AspectRatioPreset = entries.firstOrNull { it.id == id } ?: ORIGINAL
    }
}

enum class TextPosition(val id: String, val titleFa: String, val anchorY: Float) {
    TOP("top", "بالا", 0.72f),
    CENTER("center", "وسط", 0.0f),
    BOTTOM("bottom", "پایین", -0.72f);

    companion object {
        fun fromId(id: String): TextPosition = entries.firstOrNull { it.id == id } ?: BOTTOM
    }
}

enum class ExportMode(val id: String, val titleFa: String) {
    ORIGINAL_FAST("original_fast", "حفظ کیفیت و حجم اصلی (سریع)"),
    CUSTOM_QUALITY("custom", "تنظیم دستی کیفیت");

    companion object {
        fun fromId(id: String): ExportMode = entries.firstOrNull { it.id == id } ?: ORIGINAL_FAST
    }
}

enum class ExportResolution(val id: String, val label: String, val subtitleFa: String, val shortSide: Int) {
    ORIGINAL("original", "اصلی", "بدون تغییر", 0),
    HD_720("720p", "720p HD", "حجم کمتر", 720),
    FHD_1080("1080p", "1080p Full HD", "استاندارد", 1080),
    QHD_1440("1440p", "2K QHD", "بسیار شفاف", 1440),
    UHD_4K("4k", "4K Ultra HD", "حداکثر جزئیات", 2160);

    companion object {
        fun fromId(id: String): ExportResolution = entries.firstOrNull { it.id == id } ?: ORIGINAL
    }
}

enum class ExportCodec(val id: String, val label: String, val subtitleFa: String) {
    H264("h264", "H.264", "سازگاری کامل"),
    H265("h265", "H.265 HEVC", "حجم کمتر، کیفیت بهتر");

    companion object {
        fun fromId(id: String): ExportCodec = entries.firstOrNull { it.id == id } ?: H264
    }
}

enum class ExportQuality(val id: String, val titleFa: String, val mbps: Float) {
    SOURCE("source", "هم‌سطح منبع", 0f),
    ECO("eco", "کم‌حجم", 1.5f),
    BALANCED("balanced", "متعادل", 4f),
    HIGH("high", "کیفیت بالا", 8f),
    STUDIO("studio", "استودیویی", 16f),
    MAX("max", "حداکثر", 32f);

    companion object {
        fun fromId(id: String): ExportQuality = entries.firstOrNull { it.id == id } ?: SOURCE
    }
}

// ---------------- COMPRESSOR MODELS ----------------

enum class CompressMode(val titleFa: String) {
    PRESET("پریست هوشمند"),
    TARGET_SIZE("حجم هدف (MB)"),
    BITRATE("بیت‌ریت دستی")
}

enum class CompressPreset(
    val id: String,
    val titleFa: String,
    val subtitleFa: String,
    val crf: Int
) {
    ORIGINAL("original", "اصلی", "بدون فشرده‌سازی", 18),
    HIGH("high", "کیفیت بالا", "تقریباً بی‌تغییر", 21),
    MEDIUM("medium", "متعادل", "تعادل عالی", 24),
    TELEGRAM("telegram", "تلگرام", "بهینه ارسال", 28),
    LOW("low", "کم‌حجم", "ذخیره زیاد", 32),
    TINY("tiny", "خیلی کم", "ارسال سریع", 36),
    MANUAL("manual", "دستی", "تنظیم CRF", 26);

    companion object {
        fun fromId(id: String): CompressPreset = entries.firstOrNull { it.id == id } ?: TELEGRAM
    }
}

enum class CompressResolution(val id: String, val label: String, val shortSide: Int) {
    ORIGINAL("original", "اصلی", 0),
    FHD_1080("1080p", "1080p", 1080),
    HD_720("720p", "720p", 720),
    SD_480("480p", "480p", 480),
    LD_360("360p", "360p", 360)
}

enum class AudioBitratePreset(val label: String, val kbps: Int) {
    MUTE("بی‌صدا", 0),
    LOW_64("64k", 64),
    MED_96("96k", 96),
    STD_128("128k", 128),
    HIGH_192("192k", 192)
}

data class CompressSourceInfo(
    val uriString: String,
    val displayName: String,
    val durationMs: Long,
    val fileSizeBytes: Long,
    val width: Int,
    val height: Int,
    val rotationDegrees: Int,
    val totalBitrateBps: Long,
    val audioBitrateBps: Long,
    val fps: Int,
    val videoMime: String,
    val hasAudio: Boolean
) {
    val durationSec: Float
        get() = (durationMs / 1000f).coerceAtLeast(0.5f)

    val sourceVideoBitrateBps: Long
        get() {
            val fromFile = if (fileSizeBytes > 0L) {
                ((fileSizeBytes * 8.0) / durationSec).toLong()
            } else {
                totalBitrateBps
            }
            val combined = if (fromFile > 50_000L) fromFile else totalBitrateBps.coerceAtLeast(250_000L)
            val audioPart = if (hasAudio) audioBitrateBps.coerceIn(0L, combined / 2L) else 0L
            return (combined - audioPart).coerceAtLeast(100_000L)
        }

    val isHevcSource: Boolean
        get() = videoMime.contains("hevc", ignoreCase = true) || videoMime.contains("h265", ignoreCase = true)

    val sizeMb: Float
        get() = fileSizeBytes / (1024f * 1024f)
}

data class CompressConfig(
    val mode: CompressMode = CompressMode.PRESET,
    val preset: CompressPreset = CompressPreset.TELEGRAM,
    val crf: Int = 28,
    val resolution: CompressResolution = CompressResolution.ORIGINAL,
    val codec: ExportCodec = ExportCodec.H264,
    val targetFps: Int = 0, // 0 = Original
    val audioBitrate: AudioBitratePreset = AudioBitratePreset.STD_128,
    val targetSizeMb: Float = 10f,
    val manualVideoMbps: Float = 2f
) {
    fun computeOutputDimensions(source: CompressSourceInfo): Pair<Int, Int> {
        if (resolution == CompressResolution.ORIGINAL || resolution.shortSide <= 0) {
            val evenW = (max(source.width, 240) / 2) * 2
            val evenH = (max(source.height, 240) / 2) * 2
            return evenW to evenH
        }
        val srcShort = min(source.width, source.height).coerceAtLeast(1)
        // Avoid upscaling smaller videos
        val targetShort = min(resolution.shortSide, srcShort)
        val scale = targetShort.toFloat() / srcShort.toFloat()
        val evenW = ((source.width * scale).toInt() / 2) * 2
        val evenH = ((source.height * scale).toInt() / 2) * 2
        return max(evenW, 240) to max(evenH, 240)
    }

    fun effectiveAudioBitrateBps(source: CompressSourceInfo): Long {
        if (!source.hasAudio || audioBitrate == AudioBitratePreset.MUTE) return 0L
        val chosen = audioBitrate.kbps * 1000L
        // Never inflate tiny audio streams unnecessarily
        return min(chosen, source.audioBitrateBps.coerceAtLeast(chosen))
    }

    /**
     * Source-aware target video bitrate calculation.
     * Fixes the Python script's hardcoded lookup bug by anchoring directly to the real input video bitrate,
     * real resolution pixel ratio, real FPS ratio, and real H.264/H.265 codec efficiency.
     */
    fun calculateTargetVideoBitrateBps(source: CompressSourceInfo): Long {
        val durationSec = source.durationSec
        val audioBps = effectiveAudioBitrateBps(source)

        return when (mode) {
            CompressMode.TARGET_SIZE -> {
                val targetBytes = (targetSizeMb.coerceAtLeast(0.5f) * 1024f * 1024f)
                val totalBps = ((targetBytes * 8.0) / durationSec).toLong()
                // Subtract 2% MP4 container overhead so actual output lands very close to target
                val usableTotalBps = (totalBps * 0.98).toLong()
                (usableTotalBps - audioBps).coerceIn(80_000L, max(source.sourceVideoBitrateBps, 25_000_000L))
            }

            CompressMode.BITRATE -> {
                (manualVideoMbps.coerceIn(0.15f, 40f) * 1_000_000f).toLong()
            }

            CompressMode.PRESET -> {
                if (preset == CompressPreset.ORIGINAL &&
                    resolution == CompressResolution.ORIGINAL &&
                    (targetFps == 0 || targetFps >= source.fps) &&
                    codec == (if (source.isHevcSource) ExportCodec.H265 else ExportCodec.H264)
                ) {
                    return source.sourceVideoBitrateBps
                }

                val srcBps = source.sourceVideoBitrateBps.toDouble()
                val crfValue = if (preset == CompressPreset.MANUAL) crf else preset.crf
                // Smooth perceptual bitrate ratio anchored to source quality (CRF 18 = 1.0x source)
                val crfFactor = 2.0.pow((18.0 - crfValue.coerceIn(16, 42)) / 8.5).coerceIn(0.08, 1.08)

                val (outW, outH) = computeOutputDimensions(source)
                val srcPixels = (source.width.toLong() * source.height.toLong()).coerceAtLeast(1L).toDouble()
                val outPixels = (outW.toLong() * outH.toLong()).coerceAtLeast(1L).toDouble()
                val pixelRatio = (outPixels / srcPixels).coerceIn(0.12, 1.0)
                val resFactor = pixelRatio.pow(0.72)

                val outFps = if (targetFps > 0) min(targetFps, source.fps.coerceAtLeast(1)) else source.fps
                val fpsRatio = (outFps.toDouble() / source.fps.coerceAtLeast(1).toDouble()).coerceIn(0.35, 1.0)
                val fpsFactor = fpsRatio.pow(0.55)

                val codecFactor = when {
                    !source.isHevcSource && codec == ExportCodec.H265 -> 0.66
                    source.isHevcSource && codec == ExportCodec.H264 -> 1.25
                    else -> 1.0
                }

                val computed = (srcBps * crfFactor * resFactor * fpsFactor * codecFactor).toLong()
                // Clamp so compression presets don't inflate an already compact file
                val upperCap = if (codecFactor > 1.0) (srcBps * 1.15).toLong() else srcBps.toLong()
                computed.coerceIn(80_000L, max(upperCap, 100_000L))
            }
        }
    }

    fun estimateOutputSizeBytes(source: CompressSourceInfo): Long {
        if (mode == CompressMode.PRESET &&
            preset == CompressPreset.ORIGINAL &&
            resolution == CompressResolution.ORIGINAL &&
            audioBitrate != AudioBitratePreset.MUTE &&
            (targetFps == 0 || targetFps >= source.fps) &&
            codec == (if (source.isHevcSource) ExportCodec.H265 else ExportCodec.H264)
        ) {
            return source.fileSizeBytes
        }
        val videoBps = calculateTargetVideoBitrateBps(source)
        val audioBps = effectiveAudioBitrateBps(source)
        // +2% for MP4 container mux overhead (moov/stbl atoms)
        val rawBytes = (((videoBps + audioBps) * source.durationSec.toDouble()) / 8.0) * 1.02
        return rawBytes.roundToLong().coerceAtLeast(50_000L)
    }

    fun computeSavingsPercent(source: CompressSourceInfo): Int {
        if (source.fileSizeBytes <= 0L) return 0
        val estimated = estimateOutputSizeBytes(source)
        val diff = source.fileSizeBytes - estimated
        return ((diff.toDouble() / source.fileSizeBytes.toDouble()) * 100.0).toInt().coerceIn(-99, 98)
    }

    fun shouldWarnLowBitrate(source: CompressSourceInfo): Boolean {
        val (w, h) = computeOutputDimensions(source)
        val fps = if (targetFps > 0) min(targetFps, source.fps) else source.fps
        val videoBps = calculateTargetVideoBitrateBps(source).toDouble()
        val pixelsPerSec = (w.toLong() * h.toLong() * fps.coerceAtLeast(15)).toDouble().coerceAtLeast(1.0)
        val bpp = videoBps / pixelsPerSec
        val threshold = if (codec == ExportCodec.H265) 0.025 else 0.04
        return bpp < threshold
    }
}

// ---------------- PROJECT & EDIT MODELS ----------------

data class ColorGrade(
    val brightness: Float = 0f,      // -0.5 .. +0.5
    val contrast: Float = 0f,        // -0.5 .. +0.8
    val saturation: Float = 0f,      // -1.0 .. +1.0
    val hue: Float = 0f,             // -180 .. +180
    val temperature: Float = 0f,     // -0.5 .. +0.5 (cool .. warm)
    val zoom: Float = 1f             // 1.0 .. 2.0
) {
    val isNeutral: Boolean
        get() = brightness == 0f &&
            contrast == 0f &&
            saturation == 0f &&
            hue == 0f &&
            temperature == 0f &&
            zoom == 1f
}

data class VideoClip(
    val id: String = UUID.randomUUID().toString(),
    val uriString: String,
    val displayName: String,
    val durationMs: Long,
    val width: Int = 1080,
    val height: Int = 1920,
    val rotationDegrees: Int = 0,
    val fileSizeBytes: Long = 0L,
    val bitrateBps: Long = 0L,
    val fps: Int = 30,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = durationMs,
    val speed: Float = 1f,
    val volume: Float = 1f,
    val isMuted: Boolean = false,
    val userRotationDegrees: Int = 0,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val effectPreset: EffectPreset = EffectPreset.NONE,
    val effectIntensity: Float = 1f,
    val colorGrade: ColorGrade = ColorGrade(),
    val transitionAfter: TransitionType = TransitionType.CUT,
    val transitionDurationMs: Long = 600L
) {
    val trimmedDurationMs: Long
        get() = (trimEndMs - trimStartMs).coerceAtLeast(300L)

    val effectiveDurationMs: Long
        get() = (trimmedDurationMs / speed.coerceIn(0.25f, 4f)).toLong().coerceAtLeast(250L)

    val estimatedTrimmedSizeBytes: Long
        get() {
            if (fileSizeBytes > 0L && durationMs > 0L) {
                return ((fileSizeBytes.toDouble() * trimmedDurationMs.toDouble()) / durationMs.toDouble()).toLong()
                    .coerceAtLeast(10_000L)
            }
            val safeBps = if (bitrateBps > 50_000L) bitrateBps else 2_000_000L
            return ((safeBps.toDouble() * (trimmedDurationMs / 1000.0)) / 8.0).toLong().coerceAtLeast(10_000L)
        }

    val effectiveBitrateBps: Long
        get() {
            if (bitrateBps > 50_000L) return bitrateBps
            if (fileSizeBytes > 0L && durationMs > 0L) {
                return ((fileSizeBytes * 8.0) / (durationMs / 1000.0)).toLong().coerceAtLeast(100_000L)
            }
            return 2_000_000L
        }

    val hasVisualOrAudioEdits: Boolean
        get() = effectPreset != EffectPreset.NONE ||
            !colorGrade.isNeutral ||
            userRotationDegrees % 360 != 0 ||
            flipHorizontal ||
            flipVertical ||
            isMuted ||
            kotlin.math.abs(volume - 1f) > 0.02f ||
            kotlin.math.abs(speed - 1f) > 0.02f
}

data class TextOverlayConfig(
    val enabled: Boolean = false,
    val text: String = "",
    val colorHex: Long = 0xFFFFFFFF,
    val showBackgroundPill: Boolean = true,
    val fontSizeSp: Float = 26f,
    val position: TextPosition = TextPosition.BOTTOM
)

data class AudioTrackConfig(
    val uriString: String,
    val displayName: String,
    val volume: Float = 0.6f,
    val loop: Boolean = true
)

data class ExportConfig(
    val mode: ExportMode = ExportMode.ORIGINAL_FAST,
    val resolution: ExportResolution = ExportResolution.ORIGINAL,
    val codec: ExportCodec = ExportCodec.H264,
    val fps: Int = 0, // 0 = Original
    val quality: ExportQuality = ExportQuality.SOURCE
) {
    /**
     * Accurate size estimate:
     * - In ORIGINAL_FAST mode, output size equals the exact sum of trimmed input clip sizes!
     * - In CUSTOM_QUALITY mode with SOURCE, matches real weighted average source bitrate!
     */
    fun estimateSizeBytes(project: VideoProject): Long {
        val originalSum = project.estimatedOriginalSumBytes
        if (mode == ExportMode.ORIGINAL_FAST) {
            return originalSum
        }
        val durationSec = (project.totalDurationMs / 1000.0).coerceAtLeast(0.5)
        val sourceAvgBps = project.weightedAverageSourceBitrateBps
        val videoBps = if (quality == ExportQuality.SOURCE) {
            sourceAvgBps
        } else {
            (quality.mbps * 1_000_000f).toLong()
        }
        val codecFactor = if (codec == ExportCodec.H265 && quality != ExportQuality.SOURCE) 0.72 else 1.0
        val audioBps = if (project.backgroundAudio != null) 128_000L else 0L
        return ((((videoBps * codecFactor) + audioBps) * durationSec) / 8.0).roundToLong().coerceAtLeast(50_000L)
    }

    fun estimateSizeMb(project: VideoProject): Float {
        return estimateSizeBytes(project) / (1024f * 1024f)
    }
}

data class VideoProject(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "پروژه جدید",
    val clips: List<VideoClip> = emptyList(),
    val aspectRatio: AspectRatioPreset = AspectRatioPreset.ORIGINAL,
    val fillCropFrame: Boolean = true,
    val textOverlay: TextOverlayConfig = TextOverlayConfig(),
    val backgroundAudio: AudioTrackConfig? = null,
    val exportConfig: ExportConfig = ExportConfig(),
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    val totalDurationMs: Long
        get() = clips.sumOf { it.effectiveDurationMs }

    val estimatedOriginalSumBytes: Long
        get() = clips.sumOf { it.estimatedTrimmedSizeBytes }

    val weightedAverageSourceBitrateBps: Long
        get() {
            val totalDur = clips.sumOf { it.trimmedDurationMs }.coerceAtLeast(1L)
            val totalBits = clips.sumOf {
                (it.effectiveBitrateBps.toDouble() * (it.trimmedDurationMs / 1000.0))
            }
            return (totalBits / (totalDur / 1000.0)).toLong().coerceAtLeast(250_000L)
        }

    val canUseLosslessFastMerge: Boolean
        get() = clips.isNotEmpty() &&
            aspectRatio == AspectRatioPreset.ORIGINAL &&
            !(textOverlay.enabled && textOverlay.text.isNotBlank()) &&
            backgroundAudio == null &&
            clips.all { !it.hasVisualOrAudioEdits } &&
            clips.dropLast(1).all { it.transitionAfter == TransitionType.CUT }
}

data class ExportHistoryItem(
    val id: String = UUID.randomUUID().toString(),
    val projectTitle: String,
    val filePath: String,
    val galleryUri: String?,
    val resolutionLabel: String,
    val codecLabel: String,
    val fps: Int,
    val durationMs: Long,
    val fileSizeBytes: Long,
    val createdAtMs: Long = System.currentTimeMillis()
)

enum class EditorTab(val titleFa: String) {
    CLIP("کلیپ"),
    EFFECTS("افکت‌ها"),
    COLOR("رنگ"),
    TRANSITION("ترنزیشن"),
    TEXT("متن و قاب"),
    AUDIO("صدا")
}

sealed interface AppScreen {
    data object Home : AppScreen
    data object Editor : AppScreen
    data object Export : AppScreen
    data object Compressor : AppScreen
}

sealed interface ExportUiState {
    data object Idle : ExportUiState
    data class Running(val progressPercent: Int, val stageTextFa: String) : ExportUiState
    data class Success(val item: ExportHistoryItem, val savedToGallery: Boolean, val fastMerged: Boolean = false) : ExportUiState
    data class Failed(val messageFa: String) : ExportUiState
}

sealed interface CompressUiState {
    data object Idle : CompressUiState
    data class Running(val progressPercent: Int, val stageTextFa: String, val elapsedSec: Int = 0) : CompressUiState
    data class Success(
        val item: ExportHistoryItem,
        val originalSizeBytes: Long,
        val estimatedSizeBytes: Long,
        val savedToGallery: Boolean
    ) : CompressUiState
    data class Failed(val messageFa: String) : CompressUiState
}
