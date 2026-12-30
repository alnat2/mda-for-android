package com.mda.app.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mda.app.R
import com.mda.app.ui.components.ChaptersModal
import com.mda.app.ui.components.ChaptersModalMode
import com.mda.app.ui.components.MdaButton
import com.mda.app.ui.components.MdaStatusBanner
import com.mda.app.ui.components.PageHeader
import com.mda.app.ui.components.PlayerMobileTimeInput
import com.mda.app.ui.components.PlayerPlaylistItem
import com.mda.app.ui.components.PlayerView
import com.mda.app.ui.components.ShowNotesDialog
import com.mda.app.ui.components.StatusBannerType
import com.mda.app.ui.util.Formatters
import kotlin.math.abs

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onAddRssFeed: () -> Unit,
    onImportOpml: () -> Unit,
) {
    val playback by viewModel.playbackState.collectAsState()
    val modal by viewModel.modalState.collectAsState()

    var showTimeInputDialog by remember { mutableStateOf(false) }
    var draggedItemKey by remember { mutableStateOf<String?>(null) }
    var draftQueue by remember { mutableStateOf(playback.queue) }
    var dragAccumulatorPx by remember { mutableFloatStateOf(0f) }
    val reorderStepPx = with(LocalDensity.current) { 80.dp.toPx() }
    val currentDurationMs by rememberUpdatedState(playback.durationMs)

    LaunchedEffect(playback.queue, draggedItemKey) {
        if (draggedItemKey == null) {
            draftQueue = playback.queue
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refresh()
    }

    val visibleQueue = if (draggedItemKey != null) draftQueue else playback.queue
    val totalDurationSec = remember(visibleQueue) {
        visibleQueue.sumOf { (it.duration ?: 0).coerceAtLeast(0) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, top = 16.dp, end = 20.dp, bottom = 24.dp),
        ) {
            val activeItem = playback.activeItem
            val isEmpty = activeItem == null && visibleQueue.isEmpty()

            if (isEmpty) {
                item {
                    PageHeader(
                        title = "Now playing",
                        modifier = Modifier.padding(bottom = 16.dp),
                    )
                }

                val bannerError = modal.error ?: playback.error
                if (!bannerError.isNullOrBlank()) {
                    item {
                        MdaStatusBanner(
                            message = bannerError,
                            type = StatusBannerType.Error,
                            actionLabel = "Retry",
                            onAction = { viewModel.refresh() },
                            onDismiss = { viewModel.dismissError() },
                            modifier = Modifier.padding(bottom = 16.dp),
                        )
                    }
                }

                item {
                    NoPodcastsEmptyState(
                        onAddRssFeed = onAddRssFeed,
                        onImportOpml = onImportOpml,
                    )
                }
            } else {
                item {
                    PageHeader(
                        title = "Now playing",
                        modifier = Modifier.padding(bottom = 16.dp),
                    )
                }

                val bannerError = modal.error ?: playback.error
                if (!bannerError.isNullOrBlank()) {
                    item {
                        MdaStatusBanner(
                            message = bannerError,
                            type = StatusBannerType.Error,
                            actionLabel = "Retry",
                            onAction = { viewModel.refresh() },
                            onDismiss = { viewModel.dismissError() },
                            modifier = Modifier.padding(bottom = 16.dp),
                        )
                    }
                }

                if (!playback.syncError.isNullOrBlank()) {
                    item {
                        MdaStatusBanner(
                            message = playback.syncError.orEmpty(),
                            type = StatusBannerType.Error,
                            actionLabel = "Retry",
                            onAction = { viewModel.retrySync() },
                            onDismiss = { viewModel.retrySync() },
                            modifier = Modifier.padding(bottom = 16.dp),
                        )
                    }
                }

                if (activeItem != null) {
                    val progress = if (playback.durationMs > 0L) {
                        (playback.positionMs.toFloat() / playback.durationMs.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    item {
                        PlayerView(
                            title = activeItem.title,
                            podcastTitle = activeItem.displaySubtitle,
                            elapsedLabel = Formatters.formatTimeMs(playback.positionMs),
                            durationLabel = Formatters.formatRemainingTimeMs(
                                durationMs = playback.durationMs,
                                positionMs = playback.positionMs,
                            ),
                            progress = progress,
                            isPlaying = playback.isPlaying,
                            speedLabel = Formatters.formatSpeedValue(playback.activeSpeed),
                            onSpeedChange = viewModel::setSpeed,
                            onPlayClick = viewModel::togglePlayPause,
                            onSeekBackward = { viewModel.seekBy(-15) },
                            onSeekForward = { viewModel.seekBy(30) },
                            onSeekTo = { fraction ->
                                if (currentDurationMs > 0L) {
                                    viewModel.seekToMs((currentDurationMs * fraction).toLong())
                                }
                            },
                            onNotesClick = { viewModel.openActiveNotesOrChapters() },
                            isAudiobook = activeItem.isAudiobook,
                            hasChapters = activeItem.supportsChapters,
                            onShowChaptersClick = if (activeItem.supportsChapters) {
                                { viewModel.openActiveNotesOrChapters() }
                            } else {
                                null
                            },
                            onElapsedTimeClick = { showTimeInputDialog = true },
                            modifier = Modifier.padding(bottom = 16.dp),
                        )
                    }
                }

                item {
                    val countLabel = if (visibleQueue.size == 1) "1 episode" else "${visibleQueue.size} episodes"
                    val durText = Formatters.formatTotalDuration(totalDurationSec)
                    val summary = if (totalDurationSec > 0) "$countLabel · $durText" else countLabel
                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 4.dp),
                    ) {
                        Text(
                            text = summary,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Normal,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                itemsIndexed(
                    items = visibleQueue,
                    key = { _, item -> item.queueKey },
                ) { _, item ->
                    val isCurrent = playback.activeItem?.queueKey == item.queueKey
                    val isDragging = draggedItemKey == item.queueKey
                    val latestReorderStepPx by rememberUpdatedState(reorderStepPx)
                    val chapterInfo = if (item.isAudiobook && item.effectiveTrackCount > 1 && item.trackNumber != null) {
                        "Chapter ${item.trackNumber} of ${item.effectiveTrackCount}"
                    } else {
                        null
                    }
                    val durationText = if (isCurrent && item.isAudiobook && playback.durationMs > 0L) {
                        Formatters.formatAudiobookProgressDuration(
                            positionSeconds = (playback.positionMs / 1000L).toInt(),
                            durationSeconds = (playback.durationMs / 1000L).toInt(),
                        )
                    } else {
                        Formatters.formatDurationShort(item.duration)
                    }

                    PlayerPlaylistItem(
                        title = item.title,
                        chapterInfo = chapterInfo,
                        duration = durationText,
                        isCurrent = isCurrent,
                        isPlaying = isCurrent && playback.isPlaying,
                        downloaded = item.downloaded,
                        actionsEnabled = true,
                        modifier = Modifier
                            .padding(bottom = 4.dp)
                            .alpha(if (isDragging) 0.82f else 1f)
                            .then(
                                if (visibleQueue.size < 2) {
                                    Modifier
                                } else {
                                    Modifier.pointerInput(item.queueKey) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = {
                                                draftQueue = playback.queue
                                                draggedItemKey = item.queueKey
                                                dragAccumulatorPx = 0f
                                            },
                                            onDragCancel = {
                                                draftQueue = playback.queue
                                                draggedItemKey = null
                                                dragAccumulatorPx = 0f
                                            },
                                            onDragEnd = {
                                                val reordered = draftQueue
                                                draggedItemKey = null
                                                dragAccumulatorPx = 0f
                                                if (reordered.map { it.queueKey } != playback.queue.map { it.queueKey }) {
                                                    viewModel.persistQueueOrder(reordered)
                                                }
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                dragAccumulatorPx += dragAmount.y
                                                if (abs(dragAccumulatorPx) >= latestReorderStepPx) {
                                                    val offset = if (dragAccumulatorPx < 0f) -1 else 1
                                                    val mutable = draftQueue.toMutableList()
                                                    val fromIdx = mutable.indexOfFirst { it.queueKey == item.queueKey }
                                                    val toIdx = fromIdx + offset
                                                    if (fromIdx in mutable.indices && toIdx in mutable.indices) {
                                                        val moved = mutable.removeAt(fromIdx)
                                                        mutable.add(toIdx, moved)
                                                        draftQueue = mutable
                                                    }
                                                    dragAccumulatorPx -= latestReorderStepPx * offset
                                                }
                                            },
                                        )
                                    }
                                },
                            ),
                        onClick = { viewModel.playItem(item) },
                        onRemoveFromPlaylist = { viewModel.removeFromQueue(item) },
                        onPlayToggle = {
                            if (isCurrent) {
                                viewModel.togglePlayPause()
                            } else {
                                viewModel.playItem(item)
                            }
                        },
                    )
                }
            }
        }
    }

    if (showTimeInputDialog) {
        PlayerMobileTimeInput(
            onDismiss = { showTimeInputDialog = false },
            onDone = { seekMs ->
                showTimeInputDialog = false
                viewModel.seekToMs(seekMs)
            },
        )
    }

    modal.showNotesTitle?.let { notesTitle ->
        val subtitle = modal.showNotesSubtitle
        val header = if (subtitle.isNotBlank()) "$subtitle - $notesTitle" else notesTitle
        ShowNotesDialog(
            podcastTitle = header,
            notes = modal.showNotesHtml,
            onClose = viewModel::dismissNotes,
        )
    }

    modal.chaptersBook?.let { book ->
        ChaptersModal(
            audiobook = book,
            coverUrl = if (book.hasCover) viewModel.audiobookCoverUrl(book.id) else null,
            currentTrackId = playback.activeItem?.takeIf {
                it.isAudiobook && it.effectiveBookId == book.id
            }?.trackId,
            isPlaying = playback.isPlaying,
            mode = ChaptersModalMode.Player,
            onDismiss = viewModel::dismissChapters,
            onSelectChapter = { track -> viewModel.playChapter(book, track) },
        )
    }
}

@Composable
internal fun NoPodcastsEmptyState(
    onAddRssFeed: () -> Unit,
    onImportOpml: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_huge_podcast),
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = "No podcasts yet",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = "Add one RSS feed or bring subscriptions from another podcast app with OPML.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            MdaButton(
                text = "Add RSS feed",
                modifier = Modifier.weight(1f),
                height = 32.dp,
                radius = 6.dp,
                onClick = onAddRssFeed,
            )
            MdaButton(
                text = "Import OPML",
                primary = false,
                outlined = true,
                containerColor = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
                height = 32.dp,
                radius = 6.dp,
                onClick = onImportOpml,
            )
        }
    }
}
