package com.example

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.data.AppScreen
import com.example.data.EditorTab
import com.example.data.ExportConfig
import com.example.data.ExportHistoryItem
import com.example.media.BackgroundProcessingManager
import com.example.media.MediaProcessingService
import com.example.media.VideoExportEngine
import com.example.ui.StudioViewModel
import com.example.ui.screens.CompressorScreen
import com.example.ui.screens.EditorScreen
import com.example.ui.screens.ExportScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.theme.AmberSecondary
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.KadroTheme
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OnSurfaceText
import com.example.ui.theme.SurfaceDark
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File

@OptIn(UnstableApi::class)
class MainActivity : ComponentActivity() {

    private val pendingOpenScreen = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleNotificationIntent(intent)
        enableEdgeToEdge()
        setContent {
            KadroTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    val targetFromNotif by pendingOpenScreen.collectAsStateWithLifecycle()
                    KadroRootApp(
                        notificationTargetExtra = targetFromNotif,
                        onNotificationTargetConsumed = { pendingOpenScreen.value = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        val target = intent?.getStringExtra(MediaProcessingService.EXTRA_OPEN_SCREEN)
        if (!target.isNullOrBlank()) {
            pendingOpenScreen.value = target
            intent.removeExtra(MediaProcessingService.EXTRA_OPEN_SCREEN)
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun KadroRootApp(
    notificationTargetExtra: String? = null,
    onNotificationTargetConsumed: () -> Unit = {},
    viewModel: StudioViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val prefs = remember(context) { context.getSharedPreferences("kadro_prefs", Context.MODE_PRIVATE) }

    val screen by viewModel.screen.collectAsStateWithLifecycle()
    val activeProject by viewModel.activeProject.collectAsStateWithLifecycle()
    val selectedClipId by viewModel.selectedClipId.collectAsStateWithLifecycle()
    val activeTab by viewModel.activeEditorTab.collectAsStateWithLifecycle()
    val exportState by viewModel.exportState.collectAsStateWithLifecycle()
    val savedProjects by viewModel.savedProjects.collectAsStateWithLifecycle()
    val exportHistory by viewModel.exportHistory.collectAsStateWithLifecycle()
    val thumbnails by viewModel.thumbnails.collectAsStateWithLifecycle()
    val isImporting by viewModel.isImporting.collectAsStateWithLifecycle()
    val previewItem by viewModel.previewExportItem.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
    val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
    val compressSource by viewModel.compressSource.collectAsStateWithLifecycle()
    val compressConfig by viewModel.compressConfig.collectAsStateWithLifecycle()
    val compressState by viewModel.compressState.collectAsStateWithLifecycle()
    val activeBackgroundTask by viewModel.activeBackgroundTask.collectAsStateWithLifecycle()
    val openExportsTabSignal by viewModel.openExportsTabSignal.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var pendingInitialTab by remember { mutableStateOf(EditorTab.CLIP) }
    var hasNotificationPermission by remember {
        mutableStateOf(BackgroundProcessingManager.hasNotificationPermission(context))
    }
    var pendingActionAfterNotifPrompt by remember { mutableStateOf<(() -> Unit)?>(null) }
    var readyToRunPendingAction by remember { mutableStateOf(false) }

    LaunchedEffect(notificationTargetExtra) {
        if (!notificationTargetExtra.isNullOrBlank()) {
            viewModel.openScreenFromNotification(notificationTargetExtra)
            onNotificationTargetConsumed()
        }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotificationPermission = BackgroundProcessingManager.hasNotificationPermission(context)
                if (readyToRunPendingAction) {
                    readyToRunPendingAction = false
                    val after = pendingActionAfterNotifPrompt
                    pendingActionAfterNotifPrompt = null
                    after?.invoke()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(readyToRunPendingAction) {
        if (readyToRunPendingAction && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            readyToRunPendingAction = false
            val after = pendingActionAfterNotifPrompt
            pendingActionAfterNotifPrompt = null
            after?.invoke()
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        prefs.edit().putBoolean("notif_asked_once", true).apply()
        hasNotificationPermission = granted && BackgroundProcessingManager.hasNotificationPermission(context)
        if (pendingActionAfterNotifPrompt != null) {
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                val after = pendingActionAfterNotifPrompt
                pendingActionAfterNotifPrompt = null
                after?.invoke()
            } else {
                readyToRunPendingAction = true
            }
        }
    }

    val requestNotificationPermission: (Boolean) -> Unit = { openSettingsIfAskedBefore ->
        val alreadyGranted = BackgroundProcessingManager.hasNotificationPermission(context)
        hasNotificationPermission = alreadyGranted
        if (!alreadyGranted) {
            val askedBefore = prefs.getBoolean("notif_asked_once", false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (openSettingsIfAskedBefore && askedBefore) {
                    BackgroundProcessingManager.openNotificationSettings(context)
                } else {
                    runCatching {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            } else {
                BackgroundProcessingManager.openNotificationSettings(context)
            }
        }
    }

    val runWithNotificationPrompt: (() -> Unit) -> Unit = { action ->
        val granted = BackgroundProcessingManager.hasNotificationPermission(context)
        hasNotificationPermission = granted
        val askedBefore = prefs.getBoolean("notif_asked_once", false)
        if (!granted && !askedBefore && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pendingActionAfterNotifPrompt = action
            readyToRunPendingAction = false
            val launched = runCatching {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }.isSuccess
            if (!launched) {
                pendingActionAfterNotifPrompt = null
                action()
            }
        } else {
            action()
        }
    }

    // Zero-permission Android Photo Picker for starting a new multi-video project
    val newProjectPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.startNewProjectFromUris(uris, pendingInitialTab)
        }
    }

    // Zero-permission Android Photo Picker for appending clips inside Editor
    val appendClipPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 15)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.appendClipsFromUris(uris)
        }
    }

    // Zero-permission document picker for background audio tracks
    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.setBackgroundAudio(uri)
        }
    }

    // Zero-permission single video picker for dedicated Compressor menu
    val compressVideoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.loadVideoForCompression(uri)
        }
    }

    LaunchedEffect(toastMessage) {
        val msg = toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearToast()
    }

    Scaffold(
        containerColor = ObsidianBg,
        snackbarHost = {
            SnackbarHost(snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = SurfaceDark,
                    contentColor = CyanPrimary,
                    shape = RoundedCornerShape(14.dp)
                )
            }
        }
    ) { _ ->
        Crossfade(targetState = screen, label = "screen_crossfade") { target ->
            when (target) {
                AppScreen.Home -> {
                    HomeScreen(
                        projects = savedProjects,
                        exports = exportHistory,
                        isImporting = isImporting,
                        activeTask = activeBackgroundTask,
                        hasNotificationPermission = hasNotificationPermission,
                        openExportsTabSignal = openExportsTabSignal,
                        onOpenActiveTask = { viewModel.openActiveBackgroundTaskScreen() },
                        onCancelActiveTask = { BackgroundProcessingManager.cancelActiveTask(context) },
                        onRequestNotificationPermission = { requestNotificationPermission(true) },
                        onOpenBatterySettings = { BackgroundProcessingManager.openAppBackgroundSettings(context) },
                        onStartNewProject = { initialTab ->
                            pendingInitialTab = initialTab
                            newProjectPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                            )
                        },
                        onOpenCompressor = {
                            viewModel.openCompressorMenu(fromScreen = AppScreen.Home)
                        },
                        onOpenProject = { viewModel.openSavedProject(it) },
                        onDeleteProject = { viewModel.deleteSavedProject(it) },
                        onPreviewExport = { viewModel.openExportPreview(it) },
                        onDeleteExport = { viewModel.deleteExportItem(it) }
                    )
                }

                AppScreen.Editor -> {
                    val proj = activeProject
                    if (proj != null && proj.clips.isNotEmpty()) {
                        EditorScreen(
                            project = proj,
                            selectedClipId = selectedClipId,
                            activeTab = activeTab,
                            thumbnails = thumbnails,
                            canUndo = canUndo,
                            viewModel = viewModel,
                            onAddClips = {
                                appendClipPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            },
                            onPickAudio = { audioPicker.launch(arrayOf("audio/*")) },
                            onExportClick = { viewModel.navigateToExport() },
                            onBack = { viewModel.navigateBack() }
                        )
                    } else {
                        viewModel.navigateBack()
                    }
                }

                AppScreen.Export -> {
                    val proj = activeProject
                    if (proj != null) {
                        ExportScreen(
                            project = proj,
                            exportState = exportState,
                            hasNotificationPermission = hasNotificationPermission,
                            onRequestNotificationPermission = { requestNotificationPermission(true) },
                            onOpenBatterySettings = { BackgroundProcessingManager.openAppBackgroundSettings(context) },
                            onContinueInBackground = { viewModel.continueInBackground() },
                            onUpdateConfig = { viewModel.updateExportConfig(it) },
                            onStartExport = { cfg: ExportConfig? ->
                                runWithNotificationPrompt { viewModel.startExport(cfg) }
                            },
                            onCancelExport = { viewModel.cancelExport() },
                            onPlayOutput = { viewModel.openExportPreview(it) },
                            onSaveToGallery = { viewModel.saveExportItemToGallery(it) },
                            onOpenCompressor = { filePath ->
                                val uri = filePath?.let { Uri.fromFile(File(it)) }
                                viewModel.openCompressorMenu(fromScreen = AppScreen.Export, initialFileUri = uri)
                            },
                            onBack = { viewModel.navigateBack() }
                        )
                    } else {
                        viewModel.navigateBack()
                    }
                }

                AppScreen.Compressor -> {
                    CompressorScreen(
                        source = compressSource,
                        thumbnail = compressSource?.let { thumbnails[it.uriString] },
                        config = compressConfig,
                        compressState = compressState,
                        isImporting = isImporting,
                        hasNotificationPermission = hasNotificationPermission,
                        onRequestNotificationPermission = { requestNotificationPermission(true) },
                        onOpenBatterySettings = { BackgroundProcessingManager.openAppBackgroundSettings(context) },
                        onContinueInBackground = { viewModel.continueInBackground() },
                        onPickVideo = {
                            compressVideoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                            )
                        },
                        onUpdateConfig = { viewModel.updateCompressConfig(it) },
                        onStartCompress = {
                            runWithNotificationPrompt { viewModel.startCompression() }
                        },
                        onCancelCompress = { viewModel.cancelCompression() },
                        onPlayOutput = { viewModel.openExportPreview(it) },
                        onSaveToGallery = { viewModel.saveExportItemToGallery(it) },
                        onBack = { viewModel.navigateBack() }
                    )
                }
            }
        }
    }

    previewItem?.let { item ->
        ExportVideoPreviewDialog(
            item = item,
            onDismiss = { viewModel.closeExportPreview() }
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun ExportVideoPreviewDialog(
    item: ExportHistoryItem,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val player = remember(item.filePath) {
        ExoPlayer.Builder(context).build().apply {
            val file = File(item.filePath)
            val uri = if (file.exists()) Uri.fromFile(file) else item.galleryUri?.let { Uri.parse(it) }
            if (uri != null) {
                setMediaItem(MediaItem.fromUri(uri))
                prepare()
                playWhenReady = true
            }
        }
    }

    DisposableEffect(player) {
        onDispose { player.release() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = SurfaceDark,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.projectTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = OnSurfaceText,
                        modifier = Modifier.weight(1f).padding(start = 6.dp)
                    )
                    IconButton(onClick = {
                        VideoExportEngine.shareVideo(context, item.filePath, item.projectTitle)
                    }) {
                        Icon(Icons.Rounded.Share, contentDescription = "اشتراک‌گذاری", tint = AmberSecondary)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "بستن", tint = OnSurfaceText)
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(9f / 14f)
                        .clip(RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp))
                        .background(Color.Black)
                ) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                this.player = player
                                useController = true
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}
