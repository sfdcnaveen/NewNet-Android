package com.newnet.android.service

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.newnet.android.NewNetApplication

class ScrobbleRetryWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as NewNetApplication
        return runCatching {
            app.scrobbleRepository.retryPendingQueue()
            Result.success()
        }.getOrElse {
            Result.retry()
        }
    }
}
