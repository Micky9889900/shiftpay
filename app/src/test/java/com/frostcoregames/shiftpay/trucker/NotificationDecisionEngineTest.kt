package com.frostcoregames.shiftpay.trucker

import com.frostcoregames.shiftpay.domain.AppStateData
import org.junit.Assert.*
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class NotificationDecisionEngineTest {

    private val zone = ZoneId.of("UTC")

    private fun epoch(d: LocalDate, h: Int, m: Int = 0): Long =
        d.atTime(LocalTime.of(h, m)).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun dailyLogReminder_firesOnlyWhenEnabledAndNothingLoggedToday() {
        val today = LocalDate.of(2026, 12, 26)
        val now = epoch(today, 20, 0)
        val empty = AppStateData()
        assertTrue(NotificationDecisionEngine.shouldSendDailyLogReminder(empty, now, zone))

        val disabled = empty.copy(trucker = empty.trucker.copy(settings = empty.trucker.settings.copy(dailyLogReminderEnabled = false)))
        assertFalse(NotificationDecisionEngine.shouldSendDailyLogReminder(disabled, now, zone))

        val withTripToday = empty.copy(
            trucker = empty.trucker.copy(
                trips = listOf(TripEntry(startEpochMillis = epoch(today, 9, 0), endEpochMillis = epoch(today, 14, 0), distanceKm = 300.0))
            )
        )
        assertFalse(NotificationDecisionEngine.shouldSendDailyLogReminder(withTripToday, now, zone))
    }

    @Test
    fun nextDailyTriggerMs_schedulesTodayIfFutureOtherwiseTomorrow() {
        val day = LocalDate.of(2026, 12, 26)
        val before = epoch(day, 15, 0)
        val triggerSameDay = NotificationDecisionEngine.nextDailyTriggerMs(20, 0, before, zone)
        assertEquals(epoch(day, 20, 0), triggerSameDay)

        val after = epoch(day, 20, 0)
        val triggerNextDay = NotificationDecisionEngine.nextDailyTriggerMs(20, 0, after, zone)
        assertEquals(epoch(day.plusDays(1), 20, 0), triggerNextDay)
    }

    @Test
    fun streakAtRisk_firesOnlyWhenYesterdayLoggedAndTodayEmpty() {
        val today = LocalDate.of(2026, 12, 26)
        val yesterday = today.minusDays(1)
        val now = epoch(today, 20, 30)

        assertFalse(NotificationDecisionEngine.shouldSendStreakAtRisk(AppStateData(), now, zone))

        val atRisk = AppStateData(
            trucker = TruckerData(
                trips = listOf(TripEntry(startEpochMillis = epoch(yesterday, 10, 0), endEpochMillis = epoch(yesterday, 15, 0), distanceKm = 200.0))
            )
        )
        assertTrue(NotificationDecisionEngine.shouldSendStreakAtRisk(atRisk, now, zone))

        val safe = atRisk.copy(
            trucker = atRisk.trucker.copy(
                trips = atRisk.trucker.trips + TripEntry(startEpochMillis = epoch(today, 8, 0), endEpochMillis = epoch(today, 12, 0), distanceKm = 180.0)
            )
        )
        assertFalse(NotificationDecisionEngine.shouldSendStreakAtRisk(safe, now, zone))
    }

    @Test
    fun nextSundaySummaryTriggerMs_alwaysTargetsSunday1900InFuture() {
        val sat = LocalDate.of(2026, 12, 26)
        val t1 = NotificationDecisionEngine.nextSundaySummaryTriggerMs(epoch(sat, 12, 0), zone)
        val z1 = Instant.ofEpochMilli(t1).atZone(zone)
        assertEquals(DayOfWeek.SUNDAY, z1.dayOfWeek)
        assertEquals(19, z1.hour)
        assertEquals(LocalDate.of(2026, 12, 27), z1.toLocalDate())

        val sunEvening = epoch(LocalDate.of(2026, 12, 27), 19, 0)
        val t2 = NotificationDecisionEngine.nextSundaySummaryTriggerMs(sunEvening, zone)
        assertEquals(LocalDate.of(2027, 1, 3), Instant.ofEpochMilli(t2).atZone(zone).toLocalDate())
    }

    @Test
    fun weeklySummaryAndGoalReached_checkActivityAndThreshold() {
        val sun = LocalDate.of(2026, 12, 27)
        val now = epoch(sun, 19, 0)
        val empty = AppStateData(weeklyGoalCents = 100_00L)
        assertFalse(NotificationDecisionEngine.shouldSendWeeklySummary(empty, now, zone))
        assertFalse(NotificationDecisionEngine.hasReachedWeeklyGoal(empty, now, zone))

        val active = empty.copy(
            trucker = TruckerData(
                trips = listOf(
                    TripEntry(
                        startEpochMillis = epoch(sun.minusDays(2), 8, 0),
                        endEpochMillis = epoch(sun.minusDays(2), 16, 0),
                        distanceKm = 500.0,
                        payMode = TripPayMode.PER_LOAD,
                        rateValue = 150.0
                    )
                )
            )
        )
        assertTrue(NotificationDecisionEngine.shouldSendWeeklySummary(active, now, zone))
        assertTrue(NotificationDecisionEngine.hasReachedWeeklyGoal(active, now, zone))
    }

    @Test
    fun longShiftAlert_triggersAfterThresholdHours() {
        val day = LocalDate.of(2026, 12, 26)
        val start = epoch(day, 6, 0)
        val state = AppStateData(
            trucker = TruckerData(
                activeDrive = ActiveDrive(DriveStatus.DRIVING, start)
            )
        )
        val at9h = start + 9 * 3600_000L
        assertFalse(NotificationDecisionEngine.shouldSendLongShiftAlert(state, at9h))
        assertEquals(start + 10 * 3600_000L, NotificationDecisionEngine.longShiftAlertTriggerMs(state, at9h))

        val at10h = start + 10 * 3600_000L
        assertTrue(NotificationDecisionEngine.shouldSendLongShiftAlert(state, at10h))

        val offDuty = AppStateData()
        assertNull(NotificationDecisionEngine.longShiftAlertTriggerMs(offDuty, at10h))
        assertFalse(NotificationDecisionEngine.shouldSendLongShiftAlert(offDuty, at10h))
    }
}
