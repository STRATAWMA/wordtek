package com.wordtek.telegrab.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow

private val ID = Locale("in", "ID")

/** 1_572_864 -> "1,5 MB". Uses binary units, the way file managers report them. */
fun formatBytes(bytes: Long): String {
    if (bytes < 0) return "-" + formatBytes(abs(bytes))
    if (bytes < 1024) return "$bytes B"
    val units = arrayOf("KB", "MB", "GB", "TB", "PB")
    val exp = (ln(bytes.toDouble()) / ln(1024.0)).toInt().coerceIn(1, units.size)
    val value = bytes / 1024.0.pow(exp.toDouble())
    val pattern = if (value < 10) "%.1f %s" else "%.0f %s"
    return String.format(ID, pattern, value, units[exp - 1])
}

/** Bytes per second -> "2,4 MB/dtk". */
fun formatSpeed(bytesPerSecond: Long): String =
    if (bytesPerSecond <= 0) "–" else "${formatBytes(bytesPerSecond)}/dtk"

/** Seconds -> "1j 04m" / "3m 20d" / "45d". */
fun formatDuration(totalSeconds: Long): String {
    if (totalSeconds < 0) return "–"
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return when {
        h > 0 -> String.format(ID, "%dj %02dm", h, m)
        m > 0 -> String.format(ID, "%dm %02dd", m, s)
        else -> String.format(ID, "%dd", s)
    }
}

/** Remaining time for a transfer, or null when it cannot be estimated yet. */
fun formatEta(remainingBytes: Long, bytesPerSecond: Long): String? {
    if (remainingBytes <= 0 || bytesPerSecond <= 0) return null
    return formatDuration(remainingBytes / bytesPerSecond)
}

private val dayFormat = SimpleDateFormat("d MMM yyyy", ID)
private val timeFormat = SimpleDateFormat("HH:mm", ID)
private val fullFormat = SimpleDateFormat("d MMM yyyy, HH:mm", ID)
private val stampFormat = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)

/** Telegram hands out seconds; everything below takes seconds too. */
fun formatDate(epochSeconds: Long): String = dayFormat.format(Date(epochSeconds * 1000))

fun formatDateTime(epochSeconds: Long): String = fullFormat.format(Date(epochSeconds * 1000))

fun formatTime(epochSeconds: Long): String = timeFormat.format(Date(epochSeconds * 1000))

/** Timestamp suitable for a file name. */
fun formatStamp(epochSeconds: Long): String = stampFormat.format(Date(epochSeconds * 1000))

fun formatDateMillis(epochMillis: Long): String = fullFormat.format(Date(epochMillis))

/** Relative wording for chat lists: "Kemarin", "14:05", "3 Mar 2024". */
fun formatRelative(epochSeconds: Long, nowSeconds: Long = System.currentTimeMillis() / 1000): String {
    val delta = nowSeconds - epochSeconds
    return when {
        delta < 60 -> "baru saja"
        delta < 86_400 -> formatTime(epochSeconds)
        delta < 172_800 -> "kemarin"
        else -> formatDate(epochSeconds)
    }
}
