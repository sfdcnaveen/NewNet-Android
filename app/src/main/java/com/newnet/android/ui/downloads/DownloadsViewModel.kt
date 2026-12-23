package com.newnet.android.ui.downloads

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.newnet.android.NewNetApplication
import com.newnet.android.core.download.AudioQualityPreset
import com.newnet.android.core.download.DownloadFormat
import com.newnet.android.core.download.MediaInfoSummary
import com.newnet.android.core.download.SealDownloadOptions
import com.newnet.android.core.download.SubtitleFormat
import com.newnet.android.core.download.TrimRange
import com.newnet.android.core.download.VideoCodecPreset
import com.newnet.android.core.download.VideoResolution
import com.newnet.android.data.local.CommandTemplateEntity
import com.newnet.android.data.local.DownloadEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class TrimPreset(val label: String) {
    FULL("Full"),
    FIRST_30S("30s"),
    FIRST_60S("60s"),
    CUSTOM("Custom"),
}

data class DownloadsFormState(
    val urlInput: String = "",
    val selectedFormat: DownloadFormat = DownloadFormat.VIDEO,
    val trimPreset: TrimPreset = TrimPreset.FULL,
    val customStart: String = "00:00",
    val customEnd: String = "00:30",
    val options: SealDownloadOptions = SealDownloadOptions(),
    val showOptionsSheet: Boolean = false,
    val showTemplateDialog: Boolean = false,
    val isFetchingInfo: Boolean = false,
    val fetchedInfo: MediaInfoSummary? = null,
    val errorMessage: String? = null,
    val infoMessage: String? = null,
    val showInstallYtDlpDialog: Boolean = false,
    val isInstallingYtDlp: Boolean = false,
    val installYtDlpProgress: Float = 0f,
    val installYtDlpError: String? = null,
)

private enum class PendingYtDlpAction {
    DOWNLOAD,
    INFO,
}

data class DownloadsUiState(
    val form: DownloadsFormState = DownloadsFormState(),
    val items: List<DownloadEntity> = emptyList(),
    val templates: List<CommandTemplateEntity> = emptyList(),
)

class DownloadsViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = (application as NewNetApplication).downloadRepository
    private val formState = MutableStateFlow(DownloadsFormState())
    private var pendingAction: PendingYtDlpAction? = null

    val uiState: StateFlow<DownloadsUiState> = combine(
        formState,
        repo.downloads,
        repo.templates,
    ) { form, list, templates ->
        DownloadsUiState(form = form, items = list, templates = templates)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DownloadsUiState(),
    )

    fun setUrl(url: String) {
        val current = formState.value
        val clearFetched = url.trim() != current.urlInput.trim()
        formState.value = current.copy(
            urlInput = url,
            errorMessage = null,
            infoMessage = null,
            fetchedInfo = if (clearFetched) null else current.fetchedInfo,
            options = if (clearFetched) current.options.copy(formatIdOverride = "") else current.options,
        )
    }

    fun setFormat(format: DownloadFormat) {
        val nextPreset = if (format == DownloadFormat.RINGTONE && formState.value.trimPreset == TrimPreset.FULL) {
            TrimPreset.FIRST_30S
        } else {
            formState.value.trimPreset
        }
        formState.value = formState.value.copy(
            selectedFormat = format,
            trimPreset = nextPreset,
            errorMessage = null,
            options = formState.value.options.copy(formatIdOverride = ""),
        )
    }

    fun setTrimPreset(preset: TrimPreset) {
        formState.value = formState.value.copy(trimPreset = preset, errorMessage = null)
    }

    fun setCustomStart(value: String) {
        formState.value = formState.value.copy(customStart = value, errorMessage = null)
    }

    fun setCustomEnd(value: String) {
        formState.value = formState.value.copy(customEnd = value, errorMessage = null)
    }

    fun setOptionsSheetVisible(visible: Boolean) {
        formState.value = formState.value.copy(showOptionsSheet = visible)
    }

    fun setTemplateDialogVisible(visible: Boolean) {
        formState.value = formState.value.copy(showTemplateDialog = visible)
    }

    fun updateOptions(transform: (SealDownloadOptions) -> SealDownloadOptions) {
        formState.value = formState.value.copy(options = transform(formState.value.options))
    }

    fun setResolution(resolution: VideoResolution) = updateOptions {
        it.copy(resolution = resolution, formatIdOverride = "")
    }

    fun setCodecPreset(preset: VideoCodecPreset) = updateOptions {
        it.copy(videoCodecPreset = preset)
    }

    fun setAudioQuality(quality: AudioQualityPreset) = updateOptions {
        it.copy(audioQuality = quality)
    }

    fun setSubtitleFormat(format: SubtitleFormat) = updateOptions {
        it.copy(subtitleFormat = format)
    }

    fun selectFormatId(formatId: String) = updateOptions {
        it.copy(formatIdOverride = if (it.formatIdOverride == formatId) "" else formatId)
    }

    fun toggleSponsorBlockCategory(category: String) = updateOptions { opts ->
        val current = opts.sponsorBlockCategories
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toMutableSet()
        if (category in current) current.remove(category) else current.add(category)
        opts.copy(sponsorBlockCategories = current.joinToString(","))
    }

    fun dismissInstallYtDlpDialog() {
        if (formState.value.isInstallingYtDlp) return
        pendingAction = null
        formState.value = formState.value.copy(
            showInstallYtDlpDialog = false,
            installYtDlpError = null,
            installYtDlpProgress = 0f,
        )
    }

    fun installYtDlpAndContinue() {
        if (formState.value.isInstallingYtDlp) return
        viewModelScope.launch {
            formState.value = formState.value.copy(
                isInstallingYtDlp = true,
                installYtDlpProgress = 0f,
                installYtDlpError = null,
            )
            repo.installYtDlp { progress ->
                formState.value = formState.value.copy(installYtDlpProgress = progress)
            }.onSuccess { version ->
                val action = pendingAction
                pendingAction = null
                formState.value = formState.value.copy(
                    isInstallingYtDlp = false,
                    showInstallYtDlpDialog = false,
                    installYtDlpProgress = 1f,
                    installYtDlpError = null,
                    infoMessage = "yt-dlp $version installed",
                )
                when (action) {
                    PendingYtDlpAction.DOWNLOAD -> startDownload()
                    PendingYtDlpAction.INFO -> fetchMediaInfo()
                    null -> Unit
                }
            }.onFailure { err ->
                formState.value = formState.value.copy(
                    isInstallingYtDlp = false,
                    installYtDlpError = err.message ?: "Install failed",
                )
            }
        }
    }

    fun fetchMediaInfo() {
        val url = formState.value.urlInput.trim()
        if (url.isEmpty()) return
        if (!repo.isYtDlpInstalled()) {
            pendingAction = PendingYtDlpAction.INFO
            formState.value = formState.value.copy(
                showInstallYtDlpDialog = true,
                installYtDlpError = null,
                errorMessage = null,
            )
            return
        }
        viewModelScope.launch {
            formState.value = formState.value.copy(isFetchingInfo = true, errorMessage = null, infoMessage = null)
            repo.fetchMediaInfo(url)
                .onSuccess { summary ->
                    formState.value = formState.value.copy(
                        isFetchingInfo = false,
                        fetchedInfo = summary,
                        options = formState.value.options.copy(
                            downloadPlaylist = summary.isPlaylist,
                        ),
                    )
                }
                .onFailure { err ->
                    formState.value = formState.value.copy(
                        isFetchingInfo = false,
                        errorMessage = err.message ?: "Failed to fetch info",
                    )
                }
        }
    }

    fun applyTemplate(args: String) {
        updateOptions { it.copy(customArgs = args) }
        formState.value = formState.value.copy(infoMessage = "Template applied")
    }

    fun saveTemplate(name: String, args: String) {
        viewModelScope.launch {
            repo.saveTemplate(name, args)
            formState.value = formState.value.copy(showTemplateDialog = false, infoMessage = "Template saved")
        }
    }

    fun deleteTemplate(id: Long) {
        viewModelScope.launch { repo.deleteTemplate(id) }
    }

    fun startDownload() {
        val form = formState.value
        if (form.urlInput.isBlank()) return
        if (!repo.isYtDlpInstalled()) {
            pendingAction = PendingYtDlpAction.DOWNLOAD
            formState.value = form.copy(
                showInstallYtDlpDialog = true,
                installYtDlpError = null,
                errorMessage = null,
            )
            return
        }
        val trimRange = when (form.trimPreset) {
            TrimPreset.FULL -> TrimRange.FULL
            TrimPreset.FIRST_30S -> TrimRange.FIRST_30S
            TrimPreset.FIRST_60S -> TrimRange.FIRST_60S
            TrimPreset.CUSTOM -> {
                val start = TrimRange.parseTimestamp(form.customStart)
                val end = TrimRange.parseTimestamp(form.customEnd)
                if (start == null || end == null || end <= start) {
                    formState.value = form.copy(errorMessage = "Invalid trim range (MM:SS)")
                    return
                }
                TrimRange(startSeconds = start, endSeconds = end)
            }
        }

        viewModelScope.launch {
            val result = repo.enqueueDownload(
                url = form.urlInput,
                format = form.selectedFormat,
                trimRange = trimRange,
                options = form.options,
                titleOverride = form.fetchedInfo?.title,
                thumbnailUrl = form.fetchedInfo?.thumbnail,
            )
            result.onSuccess {
                formState.value = form.copy(
                    urlInput = "",
                    fetchedInfo = null,
                    errorMessage = null,
                    infoMessage = null,
                    options = form.options.copy(formatIdOverride = ""),
                )
            }.onFailure { err ->
                formState.value = form.copy(errorMessage = err.message ?: "Invalid URL")
            }
        }
    }

    fun cancel(id: Long) = repo.cancelDownload(id)

    fun retry(id: Long) {
        viewModelScope.launch { repo.retryDownload(id) }
    }

    fun delete(id: Long) {
        viewModelScope.launch { repo.deleteDownload(id) }
    }

    fun clearFinished() {
        viewModelScope.launch { repo.clearFinished() }
    }

    fun setAsRingtone(uri: String): Boolean {
        val ok = repo.setAsRingtone(uri)
        formState.value = formState.value.copy(
            infoMessage = if (ok) "Ringtone updated" else null,
            errorMessage = if (!ok) "Allow Modify System Settings to set ringtone" else null,
        )
        return ok
    }
}
