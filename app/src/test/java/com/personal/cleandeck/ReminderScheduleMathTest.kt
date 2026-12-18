package com.personal.cleandeck

import com.personal.cleandeck.data.local.CleanupScope
import com.personal.cleandeck.data.local.ReminderFrequency
import com.personal.cleandeck.data.local.ReminderStateEntity
import com.personal.cleandeck.data.reminder.ReminderScheduleMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

class ReminderScheduleMathTest {

    private val zone = ZoneId.of("UTC")

    @Test
    fun monthlyAnchorDayClampsSafelyForShorterMonths() {
        assertEquals(LocalDate.of(2026, 2, 28), ReminderScheduleMath.clampDayOfMonth(YearMonth.of(2026, 2), 31))
        assertEquals(LocalDate.of(2028, 2, 29), ReminderScheduleMath.clampDayOfMonth(YearMonth.of(2028, 2), 31))
        assertEquals(LocalDate.of(2026, 4, 30), ReminderScheduleMath.clampDayOfMonth(YearMonth.of(2026, 4), 31))
    }

    @Test
    fun overdueDaysRollOverAcrossMidnightAndRespectSnoozeAndThreshold() {
        val dueTime = LocalDateTime.of(2026, 12, 16, 9, 0).atZone(zone).toInstant().toEpochMilli()
        val nowTwoDaysLater = LocalDateTime.of(2026, 12, 18, 11, 0).atZone(zone).toInstant().toEpochMilli()

        val state = ReminderStateEntity(
            scope = CleanupScope.BOTH,
            isEnabled = true,
            frequency = ReminderFrequency.WEEKLY,
            intervalDays = 7,
            anchorDay = 3,
            hour = 9,
            minute = 0,
            minThresholdBytes = 500L * 1024L * 1024L,
            lastCleanedAt = null,
            nextDueAt = dueTime,
            snoozedUntil = null
        )

        // Below threshold -> suppressed
        val belowThreshold = ReminderScheduleMath.evaluateCycleStatus(
            state = state,
            nowMillis = nowTwoDaysLater,
            pendingBytes = 100L * 1024L * 1024L,
            zoneId = zone
        )
        assertFalse(belowThreshold.isDue)
        assertEquals(2, belowThreshold.overdueDays)

        // Above threshold -> due with 2 overdue days
        val dueStatus = ReminderScheduleMath.evaluateCycleStatus(
            state = state,
            nowMillis = nowTwoDaysLater,
            pendingBytes = 800L * 1024L * 1024L,
            zoneId = zone
        )
        assertTrue(dueStatus.isDue)
        assertEquals(2, dueStatus.overdueDays)
        assertTrue(dueStatus.headlineText.contains("2 days"))

        // Snoozed until tomorrow -> suppressed today without losing overdue count
        val snoozeUntil = ReminderScheduleMath.computeSnoozeUntil(nowTwoDaysLater, 9, 0, zone)
        val snoozedStatus = ReminderScheduleMath.evaluateCycleStatus(
            state = state.copy(snoozedUntil = snoozeUntil),
            nowMillis = nowTwoDaysLater,
            pendingBytes = 800L * 1024L * 1024L,
            zoneId = zone
        )
        assertFalse(snoozedStatus.isDue)
        assertTrue(snoozedStatus.isSnoozed)
        assertEquals(2, snoozedStatus.overdueDays)
    }
}
