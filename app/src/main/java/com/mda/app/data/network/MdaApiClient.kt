package com.mda.app.data.network

import com.google.gson.Gson
import com.mda.app.data.model.ActivePlaybackResponse
import com.mda.app.data.model.ApiErrorEnvelope
import com.mda.app.data.model.Audiobook
import com.mda.app.data.model.AudiobookResponse
import com.mda.app.data.model.AudiobooksResponse
import com.mda.app.data.model.AuthSession
import com.mda.app.data.model.AuthUserResponse
import com.mda.app.data.model.BulkListenedResponse
import com.mda.app.data.model.Episode
import com.mda.app.data.model.EpisodeResponse
import com.mda.app.data.model.EpisodesResponse
import com.mda.app.data.model.ImportOpmlResponse
import com.mda.app.data.model.JobsStatusResponse
import com.mda.app.data.model.MarkAllListenedResponse
import com.mda.app.data.model.PlaybackQueueResponse
import com.mda.app.data.model.PlaybackState
import com.mda.app.data.model.PlaybackStateResponse
import com.mda.app.data.model.PlaybackUpdateRequest
import com.mda.app.data.model.PlaybackUpdateResponse
import com.mda.app.data.model.Podcast
import com.mda.app.data.model.PodcastRefreshResponse
import com.mda.app.data.model.PodcastResponse
import com.mda.app.data.model.PodcastsResponse
import com.mda.app.data.model.ProxyRuntimeStatus
import com.mda.app.data.model.ProxyStatusResponse
import com.mda.app.data.model.ReorderItem
import com.mda.app.data.model.SchedulerStatus
import com.mda.app.data.model.SettingsResponse
import com.mda.app.data.model.SettingsUpdateRequest
import com.mda.app.data.model.SettingsValues
import com.mda.app.data.model.SuccessResponse
import com.mda.app.data.model.User
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

class ApiException(
    message: String,
    val code: String = "HTTP_ERROR",
    val status: Int = 0,
    val path: String? = null,
) : IOException(message)

class MdaApiClient(
    baseUrl: String,
    private val okHttpClient: OkHttpClient,
    private val gson: Gson,
) {
    val baseUrl: String = baseUrl.trimEnd('/')

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val xmlMediaType = "application/xml".toMediaType()

    private val _unauthorizedEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val unauthorizedEvents: SharedFlow<Unit> = _unauthorizedEvents.asSharedFlow()

    fun resolveUrl(pathOrUrl: String?): String? {
        if (pathOrUrl.isNullOrBlank()) return null
        return if (pathOrUrl.startsWith("http://") || pathOrUrl.startsWith("https://")) {
            pathOrUrl
        } else {
            val normalized = if (pathOrUrl.startsWith("/")) pathOrUrl else "/$pathOrUrl"
            "$baseUrl$normalized"
        }
    }

    fun podcastImageUrl(podcastId: Long): String = "$baseUrl/api/podcasts/$podcastId/image"
    fun episodeAudioUrl(episodeId: Long): String = "$baseUrl/api/episodes/$episodeId/audio"
    fun audiobookCoverUrl(audiobookId: Long): String = "$baseUrl/api/audiobooks/$audiobookId/cover"
    fun audiobookTrackAudioUrl(audiobookId: Long, trackId: Long): String =
        "$baseUrl/api/audiobooks/$audiobookId/tracks/$trackId/audio"

    // --- Auth ---

    suspend fun getSession(): AuthSession =
        executeJson("GET", "/api/auth/session", AuthSession::class.java, notifyOn401 = false)

    suspend fun register(username: String, password: String): User =
        executeJson(
            "POST",
            "/api/auth/register",
            AuthUserResponse::class.java,
            body = mapOf("username" to username, "password" to password),
            notifyOn401 = false,
        ).user

    suspend fun login(username: String, password: String): User =
        executeJson(
            "POST",
            "/api/auth/login",
            AuthUserResponse::class.java,
            body = mapOf("username" to username, "password" to password),
            notifyOn401 = false,
        ).user

    suspend fun logout() {
        executeJson("POST", "/api/auth/logout", SuccessResponse::class.java, notifyOn401 = false)
    }

    // --- Podcasts ---

    suspend fun listPodcasts(): List<Podcast> =
        executeJson("GET", "/api/podcasts", PodcastsResponse::class.java).podcasts.orEmpty()

    suspend fun createPodcast(rssUrl: String): Podcast =
        executeJson(
            "POST",
            "/api/podcasts",
            PodcastResponse::class.java,
            body = mapOf("rssUrl" to rssUrl),
        ).podcast

    suspend fun deletePodcast(podcastId: Long) {
        executeEmpty("DELETE", "/api/podcasts/$podcastId")
    }

    suspend fun refreshPodcast(podcastId: Long): PodcastRefreshResponse =
        executeJson("POST", "/api/podcasts/$podcastId/refresh", PodcastRefreshResponse::class.java)

    suspend fun refreshAllPodcasts() {
        executeEmpty("POST", "/api/podcasts/refresh-all")
    }

    suspend fun markAllListened(podcastId: Long): MarkAllListenedResponse =
        executeJson(
            "POST",
            "/api/podcasts/$podcastId/mark-all-listened",
            MarkAllListenedResponse::class.java,
        )

    suspend fun listPodcastEpisodes(podcastId: Long): List<Episode> =
        executeJson("GET", "/api/podcasts/$podcastId/episodes", EpisodesResponse::class.java)
            .episodes.orEmpty()

    suspend fun importOpml(fileName: String, bytes: ByteArray): ImportOpmlResponse =
        withContext(Dispatchers.IO) {
            val part = MultipartBody.Part.createFormData(
                "file",
                fileName,
                bytes.toRequestBody(xmlMediaType),
            )
            val multipart = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addPart(part)
                .build()
            val request = Request.Builder()
                .url("$baseUrl/api/podcasts/import-opml")
                .post(multipart)
                .build()
            executeRequest(request, "/api/podcasts/import-opml", ImportOpmlResponse::class.java, true)
        }

    suspend fun exportOpmlBytes(): ByteArray = withContext(Dispatchers.IO) {
        val path = "/api/podcasts/export-opml"
        val request = Request.Builder()
            .url("$baseUrl$path")
            .get()
            .build()
        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                if (response.code == 401) _unauthorizedEvents.tryEmit(Unit)
                throw ApiException("Failed to export OPML (HTTP ${response.code})", status = response.code, path = path)
            }
            response.body?.bytes() ?: ByteArray(0)
        }
    }

    // --- Episodes ---

    suspend fun listEpisodes(): List<Episode> =
        executeJson("GET", "/api/episodes", EpisodesResponse::class.java).episodes.orEmpty()

    suspend fun getEpisode(episodeId: Long): Episode =
        executeJson("GET", "/api/episodes/$episodeId", EpisodeResponse::class.java).episode

    suspend fun setEpisodeListened(episodeId: Long, isListened: Boolean): Episode =
        executeJson(
            "PATCH",
            "/api/episodes/$episodeId",
            EpisodeResponse::class.java,
            body = mapOf("isListened" to isListened),
        ).episode

    suspend fun setBulkListened(episodeIds: List<Long>, isListened: Boolean): BulkListenedResponse =
        executeJson(
            "POST",
            "/api/episodes/bulk-listened",
            BulkListenedResponse::class.java,
            body = mapOf("episodeIds" to episodeIds, "isListened" to isListened),
        )

    suspend fun downloadEpisode(episodeId: Long) {
        executeEmpty("POST", "/api/episodes/$episodeId/download")
    }

    suspend fun deleteEpisodeDownload(episodeId: Long) {
        executeEmpty("DELETE", "/api/episodes/$episodeId/download")
    }

    // --- Playlist ---

    suspend fun addEpisodeToPlaylist(episodeId: Long) {
        executeEmpty("POST", "/api/playlist", body = mapOf("episodeId" to episodeId))
    }

    suspend fun removeEpisodeFromPlaylist(episodeId: Long) {
        executeEmpty("DELETE", "/api/playlist/$episodeId")
    }

    suspend fun reorderPlaylist(items: List<ReorderItem>) {
        executeEmpty("PATCH", "/api/playlist/reorder", body = mapOf("items" to items))
    }

    // --- Playback ---

    suspend fun getPlaybackQueue(): PlaybackQueueResponse =
        executeJson("GET", "/api/playback/queue", PlaybackQueueResponse::class.java)

    suspend fun setActivePlayback(
        episodeId: Long? = null,
        audiobookId: Long? = null,
        trackId: Long? = null,
    ): ActivePlaybackResponse {
        val body = buildMap<String, Long> {
            if (episodeId != null) put("episodeId", episodeId)
            if (audiobookId != null) put("audiobookId", audiobookId)
            if (trackId != null) put("trackId", trackId)
        }
        return executeJson("PUT", "/api/playback/active", ActivePlaybackResponse::class.java, body = body)
    }

    suspend fun getPlayback(
        episodeId: Long? = null,
        audiobookId: Long? = null,
        trackId: Long? = null,
    ): PlaybackState? {
        val query = when {
            episodeId != null -> "episodeId=$episodeId"
            audiobookId != null && trackId != null -> "audiobookId=$audiobookId&trackId=$trackId"
            audiobookId != null -> "audiobookId=$audiobookId"
            else -> ""
        }
        return executeJson("GET", "/api/playback?$query", PlaybackStateResponse::class.java).playback
    }

    suspend fun updatePlayback(request: PlaybackUpdateRequest): PlaybackUpdateResponse =
        executeJson("POST", "/api/playback", PlaybackUpdateResponse::class.java, body = request)

    // --- Audiobooks ---

    suspend fun listAudiobooks(): List<Audiobook> =
        executeJson("GET", "/api/audiobooks", AudiobooksResponse::class.java).audiobooks.orEmpty()

    suspend fun getAudiobook(id: Long): Audiobook =
        executeJson("GET", "/api/audiobooks/$id", AudiobookResponse::class.java).audiobook

    suspend fun rescanAudiobooks() {
        executeEmpty("POST", "/api/audiobooks/rescan")
    }

    suspend fun addAudiobookToPlaylist(id: Long) {
        executeEmpty("POST", "/api/audiobooks/$id/playlist")
    }

    suspend fun removeAudiobookFromPlaylist(id: Long) {
        executeEmpty("DELETE", "/api/audiobooks/$id/playlist")
    }

    suspend fun addAudiobookTrackToPlaylist(bookId: Long, trackId: Long) {
        executeEmpty("POST", "/api/audiobooks/$bookId/tracks/$trackId/playlist")
    }

    suspend fun removeAudiobookTrackFromPlaylist(bookId: Long, trackId: Long) {
        executeEmpty("DELETE", "/api/audiobooks/$bookId/tracks/$trackId/playlist")
    }

    // --- Settings & Jobs ---

    suspend fun getSettings(): SettingsValues =
        executeJson("GET", "/api/settings", SettingsResponse::class.java).settings

    suspend fun updateSettings(payload: SettingsUpdateRequest): SettingsValues =
        executeJson("PATCH", "/api/settings", SettingsResponse::class.java, body = payload).settings

    suspend fun getProxyStatus(): ProxyRuntimeStatus =
        executeJson("GET", "/api/proxy/status", ProxyStatusResponse::class.java).proxy

    suspend fun getJobsStatus(): SchedulerStatus? =
        executeJson("GET", "/api/jobs/status", JobsStatusResponse::class.java).scheduler

    // --- Internal execution ---

    private suspend fun <T> executeJson(
        method: String,
        path: String,
        clazz: Class<T>,
        body: Any? = null,
        notifyOn401: Boolean = true,
    ): T = withContext(Dispatchers.IO) {
        val request = buildRequest(method, path, body)
        executeRequest(request, path, clazz, notifyOn401)
    }

    private suspend fun executeEmpty(
        method: String,
        path: String,
        body: Any? = null,
        notifyOn401: Boolean = true,
    ) = withContext(Dispatchers.IO) {
        val request = buildRequest(method, path, body)
        okHttpClient.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throwApiError(response.code, response.message, raw, path, notifyOn401)
            }
        }
    }

    private fun buildRequest(method: String, path: String, body: Any?): Request {
        val url = "$baseUrl$path"
        val requestBody: RequestBody? = when {
            body != null -> gson.toJson(body).toRequestBody(jsonMediaType)
            method == "POST" || method == "PUT" || method == "PATCH" ->
                ByteArray(0).toRequestBody(null)
            else -> null
        }
        return Request.Builder()
            .url(url)
            .header("Cache-Control", "no-store")
            .method(method, requestBody)
            .build()
    }

    private fun <T> executeRequest(
        request: Request,
        path: String,
        clazz: Class<T>,
        notifyOn401: Boolean,
    ): T {
        okHttpClient.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throwApiError(response.code, response.message, raw, path, notifyOn401)
            }
            if (raw.isBlank()) {
                return gson.fromJson("{}", clazz)
            }
            return gson.fromJson(raw, clazz)
        }
    }

    private fun throwApiError(
        status: Int,
        fallbackMessage: String,
        rawBody: String,
        path: String,
        notifyOn401: Boolean,
    ): Nothing {
        if (status == 401 && notifyOn401) {
            _unauthorizedEvents.tryEmit(Unit)
        }
        val parsed = runCatching { gson.fromJson(rawBody, ApiErrorEnvelope::class.java) }.getOrNull()
        val message = parsed?.error?.message?.takeIf { it.isNotBlank() }
            ?: fallbackMessage.takeIf { it.isNotBlank() }
            ?: "HTTP $status"
        val code = parsed?.error?.code?.takeIf { it.isNotBlank() } ?: "HTTP_ERROR"
        throw ApiException(message = message, code = code, status = status, path = path)
    }
}
