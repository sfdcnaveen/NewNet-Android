package com.newnet.android.ui.wallpapers

import android.app.Application
import android.app.WallpaperManager
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.newnet.android.NewNetApplication
import com.newnet.android.core.wallpaper.WallpaperItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class WallpapersUiState(
    val photos: List<WallpaperItem> = emptyList(),
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = true,
    val errorMessage: String? = null,
    val selectedPhoto: WallpaperItem? = null,
    val isBusy: Boolean = false,
    val actionStatus: String? = null,
    val pendingSystemIntent: Intent? = null,
)

class WallpaperViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = (application as NewNetApplication).wallpaperRepository
    private val _uiState = MutableStateFlow(WallpapersUiState())
    val uiState: StateFlow<WallpapersUiState> = _uiState.asStateFlow()

    init {
        loadInitial()
    }

    fun loadInitial() {
        if (_uiState.value.isLoading) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            repo.fetchPage(offset = 0)
                .onSuccess { page ->
                    _uiState.value = _uiState.value.copy(
                        photos = page.photos,
                        hasMore = page.hasMore,
                        isLoading = false,
                        errorMessage = null,
                    )
                }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        errorMessage = err.message ?: "Failed to load wallpapers",
                    )
                }
        }
    }

    fun refresh() {
        if (_uiState.value.isRefreshing) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isRefreshing = true, errorMessage = null)
            repo.fetchPage(offset = 0)
                .onSuccess { page ->
                    _uiState.value = _uiState.value.copy(
                        photos = page.photos,
                        hasMore = page.hasMore,
                        isRefreshing = false,
                        errorMessage = null,
                    )
                }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(
                        isRefreshing = false,
                        errorMessage = err.message ?: "Failed to refresh",
                    )
                }
        }
    }

    fun loadMore() {
        val current = _uiState.value
        if (current.isLoading || current.isLoadingMore || !current.hasMore) return
        viewModelScope.launch {
            _uiState.value = current.copy(isLoadingMore = true)
            repo.fetchPage(offset = current.photos.size)
                .onSuccess { page ->
                    val existingIds = current.photos.map { it.id }.toSet()
                    val appended = page.photos.filter { it.id !in existingIds }
                    _uiState.value = _uiState.value.copy(
                        photos = current.photos + appended,
                        hasMore = page.hasMore && appended.isNotEmpty(),
                        isLoadingMore = false,
                    )
                }
                .onFailure {
                    _uiState.value = _uiState.value.copy(isLoadingMore = false)
                }
        }
    }

    fun openPreview(item: WallpaperItem) {
        _uiState.value = _uiState.value.copy(selectedPhoto = item, actionStatus = null)
    }

    fun clearActionStatus() {
        if (_uiState.value.actionStatus != null) {
            _uiState.value = _uiState.value.copy(actionStatus = null)
        }
    }

    fun closePreview() {
        _uiState.value = _uiState.value.copy(
            selectedPhoto = null,
            actionStatus = null,
            isBusy = false,
            pendingSystemIntent = null,
        )
    }

    fun onSystemIntentLaunched() {
        _uiState.value = _uiState.value.copy(pendingSystemIntent = null)
    }

    fun setWithSystemWallpaperPicker(item: WallpaperItem) {
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isBusy = true, actionStatus = null)
            repo.prepareForSystemWallpaper(item)
                .onSuccess { prepared ->
                    val app = getApplication<Application>()
                    val manager = WallpaperManager.getInstance(app)
                    val intent = runCatching {
                        manager.getCropAndSetWallpaperIntent(prepared.contentUri).apply {
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                    }.getOrElse {
                        Intent(Intent.ACTION_ATTACH_DATA).apply {
                            addCategory(Intent.CATEGORY_DEFAULT)
                            setDataAndType(prepared.contentUri, prepared.mimeType)
                            putExtra("mimeType", prepared.mimeType)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                    }
                    _uiState.value = _uiState.value.copy(
                        isBusy = false,
                        pendingSystemIntent = intent,
                    )
                }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(
                        isBusy = false,
                        actionStatus = err.message ?: "Failed to prepare wallpaper",
                    )
                }
        }
    }

    fun saveToGallery(item: WallpaperItem) {
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isBusy = true, actionStatus = null)
            repo.saveToGallery(item)
                .onSuccess {
                    _uiState.value = _uiState.value.copy(
                        isBusy = false,
                        actionStatus = "Saved to Pictures/NewNet Wallpapers",
                    )
                }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(
                        isBusy = false,
                        actionStatus = err.message ?: "Failed to save",
                    )
                }
        }
    }
}
