package com.mda.app.ui.screens.subscriptions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mda.app.data.model.Episode
import com.mda.app.data.model.Podcast
import com.mda.app.data.network.MdaApiClient
import com.mda.app.playback.PlaybackController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PendingUndoAction(
    val message: String,
    val execute: suspend () -> Unit,
)

data class SubscriptionsUiState(
    val podcasts: List<Podcast> = emptyList(),
    val selectedPodcastId: Long? = null,
    val episodes: List<Episode> = emptyList(),
    val playlistEpisodeIds: Set<Long> = emptySet(),
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val infoMessage: String? = null,
    val undoLabel: String? = null,
    val activeNotesEpisode: Episode? = null,
    val lastRefreshLabel: String? = null,
) {
    val selectedPodcast: Podcast?
        get() = podcasts.firstOrNull { it.id == selectedPodcastId } ?: podcasts.firstOrNull()
}

@HiltViewModel
class SubscriptionsViewModel @Inject constructor(
    private val api: MdaApiClient,
    private val playbackController: PlaybackController,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SubscriptionsUiState())
    val uiState: StateFlow<SubscriptionsUiState> = _uiState.asStateFlow()

    private var pendingUndoJob: Job? = null
    private var pendingUndoExecute: (suspend () -> Unit)? = null

    fun podcastImageUrl(podcastId: Long): String = api.podcastImageUrl(podcastId)

    fun loadAll(selectId: Long? = null) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            runCatching {
                val podcasts = api.listPodcasts()
                val queue = api.getPlaybackQueue().queue.orEmpty()
                val inPlaylist = queue.filter { !it.isAudiobook }.map { it.id }.toSet()
                val targetId = selectId ?: _uiState.value.selectedPodcastId
                val resolvedId = podcasts.firstOrNull { it.id == targetId }?.id ?: podcasts.firstOrNull()?.id
                val episodes = if (resolvedId != null) api.listPodcastEpisodes(resolvedId) else emptyList()
                Triple(podcasts, resolvedId, Pair(episodes, inPlaylist))
            }.onSuccess { (podcasts, resolvedId, pair) ->
                _uiState.update {
                    it.copy(
                        podcasts = podcasts,
                        selectedPodcastId = resolvedId,
                        episodes = pair.first,
                        playlistEpisodeIds = pair.second,
                        isLoading = false,
                        error = null,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = err.message ?: "Failed to load subscriptions",
                    )
                }
            }
        }
    }

    fun selectPodcast(podcastId: Long) {
        _uiState.update { it.copy(selectedPodcastId = podcastId, error = null) }
        viewModelScope.launch {
            runCatching { api.listPodcastEpisodes(podcastId) }
                .onSuccess { episodes ->
                    _uiState.update { it.copy(episodes = episodes) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(error = err.message ?: "Failed to load episodes") }
                }
        }
    }

    fun refreshAll() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true, error = null, infoMessage = null) }
            runCatching {
                api.refreshAllPodcasts()
                delay(1000L)
                loadAll()
            }.onSuccess {
                _uiState.update { it.copy(isRefreshing = false, infoMessage = "Refresh started") }
            }.onFailure { err ->
                _uiState.update { it.copy(isRefreshing = false, error = err.message ?: "Refresh failed") }
            }
        }
    }

    fun refreshSelectedPodcast() {
        val podcast = _uiState.value.selectedPodcast ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true, error = null, infoMessage = null) }
            runCatching { api.refreshPodcast(podcast.id) }
                .onSuccess { res ->
                    val episodes = runCatching { api.listPodcastEpisodes(podcast.id) }.getOrNull()
                    _uiState.update {
                        it.copy(
                            isRefreshing = false,
                            episodes = episodes ?: it.episodes,
                            infoMessage = if (res.newEpisodes > 0) "${res.newEpisodes} new episode(s)" else "Up to date",
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isRefreshing = false,
                            error = "Refresh failed for \"${podcast.title}\": ${err.message}",
                        )
                    }
                }
        }
    }

    fun scheduleUnsubscribe(podcast: Podcast) {
        cancelPendingUndo()
        val remaining = _uiState.value.podcasts.filter { it.id != podcast.id }
        val nextId = remaining.firstOrNull()?.id
        _uiState.update {
            it.copy(
                podcasts = remaining,
                selectedPodcastId = nextId,
                infoMessage = "Unsubscribed from \"${podcast.title}\"",
                undoLabel = "Undo",
            )
        }
        pendingUndoExecute = {
            runCatching { api.deletePodcast(podcast.id) }
                .onSuccess {
                    loadAll()
                    playbackController.refreshQueue(preferServerPosition = false)
                }
                .onFailure { err ->
                    _uiState.update { it.copy(error = err.message ?: "Failed to unsubscribe") }
                    loadAll(selectId = podcast.id)
                }
        }
        pendingUndoJob = viewModelScope.launch {
            delay(15_000L)
            val action = pendingUndoExecute
            pendingUndoExecute = null
            _uiState.update { it.copy(infoMessage = null, undoLabel = null) }
            action?.invoke()
        }
    }

    fun undoPendingAction() {
        cancelPendingUndo()
        loadAll()
    }

    private fun cancelPendingUndo() {
        pendingUndoJob?.cancel()
        pendingUndoJob = null
        pendingUndoExecute = null
        _uiState.update { it.copy(infoMessage = null, undoLabel = null) }
    }

    fun markAllListened() {
        val podcast = _uiState.value.selectedPodcast ?: return
        viewModelScope.launch {
            runCatching { api.markAllListened(podcast.id) }
                .onSuccess { res ->
                    val episodes = runCatching { api.listPodcastEpisodes(podcast.id) }.getOrNull()
                    _uiState.update {
                        it.copy(
                            episodes = episodes ?: it.episodes,
                            infoMessage = "Marked ${res.markedEpisodes} episode(s) listened",
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(error = err.message ?: "Failed to mark all listened") }
                }
        }
    }

    fun togglePlaylist(episode: Episode) {
        val inPlaylist = episode.id in _uiState.value.playlistEpisodeIds
        viewModelScope.launch {
            runCatching {
                if (inPlaylist) {
                    api.removeEpisodeFromPlaylist(episode.id)
                } else {
                    api.addEpisodeToPlaylist(episode.id)
                }
            }.onSuccess {
                _uiState.update {
                    val updated = if (inPlaylist) it.playlistEpisodeIds - episode.id else it.playlistEpisodeIds + episode.id
                    it.copy(playlistEpisodeIds = updated)
                }
                playbackController.refreshQueue(preferServerPosition = false)
            }.onFailure { err ->
                _uiState.update { it.copy(error = err.message ?: "Failed to update playlist") }
            }
        }
    }

    fun toggleDownloaded(episode: Episode) {
        viewModelScope.launch {
            runCatching {
                if (episode.downloaded) {
                    api.deleteEpisodeDownload(episode.id)
                } else {
                    api.downloadEpisode(episode.id)
                }
            }.onSuccess {
                val podcastId = _uiState.value.selectedPodcast?.id ?: return@onSuccess
                val refreshed = runCatching { api.listPodcastEpisodes(podcastId) }.getOrNull()
                if (refreshed != null) {
                    _uiState.update { it.copy(episodes = refreshed) }
                }
            }.onFailure { err ->
                _uiState.update { it.copy(error = err.message ?: "Download action failed") }
            }
        }
    }

    fun toggleListened(episode: Episode) {
        val next = !episode.isListened
        viewModelScope.launch {
            runCatching { api.setEpisodeListened(episode.id, next) }
                .onSuccess {
                    _uiState.update { state ->
                        state.copy(
                            episodes = state.episodes.map {
                                if (it.id == episode.id) it.copy(isListened = next) else it
                            },
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(error = err.message ?: "Failed to update episode") }
                }
        }
    }

    fun openNotes(episode: Episode) {
        _uiState.update { it.copy(activeNotesEpisode = episode) }
    }

    fun dismissNotes() {
        _uiState.update { it.copy(activeNotesEpisode = null) }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(error = null, infoMessage = null, undoLabel = null) }
    }
}
