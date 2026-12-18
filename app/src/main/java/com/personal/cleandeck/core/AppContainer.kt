package com.personal.cleandeck.core

import android.content.Context
import androidx.room.Room
import com.personal.cleandeck.data.local.CleanDeckDatabase
import com.personal.cleandeck.data.local.ReviewCoordinator
import com.personal.cleandeck.data.local.SettingsRepository
import com.personal.cleandeck.data.reminder.ReminderEngine
import com.personal.cleandeck.data.scanner.CrossSourceDuplicateEngine
import com.personal.cleandeck.data.scanner.DeletionEngine
import com.personal.cleandeck.data.scanner.MediaScanner
import com.personal.cleandeck.data.scanner.SmartMediaAnalyzer
import com.personal.cleandeck.data.scanner.WhatsAppScanner

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: CleanDeckDatabase = Room.databaseBuilder(
        appContext,
        CleanDeckDatabase::class.java,
        "cleandeck.db"
    ).build()

    val settingsRepository: SettingsRepository = SettingsRepository(appContext)
    val mediaScanner: MediaScanner = MediaScanner(appContext)
    val smartMediaAnalyzer: SmartMediaAnalyzer = SmartMediaAnalyzer(database.fileHashCacheDao())
    val whatsAppScanner: WhatsAppScanner = WhatsAppScanner(database.fileHashCacheDao())
    val crossSourceDuplicateEngine: CrossSourceDuplicateEngine = CrossSourceDuplicateEngine(database.fileHashCacheDao())
    val reminderEngine: ReminderEngine = ReminderEngine(appContext, database.reminderStateDao())

    val deletionEngine: DeletionEngine = DeletionEngine(
        context = appContext,
        mediaScanner = mediaScanner,
        reviewQueueDao = database.reviewQueueDao(),
        reviewProgressDao = database.reviewProgressDao(),
        fileHashCacheDao = database.fileHashCacheDao(),
        cleanupSessionDao = database.cleanupSessionDao(),
        settingsRepository = settingsRepository
    )

    val reviewCoordinator: ReviewCoordinator = ReviewCoordinator(
        context = appContext,
        reviewQueueDao = database.reviewQueueDao(),
        reviewProgressDao = database.reviewProgressDao(),
        cleanupSessionDao = database.cleanupSessionDao(),
        settingsRepository = settingsRepository,
        mediaScanner = mediaScanner,
        deletionEngine = deletionEngine
    )
}
