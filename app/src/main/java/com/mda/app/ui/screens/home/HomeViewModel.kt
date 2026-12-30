package com.mda.app.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mda.app.data.model.Audiobook
import com.mda.app.data.model.AudiobookTrack
import com.mda.app.data.model.PlaybackQueueItem
import com.mda.app.data.model.ReorderItem
import com.mda.app.data.network.MdaApiClient
import com.mda.app.playback.PlaybackController
import com.mda.app.playback.PlaybackUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeModalState(
    val showNotesTitle: String? = null,
    val showNotesSubtitle: String = "",
    val showNotesHtml: String? = null,
    val chaptersBook: Audiobook? = null,
    val error: String? = null,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val api: MdaApiClient,
    val playbackController: PlaybackController,
) : ViewModel() {

    val playbackState: StateFlow<PlaybackUiState> = playbackController.uiState

    private val _modalState = MutableStateFlow(HomeModalState())
    val modalState: StateFlow<HomeModalState> = _modalState.asStateFlow()

    fun refresh() {
        viewModelScope.launch {
            playbackController.refreshQueue(preferServerPosition = true)
        }
    }

    fun playItem(item: PlaybackQueueItem) {
        playbackController.playItem(item)
    }

    fun togglePlayPause() = playbackController.togglePlayPause()

    fun seekBy(deltaSeconds: Int) = playbackController.seekBy(deltaSeconds)

    fun seekToMs(ms: Long) = playbackController.seekToMs(ms)

    fun setSpeed(speed: Float) = playbackController.setSpeed(speed)

    fun removeFromQueue(item: PlaybackQueueItem) {
        viewModelScope.launch {
            runCatching {
                if (item.isAudiobook) {
                    api.removeAudiobookFromPlaylist(item.effectiveBookId)
                } else {
                    api.removeEpisodeFromPlaylist(item.id)
                }
            }.onSuccess {
                playbackController.refreshQueue(preferServerPosition = false)
            }.onFailure { err ->
                _modalState.update { it.copy(error = err.message ?: "Failed to remove item") }
            }
        }
    }

    fun moveItem(index: Int, delta: Int) {
        val current = playbackState.value.queue.toMutableList()
        val targetIndex = index + delta
        if (index !in current.indices || targetIndex !in current.indices) return
        val moved = current.removeAt(index)
        current.add(targetIndex, moved)
        persistQueueOrder(current)
    }

    fun persistQueueOrder(orderedQueue: List<PlaybackQueueItem>) {
        val payload = orderedQueue.map {
            ReorderItem(
                id = if (it.isAudiobook) it.effectiveBookId else it.id,
                type = if (it.isAudiobook) "audiobook" else "episode",
            )
        }
        viewModelScope.launch {
            runCatching { api.reorderPlaylist(payload) }
                .onSuccess { playbackController.refreshQueue(preferServerPosition = false) }
                .onFailure { err ->
                    _modalState.update { it.copy(error = err.message ?: "Failed to reorder queue") }
                }
        }
    }

    fun openActiveNotesOrChapters() {
        val active = playbackState.value.activeItem ?: return
        if (active.isAudiobook) {
            openAudiobookChapters(active.effectiveBookId)
        } else {
            openEpisodeNotes(active)
        }
    }

    fun openAudiobookChapters(bookId: Long) {
        viewModelScope.launch {
            runCatching { api.getAudiobook(bookId) }
                .onSuccess { book ->
                    _modalState.update { it.copy(chaptersBook = book) }
                }
                .onFailure { err ->
                    _modalState.update { it.copy(error = err.message ?: "Failed to load chapters") }
                }
        }
    }

    fun openEpisodeNotes(item: PlaybackQueueItem) {
        val notes = item.showNotes?.takeIf { it.isNotBlank() } ?: item.description.orEmpty()
        _modalState.update {
            it.copy(
                showNotesTitle = item.title,
                showNotesSubtitle = item.displaySubtitle,
                showNotesHtml = notes,
            )
        }
    }

    fun playChapter(book: Audiobook, track: AudiobookTrack) {
        playbackController.playAudiobookTrack(
            audiobookId = book.id,
            trackId = track.id,
            title = track.title,
            author = book.author.orEmpty(),
            duration = track.duration,
            hasCover = book.hasCover,
            positionSec = track.positionSeconds.toInt(),
        )
        dismissChapters()
    }

    fun toggleTrackInPlaylist(book: Audiobook, track: AudiobookTrack) {
        viewModelScope.launch {
            runCatching {
                if (track.selectedInPlaylist) {
                    api.removeAudiobookTrackFromPlaylist(book.id, track.id)
                } else {
                    api.addAudiobookTrackToPlaylist(book.id, track.id)
                }
                api.getAudiobook(book.id)
            }.onSuccess { updated ->
                _modalState.update { it.copy(chaptersBook = updated) }
                playbackController.refreshQueue(preferServerPosition = false)
            }.onFailure { err ->
                _modalState.update { it.copy(error = err.message ?: "Failed to update chapter") }
            }
        }
    }

    fun toggleBookInPlaylist(book: Audiobook) {
        viewModelScope.launch {
            runCatching {
                if (book.selectedInPlaylist) {
                    api.removeAudiobookFromPlaylist(book.id)
                } else {
                    api.addAudiobookToPlaylist(book.id)
                }
                api.getAudiobook(book.id)
            }.onSuccess { updated ->
                _modalState.update { it.copy(chaptersBook = updated) }
                playbackController.refreshQueue(preferServerPosition = false)
            }.onFailure { err ->
                _modalState.update { it.copy(error = err.message ?: "Failed to update book") }
            }
        }
    }

    fun audiobookCoverUrl(bookId: Long): String = api.audiobookCoverUrl(bookId)

    fun dismissNotes() {
        _modalState.update { it.copy(showNotesTitle = null, showNotesHtml = null) }
    }

    fun dismissChapters() {
        _modalState.update { it.copy(chaptersBook = null) }
    }

    fun dismissError() {
        _modalState.update { it.copy(error = null) }
        playbackController.clearError()
    }

    fun retrySync() {
        playbackController.clearSyncError()
    }
}
