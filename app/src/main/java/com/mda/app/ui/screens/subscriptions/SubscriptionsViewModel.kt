package com.mda.app.ui.screens.subscriptions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mda.app.data.model.Episode
import com.mda.app.data.model.Podcast
import com.mda.app.data.network.MdaApiClient
import com.mda.app.playback.PlaybackController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
    val episodesByPodcast: Map<Long, List<Episode>> = emptyMap(),
    val selectedPodcastId: Long? = null,
    val playlistEpisodeIds: Set<Long> = emptySet(),
    val showAllEpisodes: Boolean = false,
    val isLoading: Boolean = false,
    val isRefreshingAll: Boolean = false,
    val refreshingPodcastIds: Set<Long> = emptySet(),
    val busyEpisodeIds: Set<Long> = emptySet(),
    val pendingUnsubscribe: PendingUnsubscribeUi? = null,
    val error: String? = null,
    val activeNotesEpisode: Episode? = null,
    val lastRefreshLabel: String? = null,
) {
    val podcastsWithPending: List<Podcast>
        get() = podcasts.filter { it.id != pendingUnsubscribe?.podcastId }

    val visiblePodcasts: List<Podcast>
        get() = if (showAllEpisodes) {
            podcastsWithPending
        } else {
            podcastsWithPending.filter { podcast ->
                episodesByPodcast[podcast.id].orEmpty().any { isEpisodeVisibleByDefault(it, playlistEpisodeIds) }
            }
        }

    val podcastsWithUnlistenedCount: Int
        get() = podcastsWithPending.count { podcast ->
            episodesByPodcast[podcast.id].orEmpty().any { !it.isListened }
        }

    val selectedPodcast: Podcast?
        get() = visiblePodcasts.firstOrNull { it.id == selectedPodcastId } ?: visiblePodcasts.firstOrNull()

    fun episodesFor(podcastId: Long): List<Episode> =
        episodesByPodcast[podcastId].orEmpty()

    fun visibleEpisodesFor(podcastId: Long): List<Episode> {
        val all = episodesFor(podcastId)
        return if (showAllEpisodes) {
            all
        } else {
            all.filter { isEpisodeVisibleByDefault(it, playlistEpisodeIds) }
        }
    }
}

internal fun isEpisodeVisibleByDefault(episode: Episode, playlistEpisodeIds: Set<Long>): Boolean =
    episode.id in playlistEpisodeIds || !episode.isListened

@HiltViewModel
class SubscriptionsViewModel @Inject constructor(
    private val api: MdaApiClient,
    private val playbackController: PlaybackController,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SubscriptionsUiState())
    val uiState: StateFlow<SubscriptionsUiState> = _uiState.asStateFlow()

    private var pendingUndoJob: Job? = null
    private var pendingUndoPodcastId: Long? = null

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
        try {
            val (podcasts, queue, allEpisodes) = coroutineScope {
                val podcastsDeferred = async { api.listPodcasts() }
                val queueDeferred = async { api.getPlaybackQueue().queue.orEmpty() }
                val episodesDeferred = async { api.listEpisodes() }
                Triple(
                    podcastsDeferred.await(),
                    queueDeferred.await(),
                    episodesDeferred.await(),
                )
            }
            val inPlaylist = queue.filter { !it.isAudiobook }.map { it.id }.toSet()
            val byPodcast = allEpisodes.groupBy { it.podcastId }
            val lastChecked = podcasts
                .mapNotNull { it.lastChecked?.takeIf { ts -> ts.isNotBlank() } }
                .maxOrNull()
            _uiState.update { current ->
                val withPending = podcasts.filter { it.id != current.pendingUnsubscribe?.podcastId }
                val visible = if (current.showAllEpisodes) {
                    withPending
                } else {
                    withPending.filter { p -> byPodcast[p.id].orEmpty().any { isEpisodeVisibleByDefault(it, inPlaylist) } }
                }
                val targetId = selectId ?: current.selectedPodcastId
                val resolvedId = visible.firstOrNull { it.id == targetId }?.id
                    ?: visible.firstOrNull()?.id
                current.copy(
                    podcasts = podcasts,
                    episodesByPodcast = byPodcast,
                    selectedPodcastId = resolvedId,
                    playlistEpisodeIds = inPlaylist,
                    lastRefreshLabel = lastChecked?.let { ts -> "Last refresh ${ts.take(16).replace('T', ' ')}" },
                    isLoading = false,
                    error = null,
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (err: Exception) {
            _uiState.update {
                it.copy(
                    isLoading = false,
                    error = err.message ?: "Failed to load subscriptions",
                )
            }
        }
    }

    fun selectPodcast(podcastId: Long) {
        _uiState.update { state ->
            if (state.selectedPodcastId == podcastId) state else state.copy(selectedPodcastId = podcastId)
        }
    }

    fun toggleVisibility() {
        _uiState.update { state ->
            val nextShowAll = !state.showAllEpisodes
            val nextVisible = if (nextShowAll) {
                state.podcastsWithPending
            } else {
                state.podcastsWithPending.filter { p ->
                    state.episodesByPodcast[p.id].orEmpty().any { isEpisodeVisibleByDefault(it, state.playlistEpisodeIds) }
                }
            }
            val nextSelectedId = nextVisible.firstOrNull { it.id == state.selectedPodcastId }?.id
                ?: nextVisible.firstOrNull()?.id
            state.copy(
                showAllEpisodes = nextShowAll,
                selectedPodcastId = nextSelectedId,
            )
        }
    }

    fun refreshAll() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingAll = true, error = null) }
            try {
                api.refreshAllPodcasts()
                delay(1000L)
                loadAllInternal(showLoading = false)
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Exception) {
                _uiState.update {
                    it.copy(error = err.message ?: "Refresh failed")
                }
            } finally {
                _uiState.update { it.copy(isRefreshingAll = false) }
            }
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
                        val updatedMap = if (episodes != null) {
                            state.episodesByPodcast + (podcast.id to episodes)
                        } else {
                            state.episodesByPodcast
                        }
                        state.copy(
                            refreshingPodcastIds = state.refreshingPodcastIds - podcast.id,
                            episodesByPodcast = updatedMap,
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
                        loadAllInternal(showLoading = false)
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
                        _uiState.update { state ->
                            state.copy(episodesByPodcast = state.episodesByPodcast + (podcastId to episodes))
                        }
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
                        val podcastEpisodes = state.episodesByPodcast[episode.podcastId].orEmpty().map {
                            if (it.id == episode.id) it.copy(isListened = next) else it
                        }
                        state.copy(
                            episodesByPodcast = state.episodesByPodcast + (episode.podcastId to podcastEpisodes),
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
