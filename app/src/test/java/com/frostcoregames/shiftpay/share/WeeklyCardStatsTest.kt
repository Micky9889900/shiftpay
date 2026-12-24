package com.frostcoregames.shiftpay.share

import com.frostcoregames.shiftpay.data.ShiftRepository
import com.frostcoregames.shiftpay.domain.AppStateData
import com.frostcoregames.shiftpay.trucker.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

class WeeklyCardStatsTest {
    private val utc = ZoneOffset.UTC
    private fun t(day: Int, h: Int) = LocalDateTime.of(2026, 12, day, h, 0).toInstant(utc).toEpochMilli()

    private fun state(): AppStateData {
        val trips = listOf(
            TripEntry(startEpochMillis = t(21, 6), endEpochMillis = t(21, 16), distanceKm = 600.0, payMode = TripPayMode.PER_DISTANCE, rateValue = 0.5),
            TripEntry(startEpochMillis = t(22, 6), endEpochMillis = t(22, 16), distanceKm = 500.0, payMode = TripPayMode.PER_DISTANCE, rateValue = 0.5),
            TripEntry(startEpochMillis = t(23, 6), endEpochMillis = t(23, 12), distanceKm = 300.0, payMode = TripPayMode.PER_LOAD, rateValue = 200.0),
            // previous week trip must not count
            TripEntry(startEpochMillis = t(17, 6), endEpochMillis = t(17, 12), distanceKm = 900.0, payMode = TripPayMode.PER_LOAD, rateValue = 999.0)
        )
        val drives = listOf(
            DriveSegment(status = DriveStatus.DRIVING, startEpochMillis = t(21, 6), endEpochMillis = t(21, 10)),
            DriveSegment(status = DriveStatus.BREAK, startEpochMillis = t(21, 10), endEpochMillis = t(21, 11)),
            DriveSegment(status = DriveStatus.DRIVING, startEpochMillis = t(22, 6), endEpochMillis = t(22, 9))
        )
        return AppStateData(onboardingCompleted = true, trucker = TruckerData(trips = trips, driveSegments = drives))
    }

    @Test fun weekTotalsAndStreak() {
        val now = t(24, 12)
        val d = WeeklyCardStats.forWeek(state(), LocalDate.of(2026, 12, 21), now, utc)
        assertEquals("2026-W52", d.weekKey)
        assertEquals(1400.0, d.distanceKm, 0.001)
        assertEquals(30000L + 25000L + 20000L, d.grossCents)
        assertEquals(3, d.tripCount)
        assertEquals(7 * 60, d.drivingMinutes)
        assertEquals(750.0 / 1400.0, d.earningsPerKm, 0.001)
        // trips on 21, 22, 23 -> streak ending yesterday (23rd) = 3
        assertEquals(3, d.streakDays)
        assertTrue(d.hasActivity)
    }

    @Test fun emptyWeekHasNoActivity() {
        val d = WeeklyCardStats.forWeek(AppStateData(), LocalDate.of(2026, 12, 14), t(24, 12), utc)
        assertFalse(d.hasActivity)
        assertEquals(0, d.streakDays)
    }

    @Test fun v11SaveWithoutPromptFieldLoads() {
        val s = ShiftRepository.parseStateJson("""{"onboardingCompleted":true,"profile":{"languageTag":"pt","lastWeeklyStatsSentWeek":"2026-W51"}}""")
        assertEquals("", s.profile.lastWeeklyCardPromptWeek)
        val back = ShiftRepository.parseStateJson(ShiftRepository.serializeStateJson(s.copy(profile = s.profile.copy(lastWeeklyCardPromptWeek = "2026-W52"))))
        assertEquals("2026-W52", back.profile.lastWeeklyCardPromptWeek)
        assertEquals("pt", back.profile.languageTag)
    }
}
