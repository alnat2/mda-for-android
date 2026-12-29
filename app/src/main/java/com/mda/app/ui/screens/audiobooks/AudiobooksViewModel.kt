package com.mda.app.ui.screens.audiobooks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mda.app.data.model.Audiobook
import com.mda.app.data.model.AudiobookTrack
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

data class AudiobooksUiState(
    val allBooks: List<Audiobook> = emptyList(),
    val currentFolder: String = "",
    val isLoading: Boolean = false,
    val isRescanning: Boolean = false,
    val error: String? = null,
    val infoMessage: String? = null,
    val selectedBook: Audiobook? = null,
) {
    val subFolders: List<String>
        get() {
            val prefix = if (currentFolder.isEmpty()) "" else "$currentFolder/"
            return allBooks
                .mapNotNull { book ->
                    val normalized = book.relPath.orEmpty().trim('/')
                    if (!normalized.startsWith(prefix)) return@mapNotNull null
                    val remainder = normalized.removePrefix(prefix)
                    val slashIdx = remainder.indexOf('/')
                    if (slashIdx <= 0) return@mapNotNull null
                    val segment = remainder.substring(0, slashIdx)
                    // Treat parent directory of a folder-backed multi-track book as the book itself if no deeper children
                    val childRel = "$prefix$segment"
                    val isDirectBookFolder = allBooks.any { it.relPath.orEmpty().trim('/') == childRel }
                    if (isDirectBookFolder && !allBooks.any { it.relPath.orEmpty().trim('/').startsWith("$childRel/") }) {
                        null
                    } else {
                        childRel
                    }
                }
                .distinct()
                .sorted()
        }

    val visibleBooks: List<Audiobook>
        get() {
            val prefix = if (currentFolder.isEmpty()) "" else "$currentFolder/"
            val foldersSet = subFolders.toSet()
            return allBooks.filter { book ->
                val normalized = book.relPath.orEmpty().trim('/')
                if (normalized in foldersSet) return@filter false
                if (currentFolder.isEmpty()) {
                    !normalized.contains('/')
                } else {
                    if (!normalized.startsWith(prefix)) return@filter false
                    val remainder = normalized.removePrefix(prefix)
                    !remainder.contains('/')
                }
            }.sortedBy { it.title.lowercase() }
        }
}

@HiltViewModel
class AudiobooksViewModel @Inject constructor(
    private val api: MdaApiClient,
    private val playbackController: PlaybackController,
) : ViewModel() {

    val playbackState: StateFlow<PlaybackUiState> = playbackController.uiState

    private val _uiState = MutableStateFlow(AudiobooksUiState())
    val uiState: StateFlow<AudiobooksUiState> = _uiState.asStateFlow()

    fun coverUrl(bookId: Long): String = api.audiobookCoverUrl(bookId)

    fun loadBooks() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            runCatching { api.listAudiobooks() }
                .onSuccess { books ->
                    _uiState.update { it.copy(allBooks = books, isLoading = false, error = null) }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isLoading = false, error = err.message ?: "Failed to load audiobooks")
                    }
                }
        }
    }

    fun openFolder(folder: String) {
        _uiState.update { it.copy(currentFolder = folder) }
    }

    fun navigateUp() {
        val current = _uiState.value.currentFolder
        if (current.isEmpty()) return
        val parent = current.substringBeforeLast('/', missingDelimiterValue = "")
        _uiState.update { it.copy(currentFolder = parent) }
    }

    fun rescan() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRescanning = true, error = null, infoMessage = null) }
            runCatching {
                api.rescanAudiobooks()
                api.listAudiobooks()
            }.onSuccess { books ->
                _uiState.update {
                    it.copy(
                        allBooks = books,
                        isRescanning = false,
                        infoMessage = "Library rescanned",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isRescanning = false, error = err.message ?: "Rescan failed")
                }
            }
        }
    }

    fun openBook(book: Audiobook) {
        viewModelScope.launch {
            runCatching { api.getAudiobook(book.id) }
                .onSuccess { fullBook ->
                    _uiState.update { it.copy(selectedBook = fullBook) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(error = err.message ?: "Failed to load audiobook details") }
                }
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
        dismissBook()
    }

    fun toggleBookInPlaylist(book: Audiobook) {
        viewModelScope.launch {
            runCatching {
                if (book.selectedInPlaylist) {
                    api.removeAudiobookFromPlaylist(book.id)
                } else {
                    api.addAudiobookToPlaylist(book.id)
                }
                val updated = api.getAudiobook(book.id)
                val all = api.listAudiobooks()
                Pair(updated, all)
            }.onSuccess { (updated, all) ->
                _uiState.update {
                    it.copy(
                        allBooks = all,
                        selectedBook = if (it.selectedBook?.id == book.id) updated else it.selectedBook,
                    )
                }
                playbackController.refreshQueue(preferServerPosition = false)
            }.onFailure { err ->
                _uiState.update { it.copy(error = err.message ?: "Failed to update playlist") }
            }
        }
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
                _uiState.update { it.copy(selectedBook = updated) }
                playbackController.refreshQueue(preferServerPosition = false)
            }.onFailure { err ->
                _uiState.update { it.copy(error = err.message ?: "Failed to update chapter") }
            }
        }
    }

    fun dismissBook() {
        _uiState.update { it.copy(selectedBook = null) }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(error = null, infoMessage = null) }
    }
}
