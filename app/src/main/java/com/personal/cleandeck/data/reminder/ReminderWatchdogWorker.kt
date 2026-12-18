package com.personal.cleandeck.data.reminder

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.personal.cleandeck.CleanDeckApp

class ReminderWatchdogWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? CleanDeckApp ?: return Result.success()
        app.container.reminderEngine.restoreAlarmsAndEvaluate()
        return Result.success()
    }
}
