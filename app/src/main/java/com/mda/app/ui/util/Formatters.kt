package com.mda.app.ui.util

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

object Formatters {

    fun formatTimeMs(ms: Long): String {
        val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            "%d:%02d:%02d".format(Locale.US, hours, minutes, seconds)
        } else {
            "%d:%02d".format(Locale.US, minutes, seconds)
        }
    }

    fun formatDurationShort(seconds: Int?): String {
        if (seconds == null || seconds <= 0) return ""
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        return when {
            h > 0 && m > 0 -> "${h}h ${m}m"
            h > 0 -> "${h}h"
            m > 0 -> "${m}m"
            else -> "${seconds}s"
        }
    }

    fun formatSpeed(speed: Float): String {
        return "${formatSpeedValue(speed)}x"
    }

    fun formatSpeedValue(speed: Float): String {
        return if (speed % 1f == 0f) {
            "%.1f".format(Locale.US, speed)
        } else {
            "%.2f".format(Locale.US, speed).trimEnd('0')
        }
    }

    fun formatAudiobookProgressDuration(positionSeconds: Int, durationSeconds: Int): String {
        val pos = formatDurationShort(positionSeconds.coerceAtLeast(0)).ifBlank { "0s" }
        val dur = formatDurationShort(durationSeconds.coerceAtLeast(0))
        return if (dur.isBlank()) pos else "$pos / $dur"
    }

    fun formatRemainingTimeMs(durationMs: Long, positionMs: Long): String {
        if (durationMs <= 0L) return "0:00"
        return formatTimeMs((durationMs - positionMs).coerceAtLeast(0L))
    }

    fun formatDateDot(iso: String?): String {
        if (iso.isNullOrBlank()) return ""
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd HH:mm:ss",
        )
        for (pattern in patterns) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }.parse(iso)
            }.getOrNull()
            if (parsed != null) {
                return SimpleDateFormat("dd.MM.yy", Locale.US).format(parsed)
            }
        }
        return iso.take(10)
    }

    fun formatTotalDuration(totalSeconds: Int): String {
        val h = totalSeconds / 3600
        val m = (totalSeconds % 3600) / 60
        return if (h > 0) "${h}h ${m}m" else "${m}m"
    }

    fun stripHtml(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return raw
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</p>"), "\n\n")
            .replace(Regex("(?i)</li>"), "\n")
            .replace(Regex("<[^>]+>"), "")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&nbsp;", " ")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
    }
}
