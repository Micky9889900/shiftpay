package com.frostcoregames.shiftpay.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

class PayCalculatorTest {

    private val utc = ZoneOffset.UTC

    private fun epoch(year: Int, month: Int, day: Int, hour: Int, min: Int = 0): Long =
        LocalDateTime.of(year, month, day, hour, min).toInstant(utc).toEpochMilli()

    private val standardRule = PayRule(
        id = "job-1",
        jobName = "Warehouse Forklift",
        baseHourlyRate = 10.0,
        dailyOvertimeAfterHours = 8.0,
        weeklyOvertimeAfterHours = 40.0,
        overtimeMultiplier = 1.5,
        nightStartHour = 22,
        nightEndHour = 6,
        nightPremiumPercent = 25.0,
        weekendPremiumPercent = 50.0,
        holidayPremiumPercent = 100.0,
        defaultBreakMinutes = 30
    )

    @Test
    fun regularDayShiftWithUnpaidBreak() {
        // Monday 08:00 -> 16:30 (8.5h raw - 30m break = 8h paid, no OT, no night, no weekend)
        val shift = ShiftEntry(
            id = "s1",
            jobId = "job-1",
            startEpochMillis = epoch(2026, 12, 21, 8, 0),
            endEpochMillis = epoch(2026, 12, 21, 16, 30),
            breakMinutes = 30
        )
        val b = PayCalculator.calculateShift(shift, standardRule, 0, utc)
        assertEquals(480, b.totalWorkedMinutes)
        assertEquals(480, b.regularMinutes)
        assertEquals(0, b.overtimeMinutes)
        assertEquals(0, b.nightMinutes)
        assertEquals(8000L, b.basePayCents)
        assertEquals(0L, b.overtimePremiumCents)
        assertEquals(8000L, b.totalPayCents)
    }

    @Test
    fun dailyOvertimeCalculation() {
        // Tuesday 08:00 -> 18:30 (10.5h raw - 30m break = 10h paid -> 8h regular + 2h OT at 1.5x)
        val shift = ShiftEntry(
            id = "s2",
            jobId = "job-1",
            startEpochMillis = epoch(2026, 12, 22, 8, 0),
            endEpochMillis = epoch(2026, 12, 22, 18, 30),
            breakMinutes = 30
        )
        val b = PayCalculator.calculateShift(shift, standardRule, 0, utc)
        assertEquals(600, b.totalWorkedMinutes)
        assertEquals(480, b.regularMinutes)
        assertEquals(120, b.overtimeMinutes)
        assertEquals(10000L, b.basePayCents)
        assertEquals(1000L, b.overtimePremiumCents) // 2h * €10 * 0.5 = €10
        assertEquals(11000L, b.totalPayCents)
    }

    @Test
    fun nightShiftCrossingMidnightIntoWeekend() {
        // Friday 2026-12-25 22:00 -> Saturday 2026-12-26 06:00 (8h, 0 break)
        // All 8h are night (+25%). 6h (00:00..06:00) are Saturday weekend (+50%).
        val shift = ShiftEntry(
            id = "s3",
            jobId = "job-1",
            startEpochMillis = epoch(2026, 12, 25, 22, 0),
            endEpochMillis = epoch(2026, 12, 26, 6, 0),
            breakMinutes = 0
        )
        val b = PayCalculator.calculateShift(shift, standardRule, 0, utc)
        assertEquals(480, b.totalWorkedMinutes)
        assertEquals(480, b.nightMinutes)
        assertEquals(360, b.weekendMinutes)
        assertEquals(8000L, b.basePayCents)         // €80
        assertEquals(2000L, b.nightPremiumCents)    // 8h * €2.50 = €20
        assertEquals(3000L, b.weekendHolidayPremiumCents) // 6h * €5.00 = €30
        assertEquals(13000L, b.totalPayCents)       // €130
    }

    @Test
    fun weeklyOvertimeAcrossMultipleShifts() {
        // 5 shifts of 8h Mon-Fri = 40h, then 6th shift of 4h on Saturday triggers weekly OT + weekend
        val shifts = (21..25).map { day ->
            ShiftEntry(
                id = "d$day",
                jobId = "job-1",
                startEpochMillis = epoch(2026, 12, day, 8, 0),
                endEpochMillis = epoch(2026, 12, day, 16, 0),
                breakMinutes = 0
            )
        } + ShiftEntry(
            id = "sat",
            jobId = "job-1",
            startEpochMillis = epoch(2026, 12, 26, 8, 0),
            endEpochMillis = epoch(2026, 12, 26, 12, 0),
            breakMinutes = 0
        )
        val breakdowns = PayCalculator.calculateAllShifts(shifts, { standardRule }, utc)
        val sat = breakdowns["sat"]!!
        assertEquals(240, sat.totalWorkedMinutes)
        assertEquals(240, sat.overtimeMinutes)
        assertEquals(240, sat.weekendMinutes)
        assertEquals(4000L, sat.basePayCents)       // €40
        assertEquals(2000L, sat.overtimePremiumCents) // +€20 (0.5x)
        assertEquals(2000L, sat.weekendHolidayPremiumCents) // +€20 (50%)
        assertEquals(8000L, sat.totalPayCents)
    }

    @Test
    fun holidayOverridesWeekendPremium() {
        // Sunday holiday shift 09:00 -> 13:00 (4h) -> +100% holiday premium, NOT stacked with weekend
        val shift = ShiftEntry(
            id = "hol",
            jobId = "job-1",
            startEpochMillis = epoch(2026, 12, 27, 9, 0),
            endEpochMillis = epoch(2026, 12, 27, 13, 0),
            breakMinutes = 0,
            isHoliday = true
        )
        val b = PayCalculator.calculateShift(shift, standardRule, 0, utc)
        assertEquals(240, b.holidayMinutes)
        assertEquals(0, b.weekendMinutes)
        assertEquals(4000L, b.basePayCents)
        assertEquals(4000L, b.weekendHolidayPremiumCents)
        assertEquals(8000L, b.totalPayCents)
    }

    @Test
    fun streakCalculation() {
        val today = LocalDate.of(2026, 12, 24)
        val shifts = listOf(22, 23, 24).map { day ->
            ShiftEntry(
                id = "st$day",
                jobId = "job-1",
                startEpochMillis = epoch(2026, 12, day, 8, 0),
                endEpochMillis = epoch(2026, 12, day, 16, 0)
            )
        }
        assertEquals(3, PayCalculator.calculateStreakDays(shifts, today, utc))
    }

    @Test
    fun liveEarningsTickSmoothly() {
        val start = epoch(2026, 12, 24, 9, 0)
        val active = ActiveShift(jobId = "job-1", startEpochMillis = start)
        // 30 minutes and 30 seconds elapsed -> 0.508333h * €10 = €5.0833 = 508.33 cents
        val now = start + (30 * 60 + 30) * 1000L
        val liveCents = PayCalculator.calculateLiveEarningsCents(active, standardRule, now, 0, utc)
        assertTrue("Expected ~508.33 cents, got $liveCents", liveCents in 508.0..509.0)
    }
}
