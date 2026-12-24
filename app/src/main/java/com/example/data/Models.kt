package com.example.data

import androidx.compose.ui.graphics.Color
import java.util.UUID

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

enum class ExportResolution(val id: String, val label: String, val subtitleFa: String, val shortSide: Int) {
    HD_720("720p", "720p HD", "حجم کم", 720),
    FHD_1080("1080p", "1080p Full HD", "پیشنهادی", 1080),
    QHD_1440("1440p", "2K QHD", "بسیار شفاف", 1440),
    UHD_4K("4k", "4K Ultra HD", "حداکثر جزئیات", 2160);

    companion object {
        fun fromId(id: String): ExportResolution = entries.firstOrNull { it.id == id } ?: FHD_1080
    }
}

enum class ExportCodec(val id: String, val label: String, val subtitleFa: String) {
    H264("h264", "H.264", "سازگاری کامل"),
    H265("h265", "H.265 HEVC", "کیفیت بالاتر");

    companion object {
        fun fromId(id: String): ExportCodec = entries.firstOrNull { it.id == id } ?: H264
    }
}

enum class ExportQuality(val id: String, val titleFa: String, val mbps: Int) {
    BALANCED("balanced", "متعادل", 8),
    HIGH("high", "کیفیت بالا", 16),
    STUDIO("studio", "استودیویی", 32),
    MAX("max", "حداکثر", 50);

    companion object {
        fun fromId(id: String): ExportQuality = entries.firstOrNull { it.id == id } ?: HIGH
    }
}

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
    val resolution: ExportResolution = ExportResolution.FHD_1080,
    val codec: ExportCodec = ExportCodec.H264,
    val fps: Int = 30,
    val quality: ExportQuality = ExportQuality.HIGH
) {
    fun estimateSizeMb(totalDurationMs: Long): Float {
        val seconds = (totalDurationMs / 1000f).coerceAtLeast(0.5f)
        val audioMbps = 0.192f
        val effectiveMbps = if (codec == ExportCodec.H265) quality.mbps * 0.78f else quality.mbps.toFloat()
        return ((effectiveMbps + audioMbps) * seconds) / 8f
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
}

sealed interface ExportUiState {
    data object Idle : ExportUiState
    data class Running(val progressPercent: Int, val stageTextFa: String) : ExportUiState
    data class Success(val item: ExportHistoryItem, val savedToGallery: Boolean) : ExportUiState
    data class Failed(val messageFa: String) : ExportUiState
}
