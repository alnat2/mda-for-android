package com.mda.app.ui.screens.addpodcast

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mda.app.data.network.MdaApiClient
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class AddPodcastUiState(
    val rssUrl: String = "",
    val selectedTab: Int = 0, // 0 = RSS, 1 = OPML
    val isSubmitting: Boolean = false,
    val error: String? = null,
    val successMessage: String? = null,
)

@HiltViewModel
class AddPodcastViewModel @Inject constructor(
    private val api: MdaApiClient,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AddPodcastUiState())
    val uiState: StateFlow<AddPodcastUiState> = _uiState.asStateFlow()

    fun selectTab(tab: Int) {
        _uiState.update { it.copy(selectedTab = tab, error = null, successMessage = null) }
    }

    fun updateRssUrl(url: String) {
        _uiState.update { it.copy(rssUrl = url, error = null) }
    }

    fun submitRss(onAdded: () -> Unit) {
        val url = _uiState.value.rssUrl.trim()
        if (url.isBlank()) {
            _uiState.update { it.copy(error = "Enter an RSS feed URL") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, error = null, successMessage = null) }
            runCatching { api.createPodcast(url) }
                .onSuccess { podcast ->
                    _uiState.update {
                        it.copy(
                            rssUrl = "",
                            isSubmitting = false,
                            successMessage = "Added \"${podcast.title}\"",
                        )
                    }
                    onAdded()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isSubmitting = false, error = err.message ?: "Failed to add podcast")
                    }
                }
        }
    }

    fun importOpml(context: Context, uri: Uri, onImported: () -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, error = null, successMessage = null) }
            runCatching {
                val (fileName, bytes) = withContext(Dispatchers.IO) {
                    val name = queryFileName(context, uri) ?: "subscriptions.opml"
                    val content = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("Unable to read selected file")
                    name to content
                }
                api.importOpml(fileName, bytes)
            }.onSuccess { res ->
                _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        successMessage = "Imported ${res.imported} podcast(s) (skipped ${res.skipped})",
                    )
                }
                onImported()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isSubmitting = false, error = err.message ?: "Failed to import OPML")
                }
            }
        }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(error = null, successMessage = null) }
    }

    private fun queryFileName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else {
                    null
                }
            }
        }.getOrNull()
    }
}
