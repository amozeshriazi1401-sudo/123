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
import com.example.data.CompressConfig
import com.example.data.CompressSourceInfo
import com.example.data.CompressUiState
import com.example.data.ExportConfig
import com.example.data.ExportHistoryItem
import com.example.data.ExportUiState
import com.example.data.VideoProject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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
 * Application-scoped state bridge between MediaProcessingService and Compose UI/ViewModel.
 * Ensures video merging and compression keep running seamlessly when the user leaves the app
 * or turns off the screen, while keeping live UI progress and notifications perfectly in sync.
 */
object BackgroundProcessingManager {

    private val _exportState = MutableStateFlow<ExportUiState>(ExportUiState.Idle)
    val exportState: StateFlow<ExportUiState> = _exportState.asStateFlow()

    private val _compressState = MutableStateFlow<CompressUiState>(CompressUiState.Idle)
    val compressState: StateFlow<CompressUiState> = _compressState.asStateFlow()

    private val _activeTask = MutableStateFlow<ActiveBackgroundTask?>(null)
    val activeTask: StateFlow<ActiveBackgroundTask?> = _activeTask.asStateFlow()

    @Volatile
    private var pendingRequest: PendingJobRequest? = null

    fun consumePendingRequest(): PendingJobRequest? {
        val req = pendingRequest
        pendingRequest = null
        return req
    }

    fun isBusy(): Boolean = _activeTask.value != null

    fun hasNotificationPermission(context: Context): Boolean {
        val managerEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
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
        pendingRequest = PendingJobRequest.ExportJob(effectiveProject, overrideConfig)
        _exportState.value = ExportUiState.Running(1, "آماده‌سازی ادغام در پس‌زمینه…")
        _activeTask.value = ActiveBackgroundTask(
            kind = BackgroundTaskKind.EXPORT,
            title = effectiveProject.title.ifBlank { "ادغام ویدیو" },
            progressPercent = 1,
            stageTextFa = "آماده‌سازی ادغام در پس‌زمینه…"
        )
        return try {
            val intent = Intent(appContext, MediaProcessingService::class.java).apply {
                action = MediaProcessingService.ACTION_START_EXPORT
            }
            ContextCompat.startForegroundService(appContext, intent)
            true
        } catch (e: Exception) {
            pendingRequest = null
            _activeTask.value = null
            _exportState.value = ExportUiState.Failed(
                "امکان شروع سرویس پس‌زمینه وجود ندارد: ${e.localizedMessage ?: "خطای ناشناخته"}"
            )
            false
        }
    }

    fun startCompressJob(
        context: Context,
        source: CompressSourceInfo,
        config: CompressConfig
    ): Boolean {
        if (isBusy()) return false
        val appContext = context.applicationContext
        val estimatedBytes = config.estimateOutputSizeBytes(source)
        pendingRequest = PendingJobRequest.CompressJob(source, config, estimatedBytes)
        _compressState.value = CompressUiState.Running(1, "شروع فشرده‌سازی در پس‌زمینه…", 0)
        _activeTask.value = ActiveBackgroundTask(
            kind = BackgroundTaskKind.COMPRESS,
            title = source.displayName.ifBlank { "کاهش حجم ویدیو" },
            progressPercent = 1,
            stageTextFa = "شروع فشرده‌سازی در پس‌زمینه…"
        )
        return try {
            val intent = Intent(appContext, MediaProcessingService::class.java).apply {
                action = MediaProcessingService.ACTION_START_COMPRESS
            }
            ContextCompat.startForegroundService(appContext, intent)
            true
        } catch (e: Exception) {
            pendingRequest = null
            _activeTask.value = null
            _compressState.value = CompressUiState.Failed(
                "امکان شروع سرویس پس‌زمینه وجود ندارد: ${e.localizedMessage ?: "خطای ناشناخته"}"
            )
            false
        }
    }

    fun cancelActiveTask(context: Context) {
        val active = _activeTask.value
        val appContext = context.applicationContext
        if (active != null) {
            val intent = Intent(appContext, MediaProcessingService::class.java).apply {
                action = MediaProcessingService.ACTION_CANCEL
            }
            runCatching { appContext.startService(intent) }
        }
        clearActiveTaskAndResetRunning()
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
