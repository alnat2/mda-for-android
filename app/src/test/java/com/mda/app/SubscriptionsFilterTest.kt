package com.mda.app

import com.mda.app.data.model.Episode
import com.mda.app.data.model.Podcast
import com.mda.app.ui.screens.subscriptions.PendingUnsubscribeUi
import com.mda.app.ui.screens.subscriptions.SubscriptionsUiState
import org.junit.Assert.assertEquals
import org.junit.Test

class SubscriptionsFilterTest {

    private val p1 = Podcast(id = 1L, title = "All Listened")
    private val p2 = Podcast(id = 2L, title = "Has Unlistened")
    private val p3 = Podcast(id = 3L, title = "Listened But In Playlist")

    private val episodes = mapOf(
        1L to listOf(
            Episode(id = 101L, podcastId = 1L, title = "Old 1", isListened = true),
        ),
        2L to listOf(
            Episode(id = 201L, podcastId = 2L, title = "New 1", isListened = false),
            Episode(id = 202L, podcastId = 2L, title = "Old 2", isListened = true),
        ),
        3L to listOf(
            Episode(id = 301L, podcastId = 3L, title = "Queued 1", isListened = true),
        ),
    )

    @Test
    fun defaultMode_showsOnlyUnlistenedOrInPlaylistPodcastsAndEpisodes() {
        val state = SubscriptionsUiState(
            podcasts = listOf(p1, p2, p3),
            episodesByPodcast = episodes,
            playlistEpisodeIds = setOf(301L),
            showAllEpisodes = false,
        )

        assertEquals(listOf(2L, 3L), state.visiblePodcasts.map { it.id })
        assertEquals(1, state.podcastsWithUnlistenedCount)
        assertEquals(listOf(201L), state.visibleEpisodesFor(2L).map { it.id })
        assertEquals(listOf(301L), state.visibleEpisodesFor(3L).map { it.id })
    }

    @Test
    fun showAllMode_andPendingUnsubscribe_behaveAsMda() {
        val state = SubscriptionsUiState(
            podcasts = listOf(p1, p2, p3),
            episodesByPodcast = episodes,
            playlistEpisodeIds = setOf(301L),
            showAllEpisodes = true,
            pendingUnsubscribe = PendingUnsubscribeUi(2L, "Has Unlistened", 10),
        )

        assertEquals(listOf(1L, 3L), state.visiblePodcasts.map { it.id })
        assertEquals(0, state.podcastsWithUnlistenedCount)
        assertEquals(listOf(101L), state.visibleEpisodesFor(1L).map { it.id })
    }
}
