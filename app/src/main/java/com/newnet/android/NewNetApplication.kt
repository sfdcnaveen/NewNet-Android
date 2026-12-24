package com.newnet.android

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.newnet.android.data.local.NewNetDatabase
import com.newnet.android.data.local.SecureTokenStore
import com.newnet.android.data.local.SettingsStore
import com.newnet.android.data.network.AppUpdateClient
import com.newnet.android.data.network.NetworkConnectivityMonitor
import com.newnet.android.data.repository.DownloadRepository
import com.newnet.android.data.repository.ScrobbleRepository
import com.newnet.android.data.repository.TorrentRepository
import com.newnet.android.data.repository.WallpaperRepository
import com.newnet.android.service.UpdateCheckWorker

class NewNetApplication : Application() {

    lateinit var database: NewNetDatabase
        private set
    lateinit var settingsStore: SettingsStore
        private set
    lateinit var tokenStore: SecureTokenStore
        private set
    lateinit var scrobbleRepository: ScrobbleRepository
        private set
    lateinit var downloadRepository: DownloadRepository
        private set
    lateinit var torrentRepository: TorrentRepository
        private set
    lateinit var wallpaperRepository: WallpaperRepository
        private set
    lateinit var appUpdateClient: AppUpdateClient
        private set
    lateinit var connectivityMonitor: NetworkConnectivityMonitor
        private set

    override fun onCreate() {
        super.onCreate()
        database = NewNetDatabase.getInstance(this)
        settingsStore = SettingsStore(this)
        tokenStore = SecureTokenStore(this)
        scrobbleRepository = ScrobbleRepository(this, database, tokenStore)
        downloadRepository = DownloadRepository(this, database)
        torrentRepository = TorrentRepository(this, database)
        wallpaperRepository = WallpaperRepository(this)
        appUpdateClient = AppUpdateClient(this)
        connectivityMonitor = NetworkConnectivityMonitor(this)
        createNotificationChannels()
        UpdateCheckWorker.schedule(this)
    }

    private fun createNotificationChannels() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val downloads = NotificationChannel(
            CHANNEL_DOWNLOADS,
            getString(R.string.channel_downloads),
            NotificationManager.IMPORTANCE_LOW,
        )
        val torrents = NotificationChannel(
            CHANNEL_TORRENTS,
            getString(R.string.channel_torrents),
            NotificationManager.IMPORTANCE_LOW,
        )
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

        manager.createNotificationChannels(listOf(downloads, torrents, speed, keepAwake, updates))
    }

    companion object {
        const val CHANNEL_DOWNLOADS = "newnet_downloads"
        const val CHANNEL_TORRENTS = "newnet_torrents"
        const val CHANNEL_NETWORK_SPEED = "newnet_network_speed"
        const val CHANNEL_KEEP_AWAKE = "newnet_keep_awake"
        const val CHANNEL_UPDATES = "newnet_updates"
    }
}
