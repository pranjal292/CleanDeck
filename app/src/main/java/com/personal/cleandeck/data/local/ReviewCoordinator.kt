package com.personal.cleandeck.data.local

import android.content.Context
import android.webkit.MimeTypeMap
import com.personal.cleandeck.core.util.FormatUtils
import com.personal.cleandeck.core.util.TrashInspector
import com.personal.cleandeck.core.util.TrashedEntry
import com.personal.cleandeck.core.util.TrashedSnapshot
import com.personal.cleandeck.data.scanner.CleanTrashPlan
import com.personal.cleandeck.data.scanner.DeletionEngine
import com.personal.cleandeck.data.scanner.MediaScanner
import com.personal.cleandeck.data.scanner.TrashBatchPlan
import com.personal.cleandeck.domain.CleanupResult
import com.personal.cleandeck.domain.MediaItem
import com.personal.cleandeck.domain.MediaType
import com.personal.cleandeck.domain.ReviewBinItem
import com.personal.cleandeck.domain.StorageOverview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

class ReviewCoordinator(
    private val context: Context,
    private val reviewQueueDao: ReviewQueueDao,
    private val reviewProgressDao: ReviewProgressDao,
    private val cleanupSessionDao: CleanupSessionDao,
    private val settingsRepository: SettingsRepository,
    private val mediaScanner: MediaScanner,
    private val deletionEngine: DeletionEngine
) {
    private val _storageOverview = MutableStateFlow(StorageOverview())
    val storageOverview: StateFlow<StorageOverview> = _storageOverview.asStateFlow()

    private val _trashedSnapshot = MutableStateFlow(TrashedSnapshot())
    val trashedSnapshot: StateFlow<TrashedSnapshot> = _trashedSnapshot.asStateFlow()

    private val _deletionProgress = MutableStateFlow<Pair<Int, Int>?>(null)
    val deletionProgress: StateFlow<Pair<Int, Int>?> = _deletionProgress.asStateFlow()

    private val _sessionRecap = MutableStateFlow<CleanupResult?>(null)
    val sessionRecap: StateFlow<CleanupResult?> = _sessionRecap.asStateFlow()

    val queueItemsFlow: Flow<List<ReviewBinItem>> = reviewQueueDao.observeAll().map { entities ->
        withContext(Dispatchers.IO) {
            entities.map { entity ->
                val file = File(entity.fileKey)
                val ext = file.extension.lowercase()
                val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext).orEmpty()
                val isVideo = mime.startsWith("video/") || ext in setOf("mp4", "mkv", "mov", "webm", "3gp", "avi")
                ReviewBinItem(
                    fileKey = entity.fileKey,
                    displayName = file.name.ifBlank { entity.fileKey.substringAfterLast('/') },
                    filePath = entity.fileKey,
                    contentUri = null,
                    source = entity.source,
                    sizeBytes = entity.sizeBytes,
                    mediaType = if (isVideo) MediaType.VIDEO else MediaType.IMAGE,
                    addedAt = entity.addedAt,
                    undoOrder = entity.undoOrder
                )
            }
        }
    }

    val lifetimeStatsFlow: Flow<Pair<Long, Int>> = combine(
        cleanupSessionDao.observeTotalBytesFreed(),
        cleanupSessionDao.observeTotalFilesDeleted()
    ) { bytes, count -> bytes to count }

    suspend fun refreshStorageOverview() = withContext(Dispatchers.IO) {
        val (free, total) = FormatUtils.getDeviceStorageStats()
        val snapshot = TrashInspector.scanTrashedStorage(context)
        _trashedSnapshot.value = snapshot
        val (lifeBytes, lifeCount) = lifetimeStatsFlow.first()
        _storageOverview.value = StorageOverview(
            freeBytes = free,
            totalBytes = total,
            trashedCount = snapshot.totalCount,
            trashedBytes = snapshot.totalBytes,
            lifetimeFreedBytes = lifeBytes,
            lifetimeFilesDeleted = lifeCount
        )
    }

    suspend fun prepareCleanTrashPlan(): CleanTrashPlan {
        val latest = TrashInspector.scanTrashedStorage(context)
        _trashedSnapshot.value = latest
        return deletionEngine.prepareCleanTrashBatches(latest)
    }

    suspend fun finishCleanTrash(
        confirmedMediaStoreEntries: List<TrashedEntry>,
        directEntries: List<TrashedEntry>
    ): Pair<Int, Long> {
        val (directCount, directBytes) = deletionEngine.deleteDirectTrashedEntries(directEntries)
        val totalDeleted = confirmedMediaStoreEntries.size + directCount
        val totalBytes = confirmedMediaStoreEntries.sumOf { it.sizeBytes } + directBytes
        refreshStorageOverview()
        return totalDeleted to totalBytes
    }

    suspend fun recordKeep(item: MediaItem) {
        val now = System.currentTimeMillis()
        reviewProgressDao.upsert(
            ReviewProgressEntity(
                fileKey = item.fileKey,
                folderPath = item.folderPath,
                monthKey = item.monthKey,
                status = ReviewStatus.KEPT,
                reviewedAt = now
            )
        )
        reviewQueueDao.deleteByKey(item.fileKey)
        settingsRepository.pushUndoStep(
            UndoStep(
                fileKey = item.fileKey,
                folderPath = item.folderPath,
                monthKey = item.monthKey,
                source = item.source,
                sizeBytes = item.sizeBytes,
                wasQueuedForDelete = false,
                timestamp = now
            )
        )
    }

    suspend fun recordQueueForDelete(item: MediaItem) {
        val now = System.currentTimeMillis()
        val nextOrder = reviewQueueDao.getMaxUndoOrder() + 1L
        reviewProgressDao.upsert(
            ReviewProgressEntity(
                fileKey = item.fileKey,
                folderPath = item.folderPath,
                monthKey = item.monthKey,
                status = ReviewStatus.QUEUED,
                reviewedAt = now
            )
        )
        reviewQueueDao.upsert(
            ReviewQueueEntity(
                fileKey = item.fileKey,
                source = item.source,
                sizeBytes = item.sizeBytes,
                addedAt = now,
                undoOrder = nextOrder
            )
        )
        settingsRepository.pushUndoStep(
            UndoStep(
                fileKey = item.fileKey,
                folderPath = item.folderPath,
                monthKey = item.monthKey,
                source = item.source,
                sizeBytes = item.sizeBytes,
                wasQueuedForDelete = true,
                timestamp = now
            )
        )
    }

    suspend fun enqueueMultiple(items: List<MediaItem>) {
        if (items.isEmpty()) return
        val now = System.currentTimeMillis()
        var nextOrder = reviewQueueDao.getMaxUndoOrder() + 1L
        val progressList = items.map { item ->
            ReviewProgressEntity(
                fileKey = item.fileKey,
                folderPath = item.folderPath,
                monthKey = item.monthKey,
                status = ReviewStatus.QUEUED,
                reviewedAt = now
            )
        }
        val queueList = items.map { item ->
            ReviewQueueEntity(
                fileKey = item.fileKey,
                source = item.source,
                sizeBytes = item.sizeBytes,
                addedAt = now,
                undoOrder = nextOrder++
            )
        }
        reviewProgressDao.upsertAll(progressList)
        reviewQueueDao.upsertAll(queueList)
    }

    suspend fun undoLastStep(): UndoStep? {
        val step = settingsRepository.popUndoStep() ?: return null
        reviewProgressDao.deleteByKey(step.fileKey)
        if (step.wasQueuedForDelete) {
            reviewQueueDao.deleteByKey(step.fileKey)
        }
        return step
    }

    suspend fun restoreFromBin(fileKey: String) {
        reviewQueueDao.deleteByKey(fileKey)
        reviewProgressDao.deleteByKey(fileKey)
        settingsRepository.removeUndoSteps(setOf(fileKey))
    }

    suspend fun clearBin() {
        val all = reviewQueueDao.getAll()
        all.forEach { reviewProgressDao.deleteByKey(it.fileKey) }
        reviewQueueDao.clearAll()
        settingsRepository.removeUndoSteps(all.map { it.fileKey }.toSet())
    }

    suspend fun executePermanentDelete(items: List<ReviewBinItem>): CleanupResult {
        _deletionProgress.value = 0 to items.size
        val result = deletionEngine.deletePermanently(items) { processed, total ->
            _deletionProgress.value = processed to total
        }
        _deletionProgress.value = null
        refreshStorageOverview()
        if (result.deletedCount > 0 || result.failedCount > 0) {
            _sessionRecap.value = result
        }
        if (result.deletedCount > 0) {
            (context.applicationContext as? com.personal.cleandeck.CleanDeckApp)
                ?.container?.reminderEngine?.onRealCleanupCompleted(result.scope)
        }
        return result
    }

    suspend fun prepareTrashPlan(items: List<ReviewBinItem>): TrashBatchPlan {
        return deletionEngine.prepareSafeTrashBatches(items)
    }

    suspend fun recordConfirmedTrash(
        trashedItems: List<ReviewBinItem>,
        skippedNonMediaStoreCount: Int
    ): CleanupResult {
        val result = deletionEngine.recordConfirmedTrashItems(
            trashedItems = trashedItems,
            skippedNonMediaStoreCount = skippedNonMediaStoreCount
        )
        refreshStorageOverview()
        _sessionRecap.value = result
        if (result.deletedCount > 0) {
            (context.applicationContext as? com.personal.cleandeck.CleanDeckApp)
                ?.container?.reminderEngine?.onRealCleanupCompleted(result.scope)
        }
        return result
    }

    fun dismissSessionRecap() {
        _sessionRecap.value = null
    }
}
