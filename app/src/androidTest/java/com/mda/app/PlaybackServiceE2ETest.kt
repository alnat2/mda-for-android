package com.mda.app

import android.content.Context
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.gson.GsonBuilder
import com.mda.app.data.model.PlaybackQueueItem
import com.mda.app.data.network.MdaApiClient
import com.mda.app.data.network.PersistentCookieJar
import com.mda.app.data.preferences.AppPreferences
import com.mda.app.data.repository.PlaybackSyncManager
import com.mda.app.playback.PlaybackController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CopyOnWriteArrayList

@RunWith(AndroidJUnit4::class)
class PlaybackServiceE2ETest {

    private lateinit var context: Context
    private lateinit var server: MockWebServer
    private lateinit var cookieJar: PersistentCookieJar
    private lateinit var api: MdaApiClient
    private lateinit var preferences: AppPreferences
    private lateinit var syncManager: PlaybackSyncManager
    private lateinit var playbackController: PlaybackController

    private val recordedRequests = CopyOnWriteArrayList<RecordedRequest>()
    private val recordedBodies = CopyOnWriteArrayList<Pair<String, String>>()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        server = MockWebServer()
        server.start(java.net.InetAddress.getByName("127.0.0.1"), 0)

        val appOkHttp = (context.applicationContext as MdaApplication).okHttpClient
        val appCookieJar = appOkHttp.cookieJar as PersistentCookieJar
        appCookieJar.clear()
        cookieJar = appCookieJar

        val baseUrl = server.url("/").toString().trimEnd('/')
        val loginUrl = "$baseUrl/api/auth/login".toHttpUrl()
        cookieJar.saveFromResponse(
            loginUrl,
            listOf(
                Cookie.Builder()
                    .name("mda_session")
                    .value("e2e-signed-cookie")
                    .domain(loginUrl.host)
                    .path("/")
                    .expiresAt(System.currentTimeMillis() + 3_600_000L)
                    .build(),
            ),
        )

        val gson = GsonBuilder().create()
        api = MdaApiClient(baseUrl, appOkHttp, gson)
        preferences = AppPreferences(context, gson)
        runBlocking { preferences.clearPendingProgress() }
        syncManager = PlaybackSyncManager(api, preferences)

        playbackController = runBlocking(Dispatchers.Main) {
            PlaybackController(context, api, syncManager)
        }
    }

    @After
    fun tearDown() {
        runBlocking(Dispatchers.Main) {
            playbackController.stopAndReset()
        }
        runBlocking { preferences.clearPendingProgress() }
        cookieJar.clear()
        server.shutdown()
    }

    @Test
    fun podcastStreamSendsCookie_plays_seeks_changesSpeed_andAutoAdvancesOnCompletion() {
        val longWav = generateSilenceWavBytes(durationMs = 8_000)
        val shortWav = generateSilenceWavBytes(durationMs = 900)

        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                recordedRequests.add(request)
                val path = request.path.orEmpty()
                val body = request.body.clone().readUtf8()
                if (body.isNotBlank()) recordedBodies.add(path to body)

                return when {
                    path == "/api/episodes/101/audio" -> wavResponse(longWav, request)
                    path == "/api/episodes/102/audio" -> wavResponse(shortWav, request)
                    path == "/api/audiobooks/7/tracks/31/audio" -> wavResponse(longWav, request)
                    path == "/api/playback/active" -> jsonResponse("""{"activePlayback":{"episodeId":101,"lastUpdated":"2026-12-29T10:00:00Z"}}""")
                    path == "/api/playback" && request.method == "POST" -> {
                        if (body.contains(""""episodeId":102""") && body.contains(""""completed":true""")) {
                            jsonResponse(
                                """{"playback":{"episodeId":102,"positionSeconds":1,"lastUpdated":"2026-12-29T10:00:01Z"},"nextTarget":{"type":"audiobook","audiobookId":7,"trackId":31},"nextEpisodeId":null,"nextTrackId":31}""",
                            )
                        } else {
                            jsonResponse("""{"playback":{"episodeId":101,"positionSeconds":1,"lastUpdated":"2026-12-29T10:00:00Z"},"nextTarget":null}""")
                        }
                    }
                    path == "/api/playback/queue" -> jsonResponse(
                        """
                        {
                          "queue": [
                            {
                              "id": 7,
                              "type": "audiobook",
                              "audiobookId": 7,
                              "trackId": 31,
                              "title": "Chapter 1",
                              "author": "E2E Author",
                              "podcastTitle": "E2E Book",
                              "trackCount": 2,
                              "hasChapters": true,
                              "duration": 8
                            }
                          ],
                          "activePlayback": {"audiobookId": 7, "trackId": 31, "lastUpdated": "2026-12-29T10:00:01Z"}
                        }
                        """.trimIndent(),
                    )
                    path == "/api/settings" && request.method == "PATCH" -> jsonResponse(
                        """{"settings":{"dailyRefreshTime":"03:00","playbackSpeed":"Speed 1.5x","audiobookPlaybackSpeed":"Speed 1.2x","proxyEnabled":false,"proxyConfigured":false,"appBuild":"test"}}""",
                    )
                    else -> jsonResponse("{}")
                }
            }
        }

        // 1. Play podcast episode 101
        val ep101 = PlaybackQueueItem(id = 101, podcastId = 1, title = "Ep 101", podcastTitle = "Test Pod", duration = 8)
        runBlocking(Dispatchers.Main) { playbackController.playItem(ep101) }

        waitUntil(12_000L, "Expected episode 101 to start playing") {
            playbackController.uiState.value.isPlaying && playbackController.uiState.value.durationMs >= 7_000L
        }

        // Verify session cookie was sent by ExoPlayer OkHttpDataSource
        val audioReq = recordedRequests.firstOrNull { it.path == "/api/episodes/101/audio" }
        assertNotNull("Expected HTTP request for /api/episodes/101/audio", audioReq)
        val cookieHeader = audioReq?.getHeader("Cookie").orEmpty()
        assertTrue("Expected Cookie header on audio request (${audioReq?.requestUrl}), got: '$cookieHeader'", cookieHeader.contains("mda_session=e2e-signed-cookie"))

        // 2. Verify seek sends didSeek:true
        runBlocking(Dispatchers.Main) { playbackController.seekToMs(3_000L) }
        waitUntil(5_000L, "Expected didSeek:true sync") {
            recordedBodies.any { (p, b) -> p == "/api/playback" && b.contains(""""didSeek":true""") }
        }

        // 3. Verify pause works
        runBlocking(Dispatchers.Main) { playbackController.togglePlayPause() }
        waitUntil(5_000L, "Expected player to pause") { !playbackController.uiState.value.isPlaying }

        // 4. Verify speed change sends PATCH /api/settings for podcasts
        runBlocking(Dispatchers.Main) { playbackController.setSpeed(1.5f) }
        waitUntil(5_000L, "Expected PATCH /api/settings with playbackSpeed") {
            recordedBodies.any { (p, b) -> p == "/api/settings" && b.contains(""""playbackSpeed":"Speed 1.5x"""") }
        }
        assertEquals(1.5f, playbackController.uiState.value.podcastSpeed, 0.01f)

        // 5. Play short episode 102 -> STATE_ENDED -> completed:true -> auto-advance to audiobook 7 track 31
        val ep102 = PlaybackQueueItem(id = 102, podcastId = 1, title = "Ep 102 Short", podcastTitle = "Test Pod", duration = 1)
        runBlocking(Dispatchers.Main) { playbackController.playItem(ep102) }

        waitUntil(12_000L, "Expected explicit completion sync for episode 102") {
            recordedBodies.any { (p, b) ->
                p == "/api/playback" && b.contains(""""episodeId":102""") && b.contains(""""completed":true""")
            }
        }
        waitUntil(12_000L, "Expected auto-advance to audiobook 7 track 31") {
            val active = playbackController.uiState.value.activeItem
            active != null && active.isAudiobook && active.effectiveBookId == 7L && active.trackId == 31L
        }
        waitUntil(10_000L, "Expected audiobook stream request with cookie") {
            recordedRequests.any {
                it.path == "/api/audiobooks/7/tracks/31/audio" &&
                    it.getHeader("Cookie").orEmpty().contains("mda_session=e2e-signed-cookie")
            }
        }

        // 6. Verify audiobook speed updates separately from podcast speed
        runBlocking(Dispatchers.Main) { playbackController.setSpeed(1.2f) }
        waitUntil(5_000L, "Expected PATCH /api/settings with audiobookPlaybackSpeed") {
            recordedBodies.any { (p, b) -> p == "/api/settings" && b.contains(""""audiobookPlaybackSpeed":"Speed 1.2x"""") }
        }
        assertEquals(1.5f, playbackController.uiState.value.podcastSpeed, 0.01f)
        assertEquals(1.2f, playbackController.uiState.value.audiobookSpeed, 0.01f)
    }

    @Test
    fun brokenAudioStream_surfacesPlaybackErrorInsteadOfHanging() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return when (request.path) {
                    "/api/episodes/999/audio" -> MockResponse().setResponseCode(404).setBody("not found")
                    "/api/playback/active" -> jsonResponse("""{"activePlayback":{"episodeId":999,"lastUpdated":"2026-12-29T10:00:00Z"}}""")
                    else -> jsonResponse("{}")
                }
            }
        }

        val broken = PlaybackQueueItem(id = 999, podcastId = 1, title = "Broken Ep", podcastTitle = "Test Pod", duration = 60)
        runBlocking(Dispatchers.Main) { playbackController.playItem(broken) }

        waitUntil(10_000L, "Expected playback error state on 404 stream") {
            !playbackController.uiState.value.error.isNullOrBlank() && !playbackController.uiState.value.isPlaying
        }
        assertFalse(playbackController.uiState.value.isPlaying)
    }

    @Test
    fun emptyQueuePlay_isSafeNoOp() {
        runBlocking(Dispatchers.Main) {
            playbackController.stopAndReset()
            playbackController.togglePlayPause()
            playbackController.seekBy(30)
            playbackController.seekBy(-15)
        }
        assertFalse(playbackController.uiState.value.isPlaying)
        assertEquals(0L, playbackController.uiState.value.positionMs)
    }

    private fun waitUntil(timeoutMs: Long, message: String, condition: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        while (SystemClock.elapsedRealtime() < deadline) {
            if (condition()) return
            Thread.sleep(100L)
        }
        assertTrue(message, condition())
    }

    private fun jsonResponse(body: String): MockResponse = MockResponse()
        .setResponseCode(200)
        .setHeader("Content-Type", "application/json")
        .setBody(body)

    private fun wavResponse(bytes: ByteArray, request: RecordedRequest): MockResponse {
        val range = request.getHeader("Range")
        if (range != null && range.startsWith("bytes=")) {
            val parts = range.removePrefix("bytes=").split("-")
            val start = parts[0].toIntOrNull() ?: 0
            val end = parts.getOrNull(1)?.toIntOrNull()?.coerceAtMost(bytes.lastIndex) ?: bytes.lastIndex
            if (start in bytes.indices && end >= start) {
                val slice = bytes.copyOfRange(start, end + 1)
                return MockResponse()
                    .setResponseCode(206)
                    .setHeader("Content-Type", "audio/wav")
                    .setHeader("Accept-Ranges", "bytes")
                    .setHeader("Content-Range", "bytes $start-$end/${bytes.size}")
                    .setBody(Buffer().write(slice))
            }
        }
        return MockResponse()
            .setResponseCode(200)
            .setHeader("Content-Type", "audio/wav")
            .setHeader("Accept-Ranges", "bytes")
            .setBody(Buffer().write(bytes))
    }

    private fun generateSilenceWavBytes(durationMs: Int, sampleRate: Int = 8_000): ByteArray {
        val numSamples = (sampleRate * durationMs) / 1000
        val dataSize = numSamples * 2
        val buffer = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put("RIFF".toByteArray(Charsets.US_ASCII))
        buffer.putInt(36 + dataSize)
        buffer.put("WAVE".toByteArray(Charsets.US_ASCII))
        buffer.put("fmt ".toByteArray(Charsets.US_ASCII))
        buffer.putInt(16) // PCM chunk size
        buffer.putShort(1) // PCM format
        buffer.putShort(1) // mono
        buffer.putInt(sampleRate)
        buffer.putInt(sampleRate * 2) // byte rate
        buffer.putShort(2) // block align
        buffer.putShort(16) // bits per sample
        buffer.put("data".toByteArray(Charsets.US_ASCII))
        buffer.putInt(dataSize)
        // Silent 16-bit PCM samples already zero-initialized
        return buffer.array()
    }
}
