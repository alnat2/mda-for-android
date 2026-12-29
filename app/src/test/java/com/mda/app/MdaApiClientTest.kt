package com.mda.app

import com.google.gson.GsonBuilder
import com.mda.app.data.model.Audiobook
import com.mda.app.data.model.PlaybackUpdateRequest
import com.mda.app.data.network.ApiException
import com.mda.app.data.network.MdaApiClient
import com.mda.app.ui.screens.audiobooks.AudiobooksUiState
import com.mda.app.ui.util.Formatters
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class MdaApiClientTest {

    private lateinit var server: MockWebServer
    private lateinit var client: MdaApiClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = MdaApiClient(
            baseUrl = server.url("/").toString(),
            okHttpClient = OkHttpClient(),
            gson = GsonBuilder().create(),
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun getSession_parsesAuthenticatedUser() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody("""{"authenticated":true,"user":{"id":1,"username":"alex"},"setupRequired":false}"""),
        )

        val session = client.getSession()
        assertTrue(session.authenticated)
        assertEquals("alex", session.user?.username)
        assertFalse(session.setupRequired)
        assertEquals("/api/auth/session", server.takeRequest().path)
    }

    @Test
    fun getPlaybackQueue_parsesMixedEpisodesAndAudiobooks() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody(
                    """
                    {
                      "queue": [
                        {
                          "id": 10,
                          "podcastId": 2,
                          "title": "Episode 1",
                          "podcastTitle": "Tech Pod",
                          "duration": 1800,
                          "downloaded": true,
                          "isListened": false
                        },
                        {
                          "id": 7,
                          "type": "audiobook",
                          "audiobookId": 7,
                          "trackId": 31,
                          "title": "Chapter 2",
                          "author": "Author A",
                          "podcastTitle": "Book Title",
                          "trackCount": 5,
                          "hasChapters": true,
                          "hasCover": true,
                          "duration": 900
                        }
                      ],
                      "activePlayback": {
                        "audiobookId": 7,
                        "trackId": 31,
                        "lastUpdated": "2026-12-29T10:00:00Z"
                      }
                    }
                    """.trimIndent(),
                ),
        )

        val response = client.getPlaybackQueue()
        val queue = response.queue.orEmpty()
        assertEquals(2, queue.size)
        assertFalse(queue[0].isAudiobook)
        assertEquals("episode:10", queue[0].queueKey)
        assertTrue(queue[1].isAudiobook)
        assertEquals("audiobook:7", queue[1].queueKey)
        assertEquals("audiobook:7:track:31", queue[1].mediaSourceKey)
        assertTrue(queue[1].supportsChapters)
    }

    @Test
    fun updatePlayback_sendsExplicitCompletionAndParsesNextTarget() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody(
                    """
                    {
                      "playback": {"episodeId": 10, "positionSeconds": 1800, "lastUpdated": "2026-12-29T10:00:00Z"},
                      "nextTarget": {"type": "audiobook", "audiobookId": 7, "trackId": 31},
                      "nextEpisodeId": null,
                      "nextTrackId": 31
                    }
                    """.trimIndent(),
                ),
        )

        val res = client.updatePlayback(
            PlaybackUpdateRequest(
                episodeId = 10,
                positionSeconds = 1800,
                durationSeconds = 1800,
                completed = true,
            ),
        )
        assertEquals("audiobook", res.nextTarget?.type)
        assertEquals(7L, res.nextTarget?.audiobookId)
        assertEquals(31L, res.nextTarget?.trackId)

        val recorded = server.takeRequest()
        assertEquals("POST", recorded.method)
        assertEquals("/api/playback", recorded.path)
        assertTrue(recorded.body.readUtf8().contains(""""completed":true"""))
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @Test
    fun unauthorizedResponse_emitsEventAndThrowsApiException() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(401)
                .setHeader("Content-Type", "application/json")
                .setBody("""{"error":{"code":"UNAUTHORIZED","message":"Authentication required"}}"""),
        )

        var emitted = false
        val job = launch(kotlinx.coroutines.test.UnconfinedTestDispatcher(testScheduler)) {
            client.unauthorizedEvents.first()
            emitted = true
        }

        val error = runCatching { client.listPodcasts() }.exceptionOrNull()
        assertTrue(error is ApiException)
        assertEquals(401, (error as ApiException).status)
        assertEquals("UNAUTHORIZED", error.code)
        job.join()
        assertTrue(emitted)
    }

    @Test
    fun formattersAndAudiobookHierarchyWork() {
        assertEquals("1:02:05", Formatters.formatTimeMs(3_725_000L))
        assertEquals("12:34", Formatters.formatTimeMs(754_000L))
        assertEquals("1h 15m", Formatters.formatDurationShort(4500))
        assertEquals("1.3x", Formatters.formatSpeed(1.3f))
        assertEquals("Hello\n\nWorld", Formatters.stripHtml("<p>Hello</p><p>World</p>"))

        val state = AudiobooksUiState(
            allBooks = listOf(
                Audiobook(id = 1, title = "Book A", relPath = "SciFi/Author1/BookA.m4b"),
                Audiobook(id = 2, title = "Book B", relPath = "RootBook.mp3"),
            ),
            currentFolder = "",
        )
        assertEquals(listOf("SciFi"), state.subFolders)
        assertEquals(listOf("Book B"), state.visibleBooks.map { it.title })

        val nested = state.copy(currentFolder = "SciFi/Author1")
        assertEquals(emptyList<String>(), nested.subFolders)
        assertEquals(listOf("Book A"), nested.visibleBooks.map { it.title })
    }
}
