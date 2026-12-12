package id.gayuh.musehub.studio.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder

class MuseHubForegroundService : Service() {

    companion object {
        const val CHANNEL_ID = "musehub_swarm_channel"
        const val NOTIF_ID = 14501
        const val ACTION_EMERGENCY_STOP = "id.gayuh.musehub.studio.ACTION_EMERGENCY_STOP"
    }

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_EMERGENCY_STOP) {
            // TODO: Panggil SwarmEngine.emergencyStop() lalu teruskan PressStopButton ke WebViewPoolManager
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        startForeground(NOTIF_ID, buildNotification("MuseHub Swarm aktif"))
        return START_STICKY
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
