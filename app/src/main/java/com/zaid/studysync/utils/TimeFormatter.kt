package com.zaid.studysync.utils

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

object TimeFormatter {

    fun formatVideoSeconds(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        val hours = safe / 3600
        val minutes = (safe % 3600) / 60
        val seconds = safe % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatDateHeader(millis: Long): String {
        if (millis <= 0L) return ""
        return SimpleDateFormat("MMM dd, yyyy", Locale.US)
            .format(Date(millis))
            .uppercase(Locale.US)
    }

    fun formatClockTime(millis: Long): String {
        if (millis <= 0L) return ""
        return SimpleDateFormat("h:mm a", Locale.US).format(Date(millis))
    }

    fun formatRelativeTime(millis: Long): String {
        if (millis <= 0L) return ""
        val diff = System.currentTimeMillis() - millis
        return when {
            diff < TimeUnit.MINUTES.toMillis(1) -> "Just now"
            diff < TimeUnit.HOURS.toMillis(1) -> "${TimeUnit.MILLISECONDS.toMinutes(diff)}m ago"
            diff < TimeUnit.DAYS.toMillis(1) -> "${TimeUnit.MILLISECONDS.toHours(diff)}h ago"
            diff < TimeUnit.DAYS.toMillis(2) -> "Yesterday"
            else -> "${TimeUnit.MILLISECONDS.toDays(diff)}d ago"
        }
    }
}
