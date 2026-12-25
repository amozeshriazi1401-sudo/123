package com.example.media

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.media3.common.util.UnstableApi
import com.example.MainActivity
import com.example.R
import java.util.Locale

@UnstableApi
object ProcessingNotifications {

    const val CHANNEL_PROGRESS_ID = "kadro_processing_progress"
    const val CHANNEL_DONE_ID = "kadro_processing_done"

    const val PROGRESS_NOTIFICATION_ID = 4101
    const val COMPLETE_NOTIFICATION_ID = 4102
    const val ERROR_NOTIFICATION_ID = 4103

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching {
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

    fun buildProgressNotification(
        context: Context,
        title: String,
        stage: String,
        percent: Int,
        kind: BackgroundTaskKind,
        includeCancelAction: Boolean = true
    ): Notification {
        ensureChannels(context)
        val safePct = percent.coerceIn(0, 100)
        val openIntent = buildOpenAppPendingIntent(context, kind)

        val builder = NotificationCompat.Builder(context, CHANNEL_PROGRESS_ID)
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

        if (includeCancelAction) {
            runCatching {
                val cancelIntent = PendingIntent.getService(
                    context,
                    2001,
                    Intent(context, MediaProcessingService::class.java).apply {
                        action = MediaProcessingService.ACTION_CANCEL
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                builder.addAction(
                    android.R.drawable.ic_menu_close_clear_cancel,
                    context.getString(R.string.action_cancel),
                    cancelIntent
                )
            }
        }

        return builder.build()
    }

    fun notifyProgress(
        context: Context,
        title: String,
        stage: String,
        percent: Int,
        kind: BackgroundTaskKind
    ) {
        if (!BackgroundProcessingManager.hasNotificationPermission(context)) return
        runCatching {
            val notification = buildProgressNotification(context, title, stage, percent, kind, includeCancelAction = true)
            NotificationManagerCompat.from(context).notify(PROGRESS_NOTIFICATION_ID, notification)
        }
    }

    fun cancelProgress(context: Context) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(PROGRESS_NOTIFICATION_ID)
        }
    }

    fun postResultNotification(
        context: Context,
        title: String,
        body: String,
        kind: BackgroundTaskKind,
        isError: Boolean
    ) {
        if (!BackgroundProcessingManager.hasNotificationPermission(context)) return
        ensureChannels(context)
        runCatching {
            val openIntent = buildOpenAppPendingIntent(context, kind)
            val notification = NotificationCompat.Builder(context, CHANNEL_DONE_ID)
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
            NotificationManagerCompat.from(context).notify(id, notification)
        }
    }

    fun formatBytesCompact(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return when {
            mb >= 1024.0 -> String.format(Locale.US, "%.2f GB", mb / 1024.0)
            mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
            else -> String.format(Locale.US, "%.0f KB", (bytes / 1024.0).coerceAtLeast(1.0))
        }
    }

    private fun buildOpenAppPendingIntent(context: Context, kind: BackgroundTaskKind): PendingIntent {
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MediaProcessingService.EXTRA_OPEN_SCREEN, kind.extraValue)
        }
        val reqCode = if (kind == BackgroundTaskKind.EXPORT) 1001 else 1002
        return PendingIntent.getActivity(
            context,
            reqCode,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
