package com.newnet.android.service

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.newnet.android.MainActivity
import com.newnet.android.NewNetApplication
import com.newnet.android.R
import com.newnet.android.data.network.UpdateCheckResult
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * Battery-friendly periodic check against GitHub Releases (once every 12 hours on network).
 * Notifies the user once per new version tag, matching macOS NewNet update notifications.
 */
class UpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as NewNetApplication
        val result = app.appUpdateClient.checkForUpdate()
        if (result is UpdateCheckResult.UpdateAvailable) {
            val tag = result.update.versionTag
            val currentSettings = app.settingsStore.settings.first()
            if (tag != currentSettings.lastNotifiedUpdateTag && tag != currentSettings.skippedUpdateTag) {
                app.settingsStore.setLastNotifiedUpdateTag(tag)
                postUpdateNotification(applicationContext, tag)
            }
        }
        return Result.success()
    }

    private fun postUpdateNotification(context: Context, versionTag: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val openIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            Intent(context, MainActivity::class.java).apply {
                putExtra(MainActivity.EXTRA_SHOW_UPDATE_DIALOG, true)
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val notification = NotificationCompat.Builder(context, NewNetApplication.CHANNEL_UPDATES)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle("NewNet update available")
            .setContentText(versionTag)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, notification)
    }

    companion object {
        private const val WORK_NAME = "newnet_update_check"
        private const val NOTIFICATION_ID = 4400

        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(12, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }
}
