package com.newnet.android.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.newnet.android.BuildConfig
import com.newnet.android.MainActivity
import com.newnet.android.NewNetApplication
import com.newnet.android.R
import com.newnet.android.core.torrent.TorrentUtils
import com.newnet.android.data.local.TorrentEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.libtorrent4j.AlertListener
import org.libtorrent4j.SessionHandle
import org.libtorrent4j.SessionManager
import org.libtorrent4j.SessionParams
import org.libtorrent4j.SettingsPack
import org.libtorrent4j.Sha1Hash
import org.libtorrent4j.TorrentFlags
import org.libtorrent4j.TorrentHandle
import org.libtorrent4j.TorrentStatus
import org.libtorrent4j.alerts.AddTorrentAlert
import org.libtorrent4j.alerts.Alert
import org.libtorrent4j.alerts.AlertType
import org.libtorrent4j.alerts.MetadataReceivedAlert
import org.libtorrent4j.alerts.TorrentErrorAlert
import org.libtorrent4j.alerts.TorrentFinishedAlert
import org.libtorrent4j.swig.add_torrent_params
import org.libtorrent4j.swig.bdecode_node
import org.libtorrent4j.swig.byte_vector
import org.libtorrent4j.swig.error_code
import org.libtorrent4j.swig.libtorrent
import org.libtorrent4j.swig.settings_pack
import org.libtorrent4j.swig.string_vector
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class TorrentSessionStats(
    val isRunning: Boolean = false,
    val activeCount: Int = 0,
    val downloadRateBps: Long = 0L,
    val uploadRateBps: Long = 0L,
    val dhtNodes: Long = 0L,
)

/**
 * Foreground service hosting the libtorrent4j 2.x session using LibreTorrent's
 * proven Android settings: POSIX disk I/O, disabled IP notifier, DHT bootstrap nodes,
 * tracker announcements, `load_torrent_parsed` for .torrent files, and live alert +
 * 1s status updates persisted straight into Room.
 */
class TorrentService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val dao by lazy { (application as NewNetApplication).database.torrentDao() }
    private val notificationManager by lazy { getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager }

    private val sessionLock = Any()
    private var session: SessionManager? = null
    private val pendingSequential = ConcurrentHashMap<String, Boolean>()
    // Maps any libtorrent v1/v2/best hex hash back to the Room primary key (entity.infoHash).
    private val swigToDbHash = ConcurrentHashMap<String, String>()
    private var tickerJob: Job? = null

    private val alertListener = object : AlertListener {
        override fun types(): IntArray = intArrayOf(
            AlertType.ADD_TORRENT.swig(),
            AlertType.METADATA_RECEIVED.swig(),
            AlertType.TORRENT_FINISHED.swig(),
            AlertType.TORRENT_ERROR.swig(),
        )

        override fun alert(alert: Alert<*>) {
            when (alert) {
                is AddTorrentAlert -> {
                    val handle = alert.handle()
                    if (handle.isValid) {
                        val dbHash = resolveDbHash(handle)
                        if (BuildConfig.DEBUG) Log.i(TAG, "Torrent added: $dbHash")
                        if (pendingSequential[dbHash] == true) {
                            handle.setFlags(TorrentFlags.SEQUENTIAL_DOWNLOAD)
                        }
                        handle.resume()
                        syncHandleToDb(dbHash, handle)
                    }
                }
                is MetadataReceivedAlert -> {
                    val handle = alert.handle()
                    if (handle.isValid) {
                        val dbHash = resolveDbHash(handle)
                        if (BuildConfig.DEBUG) Log.i(TAG, "Metadata received: $dbHash")
                        syncHandleToDb(dbHash, handle)
                    }
                }
                is TorrentFinishedAlert -> {
                    val handle = alert.handle()
                    if (handle.isValid) {
                        val dbHash = resolveDbHash(handle)
                        scope.launch {
                            val entity = dao.getByHash(dbHash)
                            if (entity?.autoStopSeeding == true) {
                                runCatching { handle.pause() }
                                dao.markCompleted(dbHash, "COMPLETED", 0L, entity.saveDir)
                            } else {
                                dao.markCompleted(dbHash, "SEEDING", handle.status().uploadPayloadRate().toLong(), entity?.saveDir)
                            }
                        }
                    }
                }
                is TorrentErrorAlert -> {
                    val handle = alert.handle()
                    if (handle.isValid) {
                        val dbHash = resolveDbHash(handle)
                        val msg = alert.message()?.take(140) ?: "Torrent error"
                        Log.e(TAG, "Torrent error [$dbHash]: $msg")
                        scope.launch { dao.markError(dbHash, msg) }
                    }
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: return START_NOT_STICKY
        val hash = intent.getStringExtra(EXTRA_INFO_HASH)?.lowercase(Locale.US).orEmpty()

        when (action) {
            ACTION_ADD, ACTION_RESUME -> {
                promoteForeground("Starting torrent engine…")
                if (hash.isNotEmpty()) {
                    scope.launch {
                        try {
                            ensureSessionStarted()
                            val entity = dao.getByHash(hash) ?: return@launch
                            if (action == ACTION_RESUME) {
                                val existing = findHandle(hash)
                                if (existing != null && existing.isValid) {
                                    existing.resume()
                                    syncHandleToDb(hash, existing)
                                    ensureTickerRunning()
                                    return@launch
                                }
                            }
                            addTorrentToSession(entity)
                            ensureTickerRunning()
                        } catch (t: Throwable) {
                            Log.e(TAG, "Failed to start torrent $hash", t)
                            dao.markError(hash, t.message?.take(140) ?: t.javaClass.simpleName)
                        }
                    }
                }
            }
            ACTION_PAUSE -> {
                scope.launch {
                    val handle = findHandle(hash)
                    if (handle != null && handle.isValid) {
                        runCatching { handle.pause() }
                    }
                    dao.updateStatus(hash, "PAUSED")
                }
            }
            ACTION_SET_SEQUENTIAL -> {
                val seq = intent.getBooleanExtra(EXTRA_BOOL, false)
                pendingSequential[hash] = seq
                scope.launch {
                    val handle = findHandle(hash)
                    if (handle != null && handle.isValid) {
                        if (seq) handle.setFlags(TorrentFlags.SEQUENTIAL_DOWNLOAD)
                        else handle.unsetFlags(TorrentFlags.SEQUENTIAL_DOWNLOAD)
                    }
                }
            }
            ACTION_REMOVE -> {
                val deleteFiles = intent.getBooleanExtra(EXTRA_BOOL, false)
                scope.launch {
                    val mgr = session
                    val handle = findHandle(hash)
                    if (mgr != null && handle != null && handle.isValid) {
                        if (deleteFiles) mgr.remove(handle, SessionHandle.DELETE_FILES)
                        else mgr.remove(handle)
                    }
                    pendingSequential.remove(hash)
                }
            }
            ACTION_STOP_ALL -> {
                shutdownSession()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        shutdownSession()
        scope.cancel()
        super.onDestroy()
    }

    private fun ensureSessionStarted() {
        synchronized(sessionLock) {
            if (session?.isRunning == true) return

            val sp = SettingsPack()
            val swigSp = sp.swig()
            swigSp.set_bool(settings_pack.bool_types.enable_ip_notifier.swigValue(), false)
            swigSp.set_bool(settings_pack.bool_types.enable_dht.swigValue(), true)
            swigSp.set_bool(settings_pack.bool_types.enable_lsd.swigValue(), true)
            swigSp.set_bool(settings_pack.bool_types.enable_upnp.swigValue(), true)
            swigSp.set_bool(settings_pack.bool_types.enable_natpmp.swigValue(), true)
            swigSp.set_bool(settings_pack.bool_types.announce_to_all_trackers.swigValue(), true)
            swigSp.set_bool(settings_pack.bool_types.announce_to_all_tiers.swigValue(), true)
            swigSp.set_bool(settings_pack.bool_types.validate_https_trackers.swigValue(), false)
            swigSp.set_int(settings_pack.int_types.alert_queue_size.swigValue(), 5000)
            swigSp.set_str(
                settings_pack.string_types.dht_bootstrap_nodes.swigValue(),
                DHT_BOOTSTRAP_NODES,
            )

            val params = SessionParams(sp).apply {
                setPosixDiskIO()
            }

            val mgr = SessionManager(false)
            mgr.addListener(alertListener)
            mgr.start(params)
            session = mgr
            _sessionStats.value = TorrentSessionStats(isRunning = true)
            if (BuildConfig.DEBUG) Log.i(TAG, "libtorrent4j session started")
        }
    }

    private fun addTorrentToSession(entity: TorrentEntity) {
        val mgr = session ?: error("Torrent engine not running")
        val saveDir = File(entity.saveDir).apply { mkdirs() }
        pendingSequential[entity.infoHash] = entity.sequential

        val existing = findHandle(entity.infoHash)
        if (existing != null && existing.isValid) {
            existing.resume()
            return
        }

        val ec = error_code()
        val params = if (TorrentUtils.isMagnetUri(entity.sourceUri)) {
            val p = libtorrent.parse_magnet_uri(entity.sourceUri, ec)
            if (ec.value() != 0) error("Invalid magnet link: ${ec.message()}")
            p
        } else {
            val file = File(entity.sourceUri)
            val allowedRoot = File(filesDir, "torrent_sources").canonicalPath + File.separator
            if (!file.exists() || !file.canonicalPath.startsWith(allowedRoot)) error(".torrent file missing")
            val raw = file.readBytes()
            val vec = byte_vector()
            for (b in raw) vec.add(b)
            val node = bdecode_node()
            val ret = bdecode_node.bdecode(vec, node, ec)
            if (ret != 0 || ec.value() != 0) error("Failed to decode .torrent: ${ec.message()}")
            val p = add_torrent_params.load_torrent_parsed(node, ec)
            if (ec.value() != 0) error("Failed to load .torrent: ${ec.message()}")
            p
        }

        params.setSave_path(saveDir.absolutePath)
        var flags = params.getFlags()
            .or_(TorrentFlags.AUTO_MANAGED)
            .or_(TorrentFlags.NEED_SAVE_RESUME)
            .and_(TorrentFlags.PAUSED.inv())
        if (entity.sequential) {
            flags = flags.or_(TorrentFlags.SEQUENTIAL_DOWNLOAD)
        }
        params.setFlags(flags)

        // Always merge healthy public trackers alongside any trackers present in the magnet/file.
        val existingTrackers = params.getTrackers()
        val merged = LinkedHashSet<String>()
        for (i in 0 until existingTrackers.size) {
            val t = existingTrackers[i]?.trim().orEmpty()
            if (t.isNotEmpty()) merged.add(t)
        }
        TorrentUtils.DEFAULT_TRACKERS.forEach { merged.add(it) }
        val sv = string_vector()
        merged.forEach { sv.add(it) }
        params.setTrackers(sv)

        // Record v1 / v2 / best hash aliases so alerts & live polling ALWAYS find the Room row.
        runCatching {
            val ih = params.getInfo_hashes()
            val best = ih.get_best()?.to_hex()?.lowercase(Locale.US)
            val v1 = if (ih.has_v1()) ih.getV1()?.to_hex()?.lowercase(Locale.US) else null
            val v2 = if (ih.has_v2()) ih.getV2()?.to_hex()?.lowercase(Locale.US) else null
            if (!best.isNullOrBlank()) swigToDbHash[best] = entity.infoHash
            if (!v1.isNullOrBlank()) swigToDbHash[v1] = entity.infoHash
            if (!v2.isNullOrBlank()) {
                swigToDbHash[v2] = entity.infoHash
                swigToDbHash[v2.take(40)] = entity.infoHash
            }
        }
        swigToDbHash[entity.infoHash] = entity.infoHash

        mgr.swig().async_add_torrent(params)
        if (BuildConfig.DEBUG) Log.i(TAG, "async_add_torrent queued: ${entity.infoHash} (trackers=${merged.size})")
    }

    private fun resolveDbHash(handle: TorrentHandle): String {
        val raw = handle.infoHash().toHex().lowercase(Locale.US)
        swigToDbHash[raw]?.let { return it }
        runCatching {
            val ih = handle.status().infoHashes?.swig() ?: return@runCatching
            val v1 = if (ih.has_v1()) ih.getV1()?.to_hex()?.lowercase(Locale.US) else null
            val v2 = if (ih.has_v2()) ih.getV2()?.to_hex()?.lowercase(Locale.US) else null
            val best = ih.get_best()?.to_hex()?.lowercase(Locale.US)
            if (!v1.isNullOrBlank()) swigToDbHash[v1]?.let { return it }
            if (!v2.isNullOrBlank()) {
                swigToDbHash[v2]?.let { return it }
                swigToDbHash[v2.take(40)]?.let { return it }
            }
            if (!best.isNullOrBlank()) swigToDbHash[best]?.let { return it }
        }
        return raw
    }

    private fun findHandle(infoHashHex: String): TorrentHandle? {
        val mgr = session ?: return null
        val normalized = infoHashHex.lowercase(Locale.US)
        val direct = runCatching {
            val h = mgr.swig().find_torrent(Sha1Hash.parseHex(normalized).swig())
            if (h != null && h.is_valid) TorrentHandle(h) else null
        }.getOrNull()
        if (direct != null) return direct

        // Fallback scan matching any aliased v1/v2 handle pointing to this Room row.
        val all = runCatching { mgr.swig().get_torrents() }.getOrNull() ?: return null
        for (i in 0 until all.size) {
            val candidate = TorrentHandle(all.get(i))
            if (candidate.isValid && resolveDbHash(candidate) == normalized) {
                return candidate
            }
        }
        return null
    }

    private fun ensureTickerRunning() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            var idleSeconds = 0
            while (true) {
                val mgr = session ?: break
                if (!mgr.isRunning) break

                val swigHandles = runCatching { mgr.swig().get_torrents() }.getOrNull()
                val count = swigHandles?.size ?: 0
                var totalDown = 0L
                var totalUp = 0L
                var activeCount = 0

                if (swigHandles != null) {
                    for (i in 0 until count) {
                        val h = TorrentHandle(swigHandles.get(i))
                        if (!h.isValid) continue
                        val hash = resolveDbHash(h)
                        val st = h.status()
                        val isPaused = st.flags().and_(TorrentFlags.PAUSED).non_zero()
                        if (!isPaused) activeCount++
                        totalDown += st.downloadPayloadRate().toLong()
                        totalUp += st.uploadPayloadRate().toLong()
                        syncStatusToDb(hash, st, isPaused)
                    }
                }

                val dht = runCatching { mgr.stats().dhtNodes() }.getOrDefault(0L)
                _sessionStats.value = TorrentSessionStats(
                    isRunning = true,
                    activeCount = activeCount,
                    downloadRateBps = totalDown,
                    uploadRateBps = totalUp,
                    dhtNodes = dht,
                )

                val summary = if (activeCount > 0) {
                    "$activeCount active · ↓ ${TorrentUtils.formatSpeed(totalDown)} · ↑ ${TorrentUtils.formatSpeed(totalUp)}"
                } else {
                    "Idle"
                }
                notificationManager.notify(NOTIFICATION_ID, buildNotification(summary))

                if (activeCount == 0) {
                    idleSeconds++
                    if (idleSeconds >= 20) {
                        Log.i(TAG, "Torrent session idle — shutting down cleanly")
                        shutdownSession()
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                        break
                    }
                } else {
                    idleSeconds = 0
                }
                delay(1_000L)
            }
        }
    }

    private fun syncHandleToDb(hash: String, handle: TorrentHandle) {
        scope.launch {
            if (!handle.isValid) return@launch
            val st = handle.status()
            val isPaused = st.flags().and_(TorrentFlags.PAUSED).non_zero()
            syncStatusToDb(hash, st, isPaused)
        }
    }

    private suspend fun syncStatusToDb(hash: String, st: TorrentStatus, isPaused: Boolean) {
        val existing = dao.getByHash(hash) ?: return
        val name = st.name()?.takeIf { it.isNotBlank() } ?: existing.name
        val total = st.totalWanted().coerceAtLeast(0L)
        val done = st.totalWantedDone().coerceAtLeast(0L)
        val progress = st.progress().coerceIn(0f, 1f)
        val downRate = if (isPaused) 0L else st.downloadPayloadRate().toLong()
        val upRate = if (isPaused) 0L else st.uploadPayloadRate().toLong()
        val connectedPeers = maxOf(st.numPeers(), st.numConnections())
        val hasMeta = st.hasMetadata() || total > 0L
        val statusLabel = when {
            isPaused && progress >= 0.999f -> "COMPLETED"
            isPaused -> "PAUSED"
            !hasMeta && downRate <= 0L && st.state() == TorrentStatus.State.DOWNLOADING_METADATA -> "METADATA"
            st.state() == TorrentStatus.State.CHECKING_FILES ||
                st.state() == TorrentStatus.State.CHECKING_RESUME_DATA -> "CHECKING"
            st.state() == TorrentStatus.State.SEEDING -> "SEEDING"
            st.state() == TorrentStatus.State.FINISHED -> if (existing.autoStopSeeding) "COMPLETED" else "SEEDING"
            else -> "DOWNLOADING"
        }
        dao.updateStats(
            infoHash = hash,
            name = name,
            status = statusLabel,
            progress = progress,
            totalBytes = if (total > 0L) total else existing.totalBytes,
            downloadedBytes = done,
            downloadRateBps = downRate,
            uploadRateBps = upRate,
            numPeers = connectedPeers,
            numSeeds = st.numSeeds(),
            errorMessage = if (statusLabel == "ERROR") existing.errorMessage else null,
        )
    }

    private fun shutdownSession() {
        tickerJob?.cancel()
        tickerJob = null
        synchronized(sessionLock) {
            runCatching {
                session?.removeListener(alertListener)
                session?.stop()
            }
            session = null
        }
        _sessionStats.value = TorrentSessionStats()
    }

    private fun promoteForeground(contentText: String) {
        val notification = buildNotification(contentText)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            NOTIFICATION_ID,
            Intent(this, MainActivity::class.java).apply {
                putExtra(MainActivity.EXTRA_OPEN_TAB, "torrents")
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stopIntent = PendingIntent.getService(
            this,
            NOTIFICATION_ID + 1,
            Intent(this, TorrentService::class.java).apply { action = ACTION_STOP_ALL },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, NewNetApplication.CHANNEL_TORRENTS)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle("Torrents")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    companion object {
        private const val TAG = "TorrentService"
        private const val NOTIFICATION_ID = 4300
        private const val DHT_BOOTSTRAP_NODES =
            "dht.libtorrent.org:25401,router.bittorrent.com:6881,dht.transmissionbt.com:6881,outer.silotis.us:6881"

        const val ACTION_ADD = "com.newnet.android.torrent.ADD"
        const val ACTION_RESUME = "com.newnet.android.torrent.RESUME"
        const val ACTION_PAUSE = "com.newnet.android.torrent.PAUSE"
        const val ACTION_SET_SEQUENTIAL = "com.newnet.android.torrent.SET_SEQUENTIAL"
        const val ACTION_REMOVE = "com.newnet.android.torrent.REMOVE"
        const val ACTION_STOP_ALL = "com.newnet.android.torrent.STOP_ALL"

        const val EXTRA_INFO_HASH = "info_hash"
        const val EXTRA_BOOL = "extra_bool"

        private val _sessionStats = MutableStateFlow(TorrentSessionStats())
        val sessionStats: StateFlow<TorrentSessionStats> = _sessionStats.asStateFlow()
    }
}
