package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AudioBitratePreset
import com.example.data.CompressConfig
import com.example.data.CompressMode
import com.example.data.CompressPreset
import com.example.data.CompressResolution
import com.example.data.CompressSourceInfo
import com.example.data.CompressUiState
import com.example.data.ExportCodec
import com.example.data.ExportHistoryItem
import com.example.media.VideoExportEngine
import com.example.ui.components.GlowingProgressRing
import com.example.ui.components.GradientActionButton
import com.example.ui.components.LtrText
import com.example.ui.components.NotificationPermissionBanner
import com.example.ui.components.StudioChip
import com.example.ui.components.StudioSliderRow
import com.example.ui.components.formatDuration
import com.example.ui.components.formatFileSize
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

@Composable
fun CompressorScreen(
    source: CompressSourceInfo?,
    thumbnail: Bitmap?,
    config: CompressConfig,
    compressState: CompressUiState,
    isImporting: Boolean,
    hasNotificationPermission: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onContinueInBackground: () -> Unit,
    onPickVideo: () -> Unit,
    onUpdateConfig: (CompressConfig) -> Unit,
    onStartCompress: () -> Unit,
    onCancelCompress: () -> Unit,
    onPlayOutput: (ExportHistoryItem) -> Unit,
    onSaveToGallery: (ExportHistoryItem) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 660.dp)
                .align(Alignment.TopCenter)
        ) {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = "بازگشت",
                        tint = OnSurfaceText
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "کاهش حجم و تغییر کیفیت",
                        style = MaterialTheme.typography.headlineSmall,
                        color = OnSurfaceText
                    )
                    Text(
                        text = "تخمین دقیق بر اساس بیت‌ریت واقعی ویدیو",
                        style = MaterialTheme.typography.labelMedium,
                        color = EmeraldSuccess
                    )
                }
                if (source != null && compressState is CompressUiState.Idle) {
                    IconButton(onClick = onPickVideo) {
                        Icon(
                            imageVector = Icons.Rounded.SwapHoriz,
                            contentDescription = "تغییر ویدیو",
                            tint = CyanPrimary
                        )
                    }
                }
            }

            when (compressState) {
                is CompressUiState.Idle -> {
                    if (source == null) {
                        EmptyCompressorPicker(
                            isImporting = isImporting,
                            onPickVideo = onPickVideo
                        )
                    } else {
                        CompressorConfigurator(
                            source = source,
                            thumbnail = thumbnail,
                            config = config,
                            onUpdateConfig = onUpdateConfig,
                            onStartCompress = onStartCompress
                        )
                    }
                }

                is CompressUiState.Running -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        GlowingProgressRing(progressPercent = compressState.progressPercent)
                        Spacer(modifier = Modifier.height(24.dp))
                        Text(
                            text = compressState.stageTextFa,
                            style = MaterialTheme.typography.headlineSmall,
                            color = OnSurfaceText,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        LtrText(
                            text = "Elapsed: ${formatDuration(compressState.elapsedSec * 1000L)}",
                            color = CyanPrimary,
                            fontSizeSp = 12f
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "می‌توانید از برنامه خارج شوید؛ کاهش حجم در پس‌زمینه ادامه دارد و پیشرفت در نوار اعلان نمایش داده می‌شود.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = OnSurfaceMuted,
                            textAlign = TextAlign.Center
                        )
                        if (!hasNotificationPermission) {
                            Spacer(modifier = Modifier.height(16.dp))
                            NotificationPermissionBanner(
                                onEnableClick = onRequestNotificationPermission,
                                onBatterySettingsClick = onOpenBatterySettings
                            )
                        }
                        Spacer(modifier = Modifier.height(24.dp))
                        GradientActionButton(
                            text = "ادامه در پس‌زمینه",
                            onClick = onContinueInBackground,
                            colors = listOf(EmeraldSuccess, Color(0xFF00B894)),
                            contentColor = ObsidianBg,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("continue_compress_background_button")
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onCancelCompress,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("cancel_compress_button")
                        ) {
                            Text("لغو فشرده‌سازی", color = CrimsonError, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                is CompressUiState.Success -> {
                    val item = compressState.item
                    val savedBytes = (compressState.originalSizeBytes - item.fileSizeBytes).coerceAtLeast(0L)
                    val savedPct = if (compressState.originalSizeBytes > 0L) {
                        ((savedBytes.toDouble() / compressState.originalSizeBytes.toDouble()) * 100.0).toInt()
                    } else 0

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(84.dp)
                                .clip(CircleShape)
                                .background(EmeraldSuccess.copy(alpha = 0.16f))
                                .border(2.dp, EmeraldSuccess, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "انجام شد",
                                tint = EmeraldSuccess,
                                modifier = Modifier.size(48.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "حجم ویدیو با موفقیت کم شد!",
                            style = MaterialTheme.typography.headlineMedium,
                            color = OnSurfaceText,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (savedPct > 0) "$savedPct٪ صرفه‌جویی در حجم" else "آماده پخش و اشتراک‌گذاری",
                            style = MaterialTheme.typography.titleMedium,
                            color = EmeraldSuccess
                        )
                        Spacer(modifier = Modifier.height(20.dp))

                        // Accuracy comparison card
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = SurfaceDark,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, CardStrokeSubtle, RoundedCornerShape(18.dp))
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                CompMetric("اصلی", formatFileSize(compressState.originalSizeBytes), OnSurfaceMuted)
                                CompMetric("تخمین", formatFileSize(compressState.estimatedSizeBytes), CyanPrimary)
                                CompMetric("خروجی واقعی", formatFileSize(item.fileSizeBytes), EmeraldSuccess)
                            }
                        }

                        Spacer(modifier = Modifier.height(22.dp))
                        GradientActionButton(
                            text = "پخش ویدیوی فشرده",
                            onClick = { onPlayOutput(item) },
                            modifier = Modifier.fillMaxWidth(),
                            leadingIcon = {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = ObsidianBg)
                            }
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            GradientActionButton(
                                text = "اشتراک‌گذاری",
                                onClick = { VideoExportEngine.shareVideo(context, item.filePath, item.projectTitle) },
                                colors = listOf(AmberSecondary, Color(0xFFFF5E3A)),
                                contentColor = ObsidianBg,
                                modifier = Modifier.weight(1f),
                                leadingIcon = {
                                    Icon(Icons.Rounded.Share, contentDescription = null, tint = ObsidianBg, modifier = Modifier.size(18.dp))
                                }
                            )
                            if (!compressState.savedToGallery) {
                                OutlinedButton(
                                    onClick = { onSaveToGallery(item) },
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(52.dp)
                                ) {
                                    Icon(Icons.Rounded.SaveAlt, contentDescription = null, tint = CyanPrimary, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("گالری", color = CyanPrimary)
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onPickVideo,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Text("فشرده‌سازی ویدیوی دیگر", color = OnSurfaceText)
                        }
                    }
                }

                is CompressUiState.Failed -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = "خطا",
                            tint = CrimsonError,
                            modifier = Modifier.size(56.dp)
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text("خطا در کاهش حجم", style = MaterialTheme.typography.headlineSmall, color = OnSurfaceText)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = compressState.messageFa,
                            style = MaterialTheme.typography.bodyMedium,
                            color = OnSurfaceMuted,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(22.dp))
                        GradientActionButton(
                            text = "تلاش مجدد با H.264",
                            onClick = {
                                onUpdateConfig(config.copy(codec = ExportCodec.H264))
                                onStartCompress()
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyCompressorPicker(
    isImporting: Boolean,
    onPickVideo: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(92.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(EmeraldSuccess.copy(alpha = 0.14f))
                .border(1.5.dp, EmeraldSuccess.copy(alpha = 0.5f), RoundedCornerShape(26.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (isImporting) {
                CircularProgressIndicator(color = EmeraldSuccess, strokeWidth = 3.dp)
            } else {
                Icon(
                    imageVector = Icons.Rounded.Compress,
                    contentDescription = "کاهش حجم",
                    tint = EmeraldSuccess,
                    modifier = Modifier.size(46.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = "ویدیوی خود را انتخاب کنید",
            style = MaterialTheme.typography.headlineSmall,
            color = OnSurfaceText,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "حجم واقعی، بیت‌ریت و رزولوشن فایل خوانده می‌شود تا حجم خروجی کاملاً دقیق محاسبه و کنترل شود — برخلاف اسکریپت‌های تخمینی!",
            style = MaterialTheme.typography.bodyMedium,
            color = OnSurfaceMuted,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(24.dp))
        GradientActionButton(
            text = if (isImporting) "در حال بررسی ویدیو…" else "انتخاب ویدیو",
            onClick = onPickVideo,
            enabled = !isImporting,
            colors = listOf(EmeraldSuccess, Color(0xFF00B894)),
            contentColor = ObsidianBg,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("compress_pick_video_button"),
            leadingIcon = {
                Icon(Icons.Rounded.VideoFile, contentDescription = null, tint = ObsidianBg)
            }
        )
    }
}

@Composable
private fun CompressorConfigurator(
    source: CompressSourceInfo,
    thumbnail: Bitmap?,
    config: CompressConfig,
    onUpdateConfig: (CompressConfig) -> Unit,
    onStartCompress: () -> Unit
) {
    val estimatedBytes = config.estimateOutputSizeBytes(source)
    val savingsPct = config.computeSavingsPercent(source)
    val (outW, outH) = config.computeOutputDimensions(source)
    val targetVideoMbps = config.calculateTargetVideoBitrateBps(source) / 1_000_000f
    val showLowWarning = config.shouldWarnLowBitrate(source)

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Source Video Info Card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SurfaceDark,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, CardStrokeSubtle, RoundedCornerShape(18.dp))
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceVariantDark),
                        contentAlignment = Alignment.Center
                    ) {
                        if (thumbnail != null) {
                            Image(
                                bitmap = thumbnail.asImageBitmap(),
                                contentDescription = source.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(Icons.Rounded.VideoFile, contentDescription = null, tint = CyanPrimary)
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = source.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = OnSurfaceText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        LtrText(
                            text = "${source.width}×${source.height} • ${source.fps}fps • ${if (source.isHevcSource) "H.265" else "H.264"}",
                            color = OnSurfaceMuted,
                            fontSizeSp = 10.5f
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        LtrText(
                            text = "${formatDuration(source.durationMs)} • ${String.format(Locale.US, "%.2f Mbps", source.sourceVideoBitrateBps / 1_000_000f)}",
                            color = CyanPrimary,
                            fontSizeSp = 10.5f
                        )
                    }
                }
            }

            // Live Accurate Size Comparison Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = SurfaceDark,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.5.dp,
                        if (savingsPct >= 0) EmeraldSuccess.copy(alpha = 0.55f) else AmberSecondary.copy(alpha = 0.55f),
                        RoundedCornerShape(20.dp)
                    )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("حجم اصلی", style = MaterialTheme.typography.labelMedium, color = OnSurfaceMuted)
                            LtrText(
                                text = formatFileSize(source.fileSizeBytes),
                                color = OnSurfaceText,
                                fontSizeSp = 16f,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = null,
                            tint = EmeraldSuccess,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("حجم تخمینی دقیق", style = MaterialTheme.typography.labelMedium, color = EmeraldSuccess)
                            LtrText(
                                text = formatFileSize(estimatedBytes),
                                color = EmeraldSuccess,
                                fontSizeSp = 18f,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (savingsPct > 0) EmeraldSuccess.copy(alpha = 0.18f)
                                    else AmberSecondary.copy(alpha = 0.18f)
                                )
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            LtrText(
                                text = if (savingsPct > 0) "-$savingsPct%" else if (savingsPct == 0) "0%" else "+${-savingsPct}%",
                                color = if (savingsPct > 0) EmeraldSuccess else AmberSecondary,
                                fontSizeSp = 12.5f,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        LtrText(
                            text = "Out: ${outW}×${outH}",
                            color = OnSurfaceMuted,
                            fontSizeSp = 10.5f
                        )
                        LtrText(
                            text = String.format(Locale.US, "Video: %.2f Mbps", targetVideoMbps),
                            color = CyanPrimary,
                            fontSizeSp = 10.5f
                        )
                    }
                }
            }

            if (showLowWarning) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(AmberSecondary.copy(alpha = 0.14f))
                        .border(1.dp, AmberSecondary.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = AmberSecondary, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "بیت‌ریت نسبت به رزولوشن کم است؛ برای شفافیت بهتر، رزولوشن را به 720p یا 480p کاهش دهید.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AmberSecondary
                    )
                }
            }

            // Mode Tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(SurfaceDark)
                    .border(1.dp, CardStrokeSubtle, RoundedCornerShape(14.dp))
                    .padding(4.dp)
            ) {
                CompressMode.entries.forEach { m ->
                    val selected = config.mode == m
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) SurfaceBrightDark else Color.Transparent)
                            .clickable { onUpdateConfig(config.copy(mode = m)) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = m.titleFa,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) EmeraldSuccess else OnSurfaceMuted,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }

            // Mode-specific controls
            when (config.mode) {
                CompressMode.PRESET -> {
                    Text("کیفیت فشرده‌سازی (CRF)", style = MaterialTheme.typography.titleSmall, color = OnSurfaceText)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(CompressPreset.entries) { p ->
                            val selected = config.preset == p
                            Surface(
                                onClick = {
                                    onUpdateConfig(
                                        config.copy(
                                            preset = p,
                                            crf = if (p == CompressPreset.MANUAL) config.crf else p.crf
                                        )
                                    )
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) EmeraldSuccess.copy(alpha = 0.18f) else SurfaceVariantDark,
                                modifier = Modifier.border(
                                    if (selected) 1.6.dp else 1.dp,
                                    if (selected) EmeraldSuccess else CardStrokeSubtle,
                                    RoundedCornerShape(12.dp)
                                )
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = p.titleFa,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) EmeraldSuccess else OnSurfaceText
                                    )
                                    Text(
                                        text = p.subtitleFa,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = OnSurfaceMuted
                                    )
                                }
                            }
                        }
                    }

                    StudioSliderRow(
                        label = "ضریب فشرده‌سازی دستی (CRF)",
                        value = config.crf.toFloat(),
                        valueRange = 16f..42f,
                        formattedValue = "CRF ${config.crf}",
                        accentColor = EmeraldSuccess,
                        onValueChange = { v ->
                            onUpdateConfig(
                                config.copy(
                                    preset = CompressPreset.MANUAL,
                                    crf = v.toInt().coerceIn(16, 42)
                                )
                            )
                        }
                    )
                }

                CompressMode.TARGET_SIZE -> {
                    val maxMb = source.sizeMb.coerceAtLeast(2f)
                    val minMb = (maxMb * 0.08f).coerceIn(0.5f, 3f)
                    StudioSliderRow(
                        label = "حجم هدف دقیق خروجی",
                        value = config.targetSizeMb.coerceIn(minMb, maxMb),
                        valueRange = minMb..maxMb,
                        formattedValue = String.format(Locale.US, "%.1f MB", config.targetSizeMb),
                        accentColor = EmeraldSuccess,
                        onValueChange = { v ->
                            val rounded = ((v * 10f).toInt() / 10f).coerceAtLeast(0.5f)
                            onUpdateConfig(config.copy(targetSizeMb = rounded))
                        }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(25, 40, 60, 80).forEach { pct ->
                            val target = ((source.sizeMb * pct / 100f) * 10f).toInt() / 10f
                            StudioChip(
                                label = "$pct٪ حجم",
                                selected = kotlin.math.abs(config.targetSizeMb - target) < 0.4f,
                                accentColor = CyanPrimary,
                                onClick = { onUpdateConfig(config.copy(targetSizeMb = target.coerceAtLeast(0.5f))) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                CompressMode.BITRATE -> {
                    val maxMbps = (source.sourceVideoBitrateBps / 1_000_000f * 1.15f).coerceIn(1f, 35f)
                    StudioSliderRow(
                        label = "بیت‌ریت ویدیو",
                        value = config.manualVideoMbps.coerceIn(0.15f, maxMbps),
                        valueRange = 0.15f..maxMbps,
                        formattedValue = String.format(Locale.US, "%.2f Mbps", config.manualVideoMbps),
                        accentColor = AmberSecondary,
                        onValueChange = { v ->
                            onUpdateConfig(config.copy(manualVideoMbps = ((v * 20f).toInt() / 20f).coerceAtLeast(0.15f)))
                        }
                    )
                }
            }

            // Resolution
            Text("رزولوشن خروجی", style = MaterialTheme.typography.titleSmall, color = OnSurfaceText)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(CompressResolution.entries) { res ->
                    StudioChip(
                        label = res.label,
                        selected = config.resolution == res,
                        accentColor = CyanPrimary,
                        onClick = { onUpdateConfig(config.copy(resolution = res)) }
                    )
                }
            }

            // Codec
            Text("کدک فشرده‌سازی", style = MaterialTheme.typography.titleSmall, color = OnSurfaceText)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ExportCodec.entries.forEach { codec ->
                    StudioChip(
                        label = "${codec.label} (${if (codec == ExportCodec.H265) "کم‌حجم‌تر" else "سازگار"})",
                        selected = config.codec == codec,
                        accentColor = EmeraldSuccess,
                        onClick = { onUpdateConfig(config.copy(codec = codec)) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // FPS
            Text("نرخ فریم (FPS)", style = MaterialTheme.typography.titleSmall, color = OnSurfaceText)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0 to "اصلی", 24 to "24", 30 to "30", 60 to "60").forEach { (fps, label) ->
                    StudioChip(
                        label = label,
                        selected = config.targetFps == fps,
                        accentColor = AmberSecondary,
                        onClick = { onUpdateConfig(config.copy(targetFps = fps)) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Audio Bitrate
            if (source.hasAudio) {
                Text("کیفیت صدا", style = MaterialTheme.typography.titleSmall, color = OnSurfaceText)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(AudioBitratePreset.entries) { ab ->
                        StudioChip(
                            label = ab.label,
                            selected = config.audioBitrate == ab,
                            accentColor = CyanPrimary,
                            onClick = { onUpdateConfig(config.copy(audioBitrate = ab)) }
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            GradientActionButton(
                text = "شروع کاهش حجم (${formatFileSize(estimatedBytes)})",
                onClick = onStartCompress,
                colors = listOf(EmeraldSuccess, Color(0xFF00B894)),
                contentColor = ObsidianBg,
                height = 56.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("start_compress_button"),
                leadingIcon = {
                    Icon(Icons.Rounded.Compress, contentDescription = null, tint = ObsidianBg, modifier = Modifier.size(22.dp))
                }
            )
        }
    }
}

@Composable
private fun CompMetric(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        LtrText(text = value, color = color, fontSizeSp = 14f, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(2.dp))
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = OnSurfaceMuted)
    }
}
