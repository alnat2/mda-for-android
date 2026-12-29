package com.mda.app.ui.screens.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mda.app.R
import com.mda.app.data.model.PlaybackQueueItem
import com.mda.app.ui.components.ChaptersBottomSheet
import com.mda.app.ui.components.EmptyStateCard
import com.mda.app.ui.components.MdaPrimaryButton
import com.mda.app.ui.components.MdaSecondaryButton
import com.mda.app.ui.components.NotificationBanner
import com.mda.app.ui.components.PageHeader
import com.mda.app.ui.components.PlayerCard
import com.mda.app.ui.components.ShowNotesBottomSheet
import com.mda.app.ui.components.SpeedBottomSheet
import com.mda.app.ui.components.TimeJumpBottomSheet
import com.mda.app.ui.theme.accent
import com.mda.app.ui.util.Formatters

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onNavigateToSubscriptions: () -> Unit,
    onNavigateToAddPodcast: () -> Unit,
) {
    val playback by viewModel.playbackState.collectAsState()
    val modal by viewModel.modalState.collectAsState()

    var showSpeedSheet by remember { mutableStateOf(false) }
    var showTimeJumpSheet by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.refresh()
    }

    val totalDurationSec = remember(playback.queue) {
        playback.queue.sumOf { (it.duration ?: 0).coerceAtLeast(0) }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            PageHeader(
                title = "Now playing",
                trailing = {
                    IconButton(onClick = { viewModel.refresh() }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_huge_refresh_dot),
                            contentDescription = "Refresh queue",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                },
            )
        }

        val bannerError = modal.error ?: playback.error
        if (!bannerError.isNullOrBlank()) {
            item {
                NotificationBanner(
                    message = bannerError,
                    isError = true,
                    actionLabel = "Retry",
                    onAction = { viewModel.refresh() },
                    onDismiss = { viewModel.dismissError() },
                )
            }
        }

        if (!playback.syncError.isNullOrBlank()) {
            item {
                NotificationBanner(
                    message = playback.syncError.orEmpty(),
                    isError = true,
                    actionLabel = "Retry",
                    onAction = { viewModel.retrySync() },
                )
            }
        }

        if (playback.activeItem == null && playback.queue.isEmpty()) {
            item {
                EmptyStateCard(
                    iconRes = R.drawable.ic_huge_playlist_02,
                    title = "Queue is empty",
                    description = "Add podcast episodes or audiobooks to your queue to start listening.",
                    actions = {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MdaPrimaryButton(
                                text = "Add RSS feed",
                                onClick = onNavigateToAddPodcast,
                            )
                            MdaSecondaryButton(
                                text = "Podcasts",
                                onClick = onNavigateToSubscriptions,
                            )
                        }
                    },
                )
            }
        } else {
            item {
                PlayerCard(
                    playbackState = playback,
                    onTogglePlayPause = viewModel::togglePlayPause,
                    onSeekBy = viewModel::seekBy,
                    onSeekToMs = viewModel::seekToMs,
                    onOpenSpeed = { showSpeedSheet = true },
                    onOpenTimeJump = { showTimeJumpSheet = true },
                    onOpenNotesOrChapters = {
                        val active = playback.activeItem
                        if (active != null && (!active.isAudiobook || active.supportsChapters)) {
                            viewModel.openActiveNotesOrChapters()
                        }
                    }.takeIf {
                        val active = playback.activeItem
                        active != null && (!active.isAudiobook || active.supportsChapters)
                    },
                )
            }

            item {
                val countLabel = if (playback.queue.size == 1) "1 item" else "${playback.queue.size} items"
                val durText = Formatters.formatTotalDuration(totalDurationSec)
                Text(
                    text = if (totalDurationSec > 0) "$countLabel · $durText" else countLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }

            itemsIndexed(
                items = playback.queue,
                key = { _, item -> item.queueKey },
            ) { index, item ->
                val isCurrent = playback.activeItem?.queueKey == item.queueKey
                QueueItemCard(
                    item = item,
                    isCurrent = isCurrent,
                    isPlaying = isCurrent && playback.isPlaying,
                    canMoveUp = index > 0,
                    canMoveDown = index < playback.queue.lastIndex,
                    onPlay = { viewModel.playItem(item) },
                    onMoveUp = { viewModel.moveItem(index, -1) },
                    onMoveDown = { viewModel.moveItem(index, 1) },
                    onRemove = { viewModel.removeFromQueue(item) },
                    onShowNotes = {
                        if (item.isAudiobook) {
                            viewModel.openAudiobookChapters(item.effectiveBookId)
                        } else {
                            viewModel.openEpisodeNotes(item)
                        }
                    },
                )
            }
        }
    }

    if (showSpeedSheet) {
        val active = playback.activeItem
        SpeedBottomSheet(
            currentSpeed = playback.activeSpeed,
            label = if (active?.isAudiobook == true) "Audiobooks" else "Podcasts",
            onSelectSpeed = viewModel::setSpeed,
            onDismiss = { showSpeedSheet = false },
        )
    }

    if (showTimeJumpSheet) {
        TimeJumpBottomSheet(
            currentPositionMs = playback.positionMs,
            durationMs = playback.durationMs,
            onJumpToMs = viewModel::seekToMs,
            onDismiss = { showTimeJumpSheet = false },
        )
    }

    modal.showNotesTitle?.let { notesTitle ->
        ShowNotesBottomSheet(
            title = notesTitle,
            subtitle = modal.showNotesSubtitle,
            notesHtml = modal.showNotesHtml.orEmpty(),
            onDismiss = viewModel::dismissNotes,
        )
    }

    modal.chaptersBook?.let { book ->
        ChaptersBottomSheet(
            audiobook = book,
            coverUrl = if (book.hasCover) viewModel.audiobookCoverUrl(book.id) else null,
            activeTrackId = playback.activeItem?.takeIf {
                it.isAudiobook && it.effectiveBookId == book.id
            }?.trackId,
            isPlaying = playback.isPlaying,
            onPlayTrack = { track -> viewModel.playChapter(book, track) },
            onToggleTrackInPlaylist = { track -> viewModel.toggleTrackInPlaylist(book, track) },
            onToggleBookInPlaylist = { viewModel.toggleBookInPlaylist(book) },
            onDismiss = viewModel::dismissChapters,
        )
    }
}

@Composable
private fun QueueItemCard(
    item: PlaybackQueueItem,
    isCurrent: Boolean,
    isPlaying: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onPlay: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
    onShowNotes: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val bgColor = if (isCurrent) MaterialTheme.colorScheme.accent else MaterialTheme.colorScheme.surface

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onPlay() },
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        border = BorderStroke(
            width = 1.dp,
            color = if (isCurrent) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_huge_more_vertical),
                        contentDescription = "Item actions",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    if (canMoveUp) {
                        DropdownMenuItem(
                            text = { Text("Move up") },
                            onClick = {
                                menuExpanded = false
                                onMoveUp()
                            },
                        )
                    }
                    if (canMoveDown) {
                        DropdownMenuItem(
                            text = { Text("Move down") },
                            onClick = {
                                menuExpanded = false
                                onMoveDown()
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(if (item.isAudiobook) "Show chapters" else "Show notes") },
                        onClick = {
                            menuExpanded = false
                            onShowNotes()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Remove from queue") },
                        onClick = {
                            menuExpanded = false
                            onRemove()
                        },
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val dur = Formatters.formatDurationShort(item.duration)
                    val meta = listOfNotNull(
                        dur.takeIf { it.isNotBlank() },
                        item.displaySubtitle.takeIf { it.isNotBlank() },
                    ).joinToString(" · ")
                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    if (item.downloaded) {
                        Icon(
                            painter = painterResource(R.drawable.ic_episode_status_downloaded),
                            contentDescription = "Downloaded on server",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }

            Surface(
                onClick = onPlay,
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.size(38.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(
                            if (isPlaying) R.drawable.ic_huge_pause else R.drawable.ic_huge_play,
                        ),
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}
