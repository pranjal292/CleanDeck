package com.personal.cleandeck.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        ReviewProgressEntity::class,
        ReviewQueueEntity::class,
        FileHashCacheEntity::class,
        CleanupSessionEntity::class,
        ReminderStateEntity::class
    ],
    version = 1,
    exportSchema = true
)
@TypeConverters(CleanDeckConverters::class)
abstract class CleanDeckDatabase : RoomDatabase() {
    abstract fun reviewProgressDao(): ReviewProgressDao
    abstract fun reviewQueueDao(): ReviewQueueDao
    abstract fun fileHashCacheDao(): FileHashCacheDao
    abstract fun cleanupSessionDao(): CleanupSessionDao
    abstract fun reminderStateDao(): ReminderStateDao
}
