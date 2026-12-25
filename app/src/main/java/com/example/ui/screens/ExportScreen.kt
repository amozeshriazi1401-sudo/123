package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.ExportCodec
import com.example.data.ExportConfig
import com.example.data.ExportHistoryItem
import com.example.data.ExportMode
import com.example.data.ExportQuality
import com.example.data.ExportResolution
import com.example.data.ExportUiState
import com.example.data.VideoProject
import com.example.media.VideoExportEngine
import com.example.ui.components.GlowingProgressRing
import com.example.ui.components.GradientActionButton
import com.example.ui.components.LtrText
import com.example.ui.components.NotificationPermissionBanner
import com.example.ui.components.StudioChip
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
fun ExportScreen(
    project: VideoProject,
    exportState: ExportUiState,
    hasNotificationPermission: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onContinueInBackground: () -> Unit,
    onUpdateConfig: (ExportConfig) -> Unit,
    onStartExport: (ExportConfig?) -> Unit,
    onCancelExport: () -> Unit,
    onPlayOutput: (ExportHistoryItem) -> Unit,
    onSaveToGallery: (ExportHistoryItem) -> Unit,
    onOpenCompressor: (String?) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val config = project.exportConfig
    val estimatedBytes = config.estimateSizeBytes(project)
    val sumSourceBytes = project.estimatedOriginalSumBytes
    val sourceAvgMbps = project.weightedAverageSourceBitrateBps / 1_000_000f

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
                .widthIn(max = 640.dp)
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
                Column {
                    Text(
                        text = "خروجی و ادغام نهایی",
                        style = MaterialTheme.typography.headlineSmall,
                        color = OnSurfaceText
                    )
                    Text(
                        text = "${project.title} • ${project.clips.size} کلیپ",
                        style = MaterialTheme.typography.labelMedium,
                        color = OnSurfaceMuted
                    )
                }
            }

            when (exportState) {
                is ExportUiState.Idle -> {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Accurate Size Summary Card
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = SurfaceDark,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, CardStrokeSubtle, RoundedCornerShape(20.dp))
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SummaryMetric("مدت کل", formatDuration(project.totalDurationMs, true), CyanPrimary)
                                SummaryMetric("حجم کل ورودی‌ها", formatFileSize(sumSourceBytes), EmeraldSuccess)
                                SummaryMetric("تخمین خروجی", formatFileSize(estimatedBytes), AmberSecondary)
                            }
                        }

                        // Export Mode Switcher
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(SurfaceDark)
                                .border(1.dp, CardStrokeSubtle, RoundedCornerShape(14.dp))
                                .padding(4.dp)
                        ) {
                            ExportMode.entries.forEach { mode ->
                                val selected = config.mode == mode
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) SurfaceBrightDark else Color.Transparent)
                                        .clickable { onUpdateConfig(config.copy(mode = mode)) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (mode == ExportMode.ORIGINAL_FAST) "اصلی و سریع" else "تنظیم دستی",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) {
                                            if (mode == ExportMode.ORIGINAL_FAST) EmeraldSuccess else CyanPrimary
                                        } else OnSurfaceMuted,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            }
                        }

                        if (config.mode == ExportMode.ORIGINAL_FAST) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = EmeraldSuccess.copy(alpha = 0.08f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, EmeraldSuccess.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Rounded.Bolt,
                                            contentDescription = null,
                                            tint = EmeraldSuccess,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = if (project.canUseLosslessFastMerge) {
                                                "ادغام فوری بدون افت کیفیت فعال است"
                                            } else {
                                                "ادغام هوشمند هم‌سطح کیفیت ورودی"
                                            },
                                            style = MaterialTheme.typography.titleMedium,
                                            color = EmeraldSuccess,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = if (project.canUseLosslessFastMerge) {
                                            "فایل‌ها بدون کدگذاری مجدد و با سرعت بسیار بالا به هم متصل می‌شوند. کیفیت و حجم خروجی دقیقاً برابر مجموع فایل‌های ورودی (${formatFileSize(sumSourceBytes)}) خواهد بود."
                                        } else {
                                            "چون افکت، متن یا موسیقی روی پروژه اعمال شده، رندر با بیت‌ریت میانگین خود فایل‌های ورودی (${String.format(Locale.US, "%.2f Mbps", sourceAvgMbps)}) انجام می‌شود تا حجم الکی زیاد نشود."
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = OnSurfaceText
                                    )
                                }
                            }

                            // Shortcut to dedicated Compressor Menu
                            Surface(
                                onClick = { onOpenCompressor(null) },
                                shape = RoundedCornerShape(16.dp),
                                color = SurfaceDark,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, CyanPrimary.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(CyanPrimary.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.Compress, contentDescription = null, tint = CyanPrimary)
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "می‌خواهید حجم ویدیو را کم کنید؟",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = OnSurfaceText
                                        )
                                        Text(
                                            text = "از منوی اختصاصی «کاهش حجم» با تخمین دقیق استفاده کنید",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = CyanPrimary
                                        )
                                    }
                                }
                            }
                        } else {
                            // Advanced Custom Options
                            OptionSection("رزولوشن خروجی") {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(ExportResolution.entries) { res ->
                                        RichOptionCard(
                                            title = res.label,
                                            subtitle = res.subtitleFa,
                                            selected = config.resolution == res,
                                            accent = CyanPrimary,
                                            onClick = { onUpdateConfig(config.copy(resolution = res)) },
                                            modifier = Modifier.width(118.dp)
                                        )
                                    }
                                }
                            }

                            OptionSection("کدک ویدیو") {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ExportCodec.entries.forEach { codec ->
                                        RichOptionCard(
                                            title = codec.label,
                                            subtitle = codec.subtitleFa,
                                            selected = config.codec == codec,
                                            accent = CyanPrimary,
                                            onClick = { onUpdateConfig(config.copy(codec = codec)) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }

                            OptionSection("نرخ فریم (FPS)") {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(0 to "اصلی", 24 to "24", 30 to "30", 60 to "60").forEach { (fps, lbl) ->
                                        StudioChip(
                                            label = lbl,
                                            selected = config.fps == fps,
                                            accentColor = EmeraldSuccess,
                                            onClick = { onUpdateConfig(config.copy(fps = fps)) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }

                            OptionSection("کیفیت و بیت‌ریت (مرتبط با حجم خروجی)") {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(ExportQuality.entries) { qual ->
                                        StudioChip(
                                            label = if (qual == ExportQuality.SOURCE) {
                                                "منبع (${String.format(Locale.US, "%.1fM", sourceAvgMbps)})"
                                            } else {
                                                "${qual.titleFa} (${qual.mbps}M)"
                                            },
                                            selected = config.quality == qual,
                                            accentColor = AmberSecondary,
                                            onClick = { onUpdateConfig(config.copy(quality = qual)) }
                                        )
                                    }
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
                            text = if (config.mode == ExportMode.ORIGINAL_FAST) {
                                "ادغام سریع (${formatFileSize(estimatedBytes)})"
                            } else {
                                "شروع رندر سفارشی (${formatFileSize(estimatedBytes)})"
                            },
                            onClick = { onStartExport(null) },
                            colors = if (config.mode == ExportMode.ORIGINAL_FAST) {
                                listOf(EmeraldSuccess, Color(0xFF00B894))
                            } else {
                                listOf(AmberSecondary, Color(0xFFFF5E3A))
                            },
                            contentColor = ObsidianBg,
                            height = 56.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("confirm_export_button"),
                            leadingIcon = {
                                Icon(
                                    imageVector = if (config.mode == ExportMode.ORIGINAL_FAST) Icons.Rounded.Bolt else Icons.Rounded.HighQuality,
                                    contentDescription = null,
                                    tint = ObsidianBg,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        )
                    }
                }

                is ExportUiState.Running -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        GlowingProgressRing(progressPercent = exportState.progressPercent)
                        Spacer(modifier = Modifier.height(26.dp))
                        Text(
                            text = exportState.stageTextFa,
                            style = MaterialTheme.typography.headlineSmall,
                            color = OnSurfaceText,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "می‌توانید از برنامه خارج شوید؛ ادغام در پس‌زمینه ادامه دارد و پیشرفت در نوار اعلان نمایش داده می‌شود.",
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
                            colors = listOf(CyanPrimary, Color(0xFF00B4D8)),
                            contentColor = ObsidianBg,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("continue_export_background_button")
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onCancelExport,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("cancel_export_button")
                        ) {
                            Text("لغو عملیات", color = CrimsonError, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                is ExportUiState.Success -> {
                    val item = exportState.item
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
                                contentDescription = "موفق",
                                tint = EmeraldSuccess,
                                modifier = Modifier.size(48.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(18.dp))
                        Text(
                            text = if (exportState.fastMerged) "ادغام فوری با کیفیت اصلی انجام شد!" else "ویدیو با موفقیت ساخته شد!",
                            style = MaterialTheme.typography.headlineSmall,
                            color = OnSurfaceText,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (exportState.savedToGallery) {
                                "در گالری گوشی (پوشه Movies/Kadro) ذخیره شد."
                            } else {
                                "فایل خروجی آماده پخش و اشتراک‌گذاری است."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = EmeraldSuccess
                        )
                        Spacer(modifier = Modifier.height(22.dp))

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
                                SummaryMetric("رزولوشن", item.resolutionLabel, CyanPrimary)
                                SummaryMetric("حجم واقعی", formatFileSize(item.fileSizeBytes), AmberSecondary)
                                SummaryMetric("کدک", item.codecLabel, EmeraldSuccess)
                            }
                        }

                        Spacer(modifier = Modifier.height(24.dp))

                        GradientActionButton(
                            text = "پخش ویدیوی خروجی",
                            onClick = { onPlayOutput(item) },
                            modifier = Modifier.fillMaxWidth(),
                            leadingIcon = {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = ObsidianBg)
                            }
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        GradientActionButton(
                            text = "کاهش حجم این ویدیو",
                            onClick = { onOpenCompressor(item.filePath) },
                            colors = listOf(EmeraldSuccess, Color(0xFF00B894)),
                            contentColor = ObsidianBg,
                            modifier = Modifier.fillMaxWidth(),
                            leadingIcon = {
                                Icon(Icons.Rounded.Compress, contentDescription = null, tint = ObsidianBg)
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
                            if (!exportState.savedToGallery) {
                                OutlinedButton(
                                    onClick = { onSaveToGallery(item) },
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(52.dp)
                                ) {
                                    Icon(Icons.Rounded.SaveAlt, contentDescription = null, tint = CyanPrimary, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("ذخیره", color = CyanPrimary)
                                }
                            }
                        }
                    }
                }

                is ExportUiState.Failed -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(80.dp)
                                .clip(CircleShape)
                                .background(CrimsonError.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = "خطا",
                                tint = CrimsonError,
                                modifier = Modifier.size(44.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "رندر ویدیو متوقف شد",
                            style = MaterialTheme.typography.headlineSmall,
                            color = OnSurfaceText
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = exportState.messageFa,
                            style = MaterialTheme.typography.bodyMedium,
                            color = OnSurfaceMuted,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                        GradientActionButton(
                            text = "تلاش با هم‌کیفیت منبع (H.264)",
                            onClick = {
                                onStartExport(
                                    ExportConfig(
                                        mode = ExportMode.CUSTOM_QUALITY,
                                        resolution = ExportResolution.ORIGINAL,
                                        codec = ExportCodec.H264,
                                        fps = 0,
                                        quality = ExportQuality.SOURCE
                                    )
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onBack,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Text("بازگشت به ویرایشگر", color = OnSurfaceText)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OptionSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = title, style = MaterialTheme.typography.titleMedium, color = OnSurfaceText)
        content()
    }
}

@Composable
private fun RichOptionCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) accent.copy(alpha = 0.16f) else SurfaceVariantDark,
        modifier = modifier
            .border(
                width = if (selected) 1.8.dp else 1.dp,
                color = if (selected) accent else CardStrokeSubtle,
                shape = RoundedCornerShape(14.dp)
            )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            LtrText(
                text = title,
                color = if (selected) accent else OnSurfaceText,
                fontSizeSp = 13f,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = OnSurfaceMuted
            )
        }
    }
}

@Composable
private fun SummaryMetric(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        LtrText(
            text = value,
            color = color,
            fontSizeSp = 13.5f,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = OnSurfaceMuted
        )
    }
}
