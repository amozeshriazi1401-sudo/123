package com.example.media

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.util.UnstableApi
import com.example.KadroApp
import com.example.data.CompressConfig
import com.example.data.CompressSourceInfo
import com.example.data.CompressUiState
import com.example.data.ExportConfig
import com.example.data.ExportHistoryItem
import com.example.data.ExportUiState
import com.example.data.VideoProject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class BackgroundTaskKind(val extraValue: String) {
    EXPORT("export"),
    COMPRESS("compressor")
}

data class ActiveBackgroundTask(
    val kind: BackgroundTaskKind,
    val title: String,
    val progressPercent: Int,
    val stageTextFa: String,
    val elapsedSec: Int = 0
)

sealed interface PendingJobRequest {
    data class ExportJob(
        val project: VideoProject,
        val overrideConfig: ExportConfig?
    ) : PendingJobRequest

    data class CompressJob(
        val source: CompressSourceInfo,
        val config: CompressConfig,
        val estimatedSizeBytes: Long
    ) : PendingJobRequest
}

/**
 * Application-scoped coordinator for video merging and compression.
 * Runs inside MediaProcessingService (Foreground Service) when permitted by the OS,
 * and seamlessly falls back to an app-scoped runner if any device/ROM blocks foreground
 * service promotion — preventing crashes on every Android version (API 24-37+).
 */
@UnstableApi
object BackgroundProcessingManager {

    private val managerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile
    private var sharedEngine: VideoExportEngine? = null

    private val _exportState = MutableStateFlow<ExportUiState>(ExportUiState.Idle)
    val exportState: StateFlow<ExportUiState> = _exportState.asStateFlow()

    private val _compressState = MutableStateFlow<CompressUiState>(CompressUiState.Idle)
    val compressState: StateFlow<CompressUiState> = _compressState.asStateFlow()

    private val _activeTask = MutableStateFlow<ActiveBackgroundTask?>(null)
    val activeTask: StateFlow<ActiveBackgroundTask?> = _activeTask.asStateFlow()

    @Volatile
    private var pendingRequest: PendingJobRequest? = null

    @Volatile
    private var runningJobToken: Long = 0L

    private var lastNotifyTimeMs = 0L
    private var lastNotifyPercent = -1
    private var lastNotifyStage = ""

    private fun getOrCreateEngine(context: Context): VideoExportEngine {
        return sharedEngine ?: synchronized(this) {
            sharedEngine ?: VideoExportEngine(context.applicationContext).also { sharedEngine = it }
        }
    }

    fun consumePendingRequest(): PendingJobRequest? {
        val req = pendingRequest
        pendingRequest = null
        return req
    }

    fun isBusy(): Boolean = _activeTask.value != null

    fun hasNotificationPermission(context: Context): Boolean {
        val managerEnabled = runCatching {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }.getOrDefault(false)
        if (!managerEnabled) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun openNotificationSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        runCatching { context.startActivity(intent) }
    }

    fun openAppBackgroundSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun startExportJob(
        context: Context,
        project: VideoProject,
        overrideConfig: ExportConfig?
    ): Boolean {
        if (isBusy()) return false
        val appContext = context.applicationContext
        val effectiveProject = if (overrideConfig != null) project.copy(exportConfig = overrideConfig) else project
        val request = PendingJobRequest.ExportJob(effectiveProject, overrideConfig)
        pendingRequest = request
        _exportState.value = ExportUiState.Running(1, "آماده‌سازی ادغام…")
        _activeTask.value = ActiveBackgroundTask(
            kind = BackgroundTaskKind.EXPORT,
            title = effectiveProject.title.ifBlank { "ادغام ویدیو" },
            progressPercent = 1,
            stageTextFa = "آماده‌سازی ادغام…"
        )
        launchServiceOrFallback(appContext, MediaProcessingService.ACTION_START_EXPORT, request)
        return true
    }

    fun startCompressJob(
        context: Context,
        source: CompressSourceInfo,
        config: CompressConfig
    ): Boolean {
        if (isBusy()) return false
        val appContext = context.applicationContext
        val estimatedBytes = config.estimateOutputSizeBytes(source)
        val request = PendingJobRequest.CompressJob(source, config, estimatedBytes)
        pendingRequest = request
        _compressState.value = CompressUiState.Running(1, "شروع فشرده‌سازی ویدیو…", 0)
        _activeTask.value = ActiveBackgroundTask(
            kind = BackgroundTaskKind.COMPRESS,
            title = source.displayName.ifBlank { "کاهش حجم ویدیو" },
            progressPercent = 1,
            stageTextFa = "شروع فشرده‌سازی ویدیو…"
        )
        launchServiceOrFallback(appContext, MediaProcessingService.ACTION_START_COMPRESS, request)
        return true
    }

    private fun launchServiceOrFallback(
        appContext: Context,
        action: String,
        fallbackRequest: PendingJobRequest
    ) {
        val startedService = try {
            val intent = Intent(appContext, MediaProcessingService::class.java).apply {
                this.action = action
            }
            ContextCompat.startForegroundService(appContext, intent)
            true
        } catch (_: Throwable) {
            false
        }

        if (!startedService) {
            val req = consumePendingRequest() ?: fallbackRequest
            runJob(appContext, req, notifyProgressDirectly = true, onFinished = {
                ProcessingNotifications.cancelProgress(appContext)
            })
        }
    }

    internal fun runJob(
        appContext: Context,
        request: PendingJobRequest,
        notifyProgressDirectly: Boolean,
        onFinished: () -> Unit
    ) {
        val token = ++runningJobToken
        resetThrottle()
        val engine = getOrCreateEngine(appContext)
        val repository = (appContext as KadroApp).repository

        when (request) {
            is PendingJobRequest.ExportJob -> {
                val project = request.project
                val title = project.title.ifBlank { "ادغام ویدیو" }
                engine.startExport(
                    project = project,
                    overrideConfig = request.overrideConfig,
                    onProgress = { pct, stage ->
                        if (token != runningJobToken) return@startExport
                        updateExportProgress(title, pct, stage)
                        if (notifyProgressDirectly) {
                            maybeNotifyProgress(appContext, "در حال ادغام: $title", stage, pct, BackgroundTaskKind.EXPORT)
                        }
                    },
                    onSuccess = { item, file, fastMerged ->
                        if (token != runningJobToken) return@startExport
                        managerScope.launch {
                            if (notifyProgressDirectly) {
                                maybeNotifyProgress(
                                    appContext,
                                    "در حال ذخیره: $title",
                                    "ذخیره در گالری…",
                                    99,
                                    BackgroundTaskKind.EXPORT,
                                    force = true
                                )
                            }
                            val savedUri = VideoExportEngine.saveVideoToGallery(appContext, file, item.projectTitle)
                            val finalized = item.copy(galleryUri = savedUri?.toString())
                            repository.recordExport(finalized)
                            if (token != runningJobToken) return@launch
                            updateExportSuccess(finalized, savedUri != null, fastMerged)
                            onFinished()
                            val sizeText = ProcessingNotifications.formatBytesCompact(finalized.fileSizeBytes)
                            val summary = if (savedUri != null) {
                                "${finalized.projectTitle} • $sizeText • ذخیره در گالری شد"
                            } else {
                                "${finalized.projectTitle} • $sizeText • آماده پخش و اشتراک‌گذاری"
                            }
                            ProcessingNotifications.postResultNotification(
                                context = appContext,
                                title = if (fastMerged) "ادغام سریع انجام شد" else "ادغام ویدیو تمام شد",
                                body = summary,
                                kind = BackgroundTaskKind.EXPORT,
                                isError = false
                            )
                        }
                    },
                    onError = { message ->
                        if (token != runningJobToken) return@startExport
                        updateExportError(message)
                        onFinished()
                        ProcessingNotifications.postResultNotification(
                            context = appContext,
                            title = "خطا در ادغام ویدیو",
                            body = message,
                            kind = BackgroundTaskKind.EXPORT,
                            isError = true
                        )
                    }
                )
            }

            is PendingJobRequest.CompressJob -> {
                val source = request.source
                val title = source.displayName.ifBlank { "کاهش حجم ویدیو" }
                engine.startCompression(
                    source = source,
                    config = request.config,
                    onProgress = { pct, stage, elapsed ->
                        if (token != runningJobToken) return@startCompression
                        updateCompressProgress(title, pct, stage, elapsed)
                        if (notifyProgressDirectly) {
                            maybeNotifyProgress(appContext, "در حال کاهش حجم: $title", stage, pct, BackgroundTaskKind.COMPRESS)
                        }
                    },
                    onSuccess = { item, file ->
                        if (token != runningJobToken) return@startCompression
                        managerScope.launch {
                            if (notifyProgressDirectly) {
                                maybeNotifyProgress(
                                    appContext,
                                    "در حال ذخیره: $title",
                                    "ذخیره در گالری…",
                                    99,
                                    BackgroundTaskKind.COMPRESS,
                                    force = true
                                )
                            }
                            val savedUri = VideoExportEngine.saveVideoToGallery(appContext, file, item.projectTitle)
                            val finalized = item.copy(galleryUri = savedUri?.toString())
                            repository.recordExport(finalized)
                            if (token != runningJobToken) return@launch
                            updateCompressSuccess(finalized, source.fileSizeBytes, request.estimatedSizeBytes, savedUri != null)
                            onFinished()
                            val before = ProcessingNotifications.formatBytesCompact(source.fileSizeBytes)
                            val after = ProcessingNotifications.formatBytesCompact(finalized.fileSizeBytes)
                            val savedNote = if (savedUri != null) " • در گالری ذخیره شد" else ""
                            ProcessingNotifications.postResultNotification(
                                context = appContext,
                                title = "کاهش حجم ویدیو تمام شد",
                                body = "$title: از $before به $after$savedNote",
                                kind = BackgroundTaskKind.COMPRESS,
                                isError = false
                            )
                        }
                    },
                    onError = { message ->
                        if (token != runningJobToken) return@startCompression
                        updateCompressError(message)
                        onFinished()
                        ProcessingNotifications.postResultNotification(
                            context = appContext,
                            title = "خطا در کاهش حجم ویدیو",
                            body = message,
                            kind = BackgroundTaskKind.COMPRESS,
                            isError = true
                        )
                    }
                )
            }
        }
    }

    fun cancelActiveTask(context: Context) {
        val appContext = context.applicationContext
        runningJobToken++
        pendingRequest = null
        sharedEngine?.cancel()
        clearActiveTaskAndResetRunning()
        ProcessingNotifications.cancelProgress(appContext)
        runCatching {
            val intent = Intent(appContext, MediaProcessingService::class.java).apply {
                action = MediaProcessingService.ACTION_CANCEL
            }
            appContext.startService(intent)
        }
    }

    internal fun cancelDueToTimeout() {
        val active = _activeTask.value ?: return
        runningJobToken++
        sharedEngine?.cancel()
        val msg = "زمان مجاز پردازش در پس‌زمینه به پایان رسید. لطفاً دوباره تلاش کنید."
        if (active.kind == BackgroundTaskKind.EXPORT) {
            updateExportError(msg)
        } else {
            updateCompressError(msg)
        }
    }

    private fun maybeNotifyProgress(
        context: Context,
        title: String,
        stage: String,
        percent: Int,
        kind: BackgroundTaskKind,
        force: Boolean = false
    ) {
        val now = System.currentTimeMillis()
        val safePct = percent.coerceIn(0, 99)
        if (!force && safePct == lastNotifyPercent && stage == lastNotifyStage) return
        if (!force && now - lastNotifyTimeMs < 450L && safePct - lastNotifyPercent < 3) return
        lastNotifyTimeMs = now
        lastNotifyPercent = safePct
        lastNotifyStage = stage
        ProcessingNotifications.notifyProgress(context, title, stage, safePct, kind)
    }

    private fun resetThrottle() {
        lastNotifyTimeMs = 0L
        lastNotifyPercent = -1
        lastNotifyStage = ""
    }

    internal fun clearActiveTaskAndResetRunning() {
        val kind = _activeTask.value?.kind
        _activeTask.value = null
        if (kind == BackgroundTaskKind.EXPORT && _exportState.value is ExportUiState.Running) {
            _exportState.value = ExportUiState.Idle
        }
        if (kind == BackgroundTaskKind.COMPRESS && _compressState.value is CompressUiState.Running) {
            _compressState.value = CompressUiState.Idle
        }
    }

    internal fun updateExportProgress(title: String, percent: Int, stage: String) {
        val safePct = percent.coerceIn(0, 99)
        _exportState.value = ExportUiState.Running(safePct, stage)
        _activeTask.value = ActiveBackgroundTask(
            kind = BackgroundTaskKind.EXPORT,
            title = title,
            progressPercent = safePct,
            stageTextFa = stage
        )
    }

    internal fun updateExportSuccess(item: ExportHistoryItem, savedToGallery: Boolean, fastMerged: Boolean) {
        _activeTask.value = null
        _exportState.value = ExportUiState.Success(item, savedToGallery, fastMerged)
    }

    internal fun updateExportError(message: String) {
        _activeTask.value = null
        _exportState.value = ExportUiState.Failed(message)
    }

    internal fun updateCompressProgress(title: String, percent: Int, stage: String, elapsedSec: Int) {
        val safePct = percent.coerceIn(0, 99)
        _compressState.value = CompressUiState.Running(safePct, stage, elapsedSec)
        _activeTask.value = ActiveBackgroundTask(
            kind = BackgroundTaskKind.COMPRESS,
            title = title,
            progressPercent = safePct,
            stageTextFa = stage,
            elapsedSec = elapsedSec
        )
    }

    internal fun updateCompressSuccess(
        item: ExportHistoryItem,
        originalSizeBytes: Long,
        estimatedSizeBytes: Long,
        savedToGallery: Boolean
    ) {
        _activeTask.value = null
        _compressState.value = CompressUiState.Success(
            item = item,
            originalSizeBytes = originalSizeBytes,
            estimatedSizeBytes = estimatedSizeBytes,
            savedToGallery = savedToGallery
        )
    }

    internal fun updateCompressError(message: String) {
        _activeTask.value = null
        _compressState.value = CompressUiState.Failed(message)
    }

    fun resetExportStateIfNotRunning() {
        if (_exportState.value !is ExportUiState.Running) {
            _exportState.value = ExportUiState.Idle
        }
    }

    fun resetCompressStateIfNotRunning() {
        if (_compressState.value !is CompressUiState.Running) {
            _compressState.value = CompressUiState.Idle
        }
    }

    fun updateSavedExportItem(updated: ExportHistoryItem) {
        val currentExp = _exportState.value
        if (currentExp is ExportUiState.Success && currentExp.item.id == updated.id) {
            _exportState.value = currentExp.copy(item = updated, savedToGallery = true)
        }
        val currentComp = _compressState.value
        if (currentComp is CompressUiState.Success && currentComp.item.id == updated.id) {
            _compressState.value = currentComp.copy(item = updated, savedToGallery = true)
        }
    }
}
