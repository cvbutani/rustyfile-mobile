package app.rustyfile.android.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.rustyfile.android.RustyFileApplication
import app.rustyfile.shared.core.AppResult

/**
 * Drains the persisted TUS upload queue. Because every upload is resumable,
 * a worker cut short by the system's execution limit simply continues in a
 * later run.
 */
class UploadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as RustyFileApplication).container
        return when (container.uploadManager.processQueue()) {
            is AppResult.Success -> Result.success()
            is AppResult.Failure -> Result.retry()
        }
    }

    companion object {
        fun enqueue(context: Context) {
            WorkManager.getInstance(context).enqueue(
                OneTimeWorkRequestBuilder<UploadWorker>().build(),
            )
        }
    }
}
