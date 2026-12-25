package com.newnet.android.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.newnet.android.core.network.ConnectivityEvent
import com.newnet.android.core.network.ConnectivityEventLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Zero-polling, event-driven network connectivity monitor backed by Android's
 * ConnectivityManager.NetworkCallback. Also keeps a small in-memory ring buffer
 * of connectivity transitions while the process is alive.
 */
class NetworkConnectivityMonitor(context: Context) {
    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _isOnline = MutableStateFlow(checkCurrentlyOnline())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _events = MutableStateFlow<List<ConnectivityEvent>>(emptyList())
    val events: StateFlow<List<ConnectivityEvent>> = _events.asStateFlow()

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            updateState()
        }

        override fun onLost(network: Network) {
            updateState()
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            val online = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            _isOnline.value = online
            recordEvent(networkCapabilities, online)
        }
    }

    init {
        val cm = connectivityManager
        val initialCaps = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        if (initialCaps != null) {
            val online = initialCaps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                initialCaps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            recordEvent(initialCaps, online)
        } else {
            recordOfflineEvent()
        }
        runCatching {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            connectivityManager?.registerNetworkCallback(request, callback)
        }
    }

    private fun updateState() {
        val cm = connectivityManager ?: return
        val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val online = caps != null &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        _isOnline.value = online
        if (caps != null) {
            recordEvent(caps, online)
        } else {
            recordOfflineEvent()
        }
    }

    private fun recordEvent(caps: NetworkCapabilities, online: Boolean) {
        val transport = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            else -> "Network"
        }
        val portal = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)
        val vpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) ||
            !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
        val summary = buildString {
            append(transport)
            when {
                portal -> append(" · Login portal")
                online -> append(" · Online")
                else -> append(" · No internet")
            }
            if (vpn && transport != "VPN") append(" · VPN")
        }
        _events.value = ConnectivityEventLog.append(
            _events.value,
            ConnectivityEvent(
                timestampEpochMs = System.currentTimeMillis(),
                summary = summary,
                isOnline = online,
                isVpnActive = vpn,
            ),
        )
    }

    private fun recordOfflineEvent() {
        _events.value = ConnectivityEventLog.append(
            _events.value,
            ConnectivityEvent(
                timestampEpochMs = System.currentTimeMillis(),
                summary = "Offline",
                isOnline = false,
            ),
        )
    }

    fun clearEvents() {
        _events.value = emptyList()
    }

    fun checkCurrentlyOnline(): Boolean {
        val cm = connectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }
}
