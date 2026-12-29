package com.mda.app.data.model

import com.google.gson.annotations.SerializedName

data class ApiErrorEnvelope(
    val error: ApiErrorBody? = null,
)

data class ApiErrorBody(
    val code: String = "HTTP_ERROR",
    val message: String = "Request failed",
)

data class User(
    val id: Long,
    val username: String,
)

data class AuthSession(
    val authenticated: Boolean = false,
    val user: User? = null,
    val setupRequired: Boolean = false,
)

data class AuthUserResponse(
    val user: User,
)

data class SuccessResponse(
    val success: Boolean = true,
)

data class Podcast(
    val id: Long,
    val title: String = "",
    val description: String? = null,
    val imageUrl: String? = null,
    val rssUrl: String? = null,
    val lastChecked: String? = null,
    val updateTime: String? = null,
)

data class PodcastsResponse(
    val podcasts: List<Podcast>? = null,
)

data class PodcastResponse(
    val podcast: Podcast,
)

data class PodcastRefreshResponse(
    val success: Boolean = true,
    val newEpisodes: Int = 0,
    val lastChecked: String? = null,
)

data class MarkAllListenedResponse(
    val success: Boolean = true,
    val markedEpisodes: Int = 0,
)

data class ImportOpmlResponse(
    val success: Boolean = true,
    val imported: Int = 0,
    val skipped: Int = 0,
)

data class Episode(
    val id: Long,
    val podcastId: Long = 0,
    val title: String = "",
    val description: String? = null,
    val showNotes: String? = null,
    val audioUrl: String? = null,
    val duration: Int? = null,
    val downloaded: Boolean = false,
    val isListened: Boolean = false,
    val publishedAt: String? = null,
)

data class EpisodesResponse(
    val episodes: List<Episode>? = null,
)

data class EpisodeResponse(
    val episode: Episode,
)

data class BulkListenedResponse(
    val success: Boolean = true,
    val updatedCount: Int = 0,
)

data class PlaybackState(
    val episodeId: Long? = null,
    val audiobookId: Long? = null,
    val trackId: Long? = null,
    val positionSeconds: Double = 0.0,
    val lastUpdated: String? = null,
)

data class ActivePlaybackState(
    val episodeId: Long? = null,
    val audiobookId: Long? = null,
    val trackId: Long? = null,
    val lastUpdated: String? = null,
)

data class ActivePlaybackResponse(
    val activePlayback: ActivePlaybackState? = null,
)

data class PlaybackStateResponse(
    val playback: PlaybackState? = null,
)

data class PlaybackQueueItem(
    val id: Long,
    val podcastId: Long = 0,
    val title: String = "",
    val description: String? = null,
    val showNotes: String? = null,
    val audioUrl: String? = null,
    val duration: Int? = null,
    val downloaded: Boolean = false,
    val isListened: Boolean = false,
    val publishedAt: String? = null,
    val type: String? = null,
    val audiobookId: Long? = null,
    val trackId: Long? = null,
    val trackNumber: Int? = null,
    val trackCount: Int? = null,
    val totalTrackCount: Int? = null,
    val hasChapters: Boolean? = null,
    val author: String? = null,
    val podcastTitle: String? = null,
    val podcastImageUrl: String? = null,
    val coverUrl: String? = null,
    val hasCover: Boolean? = null,
    val playback: PlaybackState? = null,
) {
    val isAudiobook: Boolean
        get() = type == "audiobook" || audiobookId != null

    val effectiveBookId: Long
        get() = audiobookId ?: id

    val queueKey: String
        get() = if (isAudiobook) "audiobook:$effectiveBookId" else "episode:$id"

    val mediaSourceKey: String
        get() = if (isAudiobook) {
            "audiobook:$effectiveBookId:track:${trackId ?: 0}"
        } else {
            "episode:$id"
        }

    val displaySubtitle: String
        get() = if (isAudiobook) {
            author?.takeIf { it.isNotBlank() } ?: podcastTitle.orEmpty()
        } else {
            podcastTitle.orEmpty()
        }

    val effectiveTrackCount: Int
        get() = totalTrackCount ?: trackCount ?: 0

    val supportsChapters: Boolean
        get() = isAudiobook && (hasChapters == true || effectiveTrackCount > 1)
}

data class PlaybackQueueResponse(
    val queue: List<PlaybackQueueItem>? = null,
    val activePlayback: ActivePlaybackState? = null,
)

data class PlaybackTarget(
    val type: String = "episode",
    val episodeId: Long? = null,
    val audiobookId: Long? = null,
    val trackId: Long? = null,
)

data class PlaybackUpdateRequest(
    val episodeId: Long? = null,
    val audiobookId: Long? = null,
    val trackId: Long? = null,
    val positionSeconds: Int,
    val durationSeconds: Int = 0,
    val completed: Boolean = false,
    val didSeek: Boolean = false,
    val clientUpdatedAt: String? = null,
)

data class PlaybackUpdateResponse(
    val playback: PlaybackState? = null,
    val nextTarget: PlaybackTarget? = null,
    val nextEpisodeId: Long? = null,
    val nextTrackId: Long? = null,
)

data class ReorderItem(
    val id: Long,
    val type: String,
)

data class AudiobookTrack(
    val id: Long,
    val audiobookId: Long,
    val trackNumber: Int = 0,
    val title: String = "",
    val relPath: String? = null,
    val filePath: String? = null,
    val duration: Int = 0,
    val isListened: Boolean = false,
    val inPlaylist: Boolean? = null,
    val isInPlaylist: Boolean? = null,
    val positionSeconds: Double = 0.0,
    val lastUpdated: String? = null,
) {
    val selectedInPlaylist: Boolean
        get() = inPlaylist == true || isInPlaylist == true
}

data class Audiobook(
    val id: Long,
    val title: String = "",
    val author: String? = null,
    val relPath: String? = null,
    val coverPath: String? = null,
    val hasCover: Boolean = false,
    val totalDuration: Int = 0,
    val trackCount: Int = 0,
    val listenedCount: Int = 0,
    val isListened: Boolean = false,
    val inPlaylist: Boolean? = null,
    val isInPlaylist: Boolean? = null,
    val positionSeconds: Double = 0.0,
    val activeTrackId: Long? = null,
    val tracks: List<AudiobookTrack>? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null,
) {
    val selectedInPlaylist: Boolean
        get() = inPlaylist == true || isInPlaylist == true

    val isMultiTrack: Boolean
        get() = trackCount > 1 || (tracks?.size ?: 0) > 1
}

data class AudiobooksResponse(
    val audiobooks: List<Audiobook>? = null,
)

data class AudiobookResponse(
    val audiobook: Audiobook,
)

data class SettingsValues(
    val dailyRefreshTime: String? = null,
    val playbackSpeed: String? = null,
    val audiobookPlaybackSpeed: String? = null,
    val proxyEnabled: Boolean = false,
    val proxyConfigured: Boolean = false,
    val appBuild: String? = null,
)

data class SettingsResponse(
    val settings: SettingsValues,
)

data class SettingsUpdateRequest(
    val dailyRefreshTime: String? = null,
    val playbackSpeed: String? = null,
    val audiobookPlaybackSpeed: String? = null,
    val proxyEnabled: Boolean? = null,
)

data class ProxyRuntimeStatus(
    val proxyEnabled: Boolean = false,
    val proxyConfigured: Boolean = false,
    val status: String? = null,
    val externalIp: String? = null,
    val country: String? = null,
    val error: String? = null,
)

data class ProxyStatusResponse(
    val proxy: ProxyRuntimeStatus,
)

data class SchedulerStatus(
    val state: String? = null,
    val lastRunAt: String? = null,
    val lastSuccessAt: String? = null,
    val lastFailureAt: String? = null,
    val lastError: String? = null,
)

data class JobsStatusResponse(
    val scheduler: SchedulerStatus? = null,
)

data class PendingProgressEntry(
    val key: String,
    val episodeId: Long? = null,
    val audiobookId: Long? = null,
    val trackId: Long? = null,
    val positionSeconds: Int,
    val durationSeconds: Int = 0,
    val completed: Boolean = false,
    val didSeek: Boolean = false,
    @SerializedName("clientUpdatedAt")
    val clientUpdatedAt: String,
)
