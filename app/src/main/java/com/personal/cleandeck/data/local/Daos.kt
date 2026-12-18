package com.personal.cleandeck.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

data class FolderMonthCount(
    val folderPath: String,
    val monthKey: String,
    val reviewedCount: Int
)

@Dao
interface ReviewProgressDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ReviewProgressEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<ReviewProgressEntity>)

    @Query("SELECT * FROM review_progress")
    fun observeAll(): Flow<List<ReviewProgressEntity>>

    @Query("SELECT * FROM review_progress WHERE status != 'DELETED'")
    suspend fun getAllActive(): List<ReviewProgressEntity>

    @Query("SELECT fileKey FROM review_progress WHERE status = :status")
    suspend fun getKeysByStatus(status: ReviewStatus): List<String>

    @Query("SELECT * FROM review_progress WHERE fileKey = :fileKey LIMIT 1")
    suspend fun getByKey(fileKey: String): ReviewProgressEntity?

    @Query(
        """
        SELECT folderPath, monthKey, COUNT(*) AS reviewedCount
        FROM review_progress
        GROUP BY folderPath, monthKey
        """
    )
    fun observeFolderMonthCounts(): Flow<List<FolderMonthCount>>

    @Query("DELETE FROM review_progress WHERE fileKey = :fileKey")
    suspend fun deleteByKey(fileKey: String)

    @Query("DELETE FROM review_progress")
    suspend fun clearAll()
}

@Dao
interface ReviewQueueDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ReviewQueueEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<ReviewQueueEntity>)

    @Query("SELECT * FROM review_queue ORDER BY undoOrder DESC")
    fun observeAll(): Flow<List<ReviewQueueEntity>>

    @Query("SELECT * FROM review_queue ORDER BY undoOrder DESC")
    suspend fun getAll(): List<ReviewQueueEntity>

    @Query("SELECT COALESCE(MAX(undoOrder), 0) FROM review_queue")
    suspend fun getMaxUndoOrder(): Long

    @Query("SELECT * FROM review_queue ORDER BY undoOrder DESC LIMIT 1")
    suspend fun getLatest(): ReviewQueueEntity?

    @Query("DELETE FROM review_queue WHERE fileKey = :fileKey")
    suspend fun deleteByKey(fileKey: String)

    @Query("DELETE FROM review_queue WHERE fileKey IN (:fileKeys)")
    suspend fun deleteByKeys(fileKeys: List<String>)

    @Query("DELETE FROM review_queue")
    suspend fun clearAll()
}

@Dao
interface UndoHistoryDao {
    // We also persist swipe actions (KEPT or QUEUED) via a lightweight table or ReviewProgress + undoOrder?
    // Wait: ReviewQueue only holds QUEUED items, whereas the user also swipes LEFT (KEPT) and can Undo up to 20 swipe actions!
    // Let's inspect Section 6: `review_queue` has `undoOrder` ("powers persisted 20-step Undo stack").
    // Wait: if a user swipes Keep, it's NOT in review_queue (review_queue is the Review Bin!).
    // So let's keep `undoOrder` in `review_queue` AND let's store recent Keep actions in `review_progress` (ordered by reviewedAt) OR a small persisted Preferences/table?
    // Actually, Section 6 specifies the 5 tables. We can reconstruct/merge Undo stack across `review_queue` (QUEUED items with `undoOrder`) and `review_progress` (KEPT items with `reviewedAt`), or even cleaner: keep an in-memory + DataStore-persisted 20-step undo log (list of `fileKey|action|folderPath|monthKey|source|sizeBytes|timestamp`) so we strictly stick to the 5 Room tables in Section 6 AND support full 20-step Undo across BOTH Keep and Delete across app restarts!
}

@Dao
interface FileHashCacheDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: FileHashCacheEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<FileHashCacheEntity>)

    @Query("SELECT * FROM file_hash_cache WHERE fileKey = :fileKey LIMIT 1")
    suspend fun getByKey(fileKey: String): FileHashCacheEntity?

    @Query("SELECT * FROM file_hash_cache")
    suspend fun getAll(): List<FileHashCacheEntity>

    @Query("SELECT * FROM file_hash_cache WHERE sizeBytes IN (SELECT sizeBytes FROM file_hash_cache GROUP BY sizeBytes HAVING COUNT(*) > 1)")
    suspend fun getPotentialDuplicatesBySize(): List<FileHashCacheEntity>

    @Query("DELETE FROM file_hash_cache WHERE fileKey = :fileKey")
    suspend fun deleteByKey(fileKey: String)

    @Query("DELETE FROM file_hash_cache")
    suspend fun clearAll()
}

@Dao
interface CleanupSessionDao {
    @Insert
    suspend fun insert(session: CleanupSessionEntity): Long

    @Query("SELECT * FROM cleanup_sessions ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<CleanupSessionEntity>>

    @Query("SELECT COALESCE(SUM(bytesFreed), 0) FROM cleanup_sessions")
    fun observeTotalBytesFreed(): Flow<Long>

    @Query("SELECT COALESCE(SUM(filesDeleted), 0) FROM cleanup_sessions")
    fun observeTotalFilesDeleted(): Flow<Int>

    @Query("DELETE FROM cleanup_sessions")
    suspend fun clearAll()
}

@Dao
interface ReminderStateDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(state: ReminderStateEntity)

    @Query("SELECT * FROM reminder_state")
    fun observeAll(): Flow<List<ReminderStateEntity>>

    @Query("SELECT * FROM reminder_state")
    suspend fun getAll(): List<ReminderStateEntity>

    @Query("SELECT * FROM reminder_state WHERE scope = :scope LIMIT 1")
    suspend fun getByScope(scope: CleanupScope): ReminderStateEntity?

    @Query("DELETE FROM reminder_state WHERE scope = :scope")
    suspend fun deleteByScope(scope: CleanupScope)
}
