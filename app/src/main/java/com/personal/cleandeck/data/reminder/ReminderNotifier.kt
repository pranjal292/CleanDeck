package com.personal.cleandeck.data.reminder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.personal.cleandeck.MainActivity
import com.personal.cleandeck.R
import com.personal.cleandeck.core.permissions.PermissionManager
import com.personal.cleandeck.core.util.FormatUtils
import com.personal.cleandeck.data.local.CleanupScope

object ReminderNotifier {

    const val CHANNEL_ID = "cleandeck_reminders"
    const val EXTRA_TARGET_TAB = "extra_target_tab"
    const val EXTRA_SCOPE = "extra_scope"

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Cleanup Reminders",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Persistent scheduled reminders for Media & WhatsApp cleanup cycles"
                setShowBadge(true)
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun notificationIdFor(scope: CleanupScope): Int = when (scope) {
        CleanupScope.MEDIA -> 4101
        CleanupScope.WHATSAPP -> 4102
        CleanupScope.BOTH -> 4103
    }

    fun postReminder(
        context: Context,
        status: DueReminderStatus,
        silent: Boolean = false
    ) {
        if (!PermissionManager.hasNotificationPermission(context)) return
        ensureChannel(context)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val scope = status.state.scope
        val notifId = notificationIdFor(scope)
        val targetTab = if (scope == CleanupScope.WHATSAPP) "whatsapp" else "media"

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_TARGET_TAB, targetTab)
        }
        val openPending = PendingIntent.getActivity(
            context,
            notifId * 10 + 1,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val markCleanedIntent = Intent(context, ReminderActionReceiver::class.java).apply {
            action = ReminderActionReceiver.ACTION_MARK_CLEANED
            putExtra(EXTRA_SCOPE, scope.name)
        }
        val markCleanedPending = PendingIntent.getBroadcast(
            context,
            notifId * 10 + 2,
            markCleanedIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = Intent(context, ReminderActionReceiver::class.java).apply {
            action = ReminderActionReceiver.ACTION_SNOOZE_ONE_DAY
            putExtra(EXTRA_SCOPE, scope.name)
        }
        val snoozePending = PendingIntent.getBroadcast(
            context,
            notifId * 10 + 3,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val deleteGuardIntent = Intent(context, ReminderActionReceiver::class.java).apply {
            action = ReminderActionReceiver.ACTION_SWIPE_GUARD
            putExtra(EXTRA_SCOPE, scope.name)
        }
        val deleteGuardPending = PendingIntent.getBroadcast(
            context,
            notifId * 10 + 4,
            deleteGuardIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val lastCleanedText = status.state.lastCleanedAt?.let {
            "Last cleaned ${FormatUtils.formatDateShort(it)}"
        } ?: "Not cleaned yet"

        val pendingSizeText = if (status.pendingBytes > 0L) {
            "${FormatUtils.formatBytes(status.pendingBytes)} awaiting review • $lastCleanedText"
        } else {
            lastCleanedText
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_cleandeck)
            .setContentTitle(status.headlineText)
            .setContentText(pendingSizeText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(pendingSizeText))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(silent)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(openPending)
            .setDeleteIntent(deleteGuardPending)
            .addAction(0, "Open Cleaner", openPending)
            .addAction(0, "Mark Cleaned", markCleanedPending)
            .addAction(0, "Snooze 1 Day", snoozePending)
            .build()

        manager.notify(notifId, notification)
    }

    fun cancelReminder(context: Context, scope: CleanupScope) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.cancel(notificationIdFor(scope))
    }
}
