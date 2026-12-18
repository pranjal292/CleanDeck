package com.personal.cleandeck.data.reminder

import com.personal.cleandeck.data.local.CleanupScope
import com.personal.cleandeck.data.local.ReminderFrequency
import com.personal.cleandeck.data.local.ReminderStateEntity
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit

data class DueReminderStatus(
    val state: ReminderStateEntity,
    val isDue: Boolean,
    val isSnoozed: Boolean,
    val overdueDays: Int,
    val pendingBytes: Long,
    val headlineText: String
)

object ReminderScheduleMath {

    fun defaultState(
        scope: CleanupScope,
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ReminderStateEntity {
        val anchorDay = LocalDate.ofInstant(Instant.ofEpochMilli(nowMillis), zoneId).dayOfWeek.value
        val nextDue = computeNextDueAt(
            fromMillis = nowMillis,
            frequency = ReminderFrequency.WEEKLY,
            intervalDays = 7,
            anchorDay = anchorDay,
            hour = 9,
            minute = 0,
            zoneId = zoneId
        )
        return ReminderStateEntity(
            scope = scope,
            isEnabled = false,
            frequency = ReminderFrequency.WEEKLY,
            intervalDays = 7,
            anchorDay = anchorDay,
            hour = 9,
            minute = 0,
            minThresholdBytes = 0L,
            lastCleanedAt = null,
            nextDueAt = nextDue,
            snoozedUntil = null
        )
    }

    /**
     * Computes the next due epoch millis strictly after `fromMillis` (or today's anchor if still ahead
     * when configuring fresh, if `allowToday = true`).
     */
    fun computeNextDueAt(
        fromMillis: Long,
        frequency: ReminderFrequency,
        intervalDays: Int,
        anchorDay: Int,
        hour: Int,
        minute: Int,
        allowToday: Boolean = false,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val nowZdt = Instant.ofEpochMilli(fromMillis).atZone(zoneId)
        val today = nowZdt.toLocalDate()
        val time = LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59))

        val targetDate: LocalDate = when (frequency) {
            ReminderFrequency.DAILY -> {
                val todayAnchor = LocalDateTime.of(today, time).atZone(zoneId).toInstant().toEpochMilli()
                if (allowToday && todayAnchor > fromMillis) today else today.plusDays(1)
            }
            ReminderFrequency.CUSTOM -> {
                val step = intervalDays.coerceAtLeast(1).toLong()
                val todayAnchor = LocalDateTime.of(today, time).atZone(zoneId).toInstant().toEpochMilli()
                if (allowToday && todayAnchor > fromMillis) today else today.plusDays(step)
            }
            ReminderFrequency.WEEKLY, ReminderFrequency.BIWEEKLY -> {
                val targetDow = DayOfWeek.of(anchorDay.coerceIn(1, 7))
                val daysUntil = (targetDow.value - today.dayOfWeek.value + 7) % 7
                var candidate = today.plusDays(daysUntil.toLong())
                val candidateMillis = LocalDateTime.of(candidate, time).atZone(zoneId).toInstant().toEpochMilli()
                if (candidateMillis <= fromMillis || (!allowToday && candidate == today)) {
                    val weeks = if (frequency == ReminderFrequency.BIWEEKLY) 2L else 1L
                    candidate = candidate.plusWeeks(weeks)
                }
                candidate
            }
            ReminderFrequency.MONTHLY -> {
                val clampedToday = clampDayOfMonth(YearMonth.from(today), anchorDay)
                val thisMonthAnchor = LocalDateTime.of(clampedToday, time).atZone(zoneId).toInstant().toEpochMilli()
                if (thisMonthAnchor > fromMillis && (allowToday || clampedToday != today)) {
                    clampedToday
                } else {
                    val nextMonth = YearMonth.from(today).plusMonths(1)
                    clampDayOfMonth(nextMonth, anchorDay)
                }
            }
        }

        return LocalDateTime.of(targetDate, time).atZone(zoneId).toInstant().toEpochMilli()
    }

    fun clampDayOfMonth(yearMonth: YearMonth, desiredDay: Int): LocalDate {
        val clamped = desiredDay.coerceIn(1, yearMonth.lengthOfMonth())
        return yearMonth.atDay(clamped)
    }

    fun computeSnoozeUntil(
        nowMillis: Long,
        hour: Int,
        minute: Int,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val tomorrow = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate().plusDays(1)
        val time = LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59))
        return LocalDateTime.of(tomorrow, time).atZone(zoneId).toInstant().toEpochMilli()
    }

    fun calculateOverdueDays(
        nextDueAt: Long,
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Int {
        if (nowMillis < nextDueAt) return 0
        val dueDate = Instant.ofEpochMilli(nextDueAt).atZone(zoneId).toLocalDate()
        val nowDate = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        return ChronoUnit.DAYS.between(dueDate, nowDate).toInt().coerceAtLeast(0)
    }

    fun evaluateCycleStatus(
        state: ReminderStateEntity,
        nowMillis: Long,
        pendingBytes: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DueReminderStatus {
        if (!state.isEnabled) {
            return DueReminderStatus(
                state = state,
                isDue = false,
                isSnoozed = false,
                overdueDays = 0,
                pendingBytes = pendingBytes,
                headlineText = ""
            )
        }

        val isSnoozed = (state.snoozedUntil ?: 0L) > nowMillis
        val timeReached = nowMillis >= state.nextDueAt
        val thresholdMet = state.minThresholdBytes <= 0L || pendingBytes >= state.minThresholdBytes
        val isDue = timeReached && !isSnoozed && thresholdMet
        val overdueDays = if (timeReached) calculateOverdueDays(state.nextDueAt, nowMillis, zoneId) else 0

        val freqLabel = when (state.frequency) {
            ReminderFrequency.DAILY -> "Daily"
            ReminderFrequency.WEEKLY -> "Weekly"
            ReminderFrequency.BIWEEKLY -> "Bi-weekly"
            ReminderFrequency.MONTHLY -> "Monthly"
            ReminderFrequency.CUSTOM -> "${state.intervalDays}-day"
        }
        val scopeLabel = when (state.scope) {
            CleanupScope.MEDIA -> "Media"
            CleanupScope.WHATSAPP -> "WhatsApp"
            CleanupScope.BOTH -> "Clean"
        }
        val headline = if (overdueDays > 0) {
            "$freqLabel $scopeLabel overdue • $overdueDays ${if (overdueDays == 1) "day" else "days"}"
        } else {
            "$freqLabel $scopeLabel due today"
        }

        return DueReminderStatus(
            state = state,
            isDue = isDue,
            isSnoozed = isSnoozed,
            overdueDays = overdueDays,
            pendingBytes = pendingBytes,
            headlineText = headline
        )
    }
}
