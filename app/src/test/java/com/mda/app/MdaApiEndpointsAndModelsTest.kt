package com.mda.app

import com.google.gson.GsonBuilder
import com.mda.app.data.model.PendingProgressEntry
import com.mda.app.data.model.PlaybackQueueItem
import com.mda.app.data.model.ReorderItem
import com.mda.app.data.model.SettingsUpdateRequest
import com.mda.app.data.network.MdaApiClient
import com.mda.app.ui.theme.ThemeMode
import com.mda.app.ui.theme.isDark
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class MdaApiEndpointsAndModelsTest {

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
    fun podcastsCrudAndOpmlImportExport() = runTest {
        server.enqueue(json("""{"podcast":{"id":3,"title":"My Pod","rssUrl":"https://example.com/rss"}}"""))
        val created = client.createPodcast("https://example.com/rss")
        assertEquals(3L, created.id)
        val createReq = server.takeRequest()
        assertEquals("POST", createReq.method)
        assertEquals("/api/podcasts", createReq.path)
        assertTrue(createReq.body.readUtf8().contains("https://example.com/rss"))

        server.enqueue(json("""{"success":true,"newEpisodes":2,"lastChecked":"2026-12-29T10:00:00Z"}"""))
        val refresh = client.refreshPodcast(3L)
        assertEquals(2, refresh.newEpisodes)
        assertEquals("/api/podcasts/3/refresh", server.takeRequest().path)

        server.enqueue(json("""{"success":true,"markedEpisodes":5}"""))
        val marked = client.markAllListened(3L)
        assertEquals(5, marked.markedEpisodes)
        assertEquals("/api/podcasts/3/mark-all-listened", server.takeRequest().path)

        server.enqueue(json("""{"success":true,"imported":4,"skipped":1}"""))
        val imported = client.importOpml("subs.opml", "<opml/>".toByteArray())
        assertEquals(4, imported.imported)
        assertEquals(1, imported.skipped)
        val importReq = server.takeRequest()
        assertEquals("/api/podcasts/import-opml", importReq.path)
        assertTrue(importReq.getHeader("Content-Type")!!.contains("multipart/form-data"))

        val expectedXml = """<opml version="2.0"><body/></opml>""".toByteArray()
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/xml")
                .setBody(String(expectedXml)),
        )
        assertArrayEquals(expectedXml, client.exportOpmlBytes())
        assertEquals("/api/podcasts/export-opml", server.takeRequest().path)
    }

    @Test
    fun episodesAndPlaylistActionsSendExpectedBodies() = runTest {
        server.enqueue(json("""{"episode":{"id":10,"isListened":true}}"""))
        val updated = client.setEpisodeListened(10L, true)
        assertTrue(updated.isListened)
        val patchReq = server.takeRequest()
        assertEquals("PATCH", patchReq.method)
        assertEquals("/api/episodes/10", patchReq.path)
        assertTrue(patchReq.body.readUtf8().contains(""""isListened":true"""))

        server.enqueue(MockResponse().setResponseCode(200))
        client.downloadEpisode(10L)
        val dlReq = server.takeRequest()
        assertEquals("POST", dlReq.method)
        assertEquals("/api/episodes/10/download", dlReq.path)

        server.enqueue(MockResponse().setResponseCode(200))
        client.deleteEpisodeDownload(10L)
        val delDlReq = server.takeRequest()
        assertEquals("DELETE", delDlReq.method)
        assertEquals("/api/episodes/10/download", delDlReq.path)

        server.enqueue(MockResponse().setResponseCode(200))
        client.reorderPlaylist(listOf(ReorderItem(7L, "audiobook"), ReorderItem(10L, "episode")))
        val reorderReq = server.takeRequest()
        assertEquals("PATCH", reorderReq.method)
        assertEquals("/api/playlist/reorder", reorderReq.path)
        val body = reorderReq.body.readUtf8()
        assertTrue(body.contains(""""type":"audiobook""""))
        assertTrue(body.contains(""""type":"episode""""))
    }

    @Test
    fun audiobooksAndSettingsEndpointsWork() = runTest {
        server.enqueue(json("""{"audiobook":{"id":7,"title":"Dune","author":"Herbert","trackCount":3,"tracks":[{"id":1,"audiobookId":7,"title":"Ch 1","duration":120,"inPlaylist":true}]}}"""))
        val book = client.getAudiobook(7L)
        assertEquals("Dune", book.title)
        assertTrue(book.tracks!!.first().selectedInPlaylist)
        assertTrue(book.isMultiTrack)
        assertEquals("/api/audiobooks/7", server.takeRequest().path)

        server.enqueue(MockResponse().setResponseCode(200))
        client.addAudiobookTrackToPlaylist(7L, 1L)
        val addTrackReq = server.takeRequest()
        assertEquals("POST", addTrackReq.method)
        assertEquals("/api/audiobooks/7/tracks/1/playlist", addTrackReq.path)

        server.enqueue(json("""{"settings":{"dailyRefreshTime":"04:30","playbackSpeed":"1.5","audiobookPlaybackSpeed":"1.2","proxyEnabled":true,"proxyConfigured":true,"appBuild":"abc123"}}"""))
        val settings = client.updateSettings(SettingsUpdateRequest(dailyRefreshTime = "04:30", proxyEnabled = true))
        assertEquals("04:30", settings.dailyRefreshTime)
        assertTrue(settings.proxyEnabled)
        assertEquals("abc123", settings.appBuild)

        server.enqueue(json("""{"proxy":{"proxyEnabled":true,"proxyConfigured":true,"status":"ok","externalIp":"1.2.3.4","country":"NL","error":null}}"""))
        val proxy = client.getProxyStatus()
        assertEquals("1.2.3.4", proxy.externalIp)
        assertEquals("NL", proxy.country)
    }

    @Test
    fun themeModeAndQueueItemHelpers() {
        assertTrue(ThemeMode.System.isDark(systemDark = true))
        assertFalse(ThemeMode.System.isDark(systemDark = false))
        assertTrue(ThemeMode.Dark.isDark(systemDark = false))
        assertFalse(ThemeMode.Light.isDark(systemDark = true))
        assertEquals(ThemeMode.Dark, ThemeMode.fromStorage("dark"))
        assertEquals(ThemeMode.System, ThemeMode.fromStorage("unknown"))

        val singleBook = PlaybackQueueItem(
            id = 5,
            type = "audiobook",
            audiobookId = 5,
            trackId = 12,
            title = "Short Story",
            author = "Writer",
            trackCount = 1,
            hasChapters = false,
        )
        assertFalse(singleBook.supportsChapters)
        assertEquals("Writer", singleBook.displaySubtitle)
        assertEquals("audiobook:5:track:12", singleBook.mediaSourceKey)

        val pending = PendingProgressEntry(
            key = "episode:10",
            episodeId = 10,
            positionSeconds = 120,
            durationSeconds = 600,
            clientUpdatedAt = "2026-12-29T10:00:00Z",
        )
        assertEquals(120, pending.positionSeconds)
    }

    private fun json(body: String): MockResponse = MockResponse()
        .setResponseCode(200)
        .setHeader("Content-Type", "application/json")
        .setBody(body)
}
