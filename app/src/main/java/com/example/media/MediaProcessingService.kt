package com.example.media

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import androidx.media3.common.util.UnstableApi

@UnstableApi
class MediaProcessingService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        ProcessingNotifications.ensureChannels(this)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return try {
            when (intent?.action) {
                ACTION_CANCEL -> {
                    BackgroundProcessingManager.cancelActiveTask(applicationContext)
                    finishAndStop()
                }

                ACTION_START_EXPORT, ACTION_START_COMPRESS -> {
                    val isCompress = intent.action == ACTION_START_COMPRESS
                    val kind = if (isCompress) BackgroundTaskKind.COMPRESS else BackgroundTaskKind.EXPORT
                    val request = BackgroundProcessingManager.consumePendingRequest()

                    if (request == null) {
                        // Satisfy foreground contract briefly only if possible, then exit cleanly
                        tryPromoteToForeground(
                            title = if (isCompress) "کاهش حجم ویدیو" else "ادغام ویدیو",
                            stage = "آماده‌سازی…",
                            percent = 0,
                            kind = kind
                        )
                        finishAndStop()
                        return START_NOT_STICKY
                    }

                    val initialTitle = when (request) {
                        is PendingJobRequest.ExportJob ->
                            "در حال ادغام: ${request.project.title.ifBlank { "ادغام ویدیو" }}"
                        is PendingJobRequest.CompressJob ->
                            "در حال کاهش حجم: ${request.source.displayName.ifBlank { "کاهش حجم ویدیو" }}"
                    }
                    val initialStage = if (isCompress) "شروع فشرده‌سازی…" else "آماده‌سازی ادغام…"

                    val promoted = tryPromoteToForeground(initialTitle, initialStage, 1, kind)
                    if (promoted) {
                        acquireWakeLock()
                        BackgroundProcessingManager.runJob(
                            appContext = applicationContext,
                            request = request,
                            notifyProgressDirectly = true,
                            onFinished = { finishAndStop() }
                        )
                    } else {
                        // Never crash on ForegroundServiceStartNotAllowedException / OEM SecurityException:
                        // stop this service cleanly and still finish the job via app-scoped runner!
                        finishAndStop()
                        BackgroundProcessingManager.runJob(
                            appContext = applicationContext,
                            request = request,
                            notifyProgressDirectly = true,
                            onFinished = { ProcessingNotifications.cancelProgress(applicationContext) }
                        )
                    }
                }

                else -> stopSelf(startId)
            }
            START_NOT_STICKY
        } catch (_: Throwable) {
            finishAndStop()
            START_NOT_STICKY
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        val kind = BackgroundProcessingManager.activeTask.value?.kind ?: BackgroundTaskKind.EXPORT
        BackgroundProcessingManager.cancelDueToTimeout()
        finishAndStop()
        ProcessingNotifications.postResultNotification(
            context = applicationContext,
            title = "پردازش ویدیو متوقف شد",
            body = "زمان مجاز پردازش در پس‌زمینه به پایان رسید. لطفاً دوباره تلاش کنید.",
            kind = kind,
            isError = true
        )
    }

    override fun onDestroy() {
        releaseWakeLock()
        super.onDestroy()
    }

    private fun finishAndStop() {
        releaseWakeLock()
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        runCatching { stopSelf() }
    }

    private fun tryPromoteToForeground(
        title: String,
        stage: String,
        percent: Int,
        kind: BackgroundTaskKind
    ): Boolean {
        val notification = runCatching {
            ProcessingNotifications.buildProgressNotification(
                context = this,
                title = title,
                stage = stage,
                percent = percent,
                kind = kind,
                includeCancelAction = true
            )
        }.getOrNull() ?: return false

        val preferredType = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM ->
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            else -> 0
        }

        // 1. Preferred type (mediaProcessing on Android 15+, dataSync on Android 10-14)
        try {
            ServiceCompat.startForeground(
                this,
                ProcessingNotifications.PROGRESS_NOTIFICATION_ID,
                notification,
                preferredType
            )
            return true
        } catch (_: Throwable) {
            // Fall through to safer compatibility types
        }

        // 2. Fallback to dataSync on Android 15+ if ROM rejects mediaProcessing
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            try {
                ServiceCompat.startForeground(
                    this,
                    ProcessingNotifications.PROGRESS_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
                return true
            } catch (_: Throwable) {
                // Fall through
            }
        }

        // 3. Final fallback: plain startForeground (works on older APIs / permissive ROMs)
        return try {
            startForeground(ProcessingNotifications.PROGRESS_NOTIFICATION_ID, notification)
            true
        } catch (_: Throwable) {
            false
        }
    }

    private fun acquireWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) return
            val pm = getSystemService(PowerManager::class.java) ?: return
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Kadro:MediaProcessing").apply {
                setReferenceCounted(false)
                acquire(2 * 60 * 60 * 1000L)
            }
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            wakeLock?.let { if (it.isHeld) it.release() }
        }
        wakeLock = null
    }

    companion object {
        const val ACTION_START_EXPORT = "com.example.kadro.action.START_EXPORT"
        const val ACTION_START_COMPRESS = "com.example.kadro.action.START_COMPRESS"
        const val ACTION_CANCEL = "com.example.kadro.action.CANCEL"
        const val EXTRA_OPEN_SCREEN = "extra_open_screen"
    }
}
