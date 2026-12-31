package com.mda.app.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.mda.app.data.model.ActivePlaybackState
import com.mda.app.data.model.PlaybackQueueItem
import com.mda.app.data.model.PlaybackTarget
import com.mda.app.data.model.SettingsUpdateRequest
import com.mda.app.data.network.MdaApiClient
import com.mda.app.data.repository.PlaybackSyncManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

data class PlaybackUiState(
    val queue: List<PlaybackQueueItem> = emptyList(),
    val activeItem: PlaybackQueueItem? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val podcastSpeed: Float = DEFAULT_PODCAST_SPEED,
    val audiobookSpeed: Float = DEFAULT_AUDIOBOOK_SPEED,
    val isLoadingQueue: Boolean = false,
    val error: String? = null,
    val syncError: String? = null,
) {
    val activeSpeed: Float
        get() = if (activeItem?.isAudiobook == true) audiobookSpeed else podcastSpeed
}

@Singleton
class PlaybackController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val api: MdaApiClient,
    private val syncManager: PlaybackSyncManager,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _uiState = MutableStateFlow(PlaybackUiState())
    val uiState: StateFlow<PlaybackUiState> = _uiState.asStateFlow()

    private var controller: MediaController? = null
    private var connecting = false
    private var progressJob: Job? = null
    private var lastSyncedSec: Int = -1
    private var completionInFlightForKey: String? = null
    private var loadedMediaSourceKey: String? = null
    private val pendingPlayActions = mutableListOf<(MediaController) -> Unit>()

    init {
        scope.launch {
            syncManager.syncError.collect { err ->
                _uiState.update { it.copy(syncError = err) }
            }
        }
        ensureConnected()
    }

    private fun ensureConnected() {
        if (controller != null || connecting) return
        connecting = true
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener(
            {
                connecting = false
                runCatching { future.get() }
                    .onSuccess { mc ->
                        controller = mc
                        mc.addListener(playerListener)
                        applyActiveSpeed()
                        val actions = pendingPlayActions.toList()
                        pendingPlayActions.clear()
                        actions.forEach { it(mc) }
                        updateFromPlayer(mc)
                        if (mc.isPlaying) startProgressLoop()
                    }
                    .onFailure {
                        pendingPlayActions.clear()
                    }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    private fun withController(block: (MediaController) -> Unit) {
        val mc = controller
        if (mc != null) {
            block(mc)
        } else {
            pendingPlayActions.add(block)
            ensureConnected()
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _uiState.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying) {
                startProgressLoop()
            } else {
                stopProgressLoop()
                syncCurrentPosition(didSeek = false)
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val mc = controller ?: return
            _uiState.update {
                it.copy(
                    isBuffering = playbackState == Player.STATE_BUFFERING,
                    durationMs = mc.duration.coerceAtLeast(0L),
                    positionMs = mc.currentPosition.coerceAtLeast(0L),
                )
            }
            if (playbackState == Player.STATE_ENDED) {
                handleTrackCompleted()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            _uiState.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    error = "Playback error: ${error.message ?: error.errorCodeName}",
                )
            }
        }
    }

    private fun startProgressLoop() {
        if (progressJob?.isActive == true) return
        progressJob = scope.launch {
            while (isActive) {
                val mc = controller
                if (mc != null) {
                    updateFromPlayer(mc)
                    val sec = (mc.currentPosition / 1000L).toInt()
                    if (mc.isPlaying && sec > 0 && kotlin.math.abs(sec - lastSyncedSec) >= 5) {
                        syncCurrentPosition(didSeek = false)
                    }
                }
                delay(1000L)
            }
        }
    }

    private fun stopProgressLoop() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun updateFromPlayer(mc: MediaController) {
        val duration = mc.duration.coerceAtLeast(0L)
        val fallbackDuration = (_uiState.value.activeItem?.duration ?: 0) * 1000L
        _uiState.update {
            it.copy(
                isPlaying = mc.isPlaying,
                isBuffering = mc.playbackState == Player.STATE_BUFFERING,
                positionMs = mc.currentPosition.coerceAtLeast(0L),
                durationMs = if (duration > 0L) duration else fallbackDuration,
            )
        }
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    fun clearSyncError() {
        syncManager.clearError()
        scope.launch { syncManager.flushPending() }
    }

    suspend fun loadInitialData() {
        syncManager.flushPending()
        loadSpeedsFromSettings()
        refreshQueue()
    }

    suspend fun loadSpeedsFromSettings() {
        runCatching { api.getSettings() }.onSuccess { settings ->
            val podcast = parseMdaSpeedLabel(settings.playbackSpeed) ?: DEFAULT_PODCAST_SPEED
            val audiobook = parseMdaSpeedLabel(settings.audiobookPlaybackSpeed) ?: DEFAULT_AUDIOBOOK_SPEED
            _uiState.update { it.copy(podcastSpeed = podcast, audiobookSpeed = audiobook) }
            applyActiveSpeed()
        }
    }

    suspend fun refreshQueue(preferServerPosition: Boolean = true) {
        _uiState.update { it.copy(isLoadingQueue = true) }
        runCatching { api.getPlaybackQueue() }
            .onSuccess { response ->
                val queue = response.queue.orEmpty()
                val active = resolveActiveItem(queue, response.activePlayback, _uiState.value.activeItem)
                val currentLoadedKey = loadedMediaSourceKey
                val isPlayingCurrent = active != null && active.mediaSourceKey == currentLoadedKey &&
                    (controller?.isPlaying == true || controller?.playbackState == Player.STATE_READY)

                _uiState.update { state ->
                    val newPosMs = when {
                        isPlayingCurrent -> state.positionMs
                        preferServerPosition && active != null -> ((active.playback?.positionSeconds ?: 0.0) * 1000.0).toLong()
                        else -> state.positionMs
                    }
                    val newDurMs = when {
                        isPlayingCurrent && state.durationMs > 0L -> state.durationMs
                        active?.duration != null && active.duration > 0 -> active.duration * 1000L
                        else -> 0L
                    }
                    state.copy(
                        queue = queue,
                        activeItem = active,
                        positionMs = newPosMs,
                        durationMs = newDurMs,
                        isLoadingQueue = false,
                        error = null,
                    )
                }
                applyActiveSpeed()
            }
            .onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingQueue = false,
                        error = err.message ?: "Failed to load queue",
                    )
                }
            }
    }

    private fun resolveActiveItem(
        queue: List<PlaybackQueueItem>,
        activePlayback: ActivePlaybackState?,
        fallbackCurrent: PlaybackQueueItem?,
    ): PlaybackQueueItem? {
        if (queue.isEmpty()) return null
        if (activePlayback?.audiobookId != null) {
            queue.firstOrNull { it.isAudiobook && it.effectiveBookId == activePlayback.audiobookId }
                ?.let { return it }
        }
        if (activePlayback?.episodeId != null) {
            queue.firstOrNull { !it.isAudiobook && it.id == activePlayback.episodeId }
                ?.let { return it }
        }
        if (fallbackCurrent != null) {
            queue.firstOrNull { it.queueKey == fallbackCurrent.queueKey }?.let { return it }
        }
        return queue.first()
    }

    fun playItem(item: PlaybackQueueItem, startPositionSec: Int? = null) {
        val current = _uiState.value.activeItem
        if (current != null && current.mediaSourceKey != item.mediaSourceKey) {
            syncCurrentPosition(didSeek = false)
        }

        val streamUrl = if (item.isAudiobook) {
            val trackId = item.trackId ?: return
            api.audiobookTrackAudioUrl(item.effectiveBookId, trackId)
        } else {
            api.episodeAudioUrl(item.id)
        }
        val artworkUrl = if (item.isAudiobook) {
            if (item.hasCover == true || !item.coverUrl.isNullOrBlank()) {
                api.audiobookCoverUrl(item.effectiveBookId)
            } else {
                null
            }
        } else {
            api.podcastImageUrl(item.podcastId)
        }

        val resumeMs = ((startPositionSec ?: item.playback?.positionSeconds?.toInt() ?: 0).coerceAtLeast(0)) * 1000L
        completionInFlightForKey = null
        loadedMediaSourceKey = item.mediaSourceKey
        lastSyncedSec = (resumeMs / 1000L).toInt()

        _uiState.update {
            it.copy(
                activeItem = item,
                positionMs = resumeMs,
                durationMs = (item.duration ?: 0) * 1000L,
                isBuffering = true,
                error = null,
            )
        }

        scope.launch {
            runCatching {
                api.setActivePlayback(
                    episodeId = if (!item.isAudiobook) item.id else null,
                    audiobookId = if (item.isAudiobook) item.effectiveBookId else null,
                    trackId = if (item.isAudiobook) item.trackId else null,
                )
            }
        }

        val mediaMetadata = MediaMetadata.Builder()
            .setTitle(item.title)
            .setArtist(item.displaySubtitle)
            .apply {
                if (!artworkUrl.isNullOrBlank()) {
                    setArtworkUri(Uri.parse(artworkUrl))
                }
            }
            .build()

        val mediaItem = MediaItem.Builder()
            .setMediaId(item.mediaSourceKey)
            .setUri(streamUrl)
            .setMediaMetadata(mediaMetadata)
            .build()

        val speed = if (item.isAudiobook) _uiState.value.audiobookSpeed else _uiState.value.podcastSpeed

        withController { mc ->
            mc.setMediaItem(mediaItem, resumeMs)
            mc.setPlaybackSpeed(speed)
            mc.prepare()
            mc.play()
        }
    }

    fun togglePlayPause() {
        val active = _uiState.value.activeItem ?: return
        if (loadedMediaSourceKey != active.mediaSourceKey) {
            playItem(active)
            return
        }
        withController { mc ->
            if (mc.isPlaying) {
                mc.pause()
            } else {
                mc.play()
            }
        }
    }

    fun seekBy(deltaSeconds: Int) {
        val targetMs = (_uiState.value.positionMs + deltaSeconds * 1000L)
            .coerceIn(0L, _uiState.value.durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE)
        seekToMs(targetMs)
    }

    fun seekToMs(positionMs: Long) {
        val active = _uiState.value.activeItem ?: return
        val clamped = positionMs.coerceAtLeast(0L)
        _uiState.update { it.copy(positionMs = clamped) }
        if (loadedMediaSourceKey == active.mediaSourceKey) {
            withController { mc ->
                mc.seekTo(clamped)
                syncCurrentPosition(didSeek = true)
            }
        } else {
            scope.launch {
                syncManager.syncProgress(
                    item = active,
                    positionSeconds = (clamped / 1000L).toInt(),
                    durationSeconds = (_uiState.value.durationMs / 1000L).toInt(),
                    didSeek = true,
                )
            }
        }
    }

    fun setSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        val isAudiobook = _uiState.value.activeItem?.isAudiobook == true
        _uiState.update {
            if (isAudiobook) it.copy(audiobookSpeed = clamped) else it.copy(podcastSpeed = clamped)
        }
        withController { mc -> mc.setPlaybackSpeed(clamped) }
        scope.launch {
            val formatted = formatMdaSpeedLabel(clamped)
            val req = if (isAudiobook) {
                SettingsUpdateRequest(audiobookPlaybackSpeed = formatted)
            } else {
                SettingsUpdateRequest(playbackSpeed = formatted)
            }
            runCatching { api.updateSettings(req) }
        }
    }

    private fun applyActiveSpeed() {
        val mc = controller ?: return
        mc.setPlaybackSpeed(_uiState.value.activeSpeed)
    }

    private fun syncCurrentPosition(didSeek: Boolean) {
        val active = _uiState.value.activeItem ?: return
        val mc = controller
        val posMs = if (mc != null && loadedMediaSourceKey == active.mediaSourceKey) {
            mc.currentPosition.coerceAtLeast(0L)
        } else {
            _uiState.value.positionMs
        }
        val durMs = if (mc != null && mc.duration > 0L && loadedMediaSourceKey == active.mediaSourceKey) {
            mc.duration
        } else {
            _uiState.value.durationMs
        }
        val posSec = (posMs / 1000L).toInt()
        val durSec = (durMs / 1000L).toInt()
        lastSyncedSec = posSec

        scope.launch {
            syncManager.syncProgress(active, posSec, durSec, didSeek)
        }
    }

    private fun handleTrackCompleted() {
        val active = _uiState.value.activeItem ?: return
        if (completionInFlightForKey == active.mediaSourceKey) return
        completionInFlightForKey = active.mediaSourceKey
        val durSec = ((_uiState.value.durationMs.takeIf { it > 0L } ?: (active.duration ?: 0) * 1000L) / 1000L).toInt()

        scope.launch {
            val result = syncManager.syncCompletion(active, durSec)
            val nextTarget = result.getOrNull()?.nextTarget
            refreshQueue(preferServerPosition = true)
            val nextItem = findNextItem(nextTarget, active)
            if (nextItem != null) {
                playItem(nextItem)
            } else {
                _uiState.update { it.copy(isPlaying = false, positionMs = 0L) }
            }
        }
    }

    private fun findNextItem(target: PlaybackTarget?, completed: PlaybackQueueItem): PlaybackQueueItem? {
        val queue = _uiState.value.queue
        if (target != null) {
            if (target.type == "audiobook" && target.audiobookId != null) {
                val match = queue.firstOrNull { it.isAudiobook && it.effectiveBookId == target.audiobookId }
                if (match != null) {
                    return if (target.trackId != null) match.copy(trackId = target.trackId, playback = null) else match
                }
            }
            if (target.type == "episode" && target.episodeId != null) {
                queue.firstOrNull { !it.isAudiobook && it.id == target.episodeId }?.let { return it }
            }
        }
        return queue.firstOrNull { it.queueKey != completed.queueKey }
    }

    fun playAudiobookTrack(audiobookId: Long, trackId: Long, title: String, author: String, duration: Int, hasCover: Boolean, positionSec: Int) {
        val synthetic = PlaybackQueueItem(
            id = audiobookId,
            title = title,
            duration = duration,
            type = "audiobook",
            audiobookId = audiobookId,
            trackId = trackId,
            author = author,
            podcastTitle = author,
            hasCover = hasCover,
        )
        playItem(synthetic, startPositionSec = positionSec)
        scope.launch { refreshQueue(preferServerPosition = false) }
    }

    fun stopAndReset() {
        stopProgressLoop()
        loadedMediaSourceKey = null
        completionInFlightForKey = null
        lastSyncedSec = -1
        controller?.run {
            stop()
            clearMediaItems()
        }
        _uiState.value = PlaybackUiState()
    }
}

internal const val DEFAULT_PODCAST_SPEED = 1.3f
internal const val DEFAULT_AUDIOBOOK_SPEED = 1.0f

internal fun parseMdaSpeedLabel(raw: String?): Float? {
    if (raw.isNullOrBlank()) return null
    val cleaned = raw.trim()
        .replaceFirst(Regex("(?i)^speed\\s*"), "")
        .replaceFirst(Regex("(?i)x$"), "")
        .trim()
    val parsed = cleaned.toFloatOrNull()?.takeIf { it.isFinite() } ?: return null
    return parsed.coerceIn(0.5f, 2.0f)
}

internal fun formatMdaSpeedLabel(speed: Float): String {
    val safe = if (speed.isFinite()) speed.coerceIn(0.5f, 2.0f) else DEFAULT_AUDIOBOOK_SPEED
    val numeric = if (safe % 1f == 0f) {
        safe.toInt().toString()
    } else {
        "%.2f".format(java.util.Locale.US, safe).trimEnd('0').trimEnd('.')
    }
    return "Speed ${numeric}x"
}
