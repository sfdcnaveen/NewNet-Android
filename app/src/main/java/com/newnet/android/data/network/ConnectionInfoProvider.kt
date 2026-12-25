package com.newnet.android.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import com.newnet.android.core.network.ConnectionInfo
import com.newnet.android.core.network.ConnectionInfoFormatter
import com.newnet.android.core.network.PortalStatus
import com.newnet.android.core.network.TraceInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.Inet4Address
import java.net.Inet6Address

/**
 * Reads local connection details without requesting Location/GPS or ACCESS_WIFI_STATE,
 * and performs on-demand HTTPS public trace and captive-portal checks.
 */
class ConnectionInfoProvider(
    private val context: Context,
    private val httpClient: OkHttpClient = HttpClientProvider.client,
) {

    fun snapshotLocal(): ConnectionInfo {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return ConnectionInfo()
        val network = cm.activeNetwork ?: return ConnectionInfo()
        val caps = cm.getNetworkCapabilities(network) ?: return ConnectionInfo()
        val linkProps = cm.getLinkProperties(network)

        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val isCaptivePortal = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)
        val isVpnActive = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) ||
            !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)

        val transport = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            else -> "Connected"
        }

        val linkAddresses = linkProps?.linkAddresses.orEmpty()
        val ipv4Link = linkAddresses.firstOrNull { it.address is Inet4Address && !it.address.isLoopbackAddress }
        val ipv4 = ipv4Link?.address?.hostAddress
        val ipv4Prefix = ipv4Link?.prefixLength
        val ipv6Global = linkAddresses
            .mapNotNull { it.address }
            .firstOrNull { it is Inet6Address && !it.isLoopbackAddress && !it.isLinkLocalAddress }
            ?.hostAddress
        val ipv6LinkLocal = linkAddresses
            .mapNotNull { it.address }
            .firstOrNull { it is Inet6Address && it.isLinkLocalAddress }
            ?.hostAddress?.substringBefore('%')
        val gateway = linkProps?.routes
            ?.firstOrNull { it.isDefaultRoute && it.hasGateway() }
            ?.gateway?.hostAddress
        val dns = linkProps?.dnsServers?.mapNotNull { it.hostAddress }.orEmpty()

        val downKbps = caps.linkDownstreamBandwidthKbps.takeIf { it > 0 }
        val upKbps = caps.linkUpstreamBandwidthKbps.takeIf { it > 0 }

        var linkSpeedMbps: Int? = null
        var frequencyMhz: Int? = null
        var signalDbm: Int? = null
        var wifiStandard: Int? = null

        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
            val wifiInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                caps.transportInfo as? WifiInfo
            } else {
                @Suppress("DEPRECATION")
                (context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager)?.connectionInfo
            }
            if (wifiInfo != null) {
                if (wifiInfo.linkSpeed > 0) linkSpeedMbps = wifiInfo.linkSpeed
                if (wifiInfo.frequency > 0) frequencyMhz = wifiInfo.frequency
                if (wifiInfo.rssi in -126..-1) signalDbm = wifiInfo.rssi
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    wifiStandard = wifiInfo.wifiStandard.takeIf { it > 0 }
                }
            }
        }

        return ConnectionInfo(
            isConnected = hasInternet,
            transport = if (hasInternet || isCaptivePortal) transport else "Offline",
            localIpv4 = ipv4,
            ipv4PrefixLength = ipv4Prefix,
            localIpv6 = ipv6Global,
            ipv6LinkLocal = ipv6LinkLocal,
            gateway = gateway,
            dnsServers = dns,
            linkSpeedMbps = linkSpeedMbps,
            frequencyMhz = frequencyMhz,
            signalDbm = signalDbm,
            wifiStandard = wifiStandard,
            downstreamBandwidthKbps = downKbps,
            upstreamBandwidthKbps = upKbps,
            isMetered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
            isCaptivePortal = isCaptivePortal,
            isVpnActive = isVpnActive,
        )
    }

    suspend fun fetchPublicTrace(): Result<TraceInfo> = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("https://speed.cloudflare.com/cdn-cgi/trace")
            .header("Cache-Control", "no-store")
            .get()
            .build()

        runCatching {
            httpClient.newCall(req).execute().use { response ->
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                val body = response.body.string()
                ConnectionInfoFormatter.parseCloudflareTrace(body)
            }
        }
    }

    /**
     * Checks whether the current network reaches the open internet or intercepts with a login portal
     * using HTTPS only (zero cleartext HTTP).
     */
    suspend fun checkCaptivePortal(): PortalStatus = withContext(Dispatchers.IO) {
        val local = snapshotLocal()
        if (local.isCaptivePortal) return@withContext PortalStatus.CAPTIVE_PORTAL

        val probeClient = httpClient.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
        val req = Request.Builder()
            .url("https://cp.cloudflare.com/generate_204")
            .header("Cache-Control", "no-store")
            .get()
            .build()

        runCatching {
            probeClient.newCall(req).execute().use { response ->
                when (response.code) {
                    204 -> PortalStatus.REAL_INTERNET
                    in 300..399 -> PortalStatus.CAPTIVE_PORTAL
                    else -> if (response.isSuccessful) PortalStatus.REAL_INTERNET else PortalStatus.CAPTIVE_PORTAL
                }
            }
        }.getOrElse {
            if (local.isCaptivePortal) PortalStatus.CAPTIVE_PORTAL else PortalStatus.NO_INTERNET
        }
    }
}
