package com.sonicstarsolutions.rustyfiles.app.work

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context

/** Notification channel shared by the foreground upload worker. */
object UploadNotifications {
    const val CHANNEL_ID = "rustyfile-uploads"
    const val NOTIFICATION_ID = 1

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "File uploads",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Progress of background uploads"
        }
        manager.createNotificationChannel(channel)
    }
}
