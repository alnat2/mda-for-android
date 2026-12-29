package com.mda.app.data.repository

import com.mda.app.data.model.PendingProgressEntry
import com.mda.app.data.model.PlaybackQueueItem
import com.mda.app.data.model.PlaybackUpdateRequest
import com.mda.app.data.model.PlaybackUpdateResponse
import com.mda.app.data.network.MdaApiClient
import com.mda.app.data.preferences.AppPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlaybackSyncManager @Inject constructor(
    private val api: MdaApiClient,
    private val preferences: AppPreferences,
) {
    private val flushMutex = Mutex()

    private val _syncError = MutableStateFlow<String?>(null)
    val syncError: StateFlow<String?> = _syncError.asStateFlow()

    fun clearError() {
        _syncError.value = null
    }

    suspend fun syncProgress(
        item: PlaybackQueueItem,
        positionSeconds: Int,
        durationSeconds: Int,
        didSeek: Boolean = false,
    ): Result<PlaybackUpdateResponse> {
        return sendUpdate(
            key = item.mediaSourceKey,
            request = PlaybackUpdateRequest(
                episodeId = if (!item.isAudiobook) item.id else null,
                audiobookId = if (item.isAudiobook) item.effectiveBookId else null,
                trackId = if (item.isAudiobook) item.trackId else null,
                positionSeconds = positionSeconds.coerceAtLeast(0),
                durationSeconds = durationSeconds.coerceAtLeast(0),
                completed = false,
                didSeek = didSeek,
                clientUpdatedAt = Instant.now().toString(),
            ),
        )
    }

    suspend fun syncCompletion(
        item: PlaybackQueueItem,
        durationSeconds: Int,
    ): Result<PlaybackUpdateResponse> {
        return sendUpdate(
            key = item.mediaSourceKey,
            request = PlaybackUpdateRequest(
                episodeId = if (!item.isAudiobook) item.id else null,
                audiobookId = if (item.isAudiobook) item.effectiveBookId else null,
                trackId = if (item.isAudiobook) item.trackId else null,
                positionSeconds = durationSeconds.coerceAtLeast(0),
                durationSeconds = durationSeconds.coerceAtLeast(0),
                completed = true,
                didSeek = false,
                clientUpdatedAt = Instant.now().toString(),
            ),
        )
    }

    suspend fun flushPending() {
        flushMutex.withLock {
            val pending = preferences.getPendingProgress()
            if (pending.isEmpty()) return
            for ((key, entry) in pending) {
                val result = runCatching {
                    api.updatePlayback(
                        PlaybackUpdateRequest(
                            episodeId = entry.episodeId,
                            audiobookId = entry.audiobookId,
                            trackId = entry.trackId,
                            positionSeconds = entry.positionSeconds,
                            durationSeconds = entry.durationSeconds,
                            completed = entry.completed,
                            didSeek = entry.didSeek,
                            clientUpdatedAt = entry.clientUpdatedAt,
                        ),
                    )
                }
                if (result.isSuccess) {
                    preferences.removePendingProgress(key)
                    _syncError.value = null
                } else {
                    _syncError.value = "Playback sync failed: ${result.exceptionOrNull()?.message ?: "No connection"}"
                    break
                }
            }
        }
    }

    private suspend fun sendUpdate(
        key: String,
        request: PlaybackUpdateRequest,
    ): Result<PlaybackUpdateResponse> {
        // Flush earlier dirty updates before sending newer state
        flushPending()
        return runCatching { api.updatePlayback(request) }
            .onSuccess {
                preferences.removePendingProgress(key)
                _syncError.value = null
            }
            .onFailure { err ->
                preferences.putPendingProgress(
                    PendingProgressEntry(
                        key = key,
                        episodeId = request.episodeId,
                        audiobookId = request.audiobookId,
                        trackId = request.trackId,
                        positionSeconds = request.positionSeconds,
                        durationSeconds = request.durationSeconds,
                        completed = request.completed,
                        didSeek = request.didSeek,
                        clientUpdatedAt = request.clientUpdatedAt ?: Instant.now().toString(),
                    ),
                )
                _syncError.value = "Playback sync failed: ${err.message ?: "No connection"}"
            }
    }
}
