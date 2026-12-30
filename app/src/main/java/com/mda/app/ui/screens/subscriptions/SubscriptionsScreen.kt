package com.mda.app.ui.screens.subscriptions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.mda.app.R
import com.mda.app.ui.components.MarkAllListenedHeader
import com.mda.app.ui.components.MdaStatusBanner
import com.mda.app.ui.components.PageHeader
import com.mda.app.ui.components.PodcastCard
import com.mda.app.ui.components.ShowNotesDialog
import com.mda.app.ui.components.StatusBannerType
import com.mda.app.ui.components.SubscriptionEpisodeItem
import com.mda.app.ui.components.UnsubscribeUndoBanner
import com.mda.app.ui.screens.home.NoPodcastsEmptyState
import com.mda.app.ui.util.Formatters

@Composable
fun SubscriptionsScreen(
    viewModel: SubscriptionsViewModel,
    refreshKey: Int = 0,
    onAddRssFeed: () -> Unit,
    onImportOpml: () -> Unit,
) {
    val state by viewModel.uiState.collectAsState()

    LaunchedEffect(refreshKey) {
        viewModel.loadAll()
    }

    val podcasts = state.podcasts
    val viewIconRes = if (state.showAllEpisodes) R.drawable.ic_huge_view_off else R.drawable.ic_huge_view
    val viewDescription = if (state.showAllEpisodes) "Show unlistened" else "Show all"

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp)
                .padding(top = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when {
                state.isLoading && podcasts.isEmpty() -> {
                    PageHeader(title = "Subscriptions")
                    MdaStatusBanner(
                        message = "Loading subscriptions",
                        type = StatusBannerType.Loading,
                    )
                }

                state.error != null && podcasts.isEmpty() -> {
                    PageHeader(title = "Subscriptions")
                    MdaStatusBanner(
                        message = state.error.orEmpty(),
                        type = StatusBannerType.Error,
                        actionLabel = "Try again",
                        onAction = { viewModel.loadAll() },
                    )
                }

                podcasts.isEmpty() -> {
                    PageHeader(
                        title = "No podcasts",
                        subtitle = "Start with one RSS feed or import subscriptions from another app.",
                    )
                    NoPodcastsEmptyState(
                        onAddRssFeed = onAddRssFeed,
                        onImportOpml = onImportOpml,
                    )
                }

                else -> {
                    val unlistenedInSelected = state.episodes.count { !it.isListened }
                    val podcastLabel = if (podcasts.size == 1) "podcast" else "podcasts"
                    val subtitle = buildString {
                        append("${podcasts.size} $podcastLabel · $unlistenedInSelected unlistened")
                        if (!state.lastRefreshLabel.isNullOrBlank()) {
                            append("\n")
                            append(state.lastRefreshLabel)
                        }
                    }

                    PageHeader(
                        title = "Subscriptions",
                        subtitle = subtitle,
                        showActions = true,
                        onRefreshClick = if (state.isRefreshingAll) null else viewModel::refreshAll,
                        isRefreshing = state.isRefreshingAll,
                        viewActionDescription = viewDescription,
                        viewIconRes = viewIconRes,
                        onViewClick = viewModel::toggleVisibility,
                    )

                    val loopsContinuously = podcasts.size > 1
                    val pagerState = rememberPagerState(
                        initialPage = if (loopsContinuously) 1 else 0,
                        pageCount = { if (loopsContinuously) podcasts.size + 2 else 1 },
                    )

                    LaunchedEffect(pagerState, podcasts.size) {
                        if (loopsContinuously) {
                            snapshotFlow { pagerState.settledPage }
                                .collect { settledPage ->
                                    when (settledPage) {
                                        0 -> pagerState.scrollToPage(podcasts.size)
                                        podcasts.size + 1 -> pagerState.scrollToPage(1)
                                    }
                                }
                        }
                    }

                    val selectedIndex = podcastIndexForCarouselPage(pagerState.settledPage, podcasts.size)
                    val selectedPodcast = podcasts[selectedIndex]

                    LaunchedEffect(pagerState, podcasts) {
                        snapshotFlow { pagerState.settledPage }
                            .collect { settled ->
                                val idx = podcastIndexForCarouselPage(settled, podcasts.size)
                                viewModel.selectPodcast(podcasts[idx].id)
                            }
                    }

                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp),
                    ) {
                        val carouselWidth = maxWidth + 40.dp
                        HorizontalPager(
                            state = pagerState,
                            key = { page ->
                                val p = podcasts[podcastIndexForCarouselPage(page, podcasts.size)]
                                if (loopsContinuously) {
                                    when (page) {
                                        0 -> "wrap_left_${p.id}"
                                        podcasts.size + 1 -> "wrap_right_${p.id}"
                                        else -> p.id
                                    }
                                } else {
                                    p.id
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            pageSize = PageSize.Fixed(maxWidth),
                            pageSpacing = 12.dp,
                            flingBehavior = PagerDefaults.flingBehavior(
                                state = pagerState,
                                pagerSnapDistance = PagerSnapDistance.atMost(1),
                            ),
                            modifier = Modifier
                                .requiredWidth(carouselWidth)
                                .height(160.dp)
                                .testTag("subscriptions_podcast_pager"),
                        ) { page ->
                            val podcast = podcasts[podcastIndexForCarouselPage(page, podcasts.size)]
                            val isSelected = page == pagerState.currentPage
                            PodcastCard(
                                title = podcast.title,
                                description = Formatters.stripHtml(podcast.description),
                                imageUrl = viewModel.podcastImageUrl(podcast.id),
                                selected = isSelected,
                                isRefreshing = podcast.id in state.refreshingPodcastIds,
                                refreshEnabled = !state.isRefreshingAll && podcast.id !in state.refreshingPodcastIds,
                                isUnsubscribePending = state.pendingUnsubscribe?.podcastId == podcast.id,
                                unsubscribeEnabled = state.pendingUnsubscribe?.podcastId != podcast.id,
                                onRefresh = { viewModel.refreshPodcast(podcast) },
                                onUnsubscribe = { viewModel.scheduleUnsubscribe(podcast) },
                                modifier = if (isSelected) Modifier else Modifier.clearAndSetSemantics { },
                            )
                        }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .testTag("subscriptions_episode_list"),
                        contentPadding = PaddingValues(bottom = 84.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        item {
                            MarkAllListenedHeader(
                                summary = "${state.episodes.size} / $unlistenedInSelected episodes",
                                enabled = unlistenedInSelected > 0,
                                onMarkAllListened = { viewModel.markAllListened(selectedPodcast.id) },
                            )
                        }
                        items(
                            items = state.visibleEpisodes,
                            key = { ep -> ep.id },
                        ) { episode ->
                            val inPlaylist = episode.id in state.playlistEpisodeIds
                            SubscriptionEpisodeItem(
                                title = episode.title,
                                duration = Formatters.formatDurationShort(episode.duration),
                                date = Formatters.formatDateDot(episode.publishedAt).takeIf { it.isNotBlank() },
                                inPlaylist = inPlaylist,
                                isListened = episode.isListened,
                                actionsEnabled = episode.id !in state.busyEpisodeIds,
                                onAddToPlaylist = { viewModel.togglePlaylist(episode) },
                                onRemoveFromPlaylist = { viewModel.togglePlaylist(episode) },
                                onShowNotes = { viewModel.openNotes(episode) },
                                onMarkListened = { viewModel.toggleListened(episode) },
                                onMarkUnlistened = { viewModel.toggleListened(episode) },
                            )
                        }
                    }
                }
            }
        }

        state.pendingUnsubscribe?.let { pending ->
            UnsubscribeUndoBanner(
                podcastTitle = pending.podcastTitle,
                secondsRemaining = pending.secondsRemaining,
                onUndo = viewModel::undoPendingUnsubscribe,
                onDismiss = viewModel::dismissPendingUnsubscribe,
                modifier = Modifier
                    .padding(horizontal = 20.dp, vertical = 10.dp)
                    .align(Alignment.TopCenter),
            )
        }

        if (state.pendingUnsubscribe == null && !state.error.isNullOrBlank() && podcasts.isNotEmpty()) {
            MdaStatusBanner(
                message = state.error.orEmpty(),
                type = StatusBannerType.Error,
                actionLabel = "Try again",
                onAction = { state.selectedPodcast?.let(viewModel::refreshPodcast) },
                onDismiss = viewModel::dismissError,
                modifier = Modifier
                    .padding(horizontal = 20.dp, vertical = 10.dp)
                    .align(Alignment.TopCenter),
            )
        }
    }

    state.activeNotesEpisode?.let { ep ->
        val podcastTitle = state.selectedPodcast?.title.orEmpty()
        val header = if (podcastTitle.isNotBlank()) "$podcastTitle - ${ep.title}" else ep.title
        ShowNotesDialog(
            podcastTitle = header,
            notes = ep.showNotes?.takeIf { it.isNotBlank() } ?: ep.description,
            onClose = viewModel::dismissNotes,
        )
    }
}

private fun podcastIndexForCarouselPage(page: Int, podcastCount: Int): Int {
    if (podcastCount <= 1) return 0
    return when {
        page <= 0 -> podcastCount - 1
        page >= podcastCount + 1 -> 0
        else -> (page - 1).coerceIn(0, podcastCount - 1)
    }
}
