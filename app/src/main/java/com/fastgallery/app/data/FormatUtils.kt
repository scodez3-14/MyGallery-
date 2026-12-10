package com.fastgallery.app.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatFileSize(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.2f MB", mb)
    val gb = mb / 1024.0
    return String.format(Locale.US, "%.2f GB", gb)
}

fun formatAlbumDateRange(oldestMs: Long, latestMs: Long): String {
    if (oldestMs <= 0L || latestMs <= 0L) return ""
    val fmt = SimpleDateFormat("MMMM d, yyyy", Locale.US)
    val start = fmt.format(Date(oldestMs)).uppercase(Locale.US)
    val end = fmt.format(Date(latestMs)).uppercase(Locale.US)
    return if (start == end) start else "$start - $end"
}
