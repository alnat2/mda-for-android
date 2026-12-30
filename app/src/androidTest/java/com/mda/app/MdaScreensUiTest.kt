package com.mda.app

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mda.app.data.model.Audiobook
import com.mda.app.data.model.AudiobookTrack
import com.mda.app.ui.components.AddPodcastMobile
import com.mda.app.ui.components.AddPodcastMode
import com.mda.app.ui.components.ChaptersModal
import com.mda.app.ui.components.MdaBottomNav
import com.mda.app.ui.components.MdaNavTab
import com.mda.app.ui.components.MdaStatusBanner
import com.mda.app.ui.components.MiniPlayer
import com.mda.app.ui.components.PlayerPlaylistItem
import com.mda.app.ui.components.PlayerView
import com.mda.app.ui.components.ShowNotesMobile
import com.mda.app.ui.components.StatusBannerType
import com.mda.app.ui.components.SubscriptionEpisodeItem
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
        composeRule.onNodeWithTag("auth_username_input").performScrollTo().performTextInput("alex")
        composeRule.onNodeWithTag("auth_password_input").performScrollTo().performTextInput("secret123")
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        composeRule.onNodeWithContentDescription("Show password").performScrollTo().performClick()
        composeRule.onNode(hasText("Log in") and hasClickAction()).performScrollTo().assertIsEnabled().performClick()

        composeRule.runOnIdle {
            assertEquals("alex", submittedUser)
            assertEquals("secret123", submittedPass)
        }
    }

    @Test
    fun playerViewAndMiniPlayer_dispatchControls() {
        var toggles = 0
        var rewinds = 0
        var forwards = 0
        var notesOpened = false

        composeRule.setContent {
            MdaTheme(themeMode = ThemeMode.Dark) {
                Column {
                    PlayerView(
                        title = "Great Episode",
                        podcastTitle = "Tech Show",
                        elapsedLabel = "02:00",
                        durationLabel = "58:00",
                        progress = 0.05f,
                        isPlaying = false,
                        speedLabel = "1.5",
                        onSpeedChange = {},
                        onPlayClick = { toggles++ },
                        onSeekBackward = { rewinds++ },
                        onSeekForward = { forwards++ },
                        onSeekTo = {},
                        onNotesClick = { notesOpened = true },
                    )
                    MiniPlayer(
                        isPlaying = false,
                        onPlayToggle = { toggles++ },
                        onSeekBackward = { rewinds++ },
                        onSeekForward = { forwards++ },
                    )
                }
            }
        }

        composeRule.onNodeWithTag("player_seek_bar").assertIsDisplayed()
        composeRule.onNodeWithText("1.5").assertIsDisplayed()
        composeRule.onNodeWithText("Show notes").performClick()
        composeRule.onNodeWithTag("mini_player").assertIsDisplayed()
        composeRule.onNodeWithTag("mini_player_play_pause").performClick()
        composeRule.onNodeWithTag("mini_player_seek_backward").performClick()
        composeRule.onNodeWithTag("mini_player_seek_forward").performClick()
        composeRule.onAllNodesWithContentDescription("Play")[0].performClick()

        composeRule.runOnIdle {
            assertEquals(2, toggles)
            assertEquals(1, rewinds)
            assertEquals(1, forwards)
            assertTrue(notesOpened)
        }
    }

    @Test
    fun episodeRows_matchFigmaControlCounts() {
        composeRule.setContent {
            MdaTheme(themeMode = ThemeMode.Dark) {
                Column {
                    PlayerPlaylistItem(
                        title = "Queued Episode",
                        duration = "45m",
                        isCurrent = true,
                        isPlaying = false,
                        onRemoveFromPlaylist = {},
                        onPlayToggle = {},
                    )
                    SubscriptionEpisodeItem(
                        title = "Sub Episode",
                        duration = "32m",
                        date = "31.03.26",
                        inPlaylist = false,
                        isListened = false,
                    )
                }
            }
        }

        composeRule.onAllNodesWithTag("player_episode_remove_action").assertCountEquals(1)
        composeRule.onAllNodesWithTag("player_episode_play_action").assertCountEquals(1)
        composeRule.onAllNodesWithTag("episode_action_icon_playlist").assertCountEquals(1)
        composeRule.onAllNodesWithTag("episode_action_icon_notes").assertCountEquals(1)
        composeRule.onAllNodesWithTag("episode_action_icon_listened").assertCountEquals(1)
    }

    @Test
    fun bannerAndBottomNav_work() {
        var retried = false
        var navTarget = ""

        composeRule.setContent {
            MdaTheme(themeMode = ThemeMode.Dark) {
                Column {
                    MdaStatusBanner(
                        message = "Sync failed",
                        type = StatusBannerType.Error,
                        actionLabel = "Retry",
                        onAction = { retried = true },
                    )
                    MdaBottomNav(
                        tabs = listOf(
                            MdaNavTab("player", "Player", R.drawable.ic_huge_play),
                            MdaNavTab("subscriptions", "Podcasts", R.drawable.ic_huge_podcast),
                            MdaNavTab("audiobooks", "Abooks", R.drawable.ic_huge_audio_book_01),
                            MdaNavTab("settings", "Settings", R.drawable.ic_huge_setting_01),
                            MdaNavTab("add_podcast", "Add", R.drawable.ic_huge_dashboard_square_add),
                        ),
                        currentRoute = "player",
                        onNavigate = { navTarget = it },
                    )
                }
            }
        }

        composeRule.onNodeWithText("Retry").performClick()
        composeRule.onNodeWithText("Abooks").performClick()

        composeRule.runOnIdle {
            assertTrue(retried)
            assertEquals("audiobooks", navTarget)
        }
    }

    @Test
    fun addPodcastModal_showsThreeTabsIncludingAudioUrlStub() {
        var selectedMode = AddPodcastMode.RssFeedUrl

        composeRule.setContent {
            MdaTheme(themeMode = ThemeMode.Dark) {
                AddPodcastMobile(
                    mode = AddPodcastMode.AudioUrl,
                    onModeChange = { selectedMode = it },
                    url = "",
                    onUrlChange = {},
                )
            }
        }

        composeRule.onNodeWithText("RSS Feed").assertIsDisplayed()
        composeRule.onNodeWithText("Import OPML").assertIsDisplayed()
        composeRule.onNodeWithText("Audio URL").assertIsDisplayed()
        composeRule.onNodeWithTag("add_podcast_audio_url").assertIsDisplayed()
        composeRule.onNode(hasText("Coming soon") and hasClickAction()).assertIsNotEnabled()
        composeRule.onNodeWithText("RSS Feed").performClick()

        composeRule.runOnIdle {
            assertEquals(AddPodcastMode.RssFeedUrl, selectedMode)
        }
    }

    @Test
    fun showNotesMobile_stripsHtml() {
        composeRule.setContent {
            MdaTheme(themeMode = ThemeMode.Light) {
                ShowNotesMobile(
                    podcastTitle = "Pod - Ep 1",
                    notes = "<p>Hello <b>world</b></p>",
                    onClose = {},
                )
            }
        }
        composeRule.onNodeWithText("Hello world").assertIsDisplayed()
    }

    @Test
    fun chaptersModal_autoScrollsToActiveChapter() {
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
                ChaptersModal(
                    audiobook = book,
                    coverUrl = null,
                    currentTrackId = 20L,
                    isPlaying = true,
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
        composeRule.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(1f, fontScale = 1.5f),
            ) {
                MdaTheme(themeMode = ThemeMode.Dark) {
                    MiniPlayer(
                        isPlaying = true,
                        onPlayToggle = {},
                        onSeekBackward = {},
                        onSeekForward = {},
                    )
                }
            }
        }
        composeRule.onNodeWithTag("mini_player_play_pause").assertIsDisplayed()
        composeRule.onNodeWithTag("mini_player_seek_backward").assertIsDisplayed()
        composeRule.onNodeWithTag("mini_player_seek_forward").assertIsDisplayed()
    }
}
