package com.personal.cleandeck.data.scanner

import android.app.PendingIntent
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.personal.cleandeck.core.util.FormatUtils
import com.personal.cleandeck.data.local.CleanSource
import com.personal.cleandeck.data.local.CleanupSessionDao
import com.personal.cleandeck.data.local.CleanupSessionEntity
import com.personal.cleandeck.data.local.CleanupScope
import com.personal.cleandeck.data.local.DeletionMode
import com.personal.cleandeck.data.local.FileHashCacheDao
import com.personal.cleandeck.data.local.ReviewProgressDao
import com.personal.cleandeck.data.local.ReviewProgressEntity
import com.personal.cleandeck.data.local.ReviewQueueDao
import com.personal.cleandeck.data.local.ReviewStatus
import com.personal.cleandeck.data.local.SettingsRepository
import com.personal.cleandeck.domain.CleanupResult
import com.personal.cleandeck.domain.ReviewBinItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class TrashBatchPlan(
    val batches: List<List<ReviewBinItem>>,
    val batchPendingIntents: List<PendingIntent>,
    val nonMediaStoreItems: List<ReviewBinItem>
)

data class CleanTrashPlan(
    val mediaStoreBatches: List<List<com.personal.cleandeck.core.util.TrashedEntry>>,
    val batchPendingIntents: List<PendingIntent>,
    val directFileEntries: List<com.personal.cleandeck.core.util.TrashedEntry>
)

class DeletionEngine(
    private val context: Context,
    private val mediaScanner: MediaScanner,
    private val reviewQueueDao: ReviewQueueDao,
    private val reviewProgressDao: ReviewProgressDao,
    private val fileHashCacheDao: FileHashCacheDao,
    private val cleanupSessionDao: CleanupSessionDao,
    private val settingsRepository: SettingsRepository
) {

    suspend fun deletePermanently(
        items: List<ReviewBinItem>,
        onProgress: (processed: Int, total: Int) -> Unit
    ): CleanupResult = withContext(Dispatchers.IO) {
        if (items.isEmpty()) {
            return@withContext CleanupResult(
                scope = CleanupScope.BOTH,
                mode = DeletionMode.PERMANENT,
                requestedCount = 0,
                deletedCount = 0,
                bytesFreed = 0L
            )
        }

        var deletedCount = 0
        var failedCount = 0
        var bytesFreed = 0L
        val deletedKeys = mutableListOf<String>()
        val scannedPaths = mutableListOf<String>()
        val progressUpdates = mutableListOf<ReviewProgressEntity>()
        val now = System.currentTimeMillis()

        items.forEachIndexed { index, item ->
            val file = File(item.filePath)
            val removed = if (!file.exists()) {
                true
            } else {
                runCatching { file.delete() }.getOrDefault(false)
            }

            if (removed) {
                deletedCount++
                bytesFreed += item.sizeBytes
                deletedKeys.add(item.fileKey)
                scannedPaths.add(item.filePath)
                progressUpdates.add(
                    ReviewProgressEntity(
                        fileKey = item.fileKey,
                        folderPath = file.parent.orEmpty(),
                        monthKey = FormatUtils.monthKeyFromEpochMillis(now),
                        status = ReviewStatus.DELETED,
                        reviewedAt = now
                    )
                )
            } else {
                failedCount++
            }
            onProgress(index + 1, items.size)
        }

        if (scannedPaths.isNotEmpty()) {
            runCatching {
                MediaScannerConnection.scanFile(
                    context,
                    scannedPaths.toTypedArray(),
                    null,
                    null
                )
            }
        }

        val scope = resolveScope(items)
        finalizeDeletedRecords(
            deletedKeys = deletedKeys,
            progressUpdates = progressUpdates,
            scope = scope,
            filesDeleted = deletedCount,
            bytesFreed = bytesFreed,
            mode = DeletionMode.PERMANENT
        )

        CleanupResult(
            scope = scope,
            mode = DeletionMode.PERMANENT,
            requestedCount = items.size,
            deletedCount = deletedCount,
            bytesFreed = bytesFreed,
            failedCount = failedCount
        )
    }

    suspend fun prepareSafeTrashBatches(items: List<ReviewBinItem>): TrashBatchPlan = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return@withContext TrashBatchPlan(
                batches = emptyList(),
                batchPendingIntents = emptyList(),
                nonMediaStoreItems = items
            )
        }

        val mediaStorePairs = mutableListOf<Pair<ReviewBinItem, Uri>>()
        val nonMediaStore = mutableListOf<ReviewBinItem>()

        for (item in items) {
            val uri = item.contentUri ?: mediaScanner.findMediaStoreUriForPath(item.filePath)
            if (uri != null && uri.scheme == "content" && uri.authority == MediaStore.AUTHORITY) {
                mediaStorePairs.add(item to uri)
            } else {
                nonMediaStore.add(item)
            }
        }

        // Batch URIs safely under binder transaction size limits
        val chunkSize = 80
        val chunkedPairs = mediaStorePairs.chunked(chunkSize)
        val batches = mutableListOf<List<ReviewBinItem>>()
        val intents = mutableListOf<PendingIntent>()

        for (chunk in chunkedPairs) {
            val uris = chunk.map { it.second }
            val pi = runCatching {
                MediaStore.createTrashRequest(context.contentResolver, uris, true)
            }.getOrNull()
            if (pi != null) {
                batches.add(chunk.map { it.first })
                intents.add(pi)
            } else {
                nonMediaStore.addAll(chunk.map { it.first })
            }
        }

        TrashBatchPlan(
            batches = batches,
            batchPendingIntents = intents,
            nonMediaStoreItems = nonMediaStore
        )
    }

    suspend fun recordConfirmedTrashItems(
        trashedItems: List<ReviewBinItem>,
        skippedNonMediaStoreCount: Int
    ): CleanupResult = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val deletedKeys = trashedItems.map { it.fileKey }
        val bytesFreed = trashedItems.sumOf { it.sizeBytes }
        val progressUpdates = trashedItems.map { item ->
            ReviewProgressEntity(
                fileKey = item.fileKey,
                folderPath = File(item.filePath).parent.orEmpty(),
                monthKey = FormatUtils.monthKeyFromEpochMillis(now),
                status = ReviewStatus.DELETED,
                reviewedAt = now
            )
        }
        val scope = resolveScope(trashedItems)

        finalizeDeletedRecords(
            deletedKeys = deletedKeys,
            progressUpdates = progressUpdates,
            scope = scope,
            filesDeleted = trashedItems.size,
            bytesFreed = bytesFreed,
            mode = DeletionMode.TRASH
        )

        CleanupResult(
            scope = scope,
            mode = DeletionMode.TRASH,
            requestedCount = trashedItems.size + skippedNonMediaStoreCount,
            deletedCount = trashedItems.size,
            bytesFreed = bytesFreed,
            skippedNonMediaStoreCount = skippedNonMediaStoreCount
        )
    }

    suspend fun prepareCleanTrashBatches(
        snapshot: com.personal.cleandeck.core.util.TrashedSnapshot
    ): CleanTrashPlan = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return@withContext CleanTrashPlan(
                mediaStoreBatches = emptyList(),
                batchPendingIntents = emptyList(),
                directFileEntries = snapshot.entries
            )
        }

        val mediaStoreEntries = snapshot.entries.filter { it.contentUri != null }
        val directEntries = snapshot.entries.filter { it.contentUri == null }.toMutableList()

        val batches = mutableListOf<List<com.personal.cleandeck.core.util.TrashedEntry>>()
        val intents = mutableListOf<PendingIntent>()

        for (chunk in mediaStoreEntries.chunked(80)) {
            val uris = chunk.mapNotNull { it.contentUri }
            val pi = if (uris.isNotEmpty()) {
                runCatching {
                    MediaStore.createDeleteRequest(context.contentResolver, uris)
                }.getOrNull()
            } else null

            if (pi != null) {
                batches.add(chunk)
                intents.add(pi)
            } else {
                directEntries.addAll(chunk)
            }
        }

        CleanTrashPlan(
            mediaStoreBatches = batches,
            batchPendingIntents = intents,
            directFileEntries = directEntries
        )
    }

    suspend fun deleteDirectTrashedEntries(
        entries: List<com.personal.cleandeck.core.util.TrashedEntry>
    ): Pair<Int, Long> = withContext(Dispatchers.IO) {
        if (entries.isEmpty()) return@withContext 0 to 0L
        var deleted = 0
        var bytes = 0L
        val scannedPaths = mutableListOf<String>()
        for (entry in entries) {
            var removed = false
            val path = entry.filePath
            if (!path.isNullOrBlank()) {
                val f = File(path)
                removed = if (!f.exists()) true else runCatching { f.delete() }.getOrDefault(false)
                if (removed) scannedPaths.add(path)
            }
            if (!removed && entry.contentUri != null) {
                removed = runCatching {
                    context.contentResolver.delete(entry.contentUri, null, null) > 0
                }.getOrDefault(false)
            }
            if (removed) {
                deleted++
                bytes += entry.sizeBytes
            }
        }
        if (scannedPaths.isNotEmpty()) {
            runCatching {
                MediaScannerConnection.scanFile(context, scannedPaths.toTypedArray(), null, null)
            }
        }
        deleted to bytes
    }

    private suspend fun finalizeDeletedRecords(
        deletedKeys: List<String>,
        progressUpdates: List<ReviewProgressEntity>,
        scope: CleanupScope,
        filesDeleted: Int,
        bytesFreed: Long,
        mode: DeletionMode
    ) {
        if (deletedKeys.isNotEmpty()) {
            reviewQueueDao.deleteByKeys(deletedKeys)
            reviewProgressDao.upsertAll(progressUpdates)
            deletedKeys.forEach { fileHashCacheDao.deleteByKey(it) }
            settingsRepository.removeUndoSteps(deletedKeys.toSet())
        }
        if (filesDeleted > 0) {
            cleanupSessionDao.insert(
                CleanupSessionEntity(
                    scope = scope,
                    filesDeleted = filesDeleted,
                    bytesFreed = bytesFreed,
                    mode = mode,
                    timestamp = System.currentTimeMillis()
                )
            )
        }
    }

    private fun resolveScope(items: List<ReviewBinItem>): CleanupScope {
        val hasMedia = items.any { it.source == CleanSource.MEDIA }
        val hasWa = items.any { it.source == CleanSource.WHATSAPP }
        return when {
            hasMedia && hasWa -> CleanupScope.BOTH
            hasWa -> CleanupScope.WHATSAPP
            else -> CleanupScope.MEDIA
        }
    }
}
