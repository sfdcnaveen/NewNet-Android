package com.newnet.android.data.network

import com.newnet.android.core.network.SpeedFormatter
import com.newnet.android.core.network.SpeedTestStats
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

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
    val downloadMbps: Double = 0.0,
    val uploadMbps: Double = 0.0,
    val progress: Float = 0f,
    val liveMbps: Double = 0.0,
    val errorMessage: String? = null,
)

/**
 * Repeatable HTTPS speed test engine modelled after Cloudflare Speed Test / Ookla methodology:
 * - Ping & Jitter: 1 warm-up request (discarded) + 6 sequential keep-alive requests, median + jitter.
 * - Download: 4 concurrent HTTPS streams over a sustained 6s window (first 1.2s discarded as TCP slow-start warm-up),
 *   sampled into 250ms buckets with a 15% trimmed mean.
 * - Upload: 3 concurrent HTTPS POST streams over a sustained 5.5s window (first 1.0s discarded),
 *   counting bytes ONLY after HTTP 200 OK is returned so OS socket buffers cannot inflate results.
 */
class SpeedTestClient(
    private val httpClient: OkHttpClient = HttpClientProvider.speedTestClient,
) {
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
                progress = 0.14f,
                liveMbps = 0.0,
            )
            onUpdate(state)

            val download = measureSustainedDownload { fraction, live ->
                onUpdate(
                    state.copy(
                        progress = 0.14f + (fraction * 0.46f),
                        liveMbps = live,
                        downloadMbps = live,
                    ),
                )
            }
            state = state.copy(
                downloadMbps = download,
                phase = SpeedTestPhase.UPLOAD,
                progress = 0.60f,
                liveMbps = 0.0,
            )
            onUpdate(state)

            val upload = measureSustainedUpload { fraction, live ->
                onUpdate(
                    state.copy(
                        progress = 0.60f + (fraction * 0.40f),
                        liveMbps = live,
                        uploadMbps = live,
                    ),
                )
            }
            val finalState = state.copy(
                phase = SpeedTestPhase.DONE,
                uploadMbps = upload,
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
                errorMessage = e.message ?: "Speed test failed",
            )
            onUpdate(failed)
            failed
        }
    }

    private suspend fun measurePingAndJitter(): Pair<Long, Long> {
        fun pingRequest() = Request.Builder()
            .url("https://speed.cloudflare.com/__down?bytes=0&t=${System.nanoTime()}")
            .header("Cache-Control", "no-store")
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Referer", CLOUDFLARE_REFERER)
            .header("Accept", "*/*")
            .get()
            .build()

        // Warm-up DNS + TLS + HTTP/2 connection (discarded)
        httpClient.newCall(pingRequest()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Ping HTTP ${response.code}")
            response.body.bytes()
        }

        val samples = mutableListOf<Long>()
        repeat(PING_SAMPLES) {
            currentCoroutineContext().ensureActive()
            val startNs = System.nanoTime()
            httpClient.newCall(pingRequest()).execute().use { response ->
                if (!response.isSuccessful) throw IOException("Ping HTTP ${response.code}")
                response.body.bytes()
            }
            val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
            samples.add(elapsedMs)
            delay(80L)
        }
        return SpeedTestStats.medianLong(samples) to SpeedTestStats.jitterMs(samples)
    }

    private suspend fun measureSustainedDownload(
        onProgress: (fraction: Float, mbps: Double) -> Unit,
    ): Double = coroutineScope {
        val stop = AtomicBoolean(false)
        val totalBytes = AtomicLong(0L)
        val steadyBytes = AtomicLong(0L)
        val useFallback = AtomicBoolean(false)
        val firstError = java.util.concurrent.atomic.AtomicReference<Throwable?>(null)
        val startNs = System.nanoTime()
        val warmupNs = DOWNLOAD_WARMUP_MS * 1_000_000L
        val durationNs = DOWNLOAD_DURATION_MS * 1_000_000L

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

                    try {
                        httpClient.newCall(req).execute().use { response ->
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
                        if (!useFallback.get()) {
                            useFallback.set(true)
                        } else {
                            firstError.compareAndSet(null, e)
                            break
                        }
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
                onProgress(fraction, if (bucketRates.isNotEmpty()) SpeedTestStats.trimmedMean(bucketRates) else bucketMbps)
            } else {
                val elapsedMs = (elapsedNs / 1_000_000L).coerceAtLeast(1L)
                onProgress(fraction, SpeedFormatter.bytesToMbps(totalBytes.get(), elapsedMs))
            }

            if (elapsedNs >= durationNs) break
        }

        stop.set(true)
        workers.awaitAll()

        if (totalBytes.get() == 0L) {
            throw (firstError.get() ?: IOException("Download failed"))
        }

        if (bucketRates.isNotEmpty()) {
            SpeedTestStats.trimmedMean(bucketRates)
        } else {
            val steadyMs = ((DOWNLOAD_DURATION_MS - DOWNLOAD_WARMUP_MS)).coerceAtLeast(1L)
            SpeedFormatter.bytesToMbps(steadyBytes.get(), steadyMs)
        }
    }

    private suspend fun measureSustainedUpload(
        onProgress: (fraction: Float, mbps: Double) -> Unit,
    ): Double = coroutineScope {
        val stop = AtomicBoolean(false)
        val confirmedTotalBytes = AtomicLong(0L)
        val confirmedSteadyBytes = AtomicLong(0L)
        val firstError = java.util.concurrent.atomic.AtomicReference<Throwable?>(null)
        val payload = ByteArray(UPLOAD_CHUNK_BYTES) // reused immutable zeroed buffer
        val mediaType = "application/octet-stream".toMediaType()
        val startNs = System.nanoTime()
        val warmupNs = UPLOAD_WARMUP_MS * 1_000_000L
        val durationNs = UPLOAD_DURATION_MS * 1_000_000L

        val workers = List(UPLOAD_STREAMS) {
            async(Dispatchers.IO) {
                while (!stop.get() && isActive) {
                    val reqStartNs = System.nanoTime()
                    val body = payload.toRequestBody(mediaType)
                    val req = Request.Builder()
                        .url("https://speed.cloudflare.com/__up?t=$reqStartNs")
                        .header("User-Agent", BROWSER_USER_AGENT)
                        .header("Origin", CLOUDFLARE_ORIGIN)
                        .header("Referer", CLOUDFLARE_REFERER)
                        .header("Accept", "*/*")
                        .post(body)
                        .build()

                    try {
                        httpClient.newCall(req).execute().use { response ->
                            if (!response.isSuccessful) {
                                throw IOException("Upload HTTP ${response.code}")
                            }
                            response.body.bytes()
                        }
                        // Only count bytes AFTER HTTP 200 OK confirms server received the full chunk.
                        confirmedTotalBytes.addAndGet(UPLOAD_CHUNK_BYTES.toLong())
                        val reqEndNs = System.nanoTime()
                        if (reqEndNs - startNs >= warmupNs) {
                            confirmedSteadyBytes.addAndGet(UPLOAD_CHUNK_BYTES.toLong())
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        firstError.compareAndSet(null, e)
                        break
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
                val steadyMs = ((nowNs - startNs - warmupNs) / 1_000_000L).coerceAtLeast(1L)
                val currentSteady = confirmedSteadyBytes.get()
                val avgMbps = SpeedFormatter.bytesToMbps(currentSteady, steadyMs)

                val deltaBytes = (currentSteady - lastSteadyBytes).coerceAtLeast(0L)
                val deltaMs = ((nowNs - lastSampleNs) / 1_000_000L).coerceAtLeast(1L)
                if (deltaBytes > 0L) {
                    bucketRates.add(SpeedFormatter.bytesToMbps(deltaBytes, deltaMs))
                    lastSteadyBytes = currentSteady
                    lastSampleNs = nowNs
                }
                onProgress(fraction, avgMbps)
            } else {
                val elapsedMs = (elapsedNs / 1_000_000L).coerceAtLeast(1L)
                onProgress(fraction, SpeedFormatter.bytesToMbps(confirmedTotalBytes.get(), elapsedMs))
            }

            if (elapsedNs >= durationNs) break
        }

        stop.set(true)
        workers.awaitAll()

        if (confirmedTotalBytes.get() == 0L) {
            throw (firstError.get() ?: IOException("Upload failed"))
        }

        val actualSteadyMs = ((System.nanoTime() - startNs - warmupNs) / 1_000_000L).coerceAtLeast(1L)
        SpeedFormatter.bytesToMbps(confirmedSteadyBytes.get(), actualSteadyMs)
    }

    companion object {
        private const val CLOUDFLARE_ORIGIN = "https://speed.cloudflare.com"
        private const val CLOUDFLARE_REFERER = "https://speed.cloudflare.com/"
        private const val BROWSER_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

        private const val PING_SAMPLES = 6
        private const val DOWNLOAD_STREAMS = 4
        private const val DOWNLOAD_CHUNK_BYTES = 25_000_000
        private const val DOWNLOAD_WARMUP_MS = 1_200L
        private const val DOWNLOAD_DURATION_MS = 6_000L

        private const val UPLOAD_STREAMS = 3
        private const val UPLOAD_CHUNK_BYTES = 1_000_000
        private const val UPLOAD_WARMUP_MS = 1_000L
        private const val UPLOAD_DURATION_MS = 5_500L

        private const val SAMPLE_BUCKET_MS = 250L
    }
}
