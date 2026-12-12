package id.gayuh.musehub.studio.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import id.gayuh.musehub.studio.core.MuseRustRuntime

class MuseHubForegroundService : Service() {

    companion object {
        const val CHANNEL_ID = "musehub_swarm_channel"
        const val NOTIF_ID = 14501
        const val ACTION_EMERGENCY_STOP = "id.gayuh.musehub.studio.ACTION_EMERGENCY_STOP"
        private const val EXTRA_STATUS = "extra_status"
        private const val EXTRA_USER_START = "extra_user_start"

        fun startOrUpdate(context: Context, statusText: String, userInitiated: Boolean = true) {
            val runtime = MuseRustRuntime.activeInstance()
            if (runtime?.isEmergencyStopped == true && !userInitiated) return
            runCatching {
                val intent = Intent(context, MuseHubForegroundService::class.java).apply {
                    putExtra(EXTRA_STATUS, statusText)
                    putExtra(EXTRA_USER_START, userInitiated)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, MuseHubForegroundService::class.java))
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val runtime = MuseRustRuntime.activeInstance()
        if (intent?.action == ACTION_EMERGENCY_STOP) {
            runtime?.emergencyStopAll()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf(startId)
            return START_NOT_STICKY
        }

        if (runtime?.isEmergencyStopped == true && intent?.getBooleanExtra(EXTRA_USER_START, false) != true) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf(startId)
            return START_NOT_STICKY
        }

        val statusText = intent?.getStringExtra(EXTRA_STATUS)?.takeIf { it.isNotBlank() }
            ?: "MuseHub Swarm aktif"
        val notification = buildNotification(statusText)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIF_ID, notification)
        }
        return START_NOT_STICKY
    }

    /** Kepatuhan Android 15+ (API 35): hentikan layanan rapi bila batas durasi dataSync tercapai. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        MuseRustRuntime.activeInstance()?.emergencyStopAll()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf(startId)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "MuseHub Swarm Orchestrator",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(ch)
        }
    }

    private fun buildNotification(statusText: String): Notification {
        val stopIntent = Intent(this, MuseHubForegroundService::class.java).apply {
            action = ACTION_EMERGENCY_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            0,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder
            .setContentTitle("MuseHub Studio")
            .setContentText(statusText)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .addAction(
                Notification.Action.Builder(
                    null,
                    "Emergency Stop",
                    stopPending
                ).build()
            )
            .build()
    }
}
