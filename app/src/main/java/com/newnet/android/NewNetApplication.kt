package com.newnet.android

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.newnet.android.data.local.SettingsStore
import com.newnet.android.data.network.AppUpdateClient
import com.newnet.android.data.network.NetworkConnectivityMonitor
import com.newnet.android.service.UpdateCheckWorker

class NewNetApplication : Application() {

    lateinit var settingsStore: SettingsStore
        private set
    lateinit var appUpdateClient: AppUpdateClient
        private set
    lateinit var connectivityMonitor: NetworkConnectivityMonitor
        private set

    override fun onCreate() {
        super.onCreate()
        settingsStore = SettingsStore(this)
        appUpdateClient = AppUpdateClient(this)
        connectivityMonitor = NetworkConnectivityMonitor(this)
        createNotificationChannels()
        UpdateCheckWorker.schedule(this)
    }

    private fun createNotificationChannels() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val speed = NotificationChannel(
            CHANNEL_NETWORK_SPEED,
            getString(R.string.channel_network_speed),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            setShowBadge(false)
        }
        val keepAwake = NotificationChannel(
            CHANNEL_KEEP_AWAKE,
            getString(R.string.channel_keep_awake),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            setShowBadge(false)
        }
        val updates = NotificationChannel(
            CHANNEL_UPDATES,
            getString(R.string.channel_updates),
            NotificationManager.IMPORTANCE_DEFAULT,
        )

        manager.createNotificationChannels(listOf(speed, keepAwake, updates))
    }

    companion object {
        const val CHANNEL_NETWORK_SPEED = "newnet_network_speed"
        const val CHANNEL_KEEP_AWAKE = "newnet_keep_awake"
        const val CHANNEL_UPDATES = "newnet_updates"
    }
}
