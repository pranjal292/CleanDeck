package com.personal.cleandeck.domain

import android.net.Uri
import com.personal.cleandeck.data.local.CleanSource
import com.personal.cleandeck.data.local.CleanupScope
import com.personal.cleandeck.data.local.DeletionMode

enum class MediaType {
    IMAGE,
    VIDEO
}

enum class DeckSortOrder(val label: String) {
    NEWEST("Newest"),
    OLDEST("Oldest"),
    LARGEST("Largest"),
    SMALLEST("Smallest")
}

enum class QuickCleanBucket(val label: String) {
    ALL("All"),
    SCREENSHOTS("Screenshots"),
    SCREEN_RECORDINGS("Recordings"),
    LARGE_VIDEOS("Large Videos"),
    BLURRY_OR_DARK("Blurry / Dark"),
    EXACT_DUPLICATES("Exact Dupes"),
    NEAR_DUPLICATES("Bursts")
}

data class MediaItem(
    val fileKey: String,
    val contentUri: Uri?,
    val filePath: String,
    val displayName: String,
    val folderPath: String,
    val folderName: String,
    val sizeBytes: Long,
    val dateModifiedMillis: Long,
    val monthKey: String,
    val mediaType: MediaType,
    val width: Int,
    val height: Int,
    val durationMs: Long = 0L,
    val mimeType: String = "",
    val source: CleanSource = CleanSource.MEDIA,
    val duplicateGroupId: String? = null,
    val burstGroupId: String? = null,
    val blurScore: Float? = null,
    val brightness: Float? = null,
    val isFlaggedBlurOrDark: Boolean = false
)

data class MonthProgress(
    val monthKey: String,
    val displayLabel: String,
    val reviewedCount: Int,
    val totalCount: Int
) {
    val fraction: Float
        get() = if (totalCount <= 0) 0f else (reviewedCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f)
}

data class MediaFolder(
    val folderPath: String,
    val folderName: String,
    val thumbnailUri: Uri?,
    val thumbnailPath: String?,
    val totalCount: Int,
    val unreviewedCount: Int,
    val totalBytes: Long,
    val monthProgress: List<MonthProgress>
)

data class ReviewBinItem(
    val fileKey: String,
    val displayName: String,
    val filePath: String,
    val contentUri: Uri?,
    val source: CleanSource,
    val sizeBytes: Long,
    val mediaType: MediaType,
    val addedAt: Long,
    val undoOrder: Long
)

data class StorageOverview(
    val freeBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val trashedCount: Int = 0,
    val trashedBytes: Long = 0L,
    val lifetimeFreedBytes: Long = 0L,
    val lifetimeFilesDeleted: Int = 0
)

data class CleanupResult(
    val scope: CleanupScope,
    val mode: DeletionMode,
    val requestedCount: Int,
    val deletedCount: Int,
    val bytesFreed: Long,
    val skippedNonMediaStoreCount: Int = 0,
    val failedCount: Int = 0,
    val errorMessage: String? = null
)
