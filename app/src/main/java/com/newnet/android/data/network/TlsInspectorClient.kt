package com.newnet.android.data.network

import com.newnet.android.core.network.TlsAndHttpModels
import com.newnet.android.core.network.TlsCertSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.security.cert.X509Certificate
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import com.newnet.android.core.network.PingModels
import com.newnet.android.core.network.SubnetCalculator

/**
 * Pure-JVM TLS / SSL certificate inspector using SSLSocket + default HostnameVerifier.
 * Zero third-party libraries and zero extra permissions.
 */
class TlsInspectorClient {

    suspend fun inspect(rawTarget: String): Result<TlsCertSummary> = withContext(Dispatchers.IO) {
        val (host, port) = TlsAndHttpModels.parseHostAndPort(rawTarget, defaultPort = 443)
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid host or port"))

        runCatching {
            val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
            val socket = factory.createSocket() as SSLSocket
            socket.use { ssl ->
                ssl.soTimeout = 6_000
                if (SubnetCalculator.parseIpv4(host) == null && !PingModels.isIpv6Literal(host)) {
                    runCatching {
                        val params = ssl.sslParameters
                        params.serverNames = listOf(SNIHostName(host))
                        ssl.sslParameters = params
                    }
                }
                ssl.connect(InetSocketAddress(host, port), 6_000)
                ssl.startHandshake()

                val session = ssl.session
                val certs = session.peerCertificates.filterIsInstance<X509Certificate>()
                val leaf = certs.firstOrNull()
                    ?: throw IllegalStateException("No certificate returned")
                val verifier = HttpsURLConnection.getDefaultHostnameVerifier()
                val hostnameValid = verifier.verify(host, session)

                val sans = runCatching {
                    leaf.subjectAlternativeNames?.mapNotNull { entry ->
                        entry.getOrNull(1)?.toString()
                    }.orEmpty().distinct().take(12)
                }.getOrDefault(emptyList())

                val expiryMs = leaf.notAfter.time
                TlsCertSummary(
                    host = host,
                    port = port,
                    protocol = session.protocol,
                    cipherSuite = session.cipherSuite,
                    hostnameValid = hostnameValid,
                    subjectCn = TlsAndHttpModels.extractCnOrFirstField(leaf.subjectX500Principal.name),
                    issuer = TlsAndHttpModels.extractCnOrFirstField(leaf.issuerX500Principal.name),
                    validFromEpochMs = leaf.notBefore.time,
                    validUntilEpochMs = expiryMs,
                    daysRemaining = TlsAndHttpModels.daysUntil(expiryMs),
                    sanList = sans,
                    chainLength = certs.size,
                )
            }
        }
    }
}
