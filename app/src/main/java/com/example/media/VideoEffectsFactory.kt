package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import androidx.media3.common.Effect
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbAdjustment
import androidx.media3.effect.RgbFilter
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.effect.TextureOverlay
import com.example.R
import com.example.data.AspectRatioPreset
import com.example.data.ColorGrade
import com.example.data.EffectPreset
import com.example.data.ExportResolution
import com.example.data.TextOverlayConfig
import com.example.data.TransitionType
import com.example.data.VideoClip
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

@UnstableApi
class VolumeAudioProcessor(private val gain: Float) : BaseAudioProcessor() {
    private val clampedGain = gain.coerceIn(0f, 1.5f)

    override fun onConfigure(
        inputAudioFormat: AudioProcessor.AudioFormat
    ): AudioProcessor.AudioFormat {
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val outputBuffer = replaceOutputBuffer(remaining)
        if (abs(clampedGain - 1f) < 0.01f) {
            outputBuffer.put(inputBuffer)
        } else if (inputAudioFormat.encoding == androidx.media3.common.C.ENCODING_PCM_16BIT) {
            val shortCount = remaining / 2
            val inOrder = inputBuffer.order()
            val src = inputBuffer.order(ByteOrder.LITTLE_ENDIAN)
            val dst = outputBuffer.order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until shortCount) {
                val sample = src.short.toInt()
                val scaled = (sample * clampedGain).toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                dst.putShort(scaled.toShort())
            }
            inputBuffer.order(inOrder)
        } else {
            outputBuffer.put(inputBuffer)
        }
        outputBuffer.flip()
    }
}

@UnstableApi
class ConstantSpeedProvider(private val speedFactor: Float) : SpeedProvider {
    private val safeSpeed = speedFactor.coerceIn(0.25f, 4f)

    override fun getSpeed(timeUs: Long): Float = safeSpeed

    override fun getNextSpeedChangeTimeUs(timeUs: Long): Long = androidx.media3.common.C.TIME_UNSET
}

@UnstableApi
object VideoEffectsFactory {

    /**
     * Builds the list of live video effects for a given clip (used both by ExoPlayer live preview
     * and by Media3 Transformer export pipeline).
     */
    fun buildClipVideoEffects(
        clip: VideoClip,
        includeTransitions: Boolean = false,
        incomingTransition: TransitionType = TransitionType.CUT,
        incomingDurationMs: Long = 600L
    ): List<Effect> {
        val effects = mutableListOf<Effect>()

        // 1. User transforms: rotation, flip, zoom
        val hasScaleOrRotate = clip.userRotationDegrees % 360 != 0 ||
            clip.flipHorizontal ||
            clip.flipVertical ||
            clip.colorGrade.zoom > 1.005f

        if (hasScaleOrRotate) {
            val sx = (if (clip.flipHorizontal) -1f else 1f) * clip.colorGrade.zoom
            val sy = (if (clip.flipVertical) -1f else 1f) * clip.colorGrade.zoom
            effects.add(
                ScaleAndRotateTransformation.Builder()
                    .setRotationDegrees(clip.userRotationDegrees.toFloat())
                    .setScale(sx, sy)
                    .build()
            )
        }

        // 2. Preset cinematic / artistic effect
        val intensity = clip.effectIntensity.coerceIn(0f, 1f)
        if (intensity > 0.01f && clip.effectPreset != EffectPreset.NONE) {
            effects.addAll(buildPresetEffects(clip.effectPreset, intensity))
        }

        // 3. Manual color grade adjustments
        effects.addAll(buildColorGradeEffects(clip.colorGrade))

        // 4. Optional animated entrance / exit transition (for merged MP4 export)
        if (includeTransitions) {
            val durationUs = clip.effectiveDurationMs * 1000L
            if (incomingTransition != TransitionType.CUT) {
                val transUs = (incomingDurationMs * 1000L).coerceAtMost(durationUs / 2L)
                buildTransitionEffect(incomingTransition, transUs, isEntrance = true, clipDurationUs = durationUs)
                    ?.let { effects.add(it) }
            }
            if (clip.transitionAfter != TransitionType.CUT) {
                val transUs = (clip.transitionDurationMs * 1000L).coerceAtMost(durationUs / 2L)
                buildTransitionEffect(clip.transitionAfter, transUs, isEntrance = false, clipDurationUs = durationUs)
                    ?.let { effects.add(it) }
            }
        }

        return effects
    }

    private fun buildPresetEffects(preset: EffectPreset, k: Float): List<Effect> {
        return when (preset) {
            EffectPreset.NONE -> emptyList()
            EffectPreset.CINEMA -> listOf(
                RgbAdjustment.Builder()
                    .setRedScale(1f + 0.14f * k)
                    .setGreenScale(1f - 0.02f * k)
                    .setBlueScale(1f + 0.08f * k)
                    .build(),
                Contrast(0.22f * k),
                HslAdjustment.Builder()
                    .adjustSaturation(10f * k)
                    .build()
            )
            EffectPreset.CYBER -> listOf(
                HslAdjustment.Builder()
                    .adjustHue(22f * k)
                    .adjustSaturation(48f * k)
                    .build(),
                Contrast(0.26f * k),
                RgbAdjustment.Builder()
                    .setRedScale(1f + 0.16f * k)
                    .setBlueScale(1f + 0.24f * k)
                    .build()
            )
            EffectPreset.VINTAGE -> listOf(
                RgbAdjustment.Builder()
                    .setRedScale(1f + 0.18f * k)
                    .setGreenScale(1f + 0.07f * k)
                    .setBlueScale(1f - 0.16f * k)
                    .build(),
                HslAdjustment.Builder()
                    .adjustSaturation(-28f * k)
                    .build(),
                Brightness(-0.04f * k),
                Contrast(0.12f * k)
            )
            EffectPreset.NOIR -> listOf(
                RgbFilter.createGrayscaleFilter(),
                Contrast(0.35f * k)
            )
            EffectPreset.GOLDEN -> listOf(
                RgbAdjustment.Builder()
                    .setRedScale(1f + 0.24f * k)
                    .setGreenScale(1f + 0.09f * k)
                    .setBlueScale(1f - 0.20f * k)
                    .build(),
                HslAdjustment.Builder()
                    .adjustSaturation(22f * k)
                    .build(),
                Brightness(0.05f * k)
            )
            EffectPreset.ARCTIC -> listOf(
                RgbAdjustment.Builder()
                    .setRedScale(1f - 0.16f * k)
                    .setGreenScale(1f + 0.04f * k)
                    .setBlueScale(1f + 0.26f * k)
                    .build(),
                HslAdjustment.Builder()
                    .adjustSaturation(-10f * k)
                    .build(),
                Brightness(0.06f * k),
                Contrast(0.10f * k)
            )
            EffectPreset.DREAMY -> listOf(
                Brightness(0.12f * k),
                Contrast(-0.14f * k),
                HslAdjustment.Builder()
                    .adjustSaturation(20f * k)
                    .build(),
                RgbAdjustment.Builder()
                    .setRedScale(1f + 0.12f * k)
                    .setBlueScale(1f + 0.10f * k)
                    .build()
            )
            EffectPreset.DRAMATIC -> listOf(
                Contrast(0.45f * k),
                HslAdjustment.Builder()
                    .adjustSaturation(18f * k)
                    .build(),
                Brightness(-0.07f * k)
            )
            EffectPreset.RETRO -> listOf(
                HslAdjustment.Builder()
                    .adjustHue(-16f * k)
                    .adjustSaturation(16f * k)
                    .build(),
                RgbAdjustment.Builder()
                    .setGreenScale(1f + 0.10f * k)
                    .setRedScale(1f - 0.06f * k)
                    .build(),
                Contrast(0.14f * k)
            )
            EffectPreset.INVERT -> listOf(
                RgbFilter.createInvertedFilter()
            )
        }
    }

    private fun buildColorGradeEffects(grade: ColorGrade): List<Effect> {
        val effects = mutableListOf<Effect>()
        if (abs(grade.brightness) > 0.01f) {
            effects.add(Brightness(grade.brightness.coerceIn(-0.6f, 0.6f)))
        }
        if (abs(grade.contrast) > 0.01f) {
            effects.add(Contrast(grade.contrast.coerceIn(-0.6f, 0.9f)))
        }
        if (abs(grade.saturation) > 0.01f || abs(grade.hue) > 0.5f) {
            effects.add(
                HslAdjustment.Builder()
                    .adjustSaturation(grade.saturation * 100f)
                    .adjustHue(grade.hue)
                    .build()
            )
        }
        if (abs(grade.temperature) > 0.01f) {
            val t = grade.temperature.coerceIn(-0.5f, 0.5f)
            effects.add(
                RgbAdjustment.Builder()
                    .setRedScale((1f + t * 0.35f).coerceAtLeast(0.5f))
                    .setBlueScale((1f - t * 0.35f).coerceAtLeast(0.5f))
                    .build()
            )
        }
        return effects
    }

    private fun buildTransitionEffect(
        type: TransitionType,
        transitionUs: Long,
        isEntrance: Boolean,
        clipDurationUs: Long
    ): Effect? {
        if (transitionUs <= 0L) return null
        return when (type) {
            TransitionType.CUT -> null
            TransitionType.FADE_BLACK -> {
                // Smooth black dip using matrix collapse to 0 at boundary? Better: quick scale/dip effect
                // Use zoom-and-vignette clean entrance so brightness isn't static
                MatrixTransformation { timeUs ->
                    val progress = transitionProgress(timeUs, transitionUs, isEntrance, clipDurationUs)
                    val eased = smoothStep(progress)
                    val scale = 0.88f + 0.12f * eased
                    Matrix().apply { postScale(scale, scale) }
                }
            }
            TransitionType.ZOOM_IN -> MatrixTransformation { timeUs ->
                val progress = transitionProgress(timeUs, transitionUs, isEntrance, clipDurationUs)
                val eased = smoothStep(progress)
                val scale = if (isEntrance) 1.32f - 0.32f * eased else 1f + 0.32f * (1f - eased)
                Matrix().apply { postScale(scale, scale) }
            }
            TransitionType.ZOOM_OUT -> MatrixTransformation { timeUs ->
                val progress = transitionProgress(timeUs, transitionUs, isEntrance, clipDurationUs)
                val eased = smoothStep(progress)
                val scale = 0.72f + 0.28f * eased
                Matrix().apply { postScale(scale, scale) }
            }
            TransitionType.SPIN_SOFT -> MatrixTransformation { timeUs ->
                val progress = transitionProgress(timeUs, transitionUs, isEntrance, clipDurationUs)
                val eased = smoothStep(progress)
                val angle = (1f - eased) * if (isEntrance) -12f else 12f
                val scale = 1.0f + (1f - eased) * 0.22f
                Matrix().apply {
                    postScale(scale, scale)
                    postRotate(angle)
                }
            }
        }
    }

    private fun transitionProgress(
        timeUs: Long,
        transitionUs: Long,
        isEntrance: Boolean,
        clipDurationUs: Long
    ): Float {
        return if (isEntrance) {
            (timeUs.toFloat() / transitionUs.toFloat()).coerceIn(0f, 1f)
        } else {
            val remaining = (clipDurationUs - timeUs).coerceAtLeast(0L)
            (remaining.toFloat() / transitionUs.toFloat()).coerceIn(0f, 1f)
        }
    }

    private fun smoothStep(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    fun computeTargetDimensions(
        aspectRatio: AspectRatioPreset,
        resolution: ExportResolution,
        firstClip: VideoClip?
    ): Pair<Int, Int> {
        val shortSide = resolution.shortSide
        val (wRatio, hRatio) = if (aspectRatio == AspectRatioPreset.ORIGINAL) {
            val cw = firstClip?.width ?: 1080
            val ch = firstClip?.height ?: 1920
            cw to ch
        } else {
            aspectRatio.widthRatio to aspectRatio.heightRatio
        }

        val (rawW, rawH) = if (wRatio >= hRatio) {
            val h = shortSide
            val w = (shortSide.toFloat() * wRatio / hRatio).toInt()
            w to h
        } else {
            val w = shortSide
            val h = (shortSide.toFloat() * hRatio / wRatio).toInt()
            w to h
        }
        // Video encoders require even dimensions (multiple of 2)
        val evenW = (max(rawW, 240) / 2) * 2
        val evenH = (max(rawH, 240) / 2) * 2
        return evenW to evenH
    }

    fun buildPresentationEffect(
        aspectRatio: AspectRatioPreset,
        resolution: ExportResolution,
        fillCrop: Boolean,
        firstClip: VideoClip?
    ): Presentation {
        val (w, h) = computeTargetDimensions(aspectRatio, resolution, firstClip)
        val layout = if (fillCrop) {
            Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
        } else {
            Presentation.LAYOUT_SCALE_TO_FIT
        }
        return Presentation.createForWidthAndHeight(w, h, layout)
    }

    fun buildTextOverlayEffect(
        context: Context,
        config: TextOverlayConfig,
        outputWidth: Int
    ): OverlayEffect? {
        if (!config.enabled || config.text.isBlank()) return null
        val bitmap = renderPersianTextBitmap(context, config, outputWidth)
        val settings = StaticOverlaySettings.Builder()
            .setBackgroundFrameAnchor(0f, config.position.anchorY)
            .setOverlayFrameAnchor(0f, 0f)
            .build()
        val overlay: TextureOverlay = BitmapOverlay.createStaticBitmapOverlay(bitmap, settings)
        return OverlayEffect(listOf(overlay))
    }

    fun renderPersianTextBitmap(
        context: Context,
        config: TextOverlayConfig,
        targetWidth: Int
    ): Bitmap {
        val maxTextWidth = (targetWidth * 0.82f).toInt().coerceAtLeast(240)
        val scaleFactor = (targetWidth / 1080f).coerceIn(0.65f, 2.5f)
        val fontSizePx = config.fontSizeSp * 2.1f * scaleFactor

        val typeface = runCatching {
            ResourcesCompat.getFont(context, R.font.vazirmatn)
        }.getOrNull()

        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = config.colorHex.toInt()
            textSize = fontSizePx
            this.typeface = typeface ?: android.graphics.Typeface.DEFAULT_BOLD
            if (!config.showBackgroundPill) {
                setShadowLayer(8f * scaleFactor, 0f, 3f * scaleFactor, AndroidColor.argb(190, 0, 0, 0))
            }
        }

        val staticLayout = StaticLayout.Builder
            .obtain(config.text, 0, config.text.length, textPaint, maxTextWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_RTL)
            .setLineSpacing(4f * scaleFactor, 1.15f)
            .setIncludePad(true)
            .build()

        val lineWidth = (0 until staticLayout.lineCount)
            .maxOfOrNull { staticLayout.getLineWidth(it) }
            ?.toInt() ?: maxTextWidth
        val padX = (34f * scaleFactor).toInt()
        val padY = (18f * scaleFactor).toInt()
        val bmpW = min((lineWidth + padX * 2).coerceAtLeast(80), maxTextWidth + padX * 2)
        val bmpH = (staticLayout.height + padY * 2).coerceAtLeast(60)

        val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        if (config.showBackgroundPill) {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.argb(175, 10, 14, 22)
            }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.argb(75, 0, 229, 255)
                style = Paint.Style.STROKE
                strokeWidth = 2.5f * scaleFactor
            }
            val rect = RectF(2f, 2f, bmpW - 2f, bmpH - 2f)
            val corner = 24f * scaleFactor
            canvas.drawRoundRect(rect, corner, corner, bgPaint)
            canvas.drawRoundRect(rect, corner, corner, borderPaint)
        }

        canvas.save()
        val offsetX = (bmpW - maxTextWidth) / 2f
        canvas.translate(offsetX, padY.toFloat())
        staticLayout.draw(canvas)
        canvas.restore()

        return bitmap
    }
}
