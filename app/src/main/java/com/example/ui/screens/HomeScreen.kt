package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.EditorTab
import com.example.data.ExportHistoryItem
import com.example.data.VideoProject
import com.example.media.ActiveBackgroundTask
import com.example.media.MediaMetadataHelper
import com.example.media.VideoExportEngine
import com.example.ui.components.ActiveBackgroundTaskBanner
import com.example.ui.components.GradientActionButton
import com.example.ui.components.NotificationPermissionBanner
import com.example.ui.components.LtrText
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

@Composable
fun HomeScreen(
    projects: List<VideoProject>,
    exports: List<ExportHistoryItem>,
    isImporting: Boolean,
    activeTask: ActiveBackgroundTask?,
    hasNotificationPermission: Boolean,
    openExportsTabSignal: Int,
    onOpenActiveTask: () -> Unit,
    onCancelActiveTask: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onStartNewProject: (EditorTab) -> Unit,
    onOpenCompressor: () -> Unit,
    onOpenProject: (VideoProject) -> Unit,
    onDeleteProject: (String) -> Unit,
    onPreviewExport: (ExportHistoryItem) -> Unit,
    onDeleteExport: (ExportHistoryItem) -> Unit
) {
    var selectedSection by remember { mutableIntStateOf(0) } // 0 = Projects, 1 = Exports
    val context = LocalContext.current

    LaunchedEffect(openExportsTabSignal) {
        if (openExportsTabSignal > 0) {
            selectedSection = 1
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.navigationBars),
            contentPadding = PaddingValues(bottom = 32.dp)
        ) {
            item {
                HeroBanner(
                    isImporting = isImporting,
                    onStartMerge = { onStartNewProject(EditorTab.CLIP) },
                    onOpenCompressor = onOpenCompressor
                )
            }

            if (activeTask != null) {
                item {
                    ActiveBackgroundTaskBanner(
                        task = activeTask,
                        onOpen = onOpenActiveTask,
                        onCancel = onCancelActiveTask,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }

            if (!hasNotificationPermission) {
                item {
                    NotificationPermissionBanner(
                        onEnableClick = onRequestNotificationPermission,
                        onBatterySettingsClick = onOpenBatterySettings,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }
            }

            item {
                Spacer(modifier = Modifier.height(14.dp))
                QuickToolsStrip(
                    onToolClick = onStartNewProject,
                    onOpenCompressor = onOpenCompressor
                )
            }

            item {
                Spacer(modifier = Modifier.height(22.dp))
                SectionToggleHeader(
                    selectedSection = selectedSection,
                    projectCount = projects.size,
                    exportCount = exports.size,
                    onSelect = { selectedSection = it }
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            if (selectedSection == 0) {
                if (projects.isEmpty()) {
                    item {
                        EmptyStudioCard(
                            title = "هنوز پروژه‌ای نساخته‌اید",
                            subtitle = "ویدیوهای دلخواهتان را انتخاب کنید تا با افکت‌های سینمایی، رنگ‌بندی حرفه‌ای و موسیقی پس‌زمینه ادغام شوند.",
                            actionLabel = "انتخاب ویدیوها",
                            onAction = { onStartNewProject(EditorTab.CLIP) }
                        )
                    }
                } else {
                    items(projects, key = { it.id }) { project ->
                        ProjectRowCard(
                            project = project,
                            onClick = { onOpenProject(project) },
                            onDelete = { onDeleteProject(project.id) },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                        )
                    }
                }
            } else {
                if (exports.isEmpty()) {
                    item {
                        EmptyStudioCard(
                            title = "هنوز خروجی گرفته نشده",
                            subtitle = "پس از ویرایش پروژه، با کیفیت تا 4K و کدک H.265 یا H.264 خروجی بگیرید تا این‌جا ذخیره شود.",
                            actionLabel = "ساخت اولین ویدیو",
                            onAction = { onStartNewProject(EditorTab.CLIP) }
                        )
                    }
                } else {
                    items(exports, key = { it.id }) { item ->
                        ExportHistoryRowCard(
                            item = item,
                            onPlay = { onPreviewExport(item) },
                            onShare = {
                                VideoExportEngine.shareVideo(context, item.filePath, item.projectTitle)
                            },
                            onDelete = { onDeleteExport(item) },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroBanner(
    isImporting: Boolean,
    onStartMerge: () -> Unit,
    onOpenCompressor: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(290.dp)
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_studio_hero_1798034101790),
            contentDescription = "استودیو ویرایش و ادغام ویدیو کادرو",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            ObsidianBg.copy(alpha = 0.55f),
                            ObsidianBg.copy(alpha = 0.35f),
                            ObsidianBg.copy(alpha = 0.92f),
                            ObsidianBg
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                Brush.linearGradient(listOf(CyanPrimary, AmberSecondary))
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MovieCreation,
                            contentDescription = "لوگوی کادرو",
                            tint = ObsidianBg,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "کادرو",
                            style = MaterialTheme.typography.headlineSmall,
                            color = OnSurfaceText,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "استودیو حرفه‌ای ویدیو",
                            style = MaterialTheme.typography.labelMedium,
                            color = CyanPrimary
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(SurfaceDark.copy(alpha = 0.8f))
                        .border(1.dp, CardStrokeSubtle, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    LtrText(
                        text = "4K • 60fps",
                        color = AmberSecondary,
                        fontSizeSp = 10.5f,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Column {
                Text(
                    text = "ویدیوها را حرفه‌ای\nادغام و سینمایی کنید",
                    style = MaterialTheme.typography.displaySmall,
                    color = OnSurfaceText,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "افکت‌های زنده • رنگ‌بندی • ترنزیشن • خروجی H.265",
                    style = MaterialTheme.typography.bodyMedium,
                    color = OnSurfaceMuted
                )
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GradientActionButton(
                        text = if (isImporting) "بارگذاری…" else "ادغام ویدیو",
                        onClick = onStartMerge,
                        enabled = !isImporting,
                        modifier = Modifier
                            .weight(1.15f)
                            .testTag("start_new_project_button"),
                        colors = listOf(CyanPrimary, Color(0xFF00B4D8)),
                        height = 54.dp,
                        leadingIcon = {
                            if (isImporting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = ObsidianBg,
                                    strokeWidth = 2.5.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    tint = ObsidianBg,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    )
                    GradientActionButton(
                        text = "کاهش حجم",
                        onClick = onOpenCompressor,
                        enabled = !isImporting,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("open_compressor_button"),
                        colors = listOf(EmeraldSuccess, Color(0xFF00B894)),
                        height = 54.dp,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Compress,
                                contentDescription = null,
                                tint = ObsidianBg,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    )
                }
            }
        }
    }
}

private data class QuickToolSpec(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color,
    val targetTab: EditorTab? = null,
    val openCompressor: Boolean = false
)

@Composable
private fun QuickToolsStrip(
    onToolClick: (EditorTab) -> Unit,
    onOpenCompressor: () -> Unit
) {
    val tools = remember {
        listOf(
            QuickToolSpec("کاهش حجم", "تخمین دقیق", Icons.Rounded.Compress, EmeraldSuccess, openCompressor = true),
            QuickToolSpec("ادغام سریع", "هم‌کیفیت اصلی", Icons.Rounded.VideoLibrary, CyanPrimary, EditorTab.CLIP),
            QuickToolSpec("افکت سینمایی", "۱۱ فیلتر", Icons.Rounded.AutoAwesome, AmberSecondary, EditorTab.EFFECTS),
            QuickToolSpec("سرعت / اسلو", "0.25x–4x", Icons.Rounded.Speed, Color(0xFF4CC9F0), EditorTab.CLIP),
            QuickToolSpec("متن فارسی", "روی ویدیو", Icons.Rounded.TextFields, Color(0xFFC77DFF), EditorTab.TEXT),
            QuickToolSpec("میکس صدا", "موسیقی متن", Icons.Rounded.MusicNote, Color(0xFFFFB703), EditorTab.AUDIO)
        )
    }
    Column {
        Text(
            text = "ابزارهای سریع استودیو",
            style = MaterialTheme.typography.titleMedium,
            color = OnSurfaceText,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        Spacer(modifier = Modifier.height(10.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(tools) { tool ->
                Surface(
                    onClick = {
                        if (tool.openCompressor) onOpenCompressor()
                        else tool.targetTab?.let(onToolClick)
                    },
                    shape = RoundedCornerShape(16.dp),
                    color = SurfaceDark,
                    modifier = Modifier
                        .width(116.dp)
                        .border(1.dp, CardStrokeSubtle, RoundedCornerShape(16.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        horizontalAlignment = Alignment.Start
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(tool.accent.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = tool.icon,
                                contentDescription = tool.title,
                                tint = tool.accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = tool.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = OnSurfaceText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = tool.subtitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = OnSurfaceMuted,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionToggleHeader(
    selectedSection: Int,
    projectCount: Int,
    exportCount: Int,
    onSelect: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceDark)
            .border(1.dp, CardStrokeSubtle, RoundedCornerShape(14.dp))
            .padding(4.dp)
    ) {
        ToggleTabButton(
            label = "پروژه‌های اخیر ($projectCount)",
            selected = selectedSection == 0,
            onClick = { onSelect(0) },
            modifier = Modifier
                .weight(1f)
                .testTag("tab_projects")
        )
        ToggleTabButton(
            label = "خروجی‌ها ($exportCount)",
            selected = selectedSection == 1,
            onClick = { onSelect(1) },
            modifier = Modifier
                .weight(1f)
                .testTag("tab_exports")
        )
    }
}

@Composable
private fun ToggleTabButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(if (selected) SurfaceBrightDark else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) CyanPrimary else OnSurfaceMuted,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun EmptyStudioCard(
    title: String,
    subtitle: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(SurfaceDark)
            .border(1.dp, CardStrokeSubtle, RoundedCornerShape(22.dp))
            .padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_empty_timeline_1798034102096),
            contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(145.dp)
                .clip(RoundedCornerShape(14.dp))
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = OnSurfaceText,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = OnSurfaceMuted,
            lineHeight = 20.sp
        )
        Spacer(modifier = Modifier.height(14.dp))
        GradientActionButton(
            text = actionLabel,
            onClick = onAction,
            colors = listOf(AmberSecondary, Color(0xFFFF5E3A)),
            contentColor = ObsidianBg,
            height = 48.dp,
            modifier = Modifier.fillMaxWidth(0.75f)
        )
    }
}

@Composable
private fun ProjectRowCard(
    project: VideoProject,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val firstUri = project.clips.firstOrNull()?.uriString
    var thumb by remember(firstUri) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(firstUri) {
        if (firstUri != null) {
            thumb = MediaMetadataHelper.loadThumbnail(context, firstUri, maxSizePx = 220)
        }
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = SurfaceDark,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, CardStrokeSubtle, RoundedCornerShape(16.dp))
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceVariantDark),
                contentAlignment = Alignment.Center
            ) {
                if (thumb != null) {
                    Image(
                        bitmap = thumb!!.asImageBitmap(),
                        contentDescription = project.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.MovieCreation,
                        contentDescription = null,
                        tint = CyanPrimary.copy(alpha = 0.7f),
                        modifier = Modifier.size(28.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(ObsidianBg.copy(alpha = 0.85f))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    LtrText(
                        text = formatDuration(project.totalDurationMs),
                        fontSizeSp = 9.5f,
                        color = CyanPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = project.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = OnSurfaceText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MiniMetaBadge("${project.clips.size} کلیپ", CyanPrimary)
                    MiniMetaBadge(project.aspectRatio.ratioLabel, OnSurfaceMuted)
                    project.clips.firstOrNull()?.effectPreset?.takeIf { it.id != "none" }?.let {
                        MiniMetaBadge(it.titleFa, AmberSecondary)
                    }
                }
            }

            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "حذف پروژه",
                    tint = CrimsonError.copy(alpha = 0.85f),
                    modifier = Modifier.size(21.dp)
                )
            }
        }
    }
}

@Composable
private fun ExportHistoryRowCard(
    item: ExportHistoryItem,
    onPlay: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var thumb by remember(item.filePath) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(item.filePath) {
        thumb = MediaMetadataHelper.loadLocalVideoThumbnail(item.filePath)
    }

    Surface(
        onClick = onPlay,
        shape = RoundedCornerShape(16.dp),
        color = SurfaceDark,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, CardStrokeSubtle, RoundedCornerShape(16.dp))
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceVariantDark),
                contentAlignment = Alignment.Center
            ) {
                if (thumb != null) {
                    Image(
                        bitmap = thumb!!.asImageBitmap(),
                        contentDescription = item.projectTitle,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(ObsidianBg.copy(alpha = 0.72f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "پخش خروجی",
                        tint = CyanPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.projectTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = OnSurfaceText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MiniMetaBadge(item.resolutionLabel, EmeraldSuccess, isLtr = true)
                    MiniMetaBadge(item.codecLabel, CyanPrimary, isLtr = true)
                    MiniMetaBadge(formatFileSize(item.fileSizeBytes), AmberSecondary, isLtr = true)
                }
            }

            IconButton(onClick = onShare) {
                Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = "اشتراک‌گذاری",
                    tint = CyanPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "حذف فایل خروجی",
                    tint = CrimsonError.copy(alpha = 0.85f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun MiniMetaBadge(text: String, tint: Color, isLtr: Boolean = false) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(tint.copy(alpha = 0.14f))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        if (isLtr) {
            LtrText(text = text, color = tint, fontSizeSp = 10f, fontWeight = FontWeight.SemiBold)
        } else {
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = tint,
                maxLines = 1
            )
        }
    }
}
