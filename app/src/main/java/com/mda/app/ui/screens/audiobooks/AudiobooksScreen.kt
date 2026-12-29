package com.mda.app.ui.screens.audiobooks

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
import com.mda.app.data.model.Audiobook
import com.mda.app.ui.components.ChaptersBottomSheet
import com.mda.app.ui.components.EmptyStateCard
import com.mda.app.ui.components.NotificationBanner
import com.mda.app.ui.components.PageHeader
import com.mda.app.ui.util.Formatters

@Composable
fun AudiobooksScreen(
    viewModel: AudiobooksViewModel,
) {
    val state by viewModel.uiState.collectAsState()
    val playback by viewModel.playbackState.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.loadBooks()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            PageHeader(
                title = "Audiobooks",
                subtitle = if (state.currentFolder.isNotEmpty()) state.currentFolder else "${state.allBooks.size} book(s)",
                trailing = {
                    Surface(
                        onClick = { viewModel.rescan() },
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.size(36.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (state.isRescanning) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                            } else {
                                Icon(
                                    painter = painterResource(R.drawable.ic_huge_refresh_dot),
                                    contentDescription = "Rescan library",
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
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
                    actionLabel = "Retry",
                    onAction = { viewModel.loadBooks() },
                    onDismiss = { viewModel.dismissBanner() },
                )
            }
        }

        if (!state.infoMessage.isNullOrBlank()) {
            item {
                NotificationBanner(
                    message = state.infoMessage.orEmpty(),
                    isError = false,
                    onDismiss = { viewModel.dismissBanner() },
                )
            }
        }

        if (state.currentFolder.isNotEmpty()) {
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.navigateUp() },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_huge_arrow_left_02),
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Back",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }
        }

        if (state.isLoading && state.allBooks.isEmpty()) {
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
        } else if (state.allBooks.isEmpty()) {
            item {
                EmptyStateCard(
                    iconRes = R.drawable.ic_huge_audio_book_01,
                    title = "No audiobooks found",
                    description = "Place audiobook files on the server library and tap rescan.",
                )
            }
        } else {
            items(state.subFolders, key = { "folder:$it" }) { folderPath ->
                val folderName = folderPath.substringAfterLast('/')
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.openFolder(folderPath) },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_huge_folder_03),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp),
                        )
                        Text(
                            text = folderName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            painter = painterResource(R.drawable.ic_huge_arrow_right_01),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            items(state.visibleBooks, key = { "book:${it.id}" }) { book ->
                AudiobookRow(
                    book = book,
                    coverUrl = if (book.hasCover) viewModel.coverUrl(book.id) else null,
                    onClick = { viewModel.openBook(book) },
                    onTogglePlaylist = { viewModel.toggleBookInPlaylist(book) },
                )
            }
        }
    }

    state.selectedBook?.let { book ->
        ChaptersBottomSheet(
            audiobook = book,
            coverUrl = if (book.hasCover) viewModel.coverUrl(book.id) else null,
            activeTrackId = playback.activeItem?.takeIf {
                it.isAudiobook && it.effectiveBookId == book.id
            }?.trackId,
            isPlaying = playback.isPlaying,
            onPlayTrack = { track -> viewModel.playChapter(book, track) },
            onToggleTrackInPlaylist = { track -> viewModel.toggleTrackInPlaylist(book, track) },
            onToggleBookInPlaylist = { viewModel.toggleBookInPlaylist(book) },
            onDismiss = { viewModel.dismissBook() },
        )
    }
}

@Composable
private fun AudiobookRow(
    book: Audiobook,
    coverUrl: String?,
    onClick: () -> Unit,
    onTogglePlaylist: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AsyncImage(
                model = coverUrl,
                placeholder = painterResource(R.drawable.audiobook_fallback),
                error = painterResource(R.drawable.audiobook_fallback),
                contentDescription = book.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = book.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (book.isListened) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = listOfNotNull(
                    book.author?.takeIf { it.isNotBlank() },
                    if (book.trackCount > 1) "${book.listenedCount}/${book.trackCount} ch." else null,
                    Formatters.formatDurationShort(book.totalDuration).takeIf { it.isNotBlank() },
                ).joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(
                onClick = onTogglePlaylist,
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    painter = painterResource(
                        if (book.selectedInPlaylist) R.drawable.ic_huge_playlist_remove
                        else R.drawable.ic_huge_playlist_add,
                    ),
                    contentDescription = if (book.selectedInPlaylist) "Remove from queue" else "Add to queue",
                    tint = if (book.selectedInPlaylist) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
