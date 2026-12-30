package com.payrelaybd.companion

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
import androidx.core.app.NotificationCompat

/**
 * Persistent Foreground Service (Android 14/15 dataSync compliant) so Xiaomi/MIUI,
 * Samsung, Vivo, Oppo, and Realme OS battery savers do NOT kill background SMS forwarding.
 */
class RelayForegroundService : Service() {

    companion object {
        const val CHANNEL_ID = "payrelay_relay_service"
        const val NOTIF_ID = 20261

        fun start(context: Context) {
            val intent = Intent(context, RelayForegroundService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, RelayForegroundService::class.java))
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val slotsCount = PairedSlotStore.loadSlots(this).size
        val notification = buildNotification(slotsCount)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIF_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIF_ID, notification)
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "PayRelay BD Background Relay",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps MFS SMS and notification verification active 24/7"
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(slotsCount: Int): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val pendingIntent = PendingIntent.getActivity(this, 0, openIntent, pendingFlags)

        val contentText = if (slotsCount > 0) {
            "Active · $slotsCount paired SIM slot(s) listening for MFS payments"
        } else {
            "Ready · Open app to scan Merchant QR code"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("PayRelay BD Relay Active")
            .setContentText(contentText)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .build()
    }
}