package com.mda.app.ui.screens.audiobooks

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mda.app.R
import com.mda.app.ui.components.ChaptersModal
import com.mda.app.ui.components.ChaptersModalMode
import com.mda.app.ui.components.FilemanagerItem
import com.mda.app.ui.components.FilemanagerItemType
import com.mda.app.ui.components.MdaButton
import com.mda.app.ui.components.MdaStatusBanner
import com.mda.app.ui.components.PageHeader
import com.mda.app.ui.components.StatusBannerType
import com.mda.app.ui.theme.InterFontFamily
import com.mda.app.ui.util.Formatters

@Composable
fun AudiobooksScreen(
    viewModel: AudiobooksViewModel,
) {
    val state by viewModel.uiState.collectAsState()
    val pathSegments = if (state.currentFolder.isEmpty()) emptyList() else state.currentFolder.split('/')

    LaunchedEffect(Unit) {
        viewModel.loadBooks()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, top = 16.dp, end = 20.dp, bottom = 84.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item {
                val itemLabel = if (state.allBooks.size == 1) "item" else "items"
                PageHeader(
                    title = "Audiobooks",
                    subtitle = if (state.allBooks.isNotEmpty()) {
                        "Server collection · ${state.allBooks.size} $itemLabel"
                    } else {
                        null
                    },
                    showActions = true,
                    onRefreshClick = if (state.isRescanning) null else viewModel::rescan,
                    isRefreshing = state.isRescanning,
                    modifier = Modifier
                        .testTag("audiobooks_header")
                        .padding(bottom = 12.dp),
                )
            }

            if (!state.error.isNullOrBlank()) {
                item {
                    MdaStatusBanner(
                        message = state.error.orEmpty(),
                        type = StatusBannerType.Error,
                        onDismiss = viewModel::dismissBanner,
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                }
            }

            if (state.isRescanning) {
                item {
                    MdaStatusBanner(
                        message = "Scanning audiobooks...",
                        type = StatusBannerType.Loading,
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                }
            } else if (!state.infoMessage.isNullOrBlank() && state.error.isNullOrBlank()) {
                item {
                    MdaStatusBanner(
                        message = state.infoMessage.orEmpty(),
                        type = StatusBannerType.Info,
                        onDismiss = viewModel::dismissBanner,
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                }
            }

            when {
                state.isLoading && state.allBooks.isEmpty() -> {
                    item {
                        MdaStatusBanner(
                            message = "Loading audiobooks",
                            type = StatusBannerType.Loading,
                            modifier = Modifier.padding(bottom = 12.dp),
                        )
                    }
                }

                state.allBooks.isEmpty() && !state.isRescanning -> {
                    item {
                        AudiobooksEmptyState(
                            title = "No audiobooks found",
                            description = "Place audiobooks in the server library and tap rescan.",
                            buttonText = "Rescan library",
                            onButtonClick = viewModel::rescan,
                        )
                    }
                }

                else -> {
                    item {
                        BreadcrumbsBar(
                            currentPath = pathSegments,
                            onBreadcrumbClick = { idx ->
                                if (idx < 0) {
                                    viewModel.openFolder("")
                                } else {
                                    viewModel.openFolder(pathSegments.take(idx + 1).joinToString("/"))
                                }
                            },
                        )
                    }

                    items(state.subFolders, key = { "folder:$it" }) { folderPath ->
                        val folderName = folderPath.substringAfterLast('/')
                        FilemanagerItem(
                            title = folderName,
                            type = FilemanagerItemType.Directory,
                            onClick = { viewModel.openFolder(folderPath) },
                        )
                    }

                    items(state.visibleBooks, key = { "book:${it.id}" }) { book ->
                        val type = if (book.isMultiTrack) {
                            FilemanagerItemType.AudiobookDirectory
                        } else {
                            FilemanagerItemType.AudioFile
                        }
                        val actionIcon = if (book.selectedInPlaylist) {
                            R.drawable.ic_huge_playlist_remove
                        } else {
                            R.drawable.ic_huge_playlist_add
                        }
                        FilemanagerItem(
                            title = book.title,
                            type = type,
                            durationText = Formatters.formatDurationShort(book.totalDuration),
                            actionIconRes = actionIcon,
                            actionContentDescription = if (book.selectedInPlaylist) {
                                "Remove from playlist"
                            } else {
                                "Add to playlist"
                            },
                            pulseOnActionIconChange = true,
                            onActionClick = { viewModel.toggleBookInPlaylist(book) },
                            onClick = {
                                if (book.isMultiTrack) {
                                    viewModel.openBook(book)
                                } else {
                                    viewModel.toggleBookInPlaylist(book)
                                }
                            },
                        )
                    }
                }
            }
        }

        state.selectedBook?.let { book ->
            ChaptersModal(
                audiobook = book,
                coverUrl = if (book.hasCover) viewModel.coverUrl(book.id) else null,
                mode = ChaptersModalMode.FileManager,
                onDismiss = viewModel::dismissBook,
                onToggleTrackSelection = { track -> viewModel.toggleTrackInPlaylist(book, track) },
            )
        }
    }
}

@Composable
private fun BreadcrumbsBar(
    currentPath: List<String>,
    onBreadcrumbClick: (Int) -> Unit,
) {
    val scrollState = rememberScrollState()
    LaunchedEffect(currentPath) {
        scrollState.animateScrollTo(scrollState.maxValue)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .testTag("audiobooks_breadcrumbs")
            .horizontalScroll(scrollState),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val isRoot = currentPath.isEmpty()
        Text(
            text = "Abooks",
            fontFamily = InterFontFamily,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.Normal,
            color = if (isRoot) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .clickable { onBreadcrumbClick(-1) }
                .padding(vertical = 4.dp),
        )

        currentPath.forEachIndexed { index, segment ->
            Icon(
                painter = painterResource(id = R.drawable.ic_huge_arrow_right_01),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp),
            )
            val isLast = index == currentPath.lastIndex
            Text(
                text = segment,
                fontFamily = InterFontFamily,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Normal,
                color = if (isLast) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .clickable { onBreadcrumbClick(index) }
                    .padding(vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun AudiobooksEmptyState(
    title: String,
    description: String,
    buttonText: String,
    onButtonClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 228.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 228.dp)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_huge_audio_book_01),
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = title,
                fontFamily = InterFontFamily,
                fontSize = 18.sp,
                lineHeight = 28.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = description,
                fontFamily = InterFontFamily,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(16.dp))
            MdaButton(
                text = buttonText,
                onClick = onButtonClick,
            )
        }
    }
}
