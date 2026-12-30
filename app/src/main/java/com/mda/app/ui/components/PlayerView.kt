package com.mda.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mda.app.R
import com.mda.app.ui.theme.InterFontFamily
import com.mda.app.ui.util.Formatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerView(
    modifier: Modifier = Modifier,
    title: String,
    podcastTitle: String,
    elapsedLabel: String,
    durationLabel: String,
    progress: Float,
    isPlaying: Boolean,
    speedLabel: String,
    onSpeedChange: (Float) -> Unit,
    onPlayClick: () -> Unit,
    onSeekBackward: () -> Unit,
    onSeekForward: () -> Unit,
    onSeekTo: (Float) -> Unit,
    onNotesClick: () -> Unit = {},
    isAudiobook: Boolean = false,
    hasChapters: Boolean = false,
    onShowChaptersClick: (() -> Unit)? = null,
    onElapsedTimeClick: (() -> Unit)? = null,
) {
    var showSpeedSheet by remember { mutableStateOf(false) }
    var draggedProgress by remember { mutableStateOf<Float?>(null) }
    val currentOnSeekTo by rememberUpdatedState(onSeekTo)
    val speedSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
    val displayedProgress = draggedProgress ?: progress.coerceIn(0f, 1f)
    val progressTrackColor = MaterialTheme.colorScheme.surfaceVariant
    val progressFillColor = MaterialTheme.colorScheme.primary

    if (showSpeedSheet) {
        MdaBottomSheet(
            onDismissRequest = { showSpeedSheet = false },
            sheetState = speedSheetState,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            ) {
                Text(
                    text = "Playback Speed",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.height(16.dp))
                speeds.forEach { speed ->
                    val label = Formatters.formatSpeedValue(speed)
                    val selected = label == speedLabel
                    TextButton(
                        onClick = {
                            onSpeedChange(speed)
                            showSpeedSheet = false
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "${label}x",
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }

    OutlinedCard(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = modifier
            .fillMaxWidth()
            .figmaDropShadow(style = FigmaShadowStyle.Xs, radius = 16.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, top = 24.dp, end = 24.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = title,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    lineHeight = 28.sp,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = podcastTitle,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 18.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = elapsedLabel,
                                fontFamily = InterFontFamily,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = if (onElapsedTimeClick != null) {
                                    Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .clickable(onClick = onElapsedTimeClick)
                                        .padding(horizontal = 2.dp, vertical = 1.dp)
                                } else {
                                    Modifier
                                },
                            )
                            Text(
                                text = durationLabel,
                                fontFamily = InterFontFamily,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(16.dp)
                                .testTag("player_seek_bar")
                                .semantics {
                                    contentDescription = "Playback position"
                                    progressBarRangeInfo = ProgressBarRangeInfo(
                                        current = displayedProgress,
                                        range = 0f..1f,
                                    )
                                    setProgress { targetProgress ->
                                        onSeekTo(targetProgress.coerceIn(0f, 1f))
                                        true
                                    }
                                }
                                .pointerInput(Unit) {
                                    awaitEachGesture {
                                        if (size.width <= 0) return@awaitEachGesture
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        var targetProgress =
                                            (down.position.x / size.width).coerceIn(0f, 1f)
                                        draggedProgress = targetProgress

                                        try {
                                            do {
                                                val event = awaitPointerEvent()
                                                val change = event.changes.firstOrNull { it.id == down.id }
                                                    ?: break
                                                targetProgress =
                                                    (change.position.x / size.width).coerceIn(0f, 1f)
                                                draggedProgress = targetProgress
                                                change.consume()
                                            } while (change.pressed)
                                            currentOnSeekTo(targetProgress)
                                        } finally {
                                            draggedProgress = null
                                        }
                                    }
                                }
                                .figmaDropShadow(style = FigmaShadowStyle.Md, radius = 8.dp)
                                .clip(CircleShape)
                                .drawBehind {
                                    val corner = CornerRadius(size.height / 2f, size.height / 2f)
                                    drawRoundRect(
                                        color = progressTrackColor,
                                        size = size,
                                        cornerRadius = corner,
                                    )
                                    drawRoundRect(
                                        color = progressFillColor,
                                        size = Size(
                                            width = size.width * displayedProgress,
                                            height = size.height,
                                        ),
                                        cornerRadius = corner,
                                    )
                                },
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        PlayerLabelControl(
                            icon = R.drawable.ic_huge_gauge,
                            label = speedLabel,
                            contentDescription = "Playback speed ${speedLabel}x",
                            onClick = { showSpeedSheet = true },
                        )

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(56.dp)
                                .figmaDropShadow(style = FigmaShadowStyle.Lg, shape = CircleShape)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary, CircleShape)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = ripple(bounded = true),
                                    role = Role.Button,
                                    onClick = onPlayClick,
                                )
                                .semantics {
                                    contentDescription = if (isPlaying) "Pause" else "Play"
                                },
                        ) {
                            Icon(
                                painter = painterResource(
                                    id = if (isPlaying) {
                                        R.drawable.ic_huge_player_pause
                                    } else {
                                        R.drawable.ic_huge_player_play
                                    },
                                ),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(22.dp),
                            )
                        }

                        PlayerLabelControl(
                            icon = R.drawable.ic_huge_forward_02_wide,
                            label = "-15",
                            contentDescription = "Rewind 15 seconds",
                            onClick = onSeekBackward,
                        )

                        PlayerLabelControl(
                            icon = R.drawable.ic_huge_forward_02_wide,
                            label = "+30",
                            contentDescription = "Forward 30 seconds",
                            iconModifier = Modifier.rotate(180f),
                            onClick = onSeekForward,
                        )
                    }
                }

                val secondaryAction = when {
                    !isAudiobook -> "Show notes" to onNotesClick
                    hasChapters && onShowChaptersClick != null -> "Show chapters" to onShowChaptersClick
                    else -> null
                }

                secondaryAction?.let { (label, onSecondaryClick) ->
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(bounded = true),
                                role = Role.Button,
                                onClick = onSecondaryClick,
                            )
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .semantics {
                                contentDescription = label
                                role = Role.Button
                            },
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_huge_note),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = label,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerLabelControl(
    icon: Int,
    label: String,
    contentDescription: String,
    iconModifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .size(56.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true),
                role = Role.Button,
                onClick = onClick,
            )
            .semantics {
                this.contentDescription = contentDescription
                role = Role.Button
            },
        verticalArrangement = Arrangement.Bottom,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painter = painterResource(id = icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = iconModifier.height(22.dp),
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            maxLines = 1,
            softWrap = false,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
