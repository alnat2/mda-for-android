package com.mda.app.ui.screens.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mda.app.data.model.ProxyRuntimeStatus
import com.mda.app.data.model.SettingsUpdateRequest
import com.mda.app.data.model.SettingsValues
import com.mda.app.data.network.MdaApiClient
import com.mda.app.data.preferences.AppPreferences
import com.mda.app.data.repository.AuthRepository
import com.mda.app.playback.PlaybackController
import com.mda.app.ui.theme.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class SettingsUiState(
    val settings: SettingsValues = SettingsValues(),
    val refreshTimeDraft: String = "",
    val proxyStatus: ProxyRuntimeStatus? = null,
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val error: String? = null,
    val infoMessage: String? = null,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val api: MdaApiClient,
    private val preferences: AppPreferences,
    private val authRepository: AuthRepository,
    private val playbackController: PlaybackController,
) : ViewModel() {

    val themeMode: StateFlow<ThemeMode> = preferences.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ThemeMode.System)

    val useMiniPlayer: StateFlow<Boolean> = preferences.useMiniPlayer
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            runCatching { api.getSettings() }
                .onSuccess { settings ->
                    _uiState.update {
                        it.copy(
                            settings = settings,
                            refreshTimeDraft = settings.dailyRefreshTime.orEmpty(),
                            isLoading = false,
                        )
                    }
                    loadProxyStatus()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isLoading = false, error = err.message ?: "Failed to load settings")
                    }
                }
        }
    }

    private fun loadProxyStatus() {
        viewModelScope.launch {
            runCatching { api.getProxyStatus() }
                .onSuccess { status -> _uiState.update { it.copy(proxyStatus = status) } }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            proxyStatus = ProxyRuntimeStatus(
                                proxyEnabled = it.settings.proxyEnabled,
                                proxyConfigured = it.settings.proxyConfigured,
                                status = if (it.settings.proxyEnabled) "error" else "off",
                                error = err.message,
                            ),
                        )
                    }
                }
        }
    }

    fun updateRefreshTimeDraft(value: String) {
        _uiState.update { it.copy(refreshTimeDraft = value) }
    }

    fun saveRefreshTime() {
        val value = _uiState.value.refreshTimeDraft.trim()
        if (!isValidDailyRefreshTime(value)) {
            _uiState.update { it.copy(error = "Use valid HH:MM format (00:00–23:59)") }
            return
        }
        patchSettings(SettingsUpdateRequest(dailyRefreshTime = value), "Saved refresh time")
    }

    fun toggleProxy(enabled: Boolean) {
        patchSettings(SettingsUpdateRequest(proxyEnabled = enabled), if (enabled) "Proxy enabled" else "Proxy disabled")
    }

    private fun patchSettings(payload: SettingsUpdateRequest, successMsg: String) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSaving = true,
                    error = null,
                    infoMessage = null,
                    proxyStatus = if (payload.proxyEnabled != null) null else it.proxyStatus,
                )
            }
            runCatching { api.updateSettings(payload) }
                .onSuccess { updated ->
                    _uiState.update {
                        it.copy(
                            settings = updated,
                            refreshTimeDraft = updated.dailyRefreshTime.orEmpty(),
                            isSaving = false,
                            infoMessage = successMsg,
                        )
                    }
                    loadProxyStatus()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isSaving = false, error = err.message ?: "Failed to save settings")
                    }
                }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            preferences.setThemeMode(mode)
        }
    }

    fun setUseMiniPlayer(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setUseMiniPlayer(enabled)
        }
    }

    fun exportOpml(context: Context, uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, error = null, infoMessage = null) }
            runCatching {
                val bytes = api.exportOpmlBytes()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                        ?: error("Unable to open output file")
                }
            }.onSuccess {
                _uiState.update { it.copy(isSaving = false, infoMessage = "OPML exported") }
            }.onFailure { err ->
                _uiState.update { it.copy(isSaving = false, error = err.message ?: "Export failed") }
            }
        }
    }

    fun logout() {
        viewModelScope.launch {
            playbackController.stopAndReset()
            authRepository.logout()
        }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(error = null, infoMessage = null) }
    }
}

internal fun isValidDailyRefreshTime(value: String): Boolean =
    Regex("^([01]\\d|2[0-3]):[0-5]\\d$").matches(value)
