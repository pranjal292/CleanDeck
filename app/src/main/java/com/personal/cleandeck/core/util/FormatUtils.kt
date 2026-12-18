package com.personal.cleandeck.core.util

import android.content.ContentResolver
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.log10
import kotlin.math.pow

object FormatUtils {

    private val monthKeyFormat = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM", Locale.US)
    }

    private val monthDisplayFormat = ThreadLocal.withInitial {
        SimpleDateFormat("MMM yyyy", Locale.getDefault())
    }

    private val dateTimeFormat = ThreadLocal.withInitial {
        SimpleDateFormat("MMM d, yyyy • HH:mm", Locale.getDefault())
    }

    private val dateShortFormat = ThreadLocal.withInitial {
        SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        val digitGroups = (log10(bytes.toDouble()) / log10(1024.0)).toInt().coerceIn(0, units.lastIndex)
        val value = bytes / 1024.0.pow(digitGroups.toDouble())
        return if (digitGroups >= 2) {
            String.format(Locale.getDefault(), "%.1f %s", value, units[digitGroups])
        } else {
            String.format(Locale.getDefault(), "%.0f %s", value, units[digitGroups])
        }
    }

    fun monthKeyFromEpochMillis(millis: Long): String {
        return monthKeyFormat.get()?.format(Date(millis)) ?: "unknown"
    }

    fun formatMonthKey(monthKey: String): String {
        return runCatching {
            val parsed = monthKeyFormat.get()?.parse(monthKey) ?: return monthKey
            monthDisplayFormat.get()?.format(parsed) ?: monthKey
        }.getOrDefault(monthKey)
    }

    fun formatDateTime(millis: Long): String {
        return dateTimeFormat.get()?.format(Date(millis)) ?: ""
    }

    fun formatDateShort(millis: Long): String {
        return dateShortFormat.get()?.format(Date(millis)) ?: ""
    }

    fun formatDurationMs(durationMs: Long): String {
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return String.format(Locale.getDefault(), "%d:%02d", minutes, seconds)
    }

    fun getDeviceStorageStats(): Pair<Long, Long> {
        return runCatching {
            val root = Environment.getExternalStorageDirectory()
            val stat = StatFs(root.absolutePath)
            val free = stat.availableBytes
            val total = stat.totalBytes
            free to total
        }.getOrDefault(0L to 0L)
    }

    fun queryTrashedBytes(context: Context): Pair<Int, Long> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return 0 to 0L
        return runCatching {
            val bundle = Bundle().apply {
                putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
            }
            val uri = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
            val projection = arrayOf(MediaStore.Files.FileColumns.SIZE)
            var count = 0
            var totalBytes = 0L
            context.contentResolver.query(uri, projection, bundle, null)?.use { cursor ->
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.SIZE)
                while (cursor.moveToNext()) {
                    count++
                    totalBytes += cursor.getLong(sizeCol).coerceAtLeast(0L)
                }
            }
            count to totalBytes
        }.getOrDefault(0 to 0L)
    }
}
