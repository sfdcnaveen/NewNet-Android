package com.newnet.android.data.network

import com.newnet.android.core.network.FriendlyNetworkError
import com.newnet.android.core.network.PingMethod
import com.newnet.android.core.network.PingModels
import com.newnet.android.core.network.PingSample
import com.newnet.android.core.network.TracerouteHop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Zero-permission, zero-root ping and traceroute engine:
 * - ICMP via Android's built-in /system/bin/ping (or ping6) invoked with explicit ProcessBuilder args (no shell).
 * - Pure-JVM TCP 443 connect latency fallback when carriers or OEM ROMs block ICMP.
 */
class PingAndTraceRunner {

    fun ping(
        host: String,
        count: Int = 5,
        method: PingMethod = PingMethod.ICMP,
    ): Flow<PingSample> = flow {
        val safeHost = PingModels.normalizeHost(host)
            ?: throw IllegalArgumentException("Invalid host")
        val clampedCount = count.coerceIn(1, 20)

        if (method == PingMethod.TCP_443) {
            for (seq in 1..clampedCount) {
                if (!currentCoroutineContext().isActive) break
                emit(tcpPingOnce(safeHost, seq, port = 443))
                if (seq < clampedCount) delay(450L)
            }
            return@flow
        }

        val binary = if (PingModels.isIpv6Literal(safeHost)) "/system/bin/ping6" else "/system/bin/ping"
        val cmd = listOf(binary, "-c", clampedCount.toString(), "-W", "2", safeHost)
        val process = runCatching {
            ProcessBuilder(cmd).redirectErrorStream(true).start()
        }.getOrNull()

        if (process == null) {
            // Fallback cleanly if ping binary is unavailable on this ROM
            for (seq in 1..clampedCount) {
                if (!currentCoroutineContext().isActive) break
                emit(tcpPingOnce(safeHost, seq, port = 443))
                if (seq < clampedCount) delay(450L)
            }
            return@flow
        }

        var seq = 0
        try {
            BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                while (currentCoroutineContext().isActive) {
                    val line = reader.readLine() ?: break
                    val parsed = PingModels.parsePingLine(line, seq + 1, safeHost)
                    if (parsed != null) {
                        seq++
                        emit(parsed)
                    }
                }
            }
            process.waitFor()
        } finally {
            process.destroy()
        }

        if (seq == 0 && currentCoroutineContext().isActive) {
            emit(
                PingSample(
                    seq = 1,
                    host = safeHost,
                    latencyMs = null,
                    method = PingMethod.ICMP,
                    error = "No ICMP reply (try TCP 443)",
                ),
            )
        }
    }.flowOn(Dispatchers.IO)

    fun traceroute(
        host: String,
        maxHops: Int = 20,
    ): Flow<TracerouteHop> = flow {
        val safeHost = PingModels.normalizeHost(host)
            ?: throw IllegalArgumentException("Invalid host")
        val targetIp = runCatching {
            java.net.InetAddress.getByName(safeHost).hostAddress
        }.getOrNull()
        val binary = if (PingModels.isIpv6Literal(safeHost)) "/system/bin/ping6" else "/system/bin/ping"
        val limit = maxHops.coerceIn(1, 30)

        for (ttl in 1..limit) {
            if (!currentCoroutineContext().isActive) break
            val cmd = listOf(binary, "-c", "1", "-t", ttl.toString(), "-W", "2", safeHost)
            val output = runCatching {
                val proc = ProcessBuilder(cmd).redirectErrorStream(true).start()
                try {
                    val text = proc.inputStream.bufferedReader().use { it.readText() }
                    proc.waitFor()
                    text
                } finally {
                    proc.destroy()
                }
            }.getOrDefault("")

            val hop = PingModels.parseHopFromPingOutput(output, ttl)
            emit(hop)

            if (hop.address != null &&
                (hop.address == safeHost || (targetIp != null && hop.address == targetIp))
            ) {
                break
            }
        }
    }.flowOn(Dispatchers.IO)

    private fun tcpPingOnce(host: String, seq: Int, port: Int): PingSample {
        return runCatching {
            Socket().use { socket ->
                val startNs = System.nanoTime()
                socket.connect(InetSocketAddress(host, port), 3_000)
                val ms = (System.nanoTime() - startNs) / 1_000_000.0
                PingSample(
                    seq = seq,
                    host = host,
                    latencyMs = ms,
                    method = PingMethod.TCP_443,
                )
            }
        }.getOrElse { err ->
            PingSample(
                seq = seq,
                host = host,
                latencyMs = null,
                method = PingMethod.TCP_443,
                error = FriendlyNetworkError.from(err),
            )
        }
    }
}
