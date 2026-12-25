package com.example.media

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.media3.common.util.UnstableApi
import com.example.KadroApp
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.Locale

@UnstableApi
class MediaProcessingService : Service() {

    private lateinit var exportEngine: VideoExportEngine
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var wakeLock: PowerManager.WakeLock? = null

    private var lastNotifyTimeMs = 0L
    private var lastNotifyPercent = -1
    private var lastNotifyStage = ""
    private var currentTitle = "کادرو"
    private var currentKind = BackgroundTaskKind.EXPORT

    override fun onCreate() {
        super.onCreate()
        exportEngine = VideoExportEngine(applicationContext)
        ensureNotificationChannels(this)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL -> {
                handleCancel()
                return START_NOT_STICKY
            }

            ACTION_START_EXPORT -> {
                val request = BackgroundProcessingManager.consumePendingRequest() as? PendingJobRequest.ExportJob
                if (request == null) {
                    // Nothing queued — satisfy foreground contract quickly and exit safely
                    promoteToForeground(
                        title = "ادغام ویدیو",
                        stage = "آماده‌سازی…",
                        percent = 0,
                        kind = BackgroundTaskKind.EXPORT
                    )
                    finishAndStop()
                    return START_NOT_STICKY
                }
                startExportInternal(request)
            }

            ACTION_START_COMPRESS -> {
                val request = BackgroundProcessingManager.consumePendingRequest() as? PendingJobRequest.CompressJob
                if (request == null) {
                    promoteToForeground(
                        title = "کاهش حجم ویدیو",
                        stage = "آماده‌سازی…",
                        percent = 0,
                        kind = BackgroundTaskKind.COMPRESS
                    )
                    finishAndStop()
                    return START_NOT_STICKY
                }
                startCompressInternal(request)
            }

            else -> {
                stopSelf(startId)
            }
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        exportEngine.cancel()
        val msg = "زمان مجاز پردازش در پس‌زمینه به پایان رسید. لطفاً دوباره تلاش کنید."
        if (currentKind == BackgroundTaskKind.EXPORT) {
            BackgroundProcessingManager.updateExportError(msg)
        } else {
            BackgroundProcessingManager.updateCompressError(msg)
        }
        finishAndStop()
        postResultNotification(
            title = "پردازش ویدیو متوقف شد",
            body = msg,
            kind = currentKind,
            isError = true
        )
    }

    override fun onDestroy() {
        releaseWakeLock()
        exportEngine.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startExportInternal(request: PendingJobRequest.ExportJob) {
        val project = request.project
        currentKind = BackgroundTaskKind.EXPORT
        currentTitle = project.title.ifBlank { "ادغام ویدیو" }
        resetThrottle()

        promoteToForeground(
            title = "در حال ادغام: $currentTitle",
            stage = "آماده‌سازی ادغام در پس‌زمینه…",
            percent = 1,
            kind = BackgroundTaskKind.EXPORT
        )
        acquireWakeLock()

        val repository = (application as KadroApp).repository
        exportEngine.startExport(
            project = project,
            overrideConfig = request.overrideConfig,
            onProgress = { pct, stage ->
                BackgroundProcessingManager.updateExportProgress(currentTitle, pct, stage)
                maybeUpdateProgressNotification(
                    title = "در حال ادغام: $currentTitle",
                    stage = stage,
                    percent = pct,
                    kind = BackgroundTaskKind.EXPORT
                )
            },
            onSuccess = { item, file, fastMerged ->
                serviceScope.launch {
                    maybeUpdateProgressNotification(
                        title = "در حال ذخیره: $currentTitle",
                        stage = "ذخیره در گالری…",
                        percent = 99,
                        kind = BackgroundTaskKind.EXPORT,
                        force = true
                    )
                    val savedUri = VideoExportEngine.saveVideoToGallery(
                        applicationContext,
                        file,
                        item.projectTitle
                    )
                    val finalized = item.copy(galleryUri = savedUri?.toString())
                    repository.recordExport(finalized)
                    BackgroundProcessingManager.updateExportSuccess(
                        item = finalized,
                        savedToGallery = savedUri != null,
                        fastMerged = fastMerged
                    )
                    finishAndStop()
                    val sizeText = formatBytesCompact(finalized.fileSizeBytes)
                    val summary = if (savedUri != null) {
                        "${finalized.projectTitle} • $sizeText • ذخیره در گالری شد"
                    } else {
                        "${finalized.projectTitle} • $sizeText • آماده پخش و اشتراک‌گذاری"
                    }
                    postResultNotification(
                        title = if (fastMerged) "ادغام سریع انجام شد" else "ادغام ویدیو تمام شد",
                        body = summary,
                        kind = BackgroundTaskKind.EXPORT,
                        isError = false
                    )
                }
            },
            onError = { message ->
                BackgroundProcessingManager.updateExportError(message)
                finishAndStop()
                postResultNotification(
                    title = "خطا در ادغام ویدیو",
                    body = message,
                    kind = BackgroundTaskKind.EXPORT,
                    isError = true
                )
            }
        )
    }

    private fun startCompressInternal(request: PendingJobRequest.CompressJob) {
        val source = request.source
        currentKind = BackgroundTaskKind.COMPRESS
        currentTitle = source.displayName.ifBlank { "کاهش حجم ویدیو" }
        resetThrottle()

        promoteToForeground(
            title = "در حال کاهش حجم: $currentTitle",
            stage = "شروع فشرده‌سازی در پس‌زمینه…",
            percent = 1,
            kind = BackgroundTaskKind.COMPRESS
        )
        acquireWakeLock()

        val repository = (application as KadroApp).repository
        exportEngine.startCompression(
            source = source,
            config = request.config,
            onProgress = { pct, stage, elapsed ->
                BackgroundProcessingManager.updateCompressProgress(currentTitle, pct, stage, elapsed)
                maybeUpdateProgressNotification(
                    title = "در حال کاهش حجم: $currentTitle",
                    stage = stage,
                    percent = pct,
                    kind = BackgroundTaskKind.COMPRESS
                )
            },
            onSuccess = { item, file ->
                serviceScope.launch {
                    maybeUpdateProgressNotification(
                        title = "در حال ذخیره: $currentTitle",
                        stage = "ذخیره در گالری…",
                        percent = 99,
                        kind = BackgroundTaskKind.COMPRESS,
                        force = true
                    )
                    val savedUri = VideoExportEngine.saveVideoToGallery(
                        applicationContext,
                        file,
                        item.projectTitle
                    )
                    val finalized = item.copy(galleryUri = savedUri?.toString())
                    repository.recordExport(finalized)
                    BackgroundProcessingManager.updateCompressSuccess(
                        item = finalized,
                        originalSizeBytes = source.fileSizeBytes,
                        estimatedSizeBytes = request.estimatedSizeBytes,
                        savedToGallery = savedUri != null
                    )
                    finishAndStop()
                    val before = formatBytesCompact(source.fileSizeBytes)
                    val after = formatBytesCompact(finalized.fileSizeBytes)
                    val savedNote = if (savedUri != null) " • در گالری ذخیره شد" else ""
                    postResultNotification(
                        title = "کاهش حجم ویدیو تمام شد",
                        body = "$currentTitle: از $before به $after$savedNote",
                        kind = BackgroundTaskKind.COMPRESS,
                        isError = false
                    )
                }
            },
            onError = { message ->
                BackgroundProcessingManager.updateCompressError(message)
                finishAndStop()
                postResultNotification(
                    title = "خطا در کاهش حجم ویدیو",
                    body = message,
                    kind = BackgroundTaskKind.COMPRESS,
                    isError = true
                )
            }
        )
    }

    private fun handleCancel() {
        exportEngine.cancel()
        BackgroundProcessingManager.clearActiveTaskAndResetRunning()
        finishAndStop()
    }

    private fun finishAndStop() {
        releaseWakeLock()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun promoteToForeground(
        title: String,
        stage: String,
        percent: Int,
        kind: BackgroundTaskKind
    ) {
        val notification = buildProgressNotification(title, stage, percent, kind)
        val fgsType = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM ->
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            else -> 0
        }
        ServiceCompat.startForeground(this, PROGRESS_NOTIFICATION_ID, notification, fgsType)
        lastNotifyTimeMs = System.currentTimeMillis()
        lastNotifyPercent = percent
        lastNotifyStage = stage
    }

    private fun maybeUpdateProgressNotification(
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
        if (!BackgroundProcessingManager.hasNotificationPermission(this)) return

        lastNotifyTimeMs = now
        lastNotifyPercent = safePct
        lastNotifyStage = stage
        val notification = buildProgressNotification(title, stage, safePct, kind)
        runCatching {
            NotificationManagerCompat.from(this).notify(PROGRESS_NOTIFICATION_ID, notification)
        }
    }

    private fun buildProgressNotification(
        title: String,
        stage: String,
        percent: Int,
        kind: BackgroundTaskKind
    ): Notification {
        val safePct = percent.coerceIn(0, 100)
        val openIntent = buildOpenAppPendingIntent(kind)
        val cancelIntent = PendingIntent.getService(
            this,
            2001,
            Intent(this, MediaProcessingService::class.java).apply { action = ACTION_CANCEL },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_PROGRESS_ID)
            .setSmallIcon(R.drawable.ic_stat_kadro)
            .setContentTitle(title)
            .setContentText("$stage  ($safePct٪)")
            .setSubText("$safePct٪")
            .setProgress(100, safePct, safePct <= 1)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.action_cancel), cancelIntent)
            .build()
    }

    private fun postResultNotification(
        title: String,
        body: String,
        kind: BackgroundTaskKind,
        isError: Boolean
    ) {
        if (!BackgroundProcessingManager.hasNotificationPermission(this)) return
        val openIntent = buildOpenAppPendingIntent(kind)
        val notification = NotificationCompat.Builder(this, CHANNEL_DONE_ID)
            .setSmallIcon(R.drawable.ic_stat_kadro)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setCategory(if (isError) NotificationCompat.CATEGORY_ERROR else NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openIntent)
            .build()
        val id = if (isError) ERROR_NOTIFICATION_ID else COMPLETE_NOTIFICATION_ID
        runCatching {
            NotificationManagerCompat.from(this).notify(id, notification)
        }
    }

    private fun buildOpenAppPendingIntent(kind: BackgroundTaskKind): PendingIntent {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_SCREEN, kind.extraValue)
        }
        val reqCode = if (kind == BackgroundTaskKind.EXPORT) 1001 else 1002
        return PendingIntent.getActivity(
            this,
            reqCode,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun acquireWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) return
            val pm = getSystemService(PowerManager::class.java) ?: return
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Kadro:MediaProcessing").apply {
                setReferenceCounted(false)
                // Safety cap of 2 hours so WakeLock can never leak permanently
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

    private fun resetThrottle() {
        lastNotifyTimeMs = 0L
        lastNotifyPercent = -1
        lastNotifyStage = ""
    }

    private fun formatBytesCompact(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return when {
            mb >= 1024.0 -> String.format(Locale.US, "%.2f GB", mb / 1024.0)
            mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
            else -> String.format(Locale.US, "%.0f KB", (bytes / 1024.0).coerceAtLeast(1.0))
        }
    }

    companion object {
        const val ACTION_START_EXPORT = "com.example.kadro.action.START_EXPORT"
        const val ACTION_START_COMPRESS = "com.example.kadro.action.START_COMPRESS"
        const val ACTION_CANCEL = "com.example.kadro.action.CANCEL"
        const val EXTRA_OPEN_SCREEN = "extra_open_screen"

        const val CHANNEL_PROGRESS_ID = "kadro_processing_progress"
        const val CHANNEL_DONE_ID = "kadro_processing_done"

        private const val PROGRESS_NOTIFICATION_ID = 4101
        private const val COMPLETE_NOTIFICATION_ID = 4102
        private const val ERROR_NOTIFICATION_ID = 4103

        fun ensureNotificationChannels(context: android.content.Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val nm = context.getSystemService(NotificationManager::class.java) ?: return

            val progressChannel = NotificationChannel(
                CHANNEL_PROGRESS_ID,
                context.getString(R.string.notif_channel_progress_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.notif_channel_progress_desc)
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
                setSound(null, null)
            }

            val doneChannel = NotificationChannel(
                CHANNEL_DONE_ID,
                context.getString(R.string.notif_channel_done_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notif_channel_done_desc)
                setShowBadge(true)
                enableVibration(true)
            }

            nm.createNotificationChannel(progressChannel)
            nm.createNotificationChannel(doneChannel)
        }
    }
}
