package com.wordtek.telegrab.download

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.wordtek.telegrab.MainActivity
import com.wordtek.telegrab.R
import com.wordtek.telegrab.TeleGrabApp
import com.wordtek.telegrab.core.formatBytes
import com.wordtek.telegrab.core.formatSpeed
import com.wordtek.telegrab.data.QueueStats
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Keeps downloads alive when the app is in the background.
 *
 * The queue itself lives in [DownloadEngine] (process-scoped), so this service
 * owns nothing but the foreground notification: it mirrors the engine's state
 * and shuts itself down once the queue goes idle.
 */
class DownloadService : LifecycleService() {

    private val engine by lazy { (application as TeleGrabApp).container.downloadEngine }

    override fun onCreate() {
        super.onCreate()
        startForegroundCompat(buildNotification(QueueStats(), paused = false))

        lifecycleScope.launch {
            combine(engine.stats, engine.paused, engine.active) { stats, paused, active ->
                Triple(stats, paused, active)
            }.distinctUntilChanged().collect { (stats, paused, active) ->
                if (!active && stats.remaining == 0 && stats.total > 0) {
                    notifyCompletion(stats)
                    stopSelf()
                    return@collect
                }
                NotificationManagerCompat.from(this@DownloadService)
                    .notifyIfAllowed(NOTIFICATION_ID, buildNotification(stats, paused))
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_PAUSE -> engine.pause()
            ACTION_RESUME -> engine.resume()
            ACTION_STOP -> {
                engine.cancelAll()
                stopSelf()
            }
        }
        return START_STICKY
    }

    private fun startForegroundCompat(notification: android.app.Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(stats: QueueStats, paused: Boolean): android.app.Notification {
        val content = when {
            stats.total == 0 -> getString(R.string.notif_download_idle)
            paused -> "Dijeda — ${stats.settled}/${stats.total} selesai"
            else -> buildString {
                append("${stats.settled}/${stats.total}")
                if (stats.totalBytes > 0) {
                    append(" • ").append(formatBytes(stats.downloadedBytes))
                    append(" / ").append(formatBytes(stats.totalBytes))
                }
                if (stats.bytesPerSecond > 0) {
                    append(" • ").append(formatSpeed(stats.bytesPerSecond))
                }
            }
        }

        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, TeleGrabApp.CHANNEL_DOWNLOADS)
            .setContentTitle(getString(R.string.notif_download_title))
            .setContentText(content)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openApp)
            .setProgress(100, (stats.progress * 100).toInt(), stats.totalBytes <= 0)
            .apply {
                if (paused) {
                    addAction(
                        0,
                        getString(R.string.notif_action_resume),
                        servicePendingIntent(ACTION_RESUME, 1),
                    )
                } else {
                    addAction(
                        0,
                        getString(R.string.notif_action_pause),
                        servicePendingIntent(ACTION_PAUSE, 2),
                    )
                }
                addAction(0, getString(R.string.notif_action_stop), servicePendingIntent(ACTION_STOP, 3))
            }
            .build()
    }

    private fun notifyCompletion(stats: QueueStats) {
        val summary = buildString {
            append("${stats.done} berhasil")
            if (stats.skipped > 0) append(", ${stats.skipped} dilewati")
            if (stats.failed > 0) append(", ${stats.failed} gagal")
        }
        val notification = NotificationCompat.Builder(this, TeleGrabApp.CHANNEL_DOWNLOADS)
            .setContentTitle(getString(R.string.notif_done_title))
            .setContentText(summary)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setAutoCancel(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    this,
                    0,
                    Intent(this, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE,
                )
            )
            .build()
        NotificationManagerCompat.from(this).notifyIfAllowed(COMPLETION_ID, notification)
    }

    private fun servicePendingIntent(action: String, requestCode: Int): PendingIntent =
        PendingIntent.getService(
            this,
            requestCode,
            Intent(this, DownloadService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    /** POST_NOTIFICATIONS may be denied on Android 13+; the queue runs regardless. */
    private fun NotificationManagerCompat.notifyIfAllowed(id: Int, notification: android.app.Notification) {
        if (areNotificationsEnabled()) {
            runCatching { notify(id, notification) }
        }
    }

    companion object {
        private const val NOTIFICATION_ID = 1001
        private const val COMPLETION_ID = 1002

        const val ACTION_PAUSE = "com.wordtek.telegrab.PAUSE"
        const val ACTION_RESUME = "com.wordtek.telegrab.RESUME"
        const val ACTION_STOP = "com.wordtek.telegrab.STOP"

        /** Bring the service up so the queue survives the app going to background. */
        fun ensureRunning(context: Context) {
            val intent = Intent(context, DownloadService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
