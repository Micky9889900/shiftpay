package com.frostcoregames.shiftpay.trucker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class DrivingHoursCalculatorTest {
    private val utc = ZoneOffset.UTC
    // Monday 21 Dec 2026
    private fun t(day: Int, h: Int, m: Int = 0) =
        LocalDateTime.of(2026, 12, day, h, m).toInstant(utc).toEpochMilli()

    private fun seg(status: DriveStatus, d1: Int, h1: Int, m1: Int, d2: Int, h2: Int, m2: Int) =
        DriveSegment(status = status, startEpochMillis = t(d1, h1, m1), endEpochMillis = t(d2, h2, m2))

    @Test fun euContinuousDrivingNeedsBreakAfter4h30() {
        val segs = listOf(seg(DriveStatus.DRIVING, 21, 6, 0, 21, 10, 0)) // 4 h
        val active = ActiveDrive(DriveStatus.DRIVING, t(21, 10, 0))
        val st = DrivingHoursCalculator.status(segs, active, t(21, 10, 30), HoursRuleSet.EU, utc)
        assertEquals(270, st.continuousDrivingMinutes)
        assertEquals(0, st.minutesUntilBreak)
        assertTrue(st.breakDue)
    }

    @Test fun euBreakWarningIs30MinBeforeDue() {
        val active = ActiveDrive(DriveStatus.DRIVING, t(21, 6, 0))
        val st = DrivingHoursCalculator.status(emptyList(), active, t(21, 10, 5), HoursRuleSet.EU, utc) // 4h05
        assertEquals(25, st.minutesUntilBreak)
        assertTrue(st.breakNear)
    }

    @Test fun euSplitBreak15Then30Resets() {
        val segs = listOf(
            seg(DriveStatus.DRIVING, 21, 6, 0, 21, 8, 0),
            seg(DriveStatus.BREAK, 21, 8, 0, 21, 8, 15),
            seg(DriveStatus.DRIVING, 21, 8, 15, 21, 10, 15),
            seg(DriveStatus.BREAK, 21, 10, 15, 21, 10, 45),
            seg(DriveStatus.DRIVING, 21, 10, 45, 21, 11, 45)
        )
        val st = DrivingHoursCalculator.status(segs, null, t(21, 12, 0), HoursRuleSet.EU, utc)
        assertEquals(60, st.continuousDrivingMinutes)
    }

    @Test fun euSplitBreak30Then15DoesNotReset() {
        val segs = listOf(
            seg(DriveStatus.DRIVING, 21, 6, 0, 21, 8, 0),
            seg(DriveStatus.BREAK, 21, 8, 0, 21, 8, 30),
            seg(DriveStatus.DRIVING, 21, 8, 30, 21, 10, 30),
            seg(DriveStatus.BREAK, 21, 10, 30, 21, 10, 45),
            seg(DriveStatus.DRIVING, 21, 10, 45, 21, 11, 0)
        )
        val st = DrivingHoursCalculator.status(segs, null, t(21, 11, 0), HoursRuleSet.EU, utc)
        assertEquals(255, st.continuousDrivingMinutes)
    }

    @Test fun euDailyLimitNineHoursNormally() {
        val segs = listOf(
            seg(DriveStatus.REST, 20, 18, 0, 21, 6, 0),
            seg(DriveStatus.DRIVING, 21, 6, 0, 21, 12, 0) // 6 h
        )
        val st = DrivingHoursCalculator.status(segs, null, t(21, 13, 0), HoursRuleSet.EU, utc)
        assertEquals(360, st.dailyDrivingMinutes)
        // No 10 h extension used yet this week, so the limit is 10 h
        assertEquals(600, st.dailyLimitMinutes)
        assertEquals(240, st.remainingDailyMinutes)
    }

    @Test fun euTwoExtensionsThenNineHourCap() {
        val segs = listOf(
            seg(DriveStatus.REST, 20, 17, 0, 21, 5, 0),
            seg(DriveStatus.DRIVING, 21, 5, 0, 21, 14, 30), // 9.5 h -> extension 1
            seg(DriveStatus.REST, 21, 14, 30, 22, 5, 0),
            seg(DriveStatus.DRIVING, 22, 5, 0, 22, 14, 45), // 9.75 h -> extension 2
            seg(DriveStatus.REST, 22, 14, 45, 23, 5, 0),
            seg(DriveStatus.DRIVING, 23, 5, 0, 23, 11, 0)   // 6 h
        )
        val st = DrivingHoursCalculator.status(segs, null, t(23, 11, 30), HoursRuleSet.EU, utc)
        assertEquals(2, st.extensionsUsedThisWeek)
        assertEquals(540, st.dailyLimitMinutes)
        assertEquals(180, st.remainingDailyMinutes)
    }

    @Test fun euWeeklyAndFortnightLimits() {
        val segs = mutableListOf<DriveSegment>()
        // Previous week: Mon 14 - Fri 18, 9 h each = 45 h
        for (d in 14..18) {
            segs.add(seg(DriveStatus.REST, d - 1, 17, 0, d, 5, 0))
            segs.add(seg(DriveStatus.DRIVING, d, 5, 0, d, 14, 0))
        }
        // This week: Mon 21 - Thu 24, 9 h each = 36 h
        for (d in 21..24) {
            segs.add(seg(DriveStatus.REST, d - 1, 17, 0, d, 5, 0))
            segs.add(seg(DriveStatus.DRIVING, d, 5, 0, d, 14, 0))
        }
        val st = DrivingHoursCalculator.status(segs, null, t(24, 15, 0), HoursRuleSet.EU, utc)
        assertEquals(36 * 60, st.weeklyDrivingMinutes)
        assertEquals(20 * 60, st.remainingWeeklyMinutes)
        assertEquals(81 * 60, st.periodDrivingMinutes)
        assertEquals(9 * 60, st.remainingPeriodMinutes)
        // 9 h driven today, 10 h extension still available -> 1 h left, not capped by weekly/fortnight
        assertEquals(60, st.remainingDailyMinutes)
    }

    @Test fun usBreakAfterEightHoursDriving() {
        val segs = listOf(
            seg(DriveStatus.REST, 20, 18, 0, 21, 6, 0),
            seg(DriveStatus.DRIVING, 21, 6, 0, 21, 13, 30) // 7.5 h
        )
        val st = DrivingHoursCalculator.status(segs, null, t(21, 13, 30), HoursRuleSet.US, utc)
        assertEquals(30, st.minutesUntilBreak)
        assertEquals(660 - 450, st.dailyDrivingMinutes.let { 660 - it })
    }

    @Test fun usElevenHourDrivingAndFourteenHourWindow() {
        val segs = listOf(
            seg(DriveStatus.REST, 20, 18, 0, 21, 6, 0),  // 12 h off
            seg(DriveStatus.OTHER_WORK, 21, 6, 0, 21, 7, 0),
            seg(DriveStatus.DRIVING, 21, 7, 0, 21, 16, 0) // 9 h driving
        )
        val st = DrivingHoursCalculator.status(segs, null, t(21, 16, 0), HoursRuleSet.US, utc)
        assertEquals(540, st.dailyDrivingMinutes)
        // window: 06:00 -> 16:00 = 10 h elapsed, 4 h left; driving left 2 h -> min = 2 h
        assertEquals(240, st.windowRemainingMinutes)
        assertEquals(120, st.remainingDailyMinutes)
    }

    @Test fun canadaThirteenHourLimit() {
        val segs = listOf(
            seg(DriveStatus.REST, 20, 18, 0, 21, 6, 0),
            seg(DriveStatus.DRIVING, 21, 6, 0, 21, 16, 0) // 10 h
        )
        val st = DrivingHoursCalculator.status(segs, null, t(21, 16, 0), HoursRuleSet.CANADA, utc)
        assertEquals(600, st.dailyDrivingMinutes)
        assertEquals(780, st.dailyLimitMinutes)
        assertEquals(180, st.remainingDailyMinutes)
    }

    @Test fun customLimitsApply() {
        val s = TruckerSettings(ruleSet = HoursRuleSet.CUSTOM, customDailyDrivingHours = 10.0, customContinuousDrivingHours = 5.5, customBreakMinutes = 30)
        val segs = listOf(seg(DriveStatus.DRIVING, 21, 6, 0, 21, 11, 0)) // 5 h
        val st = DrivingHoursCalculator.status(segs, null, t(21, 11, 0), HoursRuleSet.CUSTOM, utc, s)
        assertEquals(30, st.minutesUntilBreak) // 5.5 h - 5 h
        assertEquals(300, st.remainingDailyMinutes)
    }

    @Test fun noneRuleSetOnlyTracks() {
        val segs = listOf(seg(DriveStatus.DRIVING, 21, 6, 0, 21, 17, 0))
        val st = DrivingHoursCalculator.status(segs, null, t(21, 17, 0), HoursRuleSet.NONE, utc)
        assertEquals(660, st.dailyDrivingMinutes)
        assertEquals(Int.MAX_VALUE, st.minutesUntilBreak)
    }
}
