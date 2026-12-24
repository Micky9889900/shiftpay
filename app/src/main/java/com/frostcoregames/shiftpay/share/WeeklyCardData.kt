package com.frostcoregames.shiftpay.share

import com.frostcoregames.shiftpay.domain.AppStateData
import com.frostcoregames.shiftpay.trucker.DriveStatus
import com.frostcoregames.shiftpay.trucker.DrivingHoursCalculator
import com.frostcoregames.shiftpay.trucker.TruckerPayCalculator
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Locale

/** Numbers shown on the weekly share card. Pure Kotlin apart from java.time. */
data class WeeklyCardData(
    val weekKey: String,
    val weekStart: LocalDate,
    val weekEnd: LocalDate,
    val distanceKm: Double,
    val grossCents: Long,
    val drivingMinutes: Int,
    val tripCount: Int,
    val earningsPerKm: Double,
    val streakDays: Int
) {
    val hasActivity: Boolean get() = tripCount > 0 || drivingMinutes > 0 || distanceKm > 0.0
}

object WeeklyCardStats {

    fun weekKey(monday: LocalDate): String {
        val wf = WeekFields.ISO
        return String.format(Locale.US, "%d-W%02d", monday.get(wf.weekBasedYear()), monday.get(wf.weekOfWeekBasedYear()))
    }

    fun mondayOf(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    private fun day(ms: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

    /** Consecutive days with a trip or driving, ending today or yesterday. */
    fun streakDays(state: AppStateData, today: LocalDate, zone: ZoneId): Int {
        val t = state.trucker
        val days = HashSet<LocalDate>()
        t.trips.forEach { days.add(day(it.startEpochMillis, zone)) }
        t.driveSegments.filter { it.status == DriveStatus.DRIVING }.forEach { days.add(day(it.startEpochMillis, zone)) }
        t.activeDrive?.takeIf { it.status == DriveStatus.DRIVING }?.let { days.add(day(it.sinceEpochMillis, zone)) }
        state.shifts.forEach { days.add(day(it.startEpochMillis, zone)) }
        var cursor = if (today in days) today else today.minusDays(1)
        var streak = 0
        while (cursor in days) {
            streak++
            cursor = cursor.minusDays(1)
        }
        return streak
    }

    /** Stats for the ISO week starting on [monday]. */
    fun forWeek(state: AppStateData, monday: LocalDate, nowMs: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): WeeklyCardData {
        val t = state.trucker
        val startMs = monday.atStartOfDay(zone).toInstant().toEpochMilli()
        val endMs = monday.plusWeeks(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
        val summary = TruckerPayCalculator.summarizePeriod(t.trips, t.expenses, t.driveSegments, t.settings, startMs, endMs, nowMs)
        val driving = DrivingHoursCalculator.drivingMinutesBetween(t.driveSegments, startMs, minOf(endMs, nowMs), nowMs, t.activeDrive)
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val streakRef = if (today.isAfter(monday.plusDays(6))) monday.plusDays(6) else today
        return WeeklyCardData(
            weekKey = weekKey(monday),
            weekStart = monday,
            weekEnd = monday.plusDays(6),
            distanceKm = summary.distanceKm,
            grossCents = summary.grossCents,
            drivingMinutes = driving,
            tripCount = summary.tripCount,
            earningsPerKm = summary.earningsPerKm(t.settings.distanceUnit),
            streakDays = streakDays(state, streakRef, zone)
        )
    }

    fun formatRange(start: LocalDate, end: LocalDate, locale: Locale): String {
        val f = DateTimeFormatter.ofPattern("d MMM", locale)
        return start.format(f) + " – " + end.format(f) + " " + end.year
    }
}
