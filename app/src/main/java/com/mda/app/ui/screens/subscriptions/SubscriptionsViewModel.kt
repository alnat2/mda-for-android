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

data class PendingUnsubscribeUi(
    val podcastId: Long,
    val podcastTitle: String,
    val secondsRemaining: Int,
)

data class SubscriptionsUiState(
    val podcasts: List<Podcast> = emptyList(),
    val selectedPodcastId: Long? = null,
    val episodes: List<Episode> = emptyList(),
    val playlistEpisodeIds: Set<Long> = emptySet(),
    val showAllEpisodes: Boolean = true,
    val isLoading: Boolean = false,
    val isRefreshingAll: Boolean = false,
    val refreshingPodcastIds: Set<Long> = emptySet(),
    val busyEpisodeIds: Set<Long> = emptySet(),
    val pendingUnsubscribe: PendingUnsubscribeUi? = null,
    val error: String? = null,
    val activeNotesEpisode: Episode? = null,
    val lastRefreshLabel: String? = null,
) {
    val selectedPodcast: Podcast?
        get() = podcasts.firstOrNull { it.id == selectedPodcastId } ?: podcasts.firstOrNull()

    val visibleEpisodes: List<Episode>
        get() = if (showAllEpisodes) episodes else episodes.filterNot { it.isListened }
}

@HiltViewModel
class SubscriptionsViewModel @Inject constructor(
    private val api: MdaApiClient,
    private val playbackController: PlaybackController,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SubscriptionsUiState())
    val uiState: StateFlow<SubscriptionsUiState> = _uiState.asStateFlow()

    private var pendingUndoJob: Job? = null
    private var pendingUndoPodcastId: Long? = null
    private var selectPodcastJob: Job? = null

    fun podcastImageUrl(podcastId: Long): String = api.podcastImageUrl(podcastId)

    fun loadAll(selectId: Long? = null) {
        viewModelScope.launch {
            loadAllInternal(selectId = selectId, showLoading = true)
        }
    }

    private suspend fun loadAllInternal(selectId: Long? = null, showLoading: Boolean = false) {
        if (showLoading) {
            _uiState.update { it.copy(isLoading = true, error = null) }
        }
        runCatching {
            val podcasts = api.listPodcasts()
            val queue = api.getPlaybackQueue().queue.orEmpty()
            val inPlaylist = queue.filter { !it.isAudiobook }.map { it.id }.toSet()
            val targetId = selectId ?: _uiState.value.selectedPodcastId
            val resolvedId = podcasts.firstOrNull { it.id == targetId }?.id ?: podcasts.firstOrNull()?.id
            val episodes = if (resolvedId != null) api.listPodcastEpisodes(resolvedId) else emptyList()
            val lastChecked = podcasts
                .mapNotNull { it.lastChecked?.takeIf { ts -> ts.isNotBlank() } }
                .maxOrNull()
            Triple(podcasts, resolvedId, Triple(episodes, inPlaylist, lastChecked))
        }.onSuccess { (podcasts, resolvedId, triple) ->
            _uiState.update {
                it.copy(
                    podcasts = podcasts,
                    selectedPodcastId = resolvedId,
                    episodes = triple.first,
                    playlistEpisodeIds = triple.second,
                    lastRefreshLabel = triple.third?.let { ts -> "Last refresh ${ts.take(16).replace('T', ' ')}" },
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

    fun selectPodcast(podcastId: Long) {
        if (_uiState.value.selectedPodcastId == podcastId && _uiState.value.episodes.isNotEmpty()) return
        selectPodcastJob?.cancel()
        _uiState.update { it.copy(selectedPodcastId = podcastId, episodes = emptyList(), error = null) }
        selectPodcastJob = viewModelScope.launch {
            runCatching { api.listPodcastEpisodes(podcastId) }
                .onSuccess { episodes ->
                    _uiState.update {
                        if (it.selectedPodcastId == podcastId) it.copy(episodes = episodes) else it
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        if (it.selectedPodcastId == podcastId) {
                            it.copy(error = err.message ?: "Failed to load episodes")
                        } else {
                            it
                        }
                    }
                }
        }
    }

    fun toggleVisibility() {
        _uiState.update { it.copy(showAllEpisodes = !it.showAllEpisodes) }
    }

    fun refreshAll() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingAll = true, error = null) }
            runCatching {
                api.refreshAllPodcasts()
                delay(1000L)
                loadAllInternal(showLoading = false)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(error = err.message ?: "Refresh failed")
                }
            }
            _uiState.update { it.copy(isRefreshingAll = false) }
        }
    }

    fun refreshPodcast(podcast: Podcast) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    refreshingPodcastIds = it.refreshingPodcastIds + podcast.id,
                    error = null,
                )
            }
            runCatching { api.refreshPodcast(podcast.id) }
                .onSuccess { res ->
                    val episodes = runCatching { api.listPodcastEpisodes(podcast.id) }.getOrNull()
                    _uiState.update { state ->
                        state.copy(
                            refreshingPodcastIds = state.refreshingPodcastIds - podcast.id,
                            episodes = if (state.selectedPodcastId == podcast.id && episodes != null) {
                                episodes
                            } else {
                                state.episodes
                            },
                            lastRefreshLabel = res.lastChecked?.takeIf { it.isNotBlank() }?.let { ts ->
                                "Last refresh ${ts.take(16).replace('T', ' ')}"
                            } ?: state.lastRefreshLabel,
                        )
                    }
                }
                .onFailure {
                    _uiState.update {
                        it.copy(
                            refreshingPodcastIds = it.refreshingPodcastIds - podcast.id,
                            error = "Refresh failed for \"${podcast.title}\" podcast",
                        )
                    }
                }
        }
    }

    fun scheduleUnsubscribe(podcast: Podcast) {
        cancelPendingUndo()
        pendingUndoPodcastId = podcast.id
        _uiState.update {
            it.copy(
                pendingUnsubscribe = PendingUnsubscribeUi(
                    podcastId = podcast.id,
                    podcastTitle = podcast.title,
                    secondsRemaining = 15,
                ),
            )
        }
        pendingUndoJob = viewModelScope.launch {
            for (sec in 15 downTo 1) {
                _uiState.update { state ->
                    state.copy(
                        pendingUnsubscribe = state.pendingUnsubscribe?.copy(secondsRemaining = sec),
                    )
                }
                delay(1000L)
            }
            val targetId = pendingUndoPodcastId
            pendingUndoPodcastId = null
            _uiState.update { it.copy(pendingUnsubscribe = null) }
            if (targetId != null) {
                runCatching { api.deletePodcast(targetId) }
                    .onSuccess {
                        loadAll()
                        playbackController.refreshQueue(preferServerPosition = false)
                    }
                    .onFailure { err ->
                        _uiState.update { it.copy(error = err.message ?: "Failed to unsubscribe") }
                    }
            }
        }
    }

    fun undoPendingUnsubscribe() {
        cancelPendingUndo()
    }

    fun dismissPendingUnsubscribe() {
        // Closing the undo banner cancels the pending destructive unsubscribe safely.
        cancelPendingUndo()
    }

    private fun cancelPendingUndo() {
        pendingUndoJob?.cancel()
        pendingUndoJob = null
        pendingUndoPodcastId = null
        _uiState.update { it.copy(pendingUnsubscribe = null) }
    }

    fun markAllListened(podcastId: Long) {
        viewModelScope.launch {
            runCatching { api.markAllListened(podcastId) }
                .onSuccess {
                    val episodes = runCatching { api.listPodcastEpisodes(podcastId) }.getOrNull()
                    if (episodes != null) {
                        _uiState.update { it.copy(episodes = episodes) }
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
            _uiState.update { it.copy(busyEpisodeIds = it.busyEpisodeIds + episode.id) }
            runCatching {
                if (inPlaylist) {
                    api.removeEpisodeFromPlaylist(episode.id)
                } else {
                    api.addEpisodeToPlaylist(episode.id)
                }
            }.onSuccess {
                _uiState.update {
                    val updated = if (inPlaylist) {
                        it.playlistEpisodeIds - episode.id
                    } else {
                        it.playlistEpisodeIds + episode.id
                    }
                    it.copy(
                        playlistEpisodeIds = updated,
                        busyEpisodeIds = it.busyEpisodeIds - episode.id,
                    )
                }
                playbackController.refreshQueue(preferServerPosition = false)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        busyEpisodeIds = it.busyEpisodeIds - episode.id,
                        error = err.message ?: "Failed to update playlist",
                    )
                }
            }
        }
    }

    fun toggleListened(episode: Episode) {
        val next = !episode.isListened
        viewModelScope.launch {
            _uiState.update { it.copy(busyEpisodeIds = it.busyEpisodeIds + episode.id) }
            runCatching { api.setEpisodeListened(episode.id, next) }
                .onSuccess {
                    _uiState.update { state ->
                        state.copy(
                            episodes = state.episodes.map {
                                if (it.id == episode.id) it.copy(isListened = next) else it
                            },
                            busyEpisodeIds = state.busyEpisodeIds - episode.id,
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            busyEpisodeIds = it.busyEpisodeIds - episode.id,
                            error = err.message ?: "Failed to update episode",
                        )
                    }
                }
        }
    }

    fun openNotes(episode: Episode) {
        _uiState.update { it.copy(activeNotesEpisode = episode) }
    }

    fun dismissNotes() {
        _uiState.update { it.copy(activeNotesEpisode = null) }
    }

    fun dismissError() {
        _uiState.update { it.copy(error = null) }
    }
}
