package com.newnet.android.ui.dns

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.newnet.android.NewNetApplication
import com.newnet.android.core.network.DnsBenchmarkResult
import com.newnet.android.core.network.DnsHijackReport
import com.newnet.android.core.network.DnsLookupResult
import com.newnet.android.core.network.DnsModels
import com.newnet.android.core.network.DnsRecordType
import com.newnet.android.core.network.DnsResolverPreset
import com.newnet.android.core.network.FriendlyNetworkError
import com.newnet.android.data.network.DnsClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DnsUiState(
    val isOnline: Boolean = true,
    val benchmarking: Boolean = false,
    val benchmarkResults: List<DnsBenchmarkResult> = emptyList(),
    val lookupDomain: String = "example.com",
    val lookupType: DnsRecordType = DnsRecordType.A,
    val lookupResolver: DnsResolverPreset = DnsModels.JSON_CAPABLE_RESOLVERS.first(),
    val lookupBusy: Boolean = false,
    val lookupResult: DnsLookupResult? = null,
    val lookupError: String? = null,
    val hijackDomain: String = "example.com",
    val hijackBusy: Boolean = false,
    val hijackReport: DnsHijackReport? = null,
    val hijackError: String? = null,
)

class DnsViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as NewNetApplication
    private val client = DnsClient()
    private val formState = MutableStateFlow(DnsUiState(isOnline = app.connectivityMonitor.checkCurrentlyOnline()))

    val uiState: StateFlow<DnsUiState> = combine(
        formState,
        app.connectivityMonitor.isOnline,
    ) { form, online ->
        form.copy(
            isOnline = online,
            lookupError = if (!online) null else form.lookupError,
            hijackError = if (!online) null else form.hijackError,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DnsUiState(isOnline = app.connectivityMonitor.checkCurrentlyOnline()),
    )

    fun runBenchmark() {
        if (!app.connectivityMonitor.checkCurrentlyOnline() || formState.value.benchmarking) return
        viewModelScope.launch {
            formState.value = formState.value.copy(benchmarking = true)
            val results = client.benchmarkAll()
            formState.value = formState.value.copy(benchmarking = false, benchmarkResults = results)
        }
    }

    fun resetBenchmark() {
        if (formState.value.benchmarking) return
        formState.value = formState.value.copy(benchmarkResults = emptyList())
    }

    fun setLookupDomain(value: String) {
        formState.value = formState.value.copy(lookupDomain = value, lookupError = null)
    }

    fun setLookupType(type: DnsRecordType) {
        formState.value = formState.value.copy(lookupType = type, lookupError = null)
    }

    fun setLookupResolver(resolver: DnsResolverPreset) {
        formState.value = formState.value.copy(lookupResolver = resolver, lookupError = null)
    }

    fun runLookup() {
        if (!app.connectivityMonitor.checkCurrentlyOnline() || formState.value.lookupBusy) return
        val current = formState.value
        val normalized = DnsModels.normalizeDomain(current.lookupDomain)
        if (normalized == null) {
            formState.value = current.copy(lookupError = "Enter a valid domain", lookupResult = null)
            return
        }
        viewModelScope.launch {
            formState.value = current.copy(lookupDomain = normalized, lookupBusy = true, lookupError = null)
            client.lookupJson(normalized, current.lookupType, current.lookupResolver)
                .onSuccess { res ->
                    formState.value = formState.value.copy(lookupBusy = false, lookupResult = res, lookupError = null)
                }
                .onFailure { err ->
                    formState.value = formState.value.copy(
                        lookupBusy = false,
                        lookupResult = null,
                        lookupError = FriendlyNetworkError.from(err),
                    )
                }
        }
    }

    fun setHijackDomain(value: String) {
        formState.value = formState.value.copy(hijackDomain = value, hijackError = null)
    }

    fun runHijackCheck() {
        if (!app.connectivityMonitor.checkCurrentlyOnline() || formState.value.hijackBusy) return
        val current = formState.value
        val normalized = DnsModels.normalizeDomain(current.hijackDomain)
        if (normalized == null) {
            formState.value = current.copy(hijackError = "Enter a valid domain", hijackReport = null)
            return
        }
        viewModelScope.launch {
            formState.value = current.copy(hijackDomain = normalized, hijackBusy = true, hijackError = null)
            client.checkHijack(normalized)
                .onSuccess { report ->
                    formState.value = formState.value.copy(hijackBusy = false, hijackReport = report, hijackError = null)
                }
                .onFailure { err ->
                    formState.value = formState.value.copy(
                        hijackBusy = false,
                        hijackReport = null,
                        hijackError = FriendlyNetworkError.from(err),
                    )
                }
        }
    }
}
