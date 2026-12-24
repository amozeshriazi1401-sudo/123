package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.AspectRatioPreset
import com.example.data.AudioTrackConfig
import com.example.data.ColorGrade
import com.example.data.EffectPreset
import com.example.data.TextOverlayConfig
import com.example.data.TextPosition
import com.example.data.TransitionType
import com.example.data.VideoClip
import com.example.ui.StudioViewModel
import com.example.ui.components.LtrText
import com.example.ui.components.StudioChip
import com.example.ui.components.StudioSliderRow
import com.example.ui.components.formatDuration
import com.example.ui.theme.AmberSecondary
import com.example.ui.theme.CardStrokeSubtle
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OnSurfaceMuted
import com.example.ui.theme.OnSurfaceText
import com.example.ui.theme.SurfaceBrightDark
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceVariantDark
import java.util.Locale

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun ClipToolDeck(
    clip: VideoClip,
    canMoveEarlier: Boolean,
    canMoveLater: Boolean,
    canDelete: Boolean,
    viewModel: StudioViewModel
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Trim Range Slider
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("برش ابتدا و انتهای کلیپ", style = MaterialTheme.typography.titleSmall, color = OnSurfaceText)
                LtrText(
                    text = "${formatDuration(clip.trimStartMs, true)} → ${formatDuration(clip.trimEndMs, true)}",
                    color = CyanPrimary,
                    fontSizeSp = 11f,
                    fontWeight = FontWeight.Bold
                )
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                RangeSlider(
                    value = clip.trimStartMs.toFloat()..clip.trimEndMs.toFloat(),
                    onValueChange = { range ->
                        val start = range.start.toLong().coerceIn(0L, clip.durationMs - 300L)
                        val end = range.endInclusive.toLong().coerceIn(start + 300L, clip.durationMs)
                        viewModel.updateSelectedClip(recordUndo = false) {
                            it.copy(trimStartMs = start, trimEndMs = end)
                        }
                    },
                    valueRange = 0f..clip.durationMs.toFloat().coerceAtLeast(300f),
                    colors = SliderDefaults.colors(
                        thumbColor = CyanPrimary,
                        activeTrackColor = CyanPrimary,
                        inactiveTrackColor = SurfaceBrightDark
                    )
                )
            }
        }

        // Speed Presets
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("سرعت پخش", style = MaterialTheme.typography.titleSmall, color = OnSurfaceText)
                LtrText(
                    text = String.format(Locale.US, "%.2fx", clip.speed),
                    color = AmberSecondary,
                    fontSizeSp = 11.5f,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            val speeds = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f, 3f, 4f)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(speeds) { sp ->
                    StudioChip(
                        label = if (sp == 1f) "1x" else "${sp}x",
                        selected = kotlin.math.abs(clip.speed - sp) < 0.02f,
                        accentColor = AmberSecondary,
                        onClick = { viewModel.updateSelectedClip { it.copy(speed = sp) } }
                    )
                }
            }
        }

        // Quick Transform & Order Actions
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                MiniToolAction("چرخش ۹۰°", Icons.Rounded.RotateRight, CyanPrimary) {
                    viewModel.updateSelectedClip {
                        it.copy(userRotationDegrees = (it.userRotationDegrees + 90) % 360)
                    }
                }
            }
            item {
                MiniToolAction(
                    "آینه افقی",
                    Icons.Rounded.Flip,
                    if (clip.flipHorizontal) AmberSecondary else OnSurfaceMuted
                ) {
                    viewModel.updateSelectedClip { it.copy(flipHorizontal = !it.flipHorizontal) }
                }
            }
            item {
                MiniToolAction(
                    "صدای کلیپ",
                    if (clip.isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                    if (clip.isMuted) CrimsonError else EmeraldSuccess
                ) {
                    viewModel.updateSelectedClip { it.copy(isMuted = !it.isMuted) }
                }
            }
            item {
                MiniToolAction(
                    "جلوتر",
                    Icons.AutoMirrored.Rounded.ArrowForward,
                    if (canMoveEarlier) OnSurfaceText else OnSurfaceMuted.copy(alpha = 0.4f),
                    enabled = canMoveEarlier
                ) { viewModel.moveSelectedClip(-1) }
            }
            item {
                MiniToolAction(
                    "عقب‌تر",
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    if (canMoveLater) OnSurfaceText else OnSurfaceMuted.copy(alpha = 0.4f),
                    enabled = canMoveLater
                ) { viewModel.moveSelectedClip(1) }
            }
            item {
                MiniToolAction("تکثیر", Icons.Rounded.ContentCopy, CyanPrimary) {
                    viewModel.duplicateSelectedClip()
                }
            }
            item {
                MiniToolAction(
                    "حذف",
                    Icons.Rounded.DeleteOutline,
                    if (canDelete) CrimsonError else OnSurfaceMuted.copy(alpha = 0.4f),
                    enabled = canDelete
                ) { viewModel.deleteSelectedClip() }
            }
        }

        if (!clip.isMuted) {
            StudioSliderRow(
                label = "حجم صدای اصلی کلیپ",
                value = clip.volume,
                valueRange = 0f..1.5f,
                formattedValue = "${(clip.volume * 100).toInt()}%",
                accentColor = EmeraldSuccess,
                onValueChange = { vol ->
                    viewModel.updateSelectedClip(recordUndo = false) { it.copy(volume = vol) }
                },
                onReset = { viewModel.updateSelectedClip { it.copy(volume = 1f) } }
            )
        }
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun EffectsToolDeck(
    clip: VideoClip,
    viewModel: StudioViewModel
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("فیلترها و افکت‌های سینمایی", style = MaterialTheme.typography.titleSmall, color = OnSurfaceText)
            Surface(
                onClick = { viewModel.applyEffectToAllClips(clip.effectPreset, clip.effectIntensity) },
                shape = RoundedCornerShape(10.dp),
                color = AmberSecondary.copy(alpha = 0.16f)
            ) {
                Text(
                    text = "اعمال روی همه",
                    style = MaterialTheme.typography.labelMedium,
                    color = AmberSecondary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(EffectPreset.entries) { preset ->
                val selected = clip.effectPreset == preset
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(74.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            viewModel.updateSelectedClip { it.copy(effectPreset = preset) }
                        }
                        .padding(vertical = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(preset.accentColor, preset.secondaryColor)
                                )
                            )
                            .border(
                                width = if (selected) 2.5.dp else 1.dp,
                                color = if (selected) CyanPrimary else CardStrokeSubtle,
                                shape = RoundedCornerShape(14.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = preset.titleFa,
                            tint = Color.White.copy(alpha = if (selected) 1f else 0.7f),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = preset.titleFa,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) CyanPrimary else OnSurfaceText,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (clip.effectPreset != EffectPreset.NONE) {
            StudioSliderRow(
                label = "شدت افکت «${clip.effectPreset.titleFa}»",
                value = clip.effectIntensity,
                valueRange = 0f..1f,
                formattedValue = "${(clip.effectIntensity * 100).toInt()}%",
                accentColor = CyanPrimary,
                onValueChange = { valF ->
                    viewModel.updateSelectedClip(recordUndo = false) { it.copy(effectIntensity = valF) }
                },
                onReset = { viewModel.updateSelectedClip { it.copy(effectIntensity = 1f) } },
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun ColorGradeToolDeck(
    clip: VideoClip,
    viewModel: StudioViewModel
) {
    val grade = clip.colorGrade
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("تنظیم دقیق رنگ و نور", style = MaterialTheme.typography.titleSmall, color = OnSurfaceText)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    onClick = { viewModel.updateSelectedClip { it.copy(colorGrade = ColorGrade()) } },
                    shape = RoundedCornerShape(10.dp),
                    color = SurfaceVariantDark
                ) {
                    Text(
                        "بازنشانی",
                        style = MaterialTheme.typography.labelMedium,
                        color = OnSurfaceMuted,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                    )
                }
                Surface(
                    onClick = { viewModel.applyColorGradeToAllClips(grade) },
                    shape = RoundedCornerShape(10.dp),
                    color = AmberSecondary.copy(alpha = 0.16f)
                ) {
                    Text(
                        "روی همه",
                        style = MaterialTheme.typography.labelMedium,
                        color = AmberSecondary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                    )
                }
            }
        }

        StudioSliderRow(
            label = "روشنایی",
            value = grade.brightness,
            valueRange = -0.5f..0.5f,
            formattedValue = String.format(Locale.US, "%+.0f", grade.brightness * 100),
            onValueChange = { v -> viewModel.updateSelectedClip(false) { it.copy(colorGrade = grade.copy(brightness = v)) } },
            onReset = { viewModel.updateSelectedClip { it.copy(colorGrade = grade.copy(brightness = 0f)) } }
        )
        StudioSliderRow(
            label = "کنتراست",
            value = grade.contrast,
            valueRange = -0.5f..0.8f,
            formattedValue = String.format(Locale.US, "%+.0f", grade.contrast * 100),
            accentColor = AmberSecondary,
            onValueChange = { v -> viewModel.updateSelectedClip(false) { it.copy(colorGrade = grade.copy(contrast = v)) } },
            onReset = { viewModel.updateSelectedClip { it.copy(colorGrade = grade.copy(contrast = 0f)) } }
        )
        StudioSliderRow(
            label = "اشباع رنگ (Saturation)",
            value = grade.saturation,
            valueRange = -1f..1f,
            formattedValue = String.format(Locale.US, "%+.0f", grade.saturation * 100),
            accentColor = EmeraldSuccess,
            onValueChange = { v -> viewModel.updateSelectedClip(false) { it.copy(colorGrade = grade.copy(saturation = v)) } },
            onReset = { viewModel.updateSelectedClip { it.copy(colorGrade = grade.copy(saturation = 0f)) } }
        )
        StudioSliderRow(
            label = "گرمای رنگ",
            value = grade.temperature,
            valueRange = -0.5f..0.5f,
            formattedValue = String.format(Locale.US, "%+.0f", grade.temperature * 100),
            accentColor = Color(0xFFFFB703),
            onValueChange = { v -> viewModel.updateSelectedClip(false) { it.copy(colorGrade = grade.copy(temperature = v)) } },
            onReset = { viewModel.updateSelectedClip { it.copy(colorGrade = grade.copy(temperature = 0f)) } }
        )
        StudioSliderRow(
            label = "طیف رنگ (Hue)",
            value = grade.hue,
            valueRange = -180f..180f,
            formattedValue = "${grade.hue.toInt()}°",
            accentColor = Color(0xFFC77DFF),
            onValueChange = { v -> viewModel.updateSelectedClip(false) { it.copy(colorGrade = grade.copy(hue = v)) } },
            onReset = { viewModel.updateSelectedClip { it.copy(colorGrade = grade.copy(hue = 0f)) } }
        )
        StudioSliderRow(
            label = "بزرگ‌نمایی / زوم",
            value = grade.zoom,
            valueRange = 1f..2f,
            formattedValue = String.format(Locale.US, "%.2fx", grade.zoom),
            accentColor = CyanPrimary,
            onValueChange = { v -> viewModel.updateSelectedClip(false) { it.copy(colorGrade = grade.copy(zoom = v)) } },
            onReset = { viewModel.updateSelectedClip { it.copy(colorGrade = grade.copy(zoom = 1f)) } }
        )
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun TransitionToolDeck(
    clip: VideoClip,
    viewModel: StudioViewModel
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("ترنزیشن بعد از این کلیپ", style = MaterialTheme.typography.titleSmall, color = OnSurfaceText)
            Surface(
                onClick = { viewModel.applyTransitionToAllCuts(clip.transitionAfter, clip.transitionDurationMs) },
                shape = RoundedCornerShape(10.dp),
                color = AmberSecondary.copy(alpha = 0.16f)
            ) {
                Text(
                    "اعمال روی همه برش‌ها",
                    style = MaterialTheme.typography.labelMedium,
                    color = AmberSecondary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(TransitionType.entries) { tr ->
                StudioChip(
                    label = tr.titleFa,
                    selected = clip.transitionAfter == tr,
                    accentColor = AmberSecondary,
                    onClick = { viewModel.updateSelectedClip { it.copy(transitionAfter = tr) } }
                )
            }
        }

        if (clip.transitionAfter != TransitionType.CUT) {
            Text("مدت ترنزیشن", style = MaterialTheme.typography.titleSmall, color = OnSurfaceText)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val durations = listOf(300L, 600L, 1000L, 1500L)
                items(durations) { dur ->
                    StudioChip(
                        label = String.format(Locale.US, "%.1fs", dur / 1000f),
                        selected = clip.transitionDurationMs == dur,
                        accentColor = CyanPrimary,
                        onClick = { viewModel.updateSelectedClip { it.copy(transitionDurationMs = dur) } }
                    )
                }
            }
        } else {
            Text(
                text = "برای فعال‌سازی انتقال نرم بین کلیپ‌ها هنگام ادغام، یکی از ترنزیشن‌ها را انتخاب کنید.",
                style = MaterialTheme.typography.bodySmall,
                color = OnSurfaceMuted
            )
        }
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun TextAndRatioToolDeck(
    aspectRatio: AspectRatioPreset,
    fillCrop: Boolean,
    overlay: TextOverlayConfig,
    viewModel: StudioViewModel
) {
    val swatches = listOf(0xFFFFFFFFL, 0xFF00E5FFL, 0xFFFF7A38L, 0xFFFFE066L, 0xFFFF4D6DL, 0xFF141820L)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("نسبت تصویر خروجی", style = MaterialTheme.typography.titleSmall, color = OnSurfaceText)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(AspectRatioPreset.entries) { preset ->
                StudioChip(
                    label = "${preset.titleFa} ${preset.ratioLabel}",
                    selected = aspectRatio == preset,
                    onClick = { viewModel.updateAspectRatio(preset) }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("پر کردن کامل قاب (Crop)", style = MaterialTheme.typography.bodyMedium, color = OnSurfaceText)
            Switch(
                checked = fillCrop,
                onCheckedChange = { viewModel.updateFillCrop(it) },
                colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBg, checkedTrackColor = CyanPrimary)
            )
        }

        Spacer(modifier = Modifier.height(2.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("متن / واترمارک فارسی روی ویدیو", style = MaterialTheme.typography.titleSmall, color = OnSurfaceText)
            Switch(
                checked = overlay.enabled,
                onCheckedChange = { viewModel.updateTextOverlay(overlay.copy(enabled = it)) },
                colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBg, checkedTrackColor = AmberSecondary)
            )
        }

        OutlinedTextField(
            value = overlay.text,
            onValueChange = { txt ->
                viewModel.updateTextOverlay(overlay.copy(text = txt, enabled = txt.isNotBlank() || overlay.enabled))
            },
            label = { Text("متن دلخواه (مثلاً نام پیج یا عنوان)") },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = CyanPrimary,
                unfocusedBorderColor = CardStrokeSubtle,
                focusedTextColor = OnSurfaceText,
                unfocusedTextColor = OnSurfaceText,
                focusedLabelColor = CyanPrimary
            ),
            modifier = Modifier.fillMaxWidth()
        )

        if (overlay.enabled || overlay.text.isNotBlank()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("رنگ متن:", style = MaterialTheme.typography.bodySmall, color = OnSurfaceMuted)
                swatches.forEach { hex ->
                    val selected = overlay.colorHex == hex
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable { viewModel.updateTextOverlay(overlay.copy(colorHex = hex)) },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) CyanPrimary else CardStrokeSubtle,
                                    shape = CircleShape
                                )
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextPosition.entries.forEach { pos ->
                    StudioChip(
                        label = pos.titleFa,
                        selected = overlay.position == pos,
                        accentColor = AmberSecondary,
                        onClick = { viewModel.updateTextOverlay(overlay.copy(position = pos)) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("پس‌زمینه شیشه‌ای پشت متن", style = MaterialTheme.typography.bodyMedium, color = OnSurfaceText)
                Switch(
                    checked = overlay.showBackgroundPill,
                    onCheckedChange = { viewModel.updateTextOverlay(overlay.copy(showBackgroundPill = it)) },
                    colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBg, checkedTrackColor = CyanPrimary)
                )
            }

            StudioSliderRow(
                label = "اندازه فونت",
                value = overlay.fontSizeSp,
                valueRange = 16f..46f,
                formattedValue = "${overlay.fontSizeSp.toInt()}pt",
                onValueChange = { viewModel.updateTextOverlay(overlay.copy(fontSizeSp = it)) }
            )
        }
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun AudioToolDeck(
    audio: AudioTrackConfig?,
    onPickAudio: () -> Unit,
    viewModel: StudioViewModel
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("میکس موسیقی پس‌زمینه", style = MaterialTheme.typography.titleSmall, color = OnSurfaceText)

        if (audio == null) {
            Surface(
                onClick = onPickAudio,
                shape = RoundedCornerShape(16.dp),
                color = SurfaceDark,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, CyanPrimary.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LibraryMusic,
                        contentDescription = null,
                        tint = CyanPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "انتخاب موسیقی از حافظه دستگاه",
                        style = MaterialTheme.typography.titleSmall,
                        color = CyanPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        } else {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = SurfaceDark,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, CardStrokeSubtle, RoundedCornerShape(16.dp))
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(AmberSecondary.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LibraryMusic,
                            contentDescription = null,
                            tint = AmberSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = audio.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        color = OnSurfaceText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { viewModel.removeBackgroundAudio() }) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "حذف موسیقی",
                            tint = CrimsonError
                        )
                    }
                }
            }

            StudioSliderRow(
                label = "حجم صدای موسیقی",
                value = audio.volume,
                valueRange = 0f..1.2f,
                formattedValue = "${(audio.volume * 100).toInt()}%",
                accentColor = AmberSecondary,
                onValueChange = { vol -> viewModel.updateBackgroundAudio { it.copy(volume = vol) } }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Loop,
                        contentDescription = null,
                        tint = CyanPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("تکرار خودکار تا پایان ویدیو", style = MaterialTheme.typography.bodyMedium, color = OnSurfaceText)
                }
                Switch(
                    checked = audio.loop,
                    onCheckedChange = { loop -> viewModel.updateBackgroundAudio { it.copy(loop = loop) } },
                    colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBg, checkedTrackColor = CyanPrimary)
                )
            }

            OutlinedButton(
                onClick = onPickAudio,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("تغییر فایل موسیقی", color = CyanPrimary)
            }
        }
    }
}

@Composable
private fun MiniToolAction(
    label: String,
    icon: ImageVector,
    tint: Color,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        color = SurfaceVariantDark,
        modifier = Modifier.border(1.dp, CardStrokeSubtle, RoundedCornerShape(12.dp))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (enabled) OnSurfaceText else OnSurfaceMuted.copy(alpha = 0.5f),
                maxLines = 1
            )
        }
    }
}
