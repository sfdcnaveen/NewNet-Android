package com.newnet.android.data.network

import com.newnet.android.core.network.FriendlyNetworkError
import com.newnet.android.core.network.SpeedFormatter
import com.newnet.android.core.network.SpeedTestStats
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.random.Random

enum class SpeedTestPhase {
    IDLE,
    PING,
    DOWNLOAD,
    UPLOAD,
    DONE,
    ERROR,
}

data class SpeedTestResult(
    val phase: SpeedTestPhase = SpeedTestPhase.IDLE,
    val pingMs: Long = 0L,
    val jitterMs: Long = 0L,
    val loadedDownloadPingMs: Long = 0L,
    val loadedUploadPingMs: Long = 0L,
    val downloadMbps: Double = 0.0,
    val uploadMbps: Double = 0.0,
    val progress: Float = 0f,
    val liveMbps: Double = 0.0,
    val errorMessage: String? = null,
)

/**
 * Repeatable HTTPS speed test engine using Cloudflare Speed Test endpoints (with Hetzner download fallback):
 * - Idle Ping & Jitter: 1 discarded warm-up GET + 6 sequential keep-alive GETs, median + jitter.
 * - Download: 4 concurrent HTTPS streams over an 8s window (first 1.5s warm-up discarded),
 *   250ms buckets with a 15% trimmed mean, plus concurrent loaded-latency probes.
 * - Upload: 4 concurrent HTTPS POST streams over an 8s window (first 1.5s warm-up discarded) using
 *   incompressible pseudo-random bytes and adaptive chunk sizing (256 KiB–2 MiB). Bytes are counted
 *   only after HTTP 200 OK and prorated strictly to the steady window without post-deadline drift,
 *   plus concurrent loaded-latency probes.
 */
class SpeedTestClient(
    private val httpClient: OkHttpClient = HttpClientProvider.speedTestClient,
) {
    private val uploadPayload: ByteArray by lazy {
        ByteArray(SpeedTestStats.UPLOAD_CHUNK_XLARGE).also { buffer ->
            Random(0x4E65774E).nextBytes(buffer)
        }
    }

    suspend fun runTest(
        onUpdate: (SpeedTestResult) -> Unit,
    ): SpeedTestResult = withContext(Dispatchers.IO) {
        var state = SpeedTestResult(phase = SpeedTestPhase.PING, progress = 0.03f)
        onUpdate(state)

        try {
            val (ping, jitter) = measurePingAndJitter()
            state = state.copy(
                pingMs = ping,
                jitterMs = jitter,
                phase = SpeedTestPhase.DOWNLOAD,
                progress = 0.12f,
                liveMbps = 0.0,
            )
            onUpdate(state)

            val (download, loadedDownPing) = measureSustainedDownload { fraction, live, loadedPing ->
                onUpdate(
                    state.copy(
                        progress = 0.12f + (fraction * 0.44f),
                        liveMbps = live,
                        downloadMbps = live,
                        loadedDownloadPingMs = loadedPing,
                    ),
                )
            }
            state = state.copy(
                downloadMbps = download,
                loadedDownloadPingMs = loadedDownPing,
                phase = SpeedTestPhase.UPLOAD,
                progress = 0.56f,
                liveMbps = 0.0,
            )
            onUpdate(state)

            val (upload, loadedUpPing) = measureSustainedUpload { fraction, live, loadedPing ->
                onUpdate(
                    state.copy(
                        progress = 0.56f + (fraction * 0.44f),
                        liveMbps = live,
                        uploadMbps = live,
                        loadedUploadPingMs = loadedPing,
                    ),
                )
            }
            val finalState = state.copy(
                phase = SpeedTestPhase.DONE,
                uploadMbps = upload,
                loadedUploadPingMs = loadedUpPing,
                liveMbps = 0.0,
                progress = 1f,
            )
            onUpdate(finalState)
            finalState
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val failed = state.copy(
                phase = SpeedTestPhase.ERROR,
                liveMbps = 0.0,
                errorMessage = FriendlyNetworkError.from(e),
            )
            onUpdate(failed)
            failed
        }
    }

    private fun buildPingRequest(): Request = Request.Builder()
        .url("https://speed.cloudflare.com/__down?bytes=0&t=${System.nanoTime()}")
        .header("Cache-Control", "no-store")
        .header("User-Agent", BROWSER_USER_AGENT)
        .header("Referer", CLOUDFLARE_REFERER)
        .header("Accept", "*/*")
        .get()
        .build()

    private fun probePingOnce(): Long = probePingTracked(null)

    private fun probePingTracked(activeCalls: MutableSet<Call>?): Long {
        val call = httpClient.newCall(buildPingRequest())
        activeCalls?.add(call)
        return try {
            val startNs = System.nanoTime()
            call.execute().use { response ->
                if (!response.isSuccessful) throw IOException("Ping HTTP ${response.code}")
                response.body.bytes()
            }
            ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
        } finally {
            activeCalls?.remove(call)
        }
    }

    private suspend fun measurePingAndJitter(): Pair<Long, Long> {
        // Warm-up DNS + TLS + HTTP/2 connection (discarded)
        probePingOnce()

        val samples = mutableListOf<Long>()
        repeat(PING_SAMPLES) {
            currentCoroutineContext().ensureActive()
            samples.add(probePingOnce())
            delay(80L)
        }
        return SpeedTestStats.medianLong(samples) to SpeedTestStats.jitterMs(samples)
    }

    private suspend fun measureSustainedDownload(
        onProgress: (fraction: Float, mbps: Double, loadedPingMs: Long) -> Unit,
    ): Pair<Double, Long> = coroutineScope {
        val stop = AtomicBoolean(false)
        val totalBytes = AtomicLong(0L)
        val steadyBytes = AtomicLong(0L)
        val loadedPingMedian = AtomicLong(0L)
        val activeCalls: MutableSet<Call> = Collections.newSetFromMap(ConcurrentHashMap())
        val useFallback = AtomicBoolean(false)
        val firstError = AtomicReference<Throwable?>(null)
        val startNs = System.nanoTime()
        val warmupNs = DOWNLOAD_WARMUP_MS * 1_000_000L
        val durationNs = DOWNLOAD_DURATION_MS * 1_000_000L

        val pingJob = launch(Dispatchers.IO) {
            val samples = mutableListOf<Long>()
            delay(DOWNLOAD_WARMUP_MS)
            while (!stop.get() && isActive) {
                runCatching { probePingTracked(activeCalls) }.onSuccess { ms ->
                    samples.add(ms)
                    loadedPingMedian.set(SpeedTestStats.medianLong(samples))
                }
                delay(LOADED_PING_INTERVAL_MS)
            }
        }

        val workers = List(DOWNLOAD_STREAMS) {
            async(Dispatchers.IO) {
                val buffer = ByteArray(64 * 1024)
                while (!stop.get() && isActive) {
                    val req = if (!useFallback.get()) {
                        Request.Builder()
                            .url("https://speed.cloudflare.com/__down?bytes=$DOWNLOAD_CHUNK_BYTES&t=${System.nanoTime()}")
                            .header("Cache-Control", "no-store")
                            .header("User-Agent", BROWSER_USER_AGENT)
                            .header("Referer", CLOUDFLARE_REFERER)
                            .header("Accept", "*/*")
                            .get()
                            .build()
                    } else {
                        Request.Builder()
                            .url("https://ash-speed.hetzner.com/100MB.bin")
                            .header("Cache-Control", "no-store")
                            .header("User-Agent", BROWSER_USER_AGENT)
                            .header("Range", "bytes=0-${DOWNLOAD_CHUNK_BYTES - 1}")
                            .header("Accept", "*/*")
                            .get()
                            .build()
                    }

                    val call = httpClient.newCall(req)
                    activeCalls.add(call)
                    try {
                        call.execute().use { response ->
                            if (!response.isSuccessful) {
                                if (!useFallback.get()) {
                                    useFallback.set(true)
                                    return@use
                                }
                                throw IOException("Download HTTP ${response.code}")
                            }
                            val stream = response.body.byteStream()
                            while (!stop.get() && isActive) {
                                val read = stream.read(buffer)
                                if (read <= 0) break
                                totalBytes.addAndGet(read.toLong())
                                if (System.nanoTime() - startNs >= warmupNs) {
                                    steadyBytes.addAndGet(read.toLong())
                                }
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        if (stop.get()) break
                        if (!useFallback.get()) {
                            useFallback.set(true)
                        } else {
                            firstError.compareAndSet(null, e)
                            break
                        }
                    } finally {
                        activeCalls.remove(call)
                    }
                }
            }
        }

        val bucketRates = mutableListOf<Double>()
        var lastSteadyBytes = 0L
        var lastSampleNs = startNs + warmupNs

        while (isActive) {
            delay(SAMPLE_BUCKET_MS)
            val nowNs = System.nanoTime()
            val elapsedNs = nowNs - startNs
            val fraction = (elapsedNs.toFloat() / durationNs).coerceIn(0f, 1f)

            if (elapsedNs >= warmupNs) {
                val currentSteady = steadyBytes.get()
                val deltaBytes = (currentSteady - lastSteadyBytes).coerceAtLeast(0L)
                val deltaMs = ((nowNs - lastSampleNs) / 1_000_000L).coerceAtLeast(1L)
                lastSteadyBytes = currentSteady
                lastSampleNs = nowNs

                val bucketMbps = SpeedFormatter.bytesToMbps(deltaBytes, deltaMs)
                if (bucketMbps > 0.0) bucketRates.add(bucketMbps)
                onProgress(
                    fraction,
                    if (bucketRates.isNotEmpty()) SpeedTestStats.trimmedMean(bucketRates) else bucketMbps,
                    loadedPingMedian.get(),
                )
            } else {
                val elapsedMs = (elapsedNs / 1_000_000L).coerceAtLeast(1L)
                onProgress(
                    fraction,
                    SpeedFormatter.bytesToMbps(totalBytes.get(), elapsedMs),
                    loadedPingMedian.get(),
                )
            }

            if (elapsedNs >= durationNs) break
        }

        // Snapshot results strictly at the deadline before cancelling in-flight streams.
        val capturedTotalBytes = totalBytes.get()
        val capturedSteadyBytes = steadyBytes.get()
        val capturedLoadedPing = loadedPingMedian.get()
        stop.set(true)
        pingJob.cancel()
        activeCalls.forEach { it.cancel() }
        workers.forEach { it.cancel() }

        if (capturedTotalBytes == 0L) {
            throw (firstError.get() ?: IOException("Download failed"))
        }

        val finalMbps = if (bucketRates.isNotEmpty()) {
            SpeedTestStats.trimmedMean(bucketRates)
        } else {
            val steadyMs = (DOWNLOAD_DURATION_MS - DOWNLOAD_WARMUP_MS).coerceAtLeast(1L)
            SpeedFormatter.bytesToMbps(capturedSteadyBytes, steadyMs)
        }
        finalMbps to capturedLoadedPing
    }

    private suspend fun measureSustainedUpload(
        onProgress: (fraction: Float, mbps: Double, loadedPingMs: Long) -> Unit,
    ): Pair<Double, Long> = coroutineScope {
        val stop = AtomicBoolean(false)
        val confirmedTotalBytes = AtomicLong(0L)
        val confirmedSteadyBytes = AtomicLong(0L)
        val loadedPingMedian = AtomicLong(0L)
        val estimatedRateBitsPerSec = AtomicLong(0L)
        val activeCalls: MutableSet<Call> = Collections.newSetFromMap(ConcurrentHashMap())
        val firstError = AtomicReference<Throwable?>(null)
        val payload = uploadPayload
        val mediaType = "application/octet-stream".toMediaType()
        val startNs = System.nanoTime()
        val warmupNs = UPLOAD_WARMUP_MS * 1_000_000L
        val durationNs = UPLOAD_DURATION_MS * 1_000_000L
        val windowStartNs = startNs + warmupNs
        val windowEndNs = startNs + durationNs

        val pingJob = launch(Dispatchers.IO) {
            val samples = mutableListOf<Long>()
            delay(UPLOAD_WARMUP_MS)
            while (!stop.get() && isActive) {
                runCatching { probePingTracked(activeCalls) }.onSuccess { ms ->
                    samples.add(ms)
                    loadedPingMedian.set(SpeedTestStats.medianLong(samples))
                }
                delay(LOADED_PING_INTERVAL_MS)
            }
        }

        val workers = List(UPLOAD_STREAMS) {
            async(Dispatchers.IO) {
                while (!stop.get() && isActive) {
                    val currentMbps = estimatedRateBitsPerSec.get() / 1_000_000.0
                    val chunkBytes = SpeedTestStats.chooseUploadChunkBytes(currentMbps)
                    val reqStartNs = System.nanoTime()
                    val body = payload.toRequestBody(mediaType, offset = 0, byteCount = chunkBytes)
                    val req = Request.Builder()
                        .url("https://speed.cloudflare.com/__up?t=$reqStartNs")
                        .header("User-Agent", BROWSER_USER_AGENT)
                        .header("Origin", CLOUDFLARE_ORIGIN)
                        .header("Referer", CLOUDFLARE_REFERER)
                        .header("Accept", "*/*")
                        .post(body)
                        .build()

                    val call = httpClient.newCall(req)
                    activeCalls.add(call)
                    try {
                        call.execute().use { response ->
                            if (!response.isSuccessful) {
                                throw IOException("Upload HTTP ${response.code}")
                            }
                            response.body.bytes()
                        }
                        val reqEndNs = System.nanoTime()
                        // Count only AFTER HTTP 200 OK confirms receipt, and prorate strictly
                        // to [windowStartNs, windowEndNs] so warm-up/deadline boundaries never skew.
                        confirmedTotalBytes.addAndGet(chunkBytes.toLong())
                        val steadyShare = SpeedTestStats.overlapBytes(
                            chunkBytes = chunkBytes.toLong(),
                            reqStartNs = reqStartNs,
                            reqEndNs = reqEndNs,
                            windowStartNs = windowStartNs,
                            windowEndNs = windowEndNs,
                        )
                        if (steadyShare > 0L) {
                            confirmedSteadyBytes.addAndGet(steadyShare)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        if (!stop.get()) {
                            firstError.compareAndSet(null, e)
                        }
                        break
                    } finally {
                        activeCalls.remove(call)
                    }
                }
            }
        }

        val bucketRates = mutableListOf<Double>()
        var lastSteadyBytes = 0L
        var lastSampleNs = windowStartNs

        while (isActive) {
            delay(SAMPLE_BUCKET_MS)
            val nowNs = System.nanoTime()
            val elapsedNs = nowNs - startNs
            val fraction = (elapsedNs.toFloat() / durationNs).coerceIn(0f, 1f)

            if (elapsedNs >= warmupNs) {
                val steadyMs = ((nowNs - windowStartNs) / 1_000_000L).coerceAtLeast(1L)
                val currentSteady = confirmedSteadyBytes.get()
                val avgMbps = SpeedFormatter.bytesToMbps(currentSteady, steadyMs)
                if (avgMbps > 0.0) {
                    estimatedRateBitsPerSec.set((avgMbps * 1_000_000.0).toLong())
                }

                val deltaBytes = (currentSteady - lastSteadyBytes).coerceAtLeast(0L)
                val deltaMs = ((nowNs - lastSampleNs) / 1_000_000L).coerceAtLeast(1L)
                if (deltaBytes > 0L) {
                    bucketRates.add(SpeedFormatter.bytesToMbps(deltaBytes, deltaMs))
                    lastSteadyBytes = currentSteady
                    lastSampleNs = nowNs
                }
                val liveMbps = if (bucketRates.size >= 4) SpeedTestStats.trimmedMean(bucketRates) else avgMbps
                onProgress(fraction, liveMbps, loadedPingMedian.get())
            } else {
                val elapsedMs = (elapsedNs / 1_000_000L).coerceAtLeast(1L)
                val earlyMbps = SpeedFormatter.bytesToMbps(confirmedTotalBytes.get(), elapsedMs)
                if (earlyMbps > 0.0) {
                    estimatedRateBitsPerSec.set((earlyMbps * 1_000_000.0).toLong())
                }
                onProgress(fraction, earlyMbps, loadedPingMedian.get())
            }

            if (elapsedNs >= durationNs) break
        }

        // Snapshot strictly at the deadline; never wait for slow in-flight chunks to stretch the denominator.
        val endSnapshotNs = minOf(System.nanoTime(), windowEndNs)
        val capturedTotalBytes = confirmedTotalBytes.get()
        val capturedSteadyBytes = confirmedSteadyBytes.get()
        val capturedLoadedPing = loadedPingMedian.get()
        stop.set(true)
        pingJob.cancel()
        activeCalls.forEach { it.cancel() }
        workers.forEach { it.cancel() }

        if (capturedTotalBytes == 0L) {
            throw (firstError.get() ?: IOException("Upload failed"))
        }

        val steadyDurationMs = ((endSnapshotNs - windowStartNs) / 1_000_000L).coerceAtLeast(1L)
        val finalMbps = if (bucketRates.size >= 4) {
            SpeedTestStats.trimmedMean(bucketRates)
        } else {
            SpeedFormatter.bytesToMbps(capturedSteadyBytes, steadyDurationMs)
        }
        finalMbps to capturedLoadedPing
    }

    companion object {
        private const val CLOUDFLARE_ORIGIN = "https://speed.cloudflare.com"
        private const val CLOUDFLARE_REFERER = "https://speed.cloudflare.com/"
        private const val BROWSER_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

        private const val PING_SAMPLES = 6
        private const val LOADED_PING_INTERVAL_MS = 900L

        private const val DOWNLOAD_STREAMS = 4
        private const val DOWNLOAD_CHUNK_BYTES = 25_000_000
        private const val DOWNLOAD_WARMUP_MS = 1_500L
        private const val DOWNLOAD_DURATION_MS = 8_000L

        private const val UPLOAD_STREAMS = 4
        private const val UPLOAD_WARMUP_MS = 1_500L
        private const val UPLOAD_DURATION_MS = 8_000L

        private const val SAMPLE_BUCKET_MS = 250L
    }
}
