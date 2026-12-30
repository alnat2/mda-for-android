package com.mda.app.ui.components

import android.text.Html
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mda.app.R
import com.mda.app.ui.util.Formatters

@Composable
fun ModalScreenMobile(
    onDismissRequest: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.30f))
            .then(
                if (onDismissRequest != null) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismissRequest,
                    )
                } else {
                    Modifier
                },
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier.clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
        ) {
            content()
        }
    }
}

@Composable
fun ShowNotesDialog(
    podcastTitle: String,
    notes: String?,
    onClose: () -> Unit,
) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        ModalScreenMobile(onDismissRequest = onClose) {
            ShowNotesMobile(
                podcastTitle = podcastTitle,
                notes = notes,
                onClose = onClose,
            )
        }
    }
}

@Composable
fun ShowNotesMobile(
    podcastTitle: String,
    notes: String? = null,
    onClose: () -> Unit = {},
    onOpenLink: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val notesText = remember(notes) {
        notes?.let { formatShowNotesText(it) }?.ifBlank { null } ?: "No show notes for this episode."
    }
    val linkColor = MaterialTheme.colorScheme.primary
    val uriHandler = LocalUriHandler.current
    val openLink: (String) -> Unit = onOpenLink ?: { url -> runCatching { uriHandler.openUri(url) } }
    val annotatedNotes = remember(notesText, linkColor, openLink) {
        notesWithClickableLinks(notesText, linkColor, openLink)
    }
    val hasLongNotes = notesText.length > 280 || notesText.count { it == '\n' } > 6

    Column(
        modifier = modifier
            .widthIn(max = 320.dp)
            .fillMaxWidth()
            .figmaDropShadow(style = FigmaShadowStyle.Lg, radius = 20.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Show notes",
                    fontSize = 24.sp,
                    lineHeight = 32.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = podcastTitle,
                    fontSize = 16.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SquareIconButton(
                iconRes = R.drawable.ic_huge_multiplication_sign,
                contentDescription = "Close show notes",
                size = 44.dp,
                iconSize = 24.dp,
                radius = 10.dp,
                containerColor = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.primary,
                shadowStyle = FigmaShadowStyle.Sm,
                onClick = onClose,
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (hasLongNotes) Modifier.height(360.dp) else Modifier),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalAlignment = Alignment.Top,
        ) {
            val scrollState = rememberScrollState()
            Text(
                text = annotatedNotes,
                fontSize = 16.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(scrollState),
            )
            if (hasLongNotes) {
                DynamicScrollbar(scrollState = scrollState)
            }
        }
    }
}

private val SHOW_NOTES_URL_REGEX = Regex("https?://[^\\s<>]+")

internal fun notesWithClickableLinks(
    text: String,
    linkColor: Color,
    onOpenLink: (String) -> Unit = {},
): AnnotatedString {
    val builder = AnnotatedString.Builder()
    var cursor = 0
    SHOW_NOTES_URL_REGEX.findAll(text).forEach { match ->
        builder.append(text.substring(cursor, match.range.first))
        val rawUrl = match.value
        val trailingPunctuation = rawUrl.takeLastWhile { it in ".,;:!?)]}" }
        val url = rawUrl.dropLast(trailingPunctuation.length)
        builder.withLink(
            LinkAnnotation.Clickable(
                tag = url,
                styles = TextLinkStyles(
                    style = SpanStyle(
                        color = linkColor,
                        textDecoration = TextDecoration.Underline,
                    ),
                ),
                linkInteractionListener = { onOpenLink(url) },
            ),
        ) {
            append(url)
        }
        builder.append(trailingPunctuation)
        cursor = match.range.last + 1
    }
    builder.append(text.substring(cursor))
    return builder.toAnnotatedString()
}

@Composable
private fun DynamicScrollbar(scrollState: androidx.compose.foundation.ScrollState) {
    val trackHeightDp = 360.dp
    val maxScroll = scrollState.maxValue
    if (maxScroll <= 0) return
    val visibleFraction = (1f / (1f + (maxScroll / 800f))).coerceIn(0.18f, 0.7f)
    val thumbHeightDp = trackHeightDp * visibleFraction
    val progress = (scrollState.value.toFloat() / maxScroll.toFloat()).coerceIn(0f, 1f)
    val topOffsetDp = (trackHeightDp - thumbHeightDp) * progress

    Box(
        modifier = Modifier
            .width(6.dp)
            .height(trackHeightDp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Box(
            modifier = Modifier
                .padding(top = topOffsetDp)
                .width(6.dp)
                .height(thumbHeightDp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)),
        )
    }
}

internal fun formatShowNotesText(rawNotes: String?): String {
    if (rawNotes.isNullOrBlank()) return ""
    val text = if (rawNotes.contains("<") && rawNotes.contains(">")) {
        try {
            Html.fromHtml(rawNotes, Html.FROM_HTML_MODE_LEGACY)
                .toString()
                .trim()
        } catch (_: Exception) {
            Formatters.stripHtml(rawNotes)
        }
    } else {
        rawNotes
    }
    return text.replace(Regex("\n{3,}"), "\n\n").trim()
}
