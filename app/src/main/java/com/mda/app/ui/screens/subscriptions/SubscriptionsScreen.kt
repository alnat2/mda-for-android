package com.mda.app.ui.screens.subscriptions

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.mda.app.R
import com.mda.app.data.model.Episode
import com.mda.app.data.model.Podcast
import com.mda.app.ui.components.EmptyStateCard
import com.mda.app.ui.components.MdaPrimaryButton
import com.mda.app.ui.components.MdaSecondaryButton
import com.mda.app.ui.components.NotificationBanner
import com.mda.app.ui.components.PageHeader
import com.mda.app.ui.components.ShowNotesBottomSheet
import com.mda.app.ui.util.Formatters

@Composable
fun SubscriptionsScreen(
    viewModel: SubscriptionsViewModel,
    onNavigateToAddPodcast: () -> Unit,
) {
    val state by viewModel.uiState.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.loadAll()
    }

    val selectedPodcast = state.selectedPodcast
    val unlistenedCount = state.episodes.count { !it.isListened }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            PageHeader(
                title = "Subscriptions",
                subtitle = if (state.podcasts.isNotEmpty()) "${state.podcasts.size} podcast(s)" else null,
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            onClick = { viewModel.refreshAll() },
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.size(36.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (state.isRefreshing) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                } else {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_huge_refresh_dot),
                                        contentDescription = "Refresh all",
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                        Surface(
                            onClick = onNavigateToAddPodcast,
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_huge_rss),
                                    contentDescription = "Add podcast",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                },
            )
        }

        if (!state.error.isNullOrBlank()) {
            item {
                NotificationBanner(
                    message = state.error.orEmpty(),
                    isError = true,
                    actionLabel = "Try again",
                    onAction = { viewModel.refreshSelectedPodcast() },
                    onDismiss = { viewModel.dismissBanner() },
                )
            }
        }

        if (!state.infoMessage.isNullOrBlank()) {
            item {
                NotificationBanner(
                    message = state.infoMessage.orEmpty(),
                    isError = false,
                    actionLabel = state.undoLabel,
                    onAction = if (state.undoLabel != null) ({ viewModel.undoPendingAction() }) else null,
                    onDismiss = { viewModel.dismissBanner() },
                )
            }
        }

        if (state.isLoading && state.podcasts.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }
        } else if (state.podcasts.isEmpty()) {
            item {
                EmptyStateCard(
                    iconRes = R.drawable.ic_huge_podcast,
                    title = "No podcasts yet",
                    description = "Add an RSS feed or import subscriptions from another podcast app with OPML.",
                    actions = {
                        MdaPrimaryButton(
                            text = "Add RSS feed",
                            onClick = onNavigateToAddPodcast,
                        )
                    },
                )
            }
        } else {
            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(state.podcasts, key = { it.id }) { podcast ->
                        PodcastCarouselItem(
                            podcast = podcast,
                            imageUrl = viewModel.podcastImageUrl(podcast.id),
                            selected = podcast.id == selectedPodcast?.id,
                            onClick = { viewModel.selectPodcast(podcast.id) },
                        )
                    }
                }
            }

            if (selectedPodcast != null) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AsyncImage(
                                    model = viewModel.podcastImageUrl(selectedPodcast.id),
                                    placeholder = painterResource(R.drawable.podcast_fallback),
                                    error = painterResource(R.drawable.podcast_fallback),
                                    contentDescription = selectedPodcast.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = selectedPodcast.title,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val desc = Formatters.stripHtml(selectedPodcast.description)
                                    if (desc.isNotBlank()) {
                                        Text(
                                            text = desc,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                MdaSecondaryButton(
                                    text = "Refresh",
                                    onClick = { viewModel.refreshSelectedPodcast() },
                                    modifier = Modifier.weight(1f),
                                )
                                MdaSecondaryButton(
                                    text = "Unsubscribe",
                                    destructive = true,
                                    onClick = { viewModel.scheduleUnsubscribe(selectedPodcast) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${state.episodes.size} / $unlistenedCount episodes",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (unlistenedCount > 0) {
                            Text(
                                text = "Mark all listened",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { viewModel.markAllListened() }
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }

                items(state.episodes, key = { it.id }) { episode ->
                    SubscriptionEpisodeCard(
                        episode = episode,
                        inPlaylist = episode.id in state.playlistEpisodeIds,
                        onOpenNotes = { viewModel.openNotes(episode) },
                        onTogglePlaylist = { viewModel.togglePlaylist(episode) },
                        onToggleDownload = { viewModel.toggleDownloaded(episode) },
                        onToggleListened = { viewModel.toggleListened(episode) },
                    )
                }
            }
        }
    }

    state.activeNotesEpisode?.let { ep ->
        ShowNotesBottomSheet(
            title = ep.title,
            subtitle = selectedPodcast?.title.orEmpty(),
            notesHtml = ep.showNotes?.takeIf { it.isNotBlank() } ?: ep.description.orEmpty(),
            onDismiss = { viewModel.dismissNotes() },
        )
    }
}

@Composable
private fun PodcastCarouselItem(
    podcast: Podcast,
    imageUrl: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    Box(
        modifier = Modifier
            .size(64.dp)
            .clip(RoundedCornerShape(12.dp))
            .border(if (selected) 2.5.dp else 1.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable { onClick() },
    ) {
        AsyncImage(
            model = imageUrl,
            placeholder = painterResource(R.drawable.podcast_fallback),
            error = painterResource(R.drawable.podcast_fallback),
            contentDescription = podcast.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun SubscriptionEpisodeCard(
    episode: Episode,
    inPlaylist: Boolean,
    onOpenNotes: () -> Unit,
    onTogglePlaylist: () -> Unit,
    onToggleDownload: () -> Unit,
    onToggleListened: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenNotes() },
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = episode.title,
                style = MaterialTheme.typography.titleSmall,
                color = if (episode.isListened) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val meta = listOfNotNull(
                    Formatters.formatDurationShort(episode.duration).takeIf { it.isNotBlank() },
                    Formatters.formatDateShort(episode.publishedAt).takeIf { it.isNotBlank() },
                ).joinToString(" · ")
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EpisodeActionChip(
                        iconRes = if (inPlaylist) R.drawable.ic_huge_playlist_remove else R.drawable.ic_huge_playlist_add,
                        contentDescription = if (inPlaylist) "Remove from queue" else "Add to queue",
                        active = inPlaylist,
                        onClick = onTogglePlaylist,
                    )
                    EpisodeActionChip(
                        iconRes = if (episode.downloaded) R.drawable.ic_huge_download_square_02 else R.drawable.ic_huge_download_square_01,
                        contentDescription = if (episode.downloaded) "Delete server download" else "Download on server",
                        active = episode.downloaded,
                        onClick = onToggleDownload,
                    )
                    EpisodeActionChip(
                        iconRes = if (episode.isListened) R.drawable.ic_huge_view_off else R.drawable.ic_huge_view,
                        contentDescription = if (episode.isListened) "Mark unlistened" else "Mark listened",
                        active = episode.isListened,
                        onClick = onToggleListened,
                    )
                }
            }
        }
    }
}

@Composable
private fun EpisodeActionChip(
    iconRes: Int,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.secondaryContainer,
        border = BorderStroke(1.dp, if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline),
        modifier = Modifier.size(34.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = contentDescription,
                tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
