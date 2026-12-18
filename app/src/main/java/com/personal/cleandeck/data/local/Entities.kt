package com.personal.cleandeck.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter

enum class ReviewStatus {
    KEPT,
    QUEUED,
    DELETED
}

enum class CleanSource {
    MEDIA,
    WHATSAPP
}

enum class DeletionMode {
    TRASH,
    PERMANENT
}

enum class CleanupScope {
    MEDIA,
    WHATSAPP,
    BOTH
}

enum class ReminderFrequency {
    DAILY,
    WEEKLY,
    BIWEEKLY,
    MONTHLY,
    CUSTOM
}

@Entity(
    tableName = "review_progress",
    indices = [
        Index(value = ["folderPath"]),
        Index(value = ["monthKey"])
    ]
)
data class ReviewProgressEntity(
    @PrimaryKey val fileKey: String,
    val folderPath: String,
    val monthKey: String,
    val status: ReviewStatus,
    val reviewedAt: Long
)

@Entity(
    tableName = "review_queue",
    indices = [
        Index(value = ["undoOrder"])
    ]
)
data class ReviewQueueEntity(
    @PrimaryKey val fileKey: String,
    val source: CleanSource,
    val sizeBytes: Long,
    val addedAt: Long,
    val undoOrder: Long
)

@Entity(
    tableName = "file_hash_cache",
    indices = [
        Index(value = ["sizeBytes"]),
        Index(value = ["md5"])
    ]
)
data class FileHashCacheEntity(
    @PrimaryKey val fileKey: String,
    val sizeBytes: Long,
    val lastModified: Long,
    val md5: String?,
    val dHash: Long?,
    val blurScore: Float?,
    val brightness: Float?
)

@Entity(tableName = "cleanup_sessions")
data class CleanupSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val scope: CleanupScope,
    val filesDeleted: Int,
    val bytesFreed: Long,
    val mode: DeletionMode,
    val timestamp: Long
)

@Entity(tableName = "reminder_state")
data class ReminderStateEntity(
    @PrimaryKey val scope: CleanupScope,
    val isEnabled: Boolean,
    val frequency: ReminderFrequency,
    val intervalDays: Int,
    val anchorDay: Int,
    val hour: Int,
    val minute: Int,
    val minThresholdBytes: Long,
    val lastCleanedAt: Long?,
    val nextDueAt: Long,
    val snoozedUntil: Long?
)

class CleanDeckConverters {
    @TypeConverter
    fun fromReviewStatus(value: ReviewStatus): String = value.name

    @TypeConverter
    fun toReviewStatus(value: String): ReviewStatus = ReviewStatus.valueOf(value)

    @TypeConverter
    fun fromCleanSource(value: CleanSource): String = value.name

    @TypeConverter
    fun toCleanSource(value: String): CleanSource = CleanSource.valueOf(value)

    @TypeConverter
    fun fromDeletionMode(value: DeletionMode): String = value.name

    @TypeConverter
    fun toDeletionMode(value: String): DeletionMode = DeletionMode.valueOf(value)

    @TypeConverter
    fun fromCleanupScope(value: CleanupScope): String = value.name

    @TypeConverter
    fun toCleanupScope(value: String): CleanupScope = CleanupScope.valueOf(value)

    @TypeConverter
    fun fromReminderFrequency(value: ReminderFrequency): String = value.name

    @TypeConverter
    fun toReminderFrequency(value: String): ReminderFrequency = ReminderFrequency.valueOf(value)
}
