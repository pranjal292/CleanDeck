package com.personal.cleandeck.data.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.personal.cleandeck.CleanDeckApp
import com.personal.cleandeck.data.local.CleanupScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ReminderAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? CleanDeckApp ?: return
        val isRepost = intent.getBooleanExtra(ReminderEngine.EXTRA_IS_REPOST, false)
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                app.container.reminderEngine.evaluateAndNotify(silent = isRepost)
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class ReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? CleanDeckApp ?: return
        val scopeName = intent.getStringExtra(ReminderNotifier.EXTRA_SCOPE) ?: return
        val scope = runCatching { CleanupScope.valueOf(scopeName) }.getOrNull() ?: return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val engine = app.container.reminderEngine
                when (intent.action) {
                    ACTION_MARK_CLEANED -> engine.markCleaned(scope)
                    ACTION_SNOOZE_ONE_DAY -> engine.snoozeOneDay(scope)
                    ACTION_SWIPE_GUARD -> engine.handleSwipeGuard(scope)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_MARK_CLEANED = "com.personal.cleandeck.action.MARK_CLEANED"
        const val ACTION_SNOOZE_ONE_DAY = "com.personal.cleandeck.action.SNOOZE_ONE_DAY"
        const val ACTION_SWIPE_GUARD = "com.personal.cleandeck.action.SWIPE_GUARD"
    }
}

class BootAndTimeChangeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val validActions = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED
        )
        if (intent.action !in validActions) return

        val app = context.applicationContext as? CleanDeckApp ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                app.container.reminderEngine.restoreAlarmsAndEvaluate()
            } finally {
                pendingResult.finish()
            }
        }
    }
}
