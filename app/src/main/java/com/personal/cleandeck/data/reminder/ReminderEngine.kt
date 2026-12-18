package com.personal.cleandeck.data.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.personal.cleandeck.core.permissions.PermissionManager
import com.personal.cleandeck.data.local.CleanupScope
import com.personal.cleandeck.data.local.ReminderFrequency
import com.personal.cleandeck.data.local.ReminderStateDao
import com.personal.cleandeck.data.local.ReminderStateEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

class ReminderEngine(
    private val context: Context,
    private val reminderStateDao: ReminderStateDao
) {
    private val prefs = context.getSharedPreferences("cleandeck_reminder_cache", Context.MODE_PRIVATE)

    val dueStatusesFlow: Flow<List<DueReminderStatus>> = combine(
        reminderStateDao.observeAll()
    ) { arr ->
        val states = arr[0]
        val now = System.currentTimeMillis()
        states.filter { it.isEnabled }.map { state ->
            val pendingBytes = getCachedPendingBytes(state.scope)
            ReminderScheduleMath.evaluateCycleStatus(state, now, pendingBytes)
        }
    }

    fun observeAllConfigs(): Flow<List<ReminderStateEntity>> = reminderStateDao.observeAll()

    suspend fun ensureDefaultConfigExists() = withContext(Dispatchers.IO) {
        if (reminderStateDao.getAll().isEmpty()) {
            reminderStateDao.upsert(
                ReminderScheduleMath.defaultState(
                    scope = CleanupScope.BOTH,
                    nowMillis = System.currentTimeMillis()
                )
            )
        }
    }

    fun updateCachedPendingBytes(mediaBytes: Long? = null, whatsAppBytes: Long? = null) {
        prefs.edit().apply {
            if (mediaBytes != null) putLong(KEY_MEDIA_BYTES, mediaBytes.coerceAtLeast(0L))
            if (whatsAppBytes != null) putLong(KEY_WA_BYTES, whatsAppBytes.coerceAtLeast(0L))
            apply()
        }
    }

    fun getCachedPendingBytes(scope: CleanupScope): Long {
        val m = prefs.getLong(KEY_MEDIA_BYTES, 0L)
        val w = prefs.getLong(KEY_WA_BYTES, 0L)
        return when (scope) {
            CleanupScope.MEDIA -> m
            CleanupScope.WHATSAPP -> w
            CleanupScope.BOTH -> m + w
        }
    }

    suspend fun saveConfig(
        scope: CleanupScope,
        isEnabled: Boolean,
        frequency: ReminderFrequency,
        intervalDays: Int,
        anchorDay: Int,
        hour: Int,
        minute: Int,
        minThresholdBytes: Long
    ) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val existing = reminderStateDao.getByScope(scope)
        val nextDue = ReminderScheduleMath.computeNextDueAt(
            fromMillis = now,
            frequency = frequency,
            intervalDays = intervalDays,
            anchorDay = anchorDay,
            hour = hour,
            minute = minute,
            allowToday = true
        )
        val updated = ReminderStateEntity(
            scope = scope,
            isEnabled = isEnabled,
            frequency = frequency,
            intervalDays = intervalDays.coerceAtLeast(1),
            anchorDay = anchorDay,
            hour = hour.coerceIn(0, 23),
            minute = minute.coerceIn(0, 59),
            minThresholdBytes = minThresholdBytes.coerceAtLeast(0L),
            lastCleanedAt = existing?.lastCleanedAt,
            nextDueAt = nextDue,
            snoozedUntil = null
        )
        reminderStateDao.upsert(updated)
        if (isEnabled) {
            scheduleAlarmAt(scope, nextDue)
            ensurePeriodicWatchdog()
        } else {
            cancelAlarm(scope)
            ReminderNotifier.cancelReminder(context, scope)
        }
        evaluateAndNotify(silent = true)
    }

    suspend fun markCleaned(scope: CleanupScope) = withContext(Dispatchers.IO) {
        val state = reminderStateDao.getByScope(scope) ?: return@withContext
        val now = System.currentTimeMillis()
        val nextDue = ReminderScheduleMath.computeNextDueAt(
            fromMillis = now,
            frequency = state.frequency,
            intervalDays = state.intervalDays,
            anchorDay = state.anchorDay,
            hour = state.hour,
            minute = state.minute,
            allowToday = false
        )
        val updated = state.copy(
            lastCleanedAt = now,
            nextDueAt = nextDue,
            snoozedUntil = null
        )
        reminderStateDao.upsert(updated)
        ReminderNotifier.cancelReminder(context, scope)
        if (updated.isEnabled) {
            scheduleAlarmAt(scope, nextDue)
        }
    }

    suspend fun onRealCleanupCompleted(cleanedScope: CleanupScope) = withContext(Dispatchers.IO) {
        val states = reminderStateDao.getAll().filter { it.isEnabled }
        for (state in states) {
            val matches = when (cleanedScope) {
                CleanupScope.BOTH -> true
                CleanupScope.MEDIA -> state.scope == CleanupScope.MEDIA || state.scope == CleanupScope.BOTH
                CleanupScope.WHATSAPP -> state.scope == CleanupScope.WHATSAPP || state.scope == CleanupScope.BOTH
            }
            if (matches) {
                markCleaned(state.scope)
            }
        }
    }

    suspend fun snoozeOneDay(scope: CleanupScope) = withContext(Dispatchers.IO) {
        val state = reminderStateDao.getByScope(scope) ?: return@withContext
        val now = System.currentTimeMillis()
        val snoozeUntil = ReminderScheduleMath.computeSnoozeUntil(now, state.hour, state.minute)
        val updated = state.copy(snoozedUntil = snoozeUntil)
        reminderStateDao.upsert(updated)
        ReminderNotifier.cancelReminder(context, scope)
        if (updated.isEnabled) {
            scheduleAlarmAt(scope, snoozeUntil)
        }
    }

    suspend fun handleSwipeGuard(scope: CleanupScope) = withContext(Dispatchers.IO) {
        val state = reminderStateDao.getByScope(scope) ?: return@withContext
        val now = System.currentTimeMillis()
        val status = ReminderScheduleMath.evaluateCycleStatus(
            state = state,
            nowMillis = now,
            pendingBytes = getCachedPendingBytes(scope)
        )
        if (status.isDue) {
            // Schedule quiet repost with 45s cooldown so Android does not throttle rapid reposts
            val triggerAt = now + 45_000L
            scheduleAlarmAt(scope, triggerAt, requestCodeOffset = 500, isRepost = true)
        }
    }

    suspend fun evaluateAndNotify(silent: Boolean = false) = withContext(Dispatchers.IO) {
        val states = reminderStateDao.getAll()
        val now = System.currentTimeMillis()
        for (state in states) {
            val status = ReminderScheduleMath.evaluateCycleStatus(
                state = state,
                nowMillis = now,
                pendingBytes = getCachedPendingBytes(state.scope)
            )
            if (status.isDue) {
                ReminderNotifier.postReminder(context, status, silent = silent)
            } else {
                ReminderNotifier.cancelReminder(context, state.scope)
            }
        }
    }

    suspend fun restoreAlarmsAndEvaluate() = withContext(Dispatchers.IO) {
        val states = reminderStateDao.getAll().filter { it.isEnabled }
        val now = System.currentTimeMillis()
        for (state in states) {
            val nextWake = maxOf(state.nextDueAt, state.snoozedUntil ?: 0L)
            if (nextWake > now) {
                scheduleAlarmAt(state.scope, nextWake)
            }
        }
        if (states.isNotEmpty()) {
            ensurePeriodicWatchdog()
        }
        evaluateAndNotify(silent = true)
    }

    fun ensurePeriodicWatchdog() {
        val request = PeriodicWorkRequestBuilder<ReminderWatchdogWorker>(3, TimeUnit.HOURS)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WATCHDOG_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun triggerImmediateWatchdog() {
        val req = OneTimeWorkRequestBuilder<ReminderWatchdogWorker>().build()
        WorkManager.getInstance(context).enqueue(req)
    }

    private fun scheduleAlarmAt(
        scope: CleanupScope,
        triggerAtMillis: Long,
        requestCodeOffset: Int = 0,
        isRepost: Boolean = false
    ) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            putExtra(ReminderNotifier.EXTRA_SCOPE, scope.name)
            putExtra(EXTRA_IS_REPOST, isRepost)
        }
        val requestCode = ReminderNotifier.notificationIdFor(scope) + requestCodeOffset
        val pending = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val canExact = PermissionManager.canScheduleExactAlarms(context)
        if (canExact && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
            }.onFailure {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
            }
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
        }
    }

    private fun cancelAlarm(scope: CleanupScope) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(context, ReminderAlarmReceiver::class.java)
        val pending = PendingIntent.getBroadcast(
            context,
            ReminderNotifier.notificationIdFor(scope),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        alarmManager.cancel(pending)
    }

    companion object {
        private const val KEY_MEDIA_BYTES = "pending_media_bytes"
        private const val KEY_WA_BYTES = "pending_wa_bytes"
        private const val WATCHDOG_WORK_NAME = "cleandeck_reminder_watchdog"
        const val EXTRA_IS_REPOST = "extra_is_repost"
    }
}
