package com.mda.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.gson.GsonBuilder
import com.mda.app.data.model.PlaybackQueueItem
import com.mda.app.data.network.MdaApiClient
import com.mda.app.data.network.PersistentCookieJar
import com.mda.app.data.preferences.AppPreferences
import com.mda.app.data.repository.AuthRepository
import com.mda.app.data.repository.AuthState
import com.mda.app.data.repository.PlaybackSyncManager
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SyncAndAuthE2ETest {

    private lateinit var context: Context
    private lateinit var server: MockWebServer
    private lateinit var cookieJar: PersistentCookieJar
    private lateinit var preferences: AppPreferences
    private lateinit var api: MdaApiClient
    private lateinit var authRepo: AuthRepository
    private lateinit var syncManager: PlaybackSyncManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        server = MockWebServer()
        server.start(java.net.InetAddress.getByName("127.0.0.1"), 0)

        val prefs = context.getSharedPreferences("test_auth_cookies", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        cookieJar = PersistentCookieJar(prefs)

        val gson = GsonBuilder().create()
        val okHttp = OkHttpClient.Builder().cookieJar(cookieJar).build()
        api = MdaApiClient(server.url("/").toString().trimEnd('/'), okHttp, gson)
        preferences = AppPreferences(context, gson)
        runBlocking { preferences.clearPendingProgress() }

        authRepo = AuthRepository(api, cookieJar, preferences)
        syncManager = PlaybackSyncManager(api, preferences)
    }

    @After
    fun tearDown() {
        runBlocking { preferences.clearPendingProgress() }
        server.shutdown()
    }

    @Test
    fun authFlow_setupRequired_loginSetsCookie_401DropsSession_logoutClearsCookie() = runBlocking {
        // 1. Setup required
        server.enqueue(json("""{"authenticated":false,"user":null,"setupRequired":true}"""))
        authRepo.checkSession()
        assertEquals(AuthState.SetupRequired, authRepo.authState.value)

        // 2. Login stores session cookie
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setHeader("Set-Cookie", "mda_session=abc.sig; Path=/; HttpOnly; Max-Age=86400")
                .setBody("""{"user":{"id":1,"username":"alex"}}"""),
        )
        val loginRes = authRepo.login("alex", "secret")
        assertTrue(loginRes.isSuccess)
        assertTrue(authRepo.authState.value is AuthState.Authenticated)

        // Verify subsequent call carries the cookie
        server.enqueue(json("""{"podcasts":[]}"""))
        api.listPodcasts()
        server.takeRequest() // session
        server.takeRequest() // login
        val podReq = server.takeRequest()
        assertTrue(podReq.getHeader("Cookie").orEmpty().contains("mda_session=abc.sig"))

        // 3. 401 returns AuthState to Unauthenticated and clears cookie
        server.enqueue(
            MockResponse()
                .setResponseCode(401)
                .setHeader("Content-Type", "application/json")
                .setBody("""{"error":{"code":"UNAUTHORIZED","message":"expired"}}"""),
        )
        runCatching { api.listPodcasts() }
        val deadline = System.currentTimeMillis() + 3_000L
        while (authRepo.authState.value !is AuthState.Unauthenticated && System.currentTimeMillis() < deadline) {
            Thread.sleep(50L)
        }
        assertEquals(AuthState.Unauthenticated, authRepo.authState.value)

        // 4. Logout clears cookies & pending progress
        server.enqueue(json("""{"success":true}"""))
        authRepo.logout()
        assertEquals(AuthState.Unauthenticated, authRepo.authState.value)
        assertTrue(preferences.getPendingProgress().isEmpty())
    }

    @Test
    fun syncManager_persistsDirtyProgressOnFailure_andFlushesBeforeNewerUpdate() = runBlocking {
        val ep = PlaybackQueueItem(id = 42, podcastId = 1, title = "Ep 42", podcastTitle = "Pod", duration = 600)

        // 1. Server returns 500 -> update stored as pending dirty entry
        server.enqueue(MockResponse().setResponseCode(500).setBody("server down"))
        val firstAttempt = syncManager.syncProgress(ep, positionSeconds = 120, durationSeconds = 600)
        assertTrue(firstAttempt.isFailure)
        assertNotNull(syncManager.syncError.value)

        val pending = preferences.getPendingProgress()
        assertEquals(1, pending.size)
        assertEquals(120, pending["episode:42"]?.positionSeconds)

        // 2. Server recovers -> next sync flushes pending (120) BEFORE sending newer (150)
        server.enqueue(json("""{"playback":{"episodeId":42,"positionSeconds":120,"lastUpdated":"2026-12-29T10:00:00Z"}}"""))
        server.enqueue(json("""{"playback":{"episodeId":42,"positionSeconds":150,"lastUpdated":"2026-12-29T10:00:05Z"}}"""))
        val secondAttempt = syncManager.syncProgress(ep, positionSeconds = 150, durationSeconds = 600)
        assertTrue(secondAttempt.isSuccess)
        assertNull(syncManager.syncError.value)
        assertTrue(preferences.getPendingProgress().isEmpty())

        server.takeRequest() // failed 500 attempt
        val flushedReq = server.takeRequest()
        val newerReq = server.takeRequest()
        assertTrue("Expected pending 120s flushed first", flushedReq.body.readUtf8().contains(""""positionSeconds":120"""))
        assertTrue("Expected newer 150s sent second", newerReq.body.readUtf8().contains(""""positionSeconds":150"""))
    }

    private fun json(body: String): MockResponse = MockResponse()
        .setResponseCode(200)
        .setHeader("Content-Type", "application/json")
        .setBody(body)
}
