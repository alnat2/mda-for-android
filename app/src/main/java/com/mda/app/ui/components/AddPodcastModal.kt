package com.mda.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mda.app.R
import com.mda.app.ui.theme.InterFontFamily

enum class AddPodcastMode {
    RssFeedUrl,
    ImportOpmlFile,
    AudioUrl,
}

@Composable
fun AddPodcastMobile(
    mode: AddPodcastMode,
    onModeChange: (AddPodcastMode) -> Unit,
    url: String,
    onUrlChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    isSubmitting: Boolean = false,
    errorMessage: String? = null,
    onDismiss: () -> Unit = {},
    onAddUrl: () -> Unit = {},
    onImportOpml: () -> Unit = {},
) {
    val focusManager = LocalFocusManager.current

    Column(
        modifier = modifier
            .widthIn(max = 320.dp)
            .fillMaxWidth()
            .figmaDropShadow(style = FigmaShadowStyle.Xl, radius = 16.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Add Podcast",
                fontSize = 20.sp,
                lineHeight = 28.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
                maxLines = 1,
            )
            SquareIconButton(
                iconRes = R.drawable.ic_huge_multiplication_sign,
                contentDescription = "Close",
                size = 44.dp,
                iconSize = 24.dp,
                radius = 10.dp,
                containerColor = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.primary,
                shadowStyle = FigmaShadowStyle.Sm,
                enabled = !isSubmitting,
                onClick = onDismiss,
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = 3.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ModalTab(
                text = "RSS Feed",
                selected = mode == AddPodcastMode.RssFeedUrl,
                enabled = !isSubmitting,
                onClick = { onModeChange(AddPodcastMode.RssFeedUrl) },
            )
            ModalTab(
                text = "Import OPML",
                selected = mode == AddPodcastMode.ImportOpmlFile,
                enabled = !isSubmitting,
                onClick = { onModeChange(AddPodcastMode.ImportOpmlFile) },
            )
            ModalTab(
                text = "Audio URL",
                selected = mode == AddPodcastMode.AudioUrl,
                enabled = !isSubmitting,
                onClick = { onModeChange(AddPodcastMode.AudioUrl) },
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (mode) {
                AddPodcastMode.RssFeedUrl -> {
                    Text(
                        text = "Paste RSS feed URL",
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    MdaInput(
                        value = url,
                        onValueChange = onUrlChange,
                        placeholder = "https://feeds.example.com/podcast.xml",
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                focusManager.clearFocus()
                                if (!isSubmitting) onAddUrl()
                            },
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_podcast_rss_url"),
                    )
                }

                AddPodcastMode.ImportOpmlFile -> {
                    FileDropzone(
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isSubmitting,
                        onBrowse = onImportOpml,
                    )
                }

                AddPodcastMode.AudioUrl -> {
                    Text(
                        text = "Paste audio URL",
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    MdaInput(
                        value = "",
                        onValueChange = {},
                        placeholder = "https://example.com/episode.mp3",
                        enabled = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(0.5f)
                            .testTag("add_podcast_audio_url"),
                    )
                    Text(
                        text = "Coming soon: direct audio URL support is not yet available on the mda server.",
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Normal,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Normal,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MdaButton(
                text = "Cancel",
                primary = false,
                elevation = 0.dp,
                modifier = Modifier.weight(1f),
                enabled = !isSubmitting,
                onClick = onDismiss,
            )
            val actionButtonText = when {
                isSubmitting -> "Please wait..."
                mode == AddPodcastMode.AudioUrl -> "Coming soon"
                mode == AddPodcastMode.ImportOpmlFile -> "Import file"
                else -> "Add Feed"
            }
            val actionEnabled = when (mode) {
                AddPodcastMode.AudioUrl -> false
                AddPodcastMode.ImportOpmlFile -> !isSubmitting
                AddPodcastMode.RssFeedUrl -> !isSubmitting
            }
            MdaButton(
                text = actionButtonText,
                modifier = Modifier.weight(1f),
                enabled = actionEnabled,
                onClick = {
                    when (mode) {
                        AddPodcastMode.ImportOpmlFile -> onImportOpml()
                        AddPodcastMode.RssFeedUrl -> onAddUrl()
                        AddPodcastMode.AudioUrl -> Unit
                    }
                },
            )
        }
    }
}

@Composable
fun FileDropzone(
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onBrowse: () -> Unit = {},
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.background)
            .figmaDashedBorder(
                color = MaterialTheme.colorScheme.primary,
                radius = 8.dp,
            )
            .clickable(enabled = enabled, onClick = onBrowse)
            .then(if (enabled) Modifier else Modifier.alpha(0.65f))
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        Text(
            text = "Click to browse\nfrom your device",
            fontSize = 14.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Text(
            text = "Browse files",
            fontSize = 14.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(vertical = 8.dp),
        )
    }
}

@Composable
private fun ModalTab(
    text: String,
    selected: Boolean,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .heightIn(min = 28.dp)
            .clip(RoundedCornerShape(8.dp))
            .then(
                if (selected) {
                    Modifier
                        .figmaDropShadow(style = FigmaShadowStyle.Sm, radius = 8.dp)
                        .background(MaterialTheme.colorScheme.background)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                } else {
                    Modifier
                },
            )
            .selectable(selected = selected, enabled = enabled, role = Role.Tab, onClick = onClick)
            .then(if (enabled) Modifier else Modifier.alpha(0.65f))
            .padding(horizontal = 6.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontFamily = InterFontFamily,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Medium,
            color = if (selected) {
                MaterialTheme.colorScheme.onBackground
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
            softWrap = false,
        )
    }
}
