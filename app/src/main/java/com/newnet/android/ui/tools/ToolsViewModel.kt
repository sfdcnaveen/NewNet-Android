package com.newnet.android.ui.tools

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.newnet.android.NewNetApplication
import com.newnet.android.core.network.EndpointCheckStatus
import com.newnet.android.core.network.FriendlyNetworkError
import com.newnet.android.core.network.HttpProbeResult
import com.newnet.android.core.network.PingMethod
import com.newnet.android.core.network.PingModels
import com.newnet.android.core.network.PingSample
import com.newnet.android.core.network.RdapModels
import com.newnet.android.core.network.RdapResult
import com.newnet.android.core.network.SavedEndpoint
import com.newnet.android.core.network.SubnetCalculator
import com.newnet.android.core.network.SubnetInfo
import com.newnet.android.core.network.TlsAndHttpModels
import com.newnet.android.core.network.TlsCertSummary
import com.newnet.android.core.network.TracerouteHop
import com.newnet.android.data.network.HttpsProbeClient
import com.newnet.android.data.network.PingAndTraceRunner
import com.newnet.android.data.network.RdapClient
import com.newnet.android.data.network.TlsInspectorClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

enum class ToolsSection(val label: String) {
    PROBE("Probe"),
    TLS_WEB("TLS & Web"),
    LOOKUP("Lookup"),
}

data class ToolsUiState(
    val section: ToolsSection = ToolsSection.PROBE,
    val isOnline: Boolean = true,

    // Ping
    val pingHost: String = "1.1.1.1",
    val pingMethod: PingMethod = PingMethod.ICMP,
    val pingRunning: Boolean = false,
    val pingSamples: List<PingSample> = emptyList(),
    val pingError: String? = null,

    // Traceroute
    val traceHost: String = "1.1.1.1",
    val traceRunning: Boolean = false,
    val traceHops: List<TracerouteHop> = emptyList(),
    val traceError: String? = null,

    // TLS Inspector
    val tlsTarget: String = "cloudflare.com",
    val tlsBusy: Boolean = false,
    val tlsResult: TlsCertSummary? = null,
    val tlsError: String? = null,

    // HTTPS Reachability Probe
    val probeUrl: String = "https://cloudflare.com",
    val probeBusy: Boolean = false,
    val probeResult: HttpProbeResult? = null,
    val probeError: String? = null,

    // Saved HTTPS Endpoints (manual tap)
    val savedEndpoints: List<SavedEndpoint> = emptyList(),
    val endpointStatuses: Map<String, EndpointCheckStatus> = emptyMap(),
    val checkingEndpoints: Boolean = false,

    // RDAP / WHOIS
    val rdapQuery: String = "cloudflare.com",
    val rdapBusy: Boolean = false,
    val rdapResult: RdapResult? = null,
    val rdapError: String? = null,

    // Offline Subnet Calculator
    val subnetInput: String = "192.168.1.1/24",
    val subnetResult: SubnetInfo? = SubnetCalculator.calculate("192.168.1.1/24"),
)

class ToolsViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as NewNetApplication
    private val pingRunner = PingAndTraceRunner()
    private val tlsClient = TlsInspectorClient()
    private val probeClient = HttpsProbeClient()
    private val rdapClient = RdapClient()

    private val _uiState = MutableStateFlow(
        ToolsUiState(isOnline = app.connectivityMonitor.checkCurrentlyOnline()),
    )
    val uiState: StateFlow<ToolsUiState> = _uiState.asStateFlow()

    private var pingJob: Job? = null
    private var traceJob: Job? = null

    init {
        viewModelScope.launch {
            app.connectivityMonitor.isOnline.collect { online ->
                _uiState.update { it.copy(isOnline = online) }
            }
        }
        viewModelScope.launch {
            app.settingsStore.settings.collect { settings ->
                _uiState.update { state ->
                    state.copy(savedEndpoints = settings.savedEndpoints)
                }
            }
        }
    }

    fun selectSection(section: ToolsSection) {
        _uiState.update { it.copy(section = section) }
    }

    // ---- Ping ----
    fun setPingHost(value: String) {
        _uiState.update { it.copy(pingHost = value, pingError = null) }
    }

    fun setPingMethod(method: PingMethod) {
        _uiState.update { it.copy(pingMethod = method, pingError = null) }
    }

    fun togglePing() {
        if (_uiState.value.pingRunning) {
            pingJob?.cancel()
            pingJob = null
            _uiState.update { it.copy(pingRunning = false) }
            return
        }
        if (!app.connectivityMonitor.checkCurrentlyOnline()) {
            _uiState.update { it.copy(pingError = "No internet") }
            return
        }
        val host = PingModels.normalizeHost(_uiState.value.pingHost)
        if (host == null) {
            _uiState.update { it.copy(pingError = "Enter a valid hostname or IP") }
            return
        }
        val method = _uiState.value.pingMethod
        _uiState.update { it.copy(pingHost = host, pingRunning = true, pingSamples = emptyList(), pingError = null) }
        pingJob = viewModelScope.launch {
            try {
                pingRunner.ping(host, count = 6, method = method).collect { sample ->
                    _uiState.update { it.copy(pingSamples = it.pingSamples + sample) }
                }
            } catch (_: CancellationException) {
                // Stopped by user
            } catch (e: Exception) {
                _uiState.update { it.copy(pingError = FriendlyNetworkError.from(e)) }
            } finally {
                _uiState.update { it.copy(pingRunning = false) }
            }
        }
    }

    // ---- Traceroute ----
    fun setTraceHost(value: String) {
        _uiState.update { it.copy(traceHost = value, traceError = null) }
    }

    fun toggleTrace() {
        if (_uiState.value.traceRunning) {
            traceJob?.cancel()
            traceJob = null
            _uiState.update { it.copy(traceRunning = false) }
            return
        }
        if (!app.connectivityMonitor.checkCurrentlyOnline()) {
            _uiState.update { it.copy(traceError = "No internet") }
            return
        }
        val host = PingModels.normalizeHost(_uiState.value.traceHost)
        if (host == null) {
            _uiState.update { it.copy(traceError = "Enter a valid hostname or IP") }
            return
        }
        _uiState.update { it.copy(traceHost = host, traceRunning = true, traceHops = emptyList(), traceError = null) }
        traceJob = viewModelScope.launch {
            try {
                pingRunner.traceroute(host, maxHops = 20).collect { hop ->
                    _uiState.update { it.copy(traceHops = it.traceHops + hop) }
                }
            } catch (_: CancellationException) {
                // Stopped by user
            } catch (e: Exception) {
                _uiState.update { it.copy(traceError = FriendlyNetworkError.from(e)) }
            } finally {
                _uiState.update { it.copy(traceRunning = false) }
            }
        }
    }

    // ---- TLS Inspector ----
    fun setTlsTarget(value: String) {
        _uiState.update { it.copy(tlsTarget = value, tlsError = null) }
    }

    fun inspectTls() {
        if (_uiState.value.tlsBusy) return
        if (!app.connectivityMonitor.checkCurrentlyOnline()) {
            _uiState.update { it.copy(tlsError = "No internet") }
            return
        }
        if (TlsAndHttpModels.parseHostAndPort(_uiState.value.tlsTarget) == null) {
            _uiState.update { it.copy(tlsError = "Enter a valid host or host:port") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(tlsBusy = true, tlsError = null) }
            tlsClient.inspect(_uiState.value.tlsTarget)
                .onSuccess { cert -> _uiState.update { it.copy(tlsResult = cert) } }
                .onFailure { err -> _uiState.update { it.copy(tlsResult = null, tlsError = FriendlyNetworkError.from(err)) } }
            _uiState.update { it.copy(tlsBusy = false) }
        }
    }

    // ---- HTTPS Probe ----
    fun setProbeUrl(value: String) {
        _uiState.update { it.copy(probeUrl = value, probeError = null) }
    }

    fun runProbe() {
        if (_uiState.value.probeBusy) return
        if (!app.connectivityMonitor.checkCurrentlyOnline()) {
            _uiState.update { it.copy(probeError = "No internet") }
            return
        }
        val normalized = TlsAndHttpModels.normalizeHttpsUrl(_uiState.value.probeUrl)
        if (normalized == null) {
            _uiState.update { it.copy(probeError = "Enter a valid domain or HTTPS URL") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(probeUrl = normalized, probeBusy = true, probeError = null) }
            probeClient.probe(normalized)
                .onSuccess { res -> _uiState.update { it.copy(probeResult = res) } }
                .onFailure { err -> _uiState.update { it.copy(probeResult = null, probeError = FriendlyNetworkError.from(err)) } }
            _uiState.update { it.copy(probeBusy = false) }
        }
    }

    // ---- Saved HTTPS Endpoints ----
    fun saveCurrentProbeEndpoint() {
        val url = TlsAndHttpModels.normalizeHttpsUrl(_uiState.value.probeUrl) ?: return
        val current = _uiState.value.savedEndpoints
        if (current.any { it.url.equals(url, ignoreCase = true) }) return
        if (current.size >= TlsAndHttpModels.MAX_SAVED_ENDPOINTS) return
        val label = url.removePrefix("https://").substringBefore('/')
        val next = current + SavedEndpoint(
            id = UUID.randomUUID().toString(),
            label = label,
            url = url,
        )
        viewModelScope.launch { app.settingsStore.saveEndpoints(next) }
    }

    fun removeEndpoint(id: String) {
        val next = _uiState.value.savedEndpoints.filterNot { it.id == id }
        _uiState.update { state ->
            state.copy(endpointStatuses = state.endpointStatuses - id)
        }
        viewModelScope.launch { app.settingsStore.saveEndpoints(next) }
    }

    fun checkAllEndpoints() {
        val list = _uiState.value.savedEndpoints
        if (list.isEmpty() || _uiState.value.checkingEndpoints) return
        if (!app.connectivityMonitor.checkCurrentlyOnline()) return
        viewModelScope.launch {
            _uiState.update { it.copy(checkingEndpoints = true) }
            for (ep in list) {
                val res = probeClient.probe(ep.url)
                val certDays = tlsClient.inspect(ep.url).getOrNull()?.daysRemaining
                val status = res.fold(
                    onSuccess = { p ->
                        EndpointCheckStatus(
                            endpoint = ep,
                            statusCode = p.statusCode,
                            latencyMs = p.totalMs,
                            certDaysLeft = certDays,
                            checkedAtEpochMs = System.currentTimeMillis(),
                        )
                    },
                    onFailure = { err ->
                        EndpointCheckStatus(
                            endpoint = ep,
                            error = FriendlyNetworkError.from(err),
                            certDaysLeft = certDays,
                            checkedAtEpochMs = System.currentTimeMillis(),
                        )
                    },
                )
                _uiState.update { st ->
                    st.copy(endpointStatuses = st.endpointStatuses + (ep.id to status))
                }
            }
            _uiState.update { it.copy(checkingEndpoints = false) }
        }
    }

    // ---- RDAP / WHOIS ----
    fun setRdapQuery(value: String) {
        _uiState.update { it.copy(rdapQuery = value, rdapError = null) }
    }

    fun runRdapLookup() {
        if (_uiState.value.rdapBusy) return
        if (!app.connectivityMonitor.checkCurrentlyOnline()) {
            _uiState.update { it.copy(rdapError = "No internet") }
            return
        }
        if (RdapModels.buildRdapUrl(_uiState.value.rdapQuery) == null) {
            _uiState.update { it.copy(rdapError = "Enter a valid domain or IP") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(rdapBusy = true, rdapError = null) }
            rdapClient.lookup(_uiState.value.rdapQuery)
                .onSuccess { res -> _uiState.update { it.copy(rdapResult = res) } }
                .onFailure { err -> _uiState.update { it.copy(rdapResult = null, rdapError = FriendlyNetworkError.from(err)) } }
            _uiState.update { it.copy(rdapBusy = false) }
        }
    }

    // ---- Offline Subnet Calculator ----
    fun setSubnetInput(value: String) {
        _uiState.update {
            it.copy(
                subnetInput = value,
                subnetResult = SubnetCalculator.calculate(value),
            )
        }
    }

    override fun onCleared() {
        pingJob?.cancel()
        traceJob?.cancel()
        super.onCleared()
    }
}
