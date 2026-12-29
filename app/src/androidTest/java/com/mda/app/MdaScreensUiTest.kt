package com.mda.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mda.app.data.model.Audiobook
import com.mda.app.data.model.AudiobookTrack
import com.mda.app.data.model.PlaybackQueueItem
import com.mda.app.playback.PlaybackUiState
import com.mda.app.ui.components.ChaptersBottomSheet
import com.mda.app.ui.components.MdaBottomNavBar
import com.mda.app.ui.components.MiniPlayerBar
import com.mda.app.ui.components.NavTab
import com.mda.app.ui.components.NotificationBanner
import com.mda.app.ui.components.PlayerCard
import com.mda.app.ui.components.ShowNotesBottomSheet
import com.mda.app.ui.screens.auth.AuthScreen
import com.mda.app.ui.theme.MdaTheme
import com.mda.app.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MdaScreensUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun authScreen_loginValidatesFieldsAndSubmits() {
        var submittedUser = ""
        var submittedPass = ""
        var dismissed = false

        composeRule.setContent {
            MdaTheme(themeMode = ThemeMode.Dark) {
                AuthScreen(
                    isSetupMode = false,
                    isSubmitting = false,
                    error = "Invalid credentials",
                    onSubmit = { u, p ->
                        submittedUser = u
                        submittedPass = p
                    },
                    onDismissError = { dismissed = true },
                )
            }
        }

        composeRule.onNodeWithText("Invalid credentials").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Dismiss").performClick()
        composeRule.runOnIdle { assertTrue(dismissed) }

        composeRule.onNode(hasText("Log in") and hasClickAction()).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Enter your username").performScrollTo().performTextInput("alex")
        composeRule.onNodeWithText("Enter your password").performScrollTo().performTextInput("secret123")
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        composeRule.onNodeWithContentDescription("Show password").performScrollTo().performClick()
        composeRule.onNode(hasText("Log in") and hasClickAction()).performScrollTo().assertIsEnabled().performClick()

        composeRule.runOnIdle {
            assertEquals("alex", submittedUser)
            assertEquals("secret123", submittedPass)
        }
    }

    @Test
    fun playerCardAndMiniPlayer_dispatchControls() {
        var toggles = 0
        val seeks = mutableListOf<Int>()
        var notesOpened = false
        var speedOpened = false
        var miniOpened = false

        val state = PlaybackUiState(
            activeItem = PlaybackQueueItem(
                id = 10,
                podcastId = 1,
                title = "Great Episode",
                podcastTitle = "Tech Show",
                duration = 3600,
            ),
            positionMs = 120_000L,
            durationMs = 3_600_000L,
            podcastSpeed = 1.3f,
        )

        composeRule.setContent {
            MdaTheme(themeMode = ThemeMode.Dark) {
                androidx.compose.foundation.layout.Column {
                    PlayerCard(
                        playbackState = state,
                        onTogglePlayPause = { toggles++ },
                        onSeekBy = { seeks.add(it) },
                        onSeekToMs = {},
                        onOpenSpeed = { speedOpened = true },
                        onOpenTimeJump = {},
                        onOpenNotesOrChapters = { notesOpened = true },
                    )
                    MiniPlayerBar(
                        playbackState = state,
                        onTogglePlayPause = { toggles++ },
                        onSeekBy = { seeks.add(it) },
                        onOpenPlayer = { miniOpened = true },
                    )
                }
            }
        }

        composeRule.onAllNodesWithContentDescription("Play").onFirst().performClick()
        composeRule.onNodeWithContentDescription("Rewind 15 seconds").performClick()
        composeRule.onNodeWithContentDescription("Forward 30 seconds").performClick()
        composeRule.onNodeWithText("1.3x").performClick()
        composeRule.onNodeWithText("Show notes").performClick()
        composeRule.onNodeWithContentDescription("-15s").performClick()
        composeRule.onNodeWithContentDescription("+30s").performClick()

        composeRule.runOnIdle {
            assertEquals(1, toggles)
            assertEquals(listOf(-15, 30, -15, 30), seeks)
            assertTrue(speedOpened)
            assertTrue(notesOpened)
        }
    }

    @Test
    fun bannerAndBottomNavAndModals_work() {
        var retried = false
        var navTarget = ""
        var playedTrackId = -1L
        var toggledTrackId = -1L

        val book = Audiobook(
            id = 7,
            title = "Dune",
            author = "Herbert",
            trackCount = 2,
            tracks = listOf(
                AudiobookTrack(id = 1, audiobookId = 7, trackNumber = 1, title = "Ch 1", duration = 600, inPlaylist = true),
                AudiobookTrack(id = 2, audiobookId = 7, trackNumber = 2, title = "Ch 2", duration = 900, inPlaylist = false),
            ),
        )

        composeRule.setContent {
            MdaTheme(themeMode = ThemeMode.Dark) {
                androidx.compose.foundation.layout.Column {
                    NotificationBanner(
                        message = "Sync failed",
                        isError = true,
                        actionLabel = "Retry",
                        onAction = { retried = true },
                    )
                    MdaBottomNavBar(
                        tabs = listOf(
                            NavTab("player", "Player", R.drawable.ic_huge_play),
                            NavTab("subscriptions", "Podcasts", R.drawable.ic_huge_podcast),
                            NavTab("audiobooks", "Abooks", R.drawable.ic_huge_audio_book_01),
                            NavTab("settings", "Settings", R.drawable.ic_huge_setting_01),
                            NavTab("add_podcast", "Add", R.drawable.ic_huge_dashboard_square_add),
                        ),
                        currentRoute = "player",
                        onNavigate = { navTarget = it },
                    )
                    ChaptersBottomSheet(
                        audiobook = book,
                        coverUrl = null,
                        activeTrackId = 1L,
                        isPlaying = false,
                        onPlayTrack = { playedTrackId = it.id },
                        onToggleTrackInPlaylist = { toggledTrackId = it.id },
                        onToggleBookInPlaylist = {},
                        onDismiss = {},
                    )
                }
            }
        }

        composeRule.onNodeWithText("Retry").performClick()
        composeRule.onNodeWithText("Abooks").performClick()
        composeRule.onNodeWithText("Ch 2").performClick()

        composeRule.runOnIdle {
            assertTrue(retried)
            assertEquals("audiobooks", navTarget)
            assertEquals(2L, playedTrackId)
        }
    }

    @Test
    fun showNotesSheet_stripsHtml() {
        composeRule.setContent {
            MdaTheme(themeMode = ThemeMode.Light) {
                ShowNotesBottomSheet(
                    title = "Ep 1",
                    subtitle = "Pod",
                    notesHtml = "<p>Hello <b>world</b></p>",
                    onDismiss = {},
                )
            }
        }
        composeRule.onNodeWithText("Hello world").assertIsDisplayed()
    }

    @Test
    fun chaptersSheet_autoScrollsToActiveChapter() {
        val tracks = (1..25).map { idx ->
            AudiobookTrack(
                id = idx.toLong(),
                audiobookId = 9,
                trackNumber = idx,
                title = "Chapter $idx",
                duration = 600,
                inPlaylist = true,
            )
        }
        val book = Audiobook(
            id = 9,
            title = "Long Book",
            author = "Author",
            trackCount = 25,
            tracks = tracks,
        )

        composeRule.setContent {
            MdaTheme(themeMode = ThemeMode.Dark) {
                ChaptersBottomSheet(
                    audiobook = book,
                    coverUrl = null,
                    activeTrackId = 20L,
                    isPlaying = true,
                    onPlayTrack = {},
                    onToggleTrackInPlaylist = {},
                    onToggleBookInPlaylist = {},
                    onDismiss = {},
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            runCatching {
                composeRule.onNodeWithText("Chapter 20").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
    }

    @Test
    fun miniPlayer_readableAtEnlargedFontScale() {
        val state = PlaybackUiState(
            activeItem = PlaybackQueueItem(
                id = 10,
                podcastId = 1,
                title = "Very Long Podcast Episode Title For Accessibility",
                podcastTitle = "Tech Show",
                duration = 3600,
            ),
            positionMs = 120_000L,
            durationMs = 3_600_000L,
            isPlaying = true,
        )
        composeRule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(1f, fontScale = 1.5f),
            ) {
                MdaTheme(themeMode = ThemeMode.Dark) {
                    MiniPlayerBar(
                        playbackState = state,
                        onTogglePlayPause = {},
                        onSeekBy = {},
                        onOpenPlayer = {},
                    )
                }
            }
        }
        composeRule.onNodeWithContentDescription("Pause").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("-15s").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("+30s").assertIsDisplayed()
    }
}
