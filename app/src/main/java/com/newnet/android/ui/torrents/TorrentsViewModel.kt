package com.newnet.android.ui.torrents

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.newnet.android.NewNetApplication
import com.newnet.android.data.local.TorrentEntity
import com.newnet.android.service.TorrentService
import com.newnet.android.service.TorrentSessionStats
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TorrentsFormState(
    val magnetInput: String = "",
    val sequential: Boolean = false,
    val autoStopSeeding: Boolean = true,
    val errorMessage: String? = null,
    val infoMessage: String? = null,
)

data class TorrentsUiState(
    val form: TorrentsFormState = TorrentsFormState(),
    val items: List<TorrentEntity> = emptyList(),
    val sessionStats: TorrentSessionStats = TorrentSessionStats(),
)

class TorrentsViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = (application as NewNetApplication).torrentRepository
    private val formState = MutableStateFlow(TorrentsFormState())

    val uiState: StateFlow<TorrentsUiState> = combine(
        formState,
        repo.torrents,
        TorrentService.sessionStats,
    ) { form, items, stats ->
        TorrentsUiState(form = form, items = items, sessionStats = stats)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TorrentsUiState(),
    )

    fun setMagnetInput(value: String) {
        formState.value = formState.value.copy(magnetInput = value, errorMessage = null, infoMessage = null)
    }

    fun setSequential(enabled: Boolean) {
        formState.value = formState.value.copy(sequential = enabled)
    }

    fun setAutoStopSeeding(enabled: Boolean) {
        formState.value = formState.value.copy(autoStopSeeding = enabled)
    }

    fun addMagnet() {
        val form = formState.value
        if (form.magnetInput.isBlank()) return
        viewModelScope.launch {
            repo.addMagnet(form.magnetInput, form.sequential, form.autoStopSeeding)
                .onSuccess {
                    formState.value = form.copy(magnetInput = "", errorMessage = null, infoMessage = null)
                }
                .onFailure { err ->
                    formState.value = form.copy(errorMessage = err.message ?: "Invalid magnet link")
                }
        }
    }

    fun addMagnetDirect(magnetUri: String) {
        val form = formState.value
        viewModelScope.launch {
            repo.addMagnet(magnetUri, form.sequential, form.autoStopSeeding)
                .onSuccess {
                    formState.value = form.copy(errorMessage = null, infoMessage = "Torrent added")
                }
                .onFailure { err ->
                    formState.value = form.copy(magnetInput = magnetUri, errorMessage = err.message)
                }
        }
    }

    fun addTorrentFile(uri: Uri) {
        val form = formState.value
        viewModelScope.launch {
            repo.addTorrentFile(uri, form.sequential, form.autoStopSeeding)
                .onSuccess {
                    formState.value = form.copy(errorMessage = null, infoMessage = "Torrent added")
                }
                .onFailure { err ->
                    formState.value = form.copy(errorMessage = err.message ?: "Unable to read .torrent file")
                }
        }
    }

    fun togglePause(infoHash: String) {
        viewModelScope.launch { repo.togglePause(infoHash) }
    }

    fun toggleSequential(entity: TorrentEntity) {
        viewModelScope.launch { repo.setSequential(entity.infoHash, !entity.sequential) }
    }

    fun removeTorrent(infoHash: String, deleteFiles: Boolean) {
        viewModelScope.launch { repo.removeTorrent(infoHash, deleteFiles) }
    }

    fun clearFinished() {
        viewModelScope.launch { repo.clearFinished() }
    }

    fun getOpenTarget(entity: TorrentEntity): Pair<Uri, String>? = repo.getPrimaryOpenUri(entity)

    fun saveToDownloads(entity: TorrentEntity) {
        viewModelScope.launch {
            repo.exportToDownloads(entity)
                .onSuccess { count ->
                    formState.value = formState.value.copy(
                        infoMessage = if (count == 1) "Saved to Downloads" else "Saved $count files to Downloads",
                        errorMessage = null,
                    )
                }
                .onFailure { err ->
                    formState.value = formState.value.copy(
                        errorMessage = err.message ?: "Save failed",
                        infoMessage = null,
                    )
                }
        }
    }
}
