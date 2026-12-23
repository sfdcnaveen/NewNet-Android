package com.newnet.android.service

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.newnet.android.NewNetApplication
import com.newnet.android.core.scrobble.MetadataParser
import com.newnet.android.core.scrobble.ScrobbleEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Observes active media sessions via NotificationListenerService + MediaSessionManager
 * (inspired by Pano Scrobbler). Event-driven with a lightweight 1s tick only while playing
 * to advance progress and evaluate scrobble eligibility without wasteful background polling.
 */
class MediaNotificationListenerService : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val engine = ScrobbleEngine()

    private var sessionManager: MediaSessionManager? = null
    private var activeController: MediaController? = null
    private var activeBitmap: Bitmap? = null
    private var activeArtworkUrl: String? = null
    private var lastTrackKey: String? = null
    private var lastNowPlayingKey: String? = null
    private var tickJob: Job? = null

    private val scrobbleRepo by lazy { (application as NewNetApplication).scrobbleRepository }
    private val settingsStore by lazy { (application as NewNetApplication).settingsStore }

    private val sessionListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        attachPreferredController(controllers.orEmpty())
    }

    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) {
            handleControllerUpdate(activeController)
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) {
            handleControllerUpdate(activeController)
        }

        override fun onSessionDestroyed() {
            detachController()
            refreshActiveSessions()
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        PlaybackStateHolder.updateListenerConnected(true)
        sessionManager = getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
        val component = ComponentName(this, MediaNotificationListenerService::class.java)
        runCatching {
            sessionManager?.addOnActiveSessionsChangedListener(sessionListener, component)
        }
        bindPlaybackControls()
        refreshActiveSessions()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        PlaybackStateHolder.updateListenerConnected(false)
        stopTickLoop()
        detachController()
        runCatching { sessionManager?.removeOnActiveSessionsChangedListener(sessionListener) }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        // Re-check sessions if nothing is currently attached.
        if (activeController == null) {
            refreshActiveSessions()
        }
    }

    override fun onDestroy() {
        stopTickLoop()
        detachController()
        PlaybackStateHolder.onSkipNext = null
        PlaybackStateHolder.onSkipPrevious = null
        PlaybackStateHolder.onTogglePlayPause = null
        runCatching { sessionManager?.removeOnActiveSessionsChangedListener(sessionListener) }
        scope.cancel()
        super.onDestroy()
    }

    private fun bindPlaybackControls() {
        PlaybackStateHolder.onTogglePlayPause = {
            activeController?.let { controller ->
                val state = controller.playbackState?.state
                if (state == PlaybackState.STATE_PLAYING) {
                    controller.transportControls.pause()
                } else {
                    controller.transportControls.play()
                }
            }
        }
        PlaybackStateHolder.onSkipNext = {
            activeController?.transportControls?.skipToNext()
        }
        PlaybackStateHolder.onSkipPrevious = {
            activeController?.transportControls?.skipToPrevious()
        }
    }

    private fun refreshActiveSessions() {
        val component = ComponentName(this, MediaNotificationListenerService::class.java)
        val controllers = runCatching {
            sessionManager?.getActiveSessions(component).orEmpty()
        }.getOrDefault(emptyList())
        attachPreferredController(controllers)
    }

    private fun attachPreferredController(controllers: List<MediaController>) {
        if (controllers.isEmpty()) {
            detachController()
            engine.clear()
            PlaybackStateHolder.clear()
            return
        }

        val preferred = controllers.firstOrNull {
            it.playbackState?.state == PlaybackState.STATE_PLAYING
        } ?: controllers.firstOrNull {
            it.metadata != null
        } ?: controllers.first()

        if (activeController?.sessionToken != preferred.sessionToken) {
            detachController()
            activeController = preferred
            preferred.registerCallback(controllerCallback)
        }
        handleControllerUpdate(preferred)
    }

    private fun detachController() {
        runCatching { activeController?.unregisterCallback(controllerCallback) }
        activeController = null
        stopTickLoop()
    }

    private fun handleControllerUpdate(controller: MediaController?) {
        if (controller == null) return
        val metadata = controller.metadata ?: return
        val playbackState = controller.playbackState

        val rawTitle = metadata.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
        val rawArtist = metadata.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
        val rawAlbum = metadata.getString(MediaMetadata.METADATA_KEY_ALBUM)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_DESCRIPTION)
        val durationMs = metadata.getLong(MediaMetadata.METADATA_KEY_DURATION).coerceAtLeast(0L)

        val track = MetadataParser.parse(
            rawTitle = rawTitle,
            rawArtist = rawArtist,
            rawAlbum = rawAlbum,
            durationMs = durationMs,
            sourcePackage = controller.packageName,
        ) ?: return

        val isPlaying = playbackState?.state == PlaybackState.STATE_PLAYING
        val positionMs = playbackState?.position?.coerceAtLeast(0L) ?: 0L
        val bitmap = metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)

        val isNewTrack = lastTrackKey != track.trackKey
        if (isNewTrack) {
            lastTrackKey = track.trackKey
            activeArtworkUrl = null
        }
        activeBitmap = bitmap

        scope.launch {
            val connected = scrobbleRepo.getConnectedProviders()
            engine.setConnectedProviders(connected)
            val candidates = engine.onTrackUpdate(
                track = track,
                playing = isPlaying,
                positionMs = positionMs,
                nowEpochSec = System.currentTimeMillis() / 1000L,
                nowElapsedMs = SystemClock.elapsedRealtime(),
            )
            PlaybackStateHolder.updatePlayback(engine.currentSnapshot(), activeBitmap, activeArtworkUrl)

            if (isNewTrack && activeBitmap == null) {
                launch(Dispatchers.IO) {
                    val foundUrl = scrobbleRepo.resolveArtworkUrl(track)
                    if (lastTrackKey == track.trackKey) {
                        activeArtworkUrl = foundUrl
                        PlaybackStateHolder.updateArtworkUrl(track.trackKey, foundUrl)
                    }
                }
            }

            val scrobblingEnabled = settingsStore.settings.first().scrobblingEnabled
            if (isPlaying && scrobblingEnabled && lastNowPlayingKey != track.trackKey) {
                lastNowPlayingKey = track.trackKey
                launch(Dispatchers.IO) {
                    scrobbleRepo.sendNowPlaying(track)
                }
            }

            if (scrobblingEnabled && candidates.isNotEmpty()) {
                dispatchScrobbles(candidates)
            }

            if (isPlaying) startTickLoop() else stopTickLoop()
        }
    }

    private fun startTickLoop() {
        if (tickJob?.isActive == true) return
        tickJob = scope.launch {
            while (isActive) {
                delay(1_000L)
                val controller = activeController ?: break
                val pb = controller.playbackState ?: continue
                if (pb.state != PlaybackState.STATE_PLAYING) break

                val nowElapsed = SystemClock.elapsedRealtime()
                val timeDelta = (nowElapsed - pb.lastPositionUpdateTime).coerceAtLeast(0L)
                val estimatedPos = (pb.position + (timeDelta * pb.playbackSpeed).toLong()).coerceAtLeast(0L)

                val connected = scrobbleRepo.getConnectedProviders()
                engine.setConnectedProviders(connected)
                val candidates = engine.onTick(nowElapsedMs = nowElapsed, positionMs = estimatedPos)
                PlaybackStateHolder.updatePlayback(engine.currentSnapshot(), activeBitmap, activeArtworkUrl)

                val scrobblingEnabled = settingsStore.settings.first().scrobblingEnabled
                if (scrobblingEnabled && candidates.isNotEmpty()) {
                    dispatchScrobbles(candidates)
                }
            }
        }
    }

    private fun stopTickLoop() {
        tickJob?.cancel()
        tickJob = null
    }

    private fun dispatchScrobbles(candidates: List<com.newnet.android.core.scrobble.ScrobbleCandidate>) {
        val currentLoop = engine.currentSnapshot()?.loopIndex ?: 0
        val artwork = activeArtworkUrl
        candidates.forEach { candidate ->
            scope.launch(Dispatchers.IO) {
                val ok = scrobbleRepo.submitScrobble(candidate, artwork)
                scope.launch(Dispatchers.Main.immediate) {
                    if (ok) {
                        engine.markScrobbled(candidate.track.trackKey, candidate.provider, currentLoop)
                    } else {
                        engine.markFailed(candidate.track.trackKey, candidate.provider, currentLoop)
                    }
                    PlaybackStateHolder.updatePlayback(engine.currentSnapshot(), activeBitmap, activeArtworkUrl)
                }
            }
        }
    }

    companion object {
        fun isNotificationAccessEnabled(context: Context): Boolean {
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners",
            ) ?: return false
            val flat = ComponentName(context, MediaNotificationListenerService::class.java).flattenToString()
            return enabled.split(":").any { it.equals(flat, ignoreCase = true) || it.contains(context.packageName) }
        }
    }
}
