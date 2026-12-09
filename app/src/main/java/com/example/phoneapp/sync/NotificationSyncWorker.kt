package com.example.phoneapp.sync

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.phoneapp.R
import com.example.phoneapp.api.ApiClient
import com.example.phoneapp.api.TokenManager
import com.example.phoneapp.ble.BleForegroundService
import com.example.phoneapp.ble.BleManager
import com.example.phoneapp.ui.fan.FanDashboardActivity

/**
 * Periodically polls the backend for unread artist notifications in the background,
 * triggers the ESP32 LED command queue, and posts a local system notification.
 */
class NotificationSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    companion object {
        const val ALERT_CHANNEL_ID = "fan_alert_channel"
        const val ALERT_NOTIFICATION_ID = 2001
    }

    override suspend fun doWork(): Result {
        if (!TokenManager.isInitialized()) {
            TokenManager.init(applicationContext)
        }
        if (!TokenManager.isLoggedIn()) {
            return Result.success()
        }

        return try {
            val response = ApiClient.instance.getNotifications()
            if (!response.isSuccessful) {
                return Result.retry()
            }

            val notifications = response.body() ?: emptyList()
            val unread = notifications.filter { !it.readStatus }

            if (unread.isNotEmpty()) {
                BleForegroundService.writeLedCommand(applicationContext, BleManager.COMMAND_BLINK)
                postAlertNotification(unread.size, unread.first().title, unread.first().message)
            } else {
                BleForegroundService.writeLedCommand(applicationContext, BleManager.COMMAND_OFF)
            }
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    private fun postAlertNotification(unreadCount: Int, latestTitle: String, latestMessage: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val nm = applicationContext.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                ALERT_CHANNEL_ID,
                "Artist Alerts",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Alerts from subscribed artists"
            }
            nm.createNotificationChannel(channel)
        }

        val openIntent = Intent(applicationContext, FanDashboardActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            1,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = if (unreadCount == 1) latestTitle else "$unreadCount new artist alerts"
        val notification = NotificationCompat.Builder(applicationContext, ALERT_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(latestMessage)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        nm.notify(ALERT_NOTIFICATION_ID, notification)
    }
}
