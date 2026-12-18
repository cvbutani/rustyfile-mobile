package com.sonicstarsolutions.rustyfiles.app.work

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.sonicstarsolutions.rustyfiles.app.RustyFileApplication
import com.sonicstarsolutions.rustyfiles.shared.core.AppError
import com.sonicstarsolutions.rustyfiles.shared.core.AppResult
import com.sonicstarsolutions.rustyfiles.shared.core.isUnauthorized
import java.util.concurrent.TimeUnit

/**
 * Drains the persisted TUS upload queue as a foreground WorkManager job, so
 * long uploads are not cut at the 10-minute worker limit. Every upload is
 * resumable anyway: an interrupted run continues from the server offset.
 */
class UploadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        setForeground(createForegroundInfo())

        val container = (applicationContext as RustyFileApplication).container
        return when (val result = container.uploadManager.processQueue()) {
            is AppResult.Success -> Result.success()
            is AppResult.Failure ->
                if (result.error.isUnauthorized || result.error is AppError.Validation) {
                    // Signed out (revoked token or disconnected); wait for the user to reconnect.
                    Result.failure()
                } else {
                    // 429s stay QUEUED and retry with exponential backoff.
                    Result.retry()
                }
        }
    }

    private fun createForegroundInfo(): ForegroundInfo {
        val notification = NotificationCompat.Builder(applicationContext, UploadNotifications.CHANNEL_ID)
            .setContentTitle("RustyFiles upload")
            .setContentText("Uploading files…")
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setOngoing(true)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                UploadNotifications.NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            ForegroundInfo(UploadNotifications.NOTIFICATION_ID, notification)
        }
    }

    companion object {
        fun enqueue(context: Context) {
            WorkManager.getInstance(context).enqueue(
                OneTimeWorkRequestBuilder<UploadWorker>()
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                    .build(),
            )
        }
    }
}
