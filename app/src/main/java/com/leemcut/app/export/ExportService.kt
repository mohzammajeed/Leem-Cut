package com.leemcut.app.export

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.leemcut.app.R

/**
 * Keeps the process alive while a video is exporting.
 *
 * Android 14 (API 34) and above require long-running media processing to run inside a
 * foreground service — without it the system can stop the app mid-export, which is what
 * made the app "close when tapping export". This service only owns the ongoing notification;
 * the Media3 [androidx.media3.transformer.Transformer] itself runs in [Media3ExportEngine].
 */
class ExportService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel(this)
        startForeground(NOTIFICATION_ID, buildNotification(this, "Preparing export…", 0, false))
        return START_NOT_STICKY
    }

    companion object {
        const val NOTIFICATION_ID = 8801
        private const val CHANNEL_ID = "leemcut_export"

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) != null) return
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Video Export",
                    NotificationManager.IMPORTANCE_LOW
                ).apply { description = "Shows export progress" }
            )
        }

        fun buildNotification(
            context: Context,
            text: String,
            progress: Int,
            indeterminate: Boolean
        ): Notification {
            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setContentTitle("LeemCut — Exporting video")
                .setContentText(text)
                .setSmallIcon(R.drawable.ic_launcher_leemcut)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setProgress(100, progress.coerceIn(0, 100), indeterminate)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build()
        }

        fun update(context: Context, text: String, progress: Int) {
            runCatching {
                val manager = context.getSystemService(NotificationManager::class.java) ?: return
                manager.notify(NOTIFICATION_ID, buildNotification(context, text, progress, false))
            }
        }
    }
}
