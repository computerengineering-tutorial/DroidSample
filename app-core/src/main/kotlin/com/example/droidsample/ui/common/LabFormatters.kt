package com.example.droidsample.ui.common

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Shared formatting and parsing utilities for DroidSample lab UIs.
 */
object LabFormatters {
    /**
     * Formats [timestampMs] as `HH:mm:ss.SSS` (or `yyyy-MM-dd HH:mm:ss` when [withDate] is true),
     * returning `"N/A"` when non-positive.
     */
    fun formatTimestamp(timestampMs: Long, withDate: Boolean = false): String {
        if (timestampMs <= 0L) return "N/A"
        val pattern = if (withDate) "yyyy-MM-dd HH:mm:ss" else "HH:mm:ss.SSS"
        return SimpleDateFormat(pattern, Locale.US).format(Date(timestampMs))
    }

    /** Formats a byte count into a human-readable B, KB, MB, or GB string. */
    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
            mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
            kb >= 1.0 -> String.format(Locale.US, "%.1f KB", kb)
            else -> "$bytes B"
        }
    }

    /** Formats a duration in milliseconds into `ms`, `s`, or `m s`. */
    fun formatDurationMs(ms: Long): String {
        if (ms < 1000L) return "${ms}ms"
        val totalSeconds = ms / 1000L
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return if (minutes > 0L) "${minutes}m ${seconds}s" else "${totalSeconds}s"
    }

    /** Parses [raw] as a decimal or `0x`-prefixed hexadecimal integer, returning null if invalid. */
    fun parseFlexibleInt(raw: String): Int? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        return if (trimmed.startsWith("0x", ignoreCase = true)) {
            trimmed.substring(2).toIntOrNull(16)
        } else {
            trimmed.toIntOrNull()
        }
    }
}
