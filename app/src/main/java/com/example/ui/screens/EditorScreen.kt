package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.data.EditorTab
import com.example.data.TextPosition
import com.example.data.TransitionType
import com.example.data.VideoClip
import com.example.data.VideoProject
import com.example.media.VideoEffectsFactory
import com.example.ui.StudioViewModel
import com.example.ui.components.GradientActionButton
import com.example.ui.components.LtrText
import com.example.ui.components.formatDuration
import com.example.ui.theme.AmberSecondary
import com.example.ui.theme.CardStrokeSubtle
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OnSurfaceMuted
import com.example.ui.theme.OnSurfaceText
import com.example.ui.theme.SurfaceBrightDark
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceVariantDark
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
@Composable
fun EditorScreen(
    project: VideoProject,
    selectedClipId: String?,
    activeTab: EditorTab,
    thumbnails: Map<String, Bitmap>,
    canUndo: Boolean,
    viewModel: StudioViewModel,
    onAddClips: () -> Unit,
    onPickAudio: () -> Unit,
    onExportClick: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val selectedIndex = project.clips.indexOfFirst { it.id == selectedClipId }.coerceAtLeast(0)
    val selectedClip = project.clips.getOrNull(selectedIndex) ?: return

    var isPlaying by remember { mutableStateOf(false) }
    var currentPosMs by remember { mutableLongStateOf(0L) }
    var currentWindowIndex by remember { mutableIntStateOf(selectedIndex) }
    var showRenameDialog by remember { mutableStateOf(false) }

    val exoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ALL
        }
    }

    DisposableEffect(Unit) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val idx = exoPlayer.currentMediaItemIndex
                if (idx in project.clips.indices) {
                    currentWindowIndex = idx
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // Rebuild playlist when clip list or trim points change
    val playlistSignature = remember(project.clips) {
        project.clips.joinToString("|") { "${it.id}:${it.uriString}:${it.trimStartMs}:${it.trimEndMs}" }
    }
    LaunchedEffect(playlistSignature) {
        val mediaItems = project.clips.map { clip ->
            MediaItem.Builder()
                .setMediaId(clip.id)
                .setUri(Uri.parse(clip.uriString))
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(clip.trimStartMs.coerceAtLeast(0L))
                        .setEndPositionMs(clip.trimEndMs.coerceAtLeast(clip.trimStartMs + 300L))
                        .build()
                )
                .build()
        }
        val keepIdx = exoPlayer.currentMediaItemIndex.coerceIn(0, (mediaItems.size - 1).coerceAtLeast(0))
        exoPlayer.setMediaItems(mediaItems, keepIdx, 0L)
        exoPlayer.prepare()
    }

    // Apply live OpenGL video effects, speed & volume for active clip
    val previewClip = project.clips.getOrNull(currentWindowIndex) ?: selectedClip
    val effectSignature = remember(previewClip) {
        "${previewClip.id}:${previewClip.effectPreset.id}:${previewClip.effectIntensity}:" +
            "${previewClip.colorGrade}:${previewClip.userRotationDegrees}:" +
            "${previewClip.flipHorizontal}:${previewClip.flipVertical}"
    }
    LaunchedEffect(effectSignature) {
        runCatching {
            val effects = VideoEffectsFactory.buildClipVideoEffects(previewClip, includeTransitions = false)
            exoPlayer.setVideoEffects(effects)
        }
    }

    LaunchedEffect(previewClip.speed, previewClip.volume, previewClip.isMuted) {
        exoPlayer.playbackParameters = PlaybackParameters(previewClip.speed.coerceIn(0.25f, 4f))
        exoPlayer.volume = if (previewClip.isMuted) 0f else previewClip.volume.coerceIn(0f, 1f)
    }

    // Poll current timeline position smoothly
    LaunchedEffect(isPlaying, project.clips) {
        while (true) {
            val winIdx = exoPlayer.currentMediaItemIndex.coerceIn(0, (project.clips.size - 1).coerceAtLeast(0))
            val precedingMs = project.clips.take(winIdx).sumOf { it.effectiveDurationMs }
            val posInClip = (exoPlayer.currentPosition / (project.clips.getOrNull(winIdx)?.speed ?: 1f)).toLong()
            currentPosMs = (precedingMs + posInClip).coerceIn(0L, project.totalDurationMs.coerceAtLeast(1L))
            delay(120)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        // Top Studio Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("editor_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = "بازگشت",
                    tint = OnSurfaceText
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { showRenameDialog = true }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = project.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = OnSurfaceText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "تغییر نام",
                        tint = OnSurfaceMuted,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Text(
                    text = "${project.clips.size} کلیپ • ${project.aspectRatio.ratioLabel}",
                    style = MaterialTheme.typography.labelMedium,
                    color = OnSurfaceMuted
                )
            }

            IconButton(
                onClick = { viewModel.undo() },
                enabled = canUndo
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = "واگرد",
                    tint = if (canUndo) CyanPrimary else OnSurfaceMuted.copy(alpha = 0.35f)
                )
            }

            GradientActionButton(
                text = "خروجی",
                onClick = {
                    exoPlayer.pause()
                    onExportClick()
                },
                colors = listOf(AmberSecondary, Color(0xFFFF5E3A)),
                contentColor = ObsidianBg,
                height = 42.dp,
                modifier = Modifier
                    .padding(end = 4.dp)
                    .testTag("editor_export_button"),
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Upload,
                        contentDescription = null,
                        tint = ObsidianBg,
                        modifier = Modifier.size(18.dp)
                    )
                }
            )
        }

        // Video Preview Monitor
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1.05f)
                .padding(horizontal = 12.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color.Black)
                .border(1.dp, CardStrokeSubtle, RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        player = exoPlayer
                        resizeMode = if (project.fillCropFrame) {
                            AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        } else {
                            AspectRatioFrameLayout.RESIZE_MODE_FIT
                        }
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                update = { pv ->
                    pv.resizeMode = if (project.fillCropFrame) {
                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    } else {
                        AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .clickable {
                        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                    }
            )

            // Live Persian text overlay preview
            if (project.textOverlay.enabled && project.textOverlay.text.isNotBlank()) {
                val align = when (project.textOverlay.position) {
                    TextPosition.TOP -> Alignment.TopCenter
                    TextPosition.CENTER -> Alignment.Center
                    TextPosition.BOTTOM -> Alignment.BottomCenter
                }
                Box(
                    modifier = Modifier
                        .align(align)
                        .padding(horizontal = 24.dp, vertical = 18.dp)
                        .then(
                            if (project.textOverlay.showBackgroundPill) {
                                Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xB00A0E16))
                                    .border(1.dp, CyanPrimary.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                    .padding(horizontal = 14.dp, vertical = 7.dp)
                            } else Modifier
                        )
                ) {
                    Text(
                        text = project.textOverlay.text,
                        color = Color(project.textOverlay.colorHex),
                        fontSize = (project.textOverlay.fontSizeSp * 0.62f).sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // Telemetry badge in corner
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (previewClip.effectPreset.id != "none") {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(ObsidianBg.copy(alpha = 0.72f))
                            .border(1.dp, CyanPrimary.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = previewClip.effectPreset.titleFa,
                            style = MaterialTheme.typography.labelMedium,
                            color = CyanPrimary
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(ObsidianBg.copy(alpha = 0.72f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    LtrText(
                        text = project.exportConfig.resolution.id.uppercase(),
                        color = AmberSecondary,
                        fontSizeSp = 10f,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Centered play overlay when paused
            if (!isPlaying) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(ObsidianBg.copy(alpha = 0.65f))
                        .border(1.5.dp, CyanPrimary.copy(alpha = 0.8f), CircleShape)
                        .clickable { exoPlayer.play() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "پخش",
                        tint = CyanPrimary,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
        }

        // Playback Transport + Scrub Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                LtrText(
                    text = formatDuration(currentPosMs, true),
                    color = CyanPrimary,
                    fontSizeSp = 11.5f,
                    fontWeight = FontWeight.Bold
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { exoPlayer.seekTo((exoPlayer.currentPosition - 3000L).coerceAtLeast(0L)) }) {
                        Icon(Icons.Rounded.FastRewind, contentDescription = "عقب ۳ ثانیه", tint = OnSurfaceText)
                    }
                    Surface(
                        onClick = { if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play() },
                        shape = CircleShape,
                        color = CyanPrimary,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "توقف" else "پخش",
                                tint = ObsidianBg,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                    IconButton(onClick = { exoPlayer.seekTo(exoPlayer.currentPosition + 3000L) }) {
                        Icon(Icons.Rounded.FastForward, contentDescription = "جلو ۳ ثانیه", tint = OnSurfaceText)
                    }
                }
                LtrText(
                    text = formatDuration(project.totalDurationMs, true),
                    color = OnSurfaceMuted,
                    fontSizeSp = 11.5f
                )
            }

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Slider(
                    value = currentPosMs.toFloat().coerceIn(0f, project.totalDurationMs.toFloat().coerceAtLeast(1f)),
                    onValueChange = { targetMs ->
                        var acc = 0L
                        for (i in project.clips.indices) {
                            val dur = project.clips[i].effectiveDurationMs
                            if (targetMs <= acc + dur || i == project.clips.lastIndex) {
                                val offsetRaw = ((targetMs - acc) * project.clips[i].speed).toLong()
                                exoPlayer.seekTo(i, offsetRaw.coerceAtLeast(0L))
                                currentWindowIndex = i
                                currentPosMs = targetMs.toLong()
                                break
                            }
                            acc += dur
                        }
                    },
                    valueRange = 0f..project.totalDurationMs.toFloat().coerceAtLeast(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = CyanPrimary,
                        activeTrackColor = CyanPrimary,
                        inactiveTrackColor = SurfaceBrightDark
                    ),
                    modifier = Modifier.height(22.dp)
                )
            }
        }

        // Visual Multi-Clip Timeline Track
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceDark)
                .border(1.dp, CardStrokeSubtle)
                .padding(vertical = 8.dp)
        ) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                itemsIndexed(project.clips, key = { _, c -> c.id }) { idx, clip ->
                    val isSelected = clip.id == selectedClip.id
                    TimelineClipCard(
                        clip = clip,
                        index = idx,
                        thumbnail = thumbnails[clip.uriString],
                        selected = isSelected,
                        onClick = {
                            viewModel.selectClip(clip.id)
                            currentWindowIndex = idx
                            exoPlayer.seekTo(idx, 0L)
                        }
                    )

                    if (idx < project.clips.lastIndex) {
                        val tr = clip.transitionAfter
                        Box(
                            modifier = Modifier
                                .size(width = 36.dp, height = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (tr != TransitionType.CUT) AmberSecondary.copy(alpha = 0.22f)
                                    else SurfaceBrightDark
                                )
                                .border(
                                    1.dp,
                                    if (tr != TransitionType.CUT) AmberSecondary else CardStrokeSubtle,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable {
                                    viewModel.selectClip(clip.id)
                                    viewModel.cycleTransitionAfterClip(clip.id)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CompareArrows,
                                contentDescription = "تغییر ترنزیشن ${tr.titleFa}",
                                tint = if (tr != TransitionType.CUT) AmberSecondary else OnSurfaceMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                item {
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        onClick = onAddClips,
                        shape = RoundedCornerShape(12.dp),
                        color = CyanPrimary.copy(alpha = 0.14f),
                        modifier = Modifier
                            .size(width = 62.dp, height = 56.dp)
                            .border(1.dp, CyanPrimary.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                            .testTag("timeline_add_clip_button")
                    ) {
                        Column(
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "افزودن ویدیو",
                                tint = CyanPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                            Text("کلیپ", style = MaterialTheme.typography.labelMedium, color = CyanPrimary)
                        }
                    }
                }
            }

            // Optional Background Audio Track Bar
            project.backgroundAudio?.let { audio ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, top = 6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(AmberSecondary.copy(alpha = 0.14f))
                        .border(1.dp, AmberSecondary.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                        .clickable { viewModel.selectEditorTab(EditorTab.AUDIO) }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = AmberSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = audio.displayName,
                        style = MaterialTheme.typography.labelMedium,
                        color = OnSurfaceText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    LtrText(
                        text = "${(audio.volume * 100).toInt()}%",
                        color = AmberSecondary,
                        fontSizeSp = 10f
                    )
                }
            }
        }

        // Active Tool Deck Panel
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.95f)
                .background(ObsidianBg)
        ) {
            when (activeTab) {
                EditorTab.CLIP -> ClipToolDeck(
                    clip = selectedClip,
                    canMoveEarlier = selectedIndex > 0,
                    canMoveLater = selectedIndex < project.clips.lastIndex,
                    canDelete = project.clips.size > 1,
                    viewModel = viewModel
                )
                EditorTab.EFFECTS -> EffectsToolDeck(
                    clip = selectedClip,
                    viewModel = viewModel
                )
                EditorTab.COLOR -> ColorGradeToolDeck(
                    clip = selectedClip,
                    viewModel = viewModel
                )
                EditorTab.TRANSITION -> TransitionToolDeck(
                    clip = selectedClip,
                    viewModel = viewModel
                )
                EditorTab.TEXT -> TextAndRatioToolDeck(
                    aspectRatio = project.aspectRatio,
                    fillCrop = project.fillCropFrame,
                    overlay = project.textOverlay,
                    viewModel = viewModel
                )
                EditorTab.AUDIO -> AudioToolDeck(
                    audio = project.backgroundAudio,
                    onPickAudio = onPickAudio,
                    viewModel = viewModel
                )
            }
        }

        // Bottom Editor Tab Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceDark)
                .border(1.dp, CardStrokeSubtle)
                .padding(horizontal = 4.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            EditorTabItem(EditorTab.CLIP, Icons.Rounded.ContentCut, activeTab == EditorTab.CLIP) {
                viewModel.selectEditorTab(EditorTab.CLIP)
            }
            EditorTabItem(EditorTab.EFFECTS, Icons.Rounded.AutoAwesome, activeTab == EditorTab.EFFECTS) {
                viewModel.selectEditorTab(EditorTab.EFFECTS)
            }
            EditorTabItem(EditorTab.COLOR, Icons.Rounded.Tune, activeTab == EditorTab.COLOR) {
                viewModel.selectEditorTab(EditorTab.COLOR)
            }
            EditorTabItem(EditorTab.TRANSITION, Icons.Rounded.CompareArrows, activeTab == EditorTab.TRANSITION) {
                viewModel.selectEditorTab(EditorTab.TRANSITION)
            }
            EditorTabItem(EditorTab.TEXT, Icons.Rounded.TextFields, activeTab == EditorTab.TEXT) {
                viewModel.selectEditorTab(EditorTab.TEXT)
            }
            EditorTabItem(EditorTab.AUDIO, Icons.Rounded.MusicNote, activeTab == EditorTab.AUDIO) {
                viewModel.selectEditorTab(EditorTab.AUDIO)
            }
        }
    }

    if (showRenameDialog) {
        var draftTitle by remember(project.title) { mutableStateOf(project.title) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = SurfaceDark,
            title = { Text("تغییر نام پروژه", color = OnSurfaceText) },
            text = {
                OutlinedTextField(
                    value = draftTitle,
                    onValueChange = { draftTitle = it },
                    singleLine = true,
                    label = { Text("نام پروژه") }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (draftTitle.isNotBlank()) viewModel.updateProjectTitle(draftTitle.trim())
                        showRenameDialog = false
                    }
                ) { Text("ذخیره", color = CyanPrimary) }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("انصراف", color = OnSurfaceMuted)
                }
            }
        )
    }
}

@Composable
private fun TimelineClipCard(
    clip: VideoClip,
    index: Int,
    thumbnail: Bitmap?,
    selected: Boolean,
    onClick: () -> Unit
) {
    val widthDp = ((clip.effectiveDurationMs / 1000f) * 14f).coerceIn(82f, 150f).dp
    Box(
        modifier = Modifier
            .size(width = widthDp, height = 56.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceVariantDark)
            .border(
                width = if (selected) 2.2.dp else 1.dp,
                color = if (selected) CyanPrimary else CardStrokeSubtle,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
    ) {
        if (thumbnail != null) {
            Image(
                bitmap = thumbnail.asImageBitmap(),
                contentDescription = clip.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.25f),
                            Color.Black.copy(alpha = 0.65f)
                        )
                    )
                )
        )
        Text(
            text = "${index + 1}",
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) CyanPrimary else Color.White,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(5.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(ObsidianBg.copy(alpha = 0.72f))
                .padding(horizontal = 4.dp, vertical = 1.dp)
        )
        if (kotlin.math.abs(clip.speed - 1f) > 0.05f) {
            LtrText(
                text = "${clip.speed}x",
                color = AmberSecondary,
                fontSizeSp = 9f,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(ObsidianBg.copy(alpha = 0.75f))
                    .padding(horizontal = 3.dp, vertical = 1.dp)
            )
        }
        LtrText(
            text = formatDuration(clip.effectiveDurationMs, true),
            color = Color.White,
            fontSizeSp = 9.5f,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(5.dp)
        )
    }
}

@Composable
private fun EditorTabItem(
    tab: EditorTab,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = tab.titleFa,
            tint = if (selected) CyanPrimary else OnSurfaceMuted,
            modifier = Modifier.size(21.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = tab.titleFa,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) CyanPrimary else OnSurfaceMuted,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}
