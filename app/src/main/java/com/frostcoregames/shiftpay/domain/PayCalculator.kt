package com.frostcoregames.shiftpay.domain

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.WeekFields
import kotlin.math.max
import kotlin.math.roundToLong

object PayCalculator {

    fun isNightHour(hour: Int, nightStartHour: Int, nightEndHour: Int): Boolean {
        if (nightStartHour == nightEndHour) return false
        return if (nightStartHour > nightEndHour) {
            // Crosses midnight, e.g. 22 -> 6
            hour >= nightStartHour || hour < nightEndHour
        } else {
            // Same day window, e.g. 0 -> 6
            hour in nightStartHour until nightEndHour
        }
    }

    fun isWeekend(dayOfWeek: DayOfWeek): Boolean =
        dayOfWeek == DayOfWeek.SATURDAY || dayOfWeek == DayOfWeek.SUNDAY

    /**
     * Computes an exact minute-by-minute breakdown for a single shift.
     * Unpaid break minutes are deducted from the middle of the shift so night/weekend splits remain fair.
     */
    fun calculateShift(
        shift: ShiftEntry,
        rule: PayRule,
        priorWeeklyWorkedMinutes: Int = 0,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ShiftPayBreakdown {
        val rawMinutes = ((shift.endEpochMillis - shift.startEpochMillis) / 60_000L).toInt()
        if (rawMinutes <= 0) {
            return ShiftPayBreakdown(0, 0, 0, 0, 0, 0, 0L, 0L, 0L, 0L)
        }

        val clampedBreak = shift.breakMinutes.coerceIn(0, rawMinutes)
        val paidMinutesTarget = rawMinutes - clampedBreak
        if (paidMinutesTarget <= 0) {
            return ShiftPayBreakdown(0, 0, 0, 0, 0, 0, 0L, 0L, 0L, 0L)
        }

        // Deduct unpaid break from the middle of the shift
        val breakStartOffset = (rawMinutes - clampedBreak) / 2
        val breakEndOffset = breakStartOffset + clampedBreak

        val dailyOtThresholdMin = if (rule.dailyOvertimeAfterHours > 0.0) {
            (rule.dailyOvertimeAfterHours * 60.0).roundToLong().toInt()
        } else Int.MAX_VALUE

        val weeklyOtThresholdMin = if (rule.weeklyOvertimeAfterHours > 0.0) {
            (rule.weeklyOvertimeAfterHours * 60.0).roundToLong().toInt()
        } else Int.MAX_VALUE

        val basePerMin = rule.baseHourlyRate / 60.0
        val otExtraFactor = max(0.0, rule.overtimeMultiplier - 1.0)
        val nightFactor = max(0.0, rule.nightPremiumPercent / 100.0)
        val weekendFactor = max(0.0, rule.weekendPremiumPercent / 100.0)
        val holidayFactor = max(0.0, rule.holidayPremiumPercent / 100.0)

        var paidCount = 0
        var regularCount = 0
        var overtimeCount = 0
        var nightCount = 0
        var weekendCount = 0
        var holidayCount = 0

        var baseTotal = 0.0
        var otPremiumTotal = 0.0
        var nightPremiumTotal = 0.0
        var weekendHolidayTotal = 0.0

        for (offsetMin in 0 until rawMinutes) {
            if (offsetMin in breakStartOffset until breakEndOffset) continue

            val minuteMillis = shift.startEpochMillis + offsetMin * 60_000L
            val zdt = Instant.ofEpochMilli(minuteMillis).atZone(zoneId)

            baseTotal += basePerMin

            val isDailyOt = paidCount >= dailyOtThresholdMin
            val isWeeklyOt = (priorWeeklyWorkedMinutes + paidCount) >= weeklyOtThresholdMin
            if (isDailyOt || isWeeklyOt) {
                overtimeCount++
                otPremiumTotal += basePerMin * otExtraFactor
            } else {
                regularCount++
            }

            if (isNightHour(zdt.hour, rule.nightStartHour, rule.nightEndHour)) {
                nightCount++
                nightPremiumTotal += basePerMin * nightFactor
            }

            if (shift.isHoliday) {
                holidayCount++
                weekendHolidayTotal += basePerMin * holidayFactor
            } else if (isWeekend(zdt.dayOfWeek)) {
                weekendCount++
                weekendHolidayTotal += basePerMin * weekendFactor
            }

            paidCount++
        }

        return ShiftPayBreakdown(
            totalWorkedMinutes = paidCount,
            regularMinutes = regularCount,
            overtimeMinutes = overtimeCount,
            nightMinutes = nightCount,
            weekendMinutes = weekendCount,
            holidayMinutes = holidayCount,
            basePayCents = (baseTotal * 100.0).roundToLong(),
            overtimePremiumCents = (otPremiumTotal * 100.0).roundToLong(),
            nightPremiumCents = (nightPremiumTotal * 100.0).roundToLong(),
            weekendHolidayPremiumCents = (weekendHolidayTotal * 100.0).roundToLong()
        )
    }

    /**
     * Calculates breakdowns for a full list of shifts, accurately tracking weekly cumulative minutes
     * per ISO week per job so weekly overtime triggers on the exact minute it crosses the threshold.
     */
    fun calculateAllShifts(
        shifts: List<ShiftEntry>,
        ruleLookup: (String) -> PayRule,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Map<String, ShiftPayBreakdown> {
        val sorted = shifts.sortedBy { it.startEpochMillis }
        val weeklyWorkedByKey = mutableMapOf<String, Int>()
        val result = mutableMapOf<String, ShiftPayBreakdown>()
        val weekFields = WeekFields.ISO

        for (shift in sorted) {
            val zdt = Instant.ofEpochMilli(shift.startEpochMillis).atZone(zoneId)
            val weekKey = "${shift.jobId}-${zdt.get(weekFields.weekBasedYear())}-${zdt.get(weekFields.weekOfWeekBasedYear())}"
            val priorMinutes = weeklyWorkedByKey[weekKey] ?: 0
            val breakdown = calculateShift(shift, ruleLookup(shift.jobId), priorMinutes, zoneId)
            result[shift.id] = breakdown
            weeklyWorkedByKey[weekKey] = priorMinutes + breakdown.totalWorkedMinutes
        }
        return result
    }

    /**
     * Smooth real-time earnings (in cents, fractional Double for fluid counter) for an active shift.
     */
    fun calculateLiveEarningsCents(
        activeShift: ActiveShift,
        rule: PayRule,
        nowEpochMillis: Long,
        priorWeeklyWorkedMinutes: Int = 0,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Double {
        val currentBreakMillis = activeShift.accumulatedBreakMillis +
            if (activeShift.isOnBreak && activeShift.breakStartEpochMillis != null) {
                max(0L, nowEpochMillis - activeShift.breakStartEpochMillis)
            } else 0L

        val elapsedMillis = max(0L, nowEpochMillis - activeShift.startEpochMillis)
        val paidMillis = max(0L, elapsedMillis - currentBreakMillis)
        if (paidMillis == 0L) return 0.0

        val fullBreakMinutes = (currentBreakMillis / 60_000L).toInt()
        val fullElapsedMinutes = (elapsedMillis / 60_000L).toInt()
        val remainderMillis = paidMillis % 60_000L

        val completedEndMillis = activeShift.startEpochMillis + fullElapsedMinutes * 60_000L
        val tempShift = ShiftEntry(
            id = "live",
            jobId = activeShift.jobId,
            startEpochMillis = activeShift.startEpochMillis,
            endEpochMillis = completedEndMillis,
            breakMinutes = fullBreakMinutes,
            isHoliday = activeShift.isHoliday
        )
        val baseBreakdown = calculateShift(tempShift, rule, priorWeeklyWorkedMinutes, zoneId)

        // Add fractional current minute so the ticker smoothly ticks up every second
        val fractionalCents = if (!activeShift.isOnBreak && remainderMillis > 0L) {
            val zdt = Instant.ofEpochMilli(nowEpochMillis).atZone(zoneId)
            val paidMinutesSoFar = (paidMillis / 60_000L).toInt()
            val dailyOt = rule.dailyOvertimeAfterHours > 0.0 &&
                paidMinutesSoFar >= (rule.dailyOvertimeAfterHours * 60.0).roundToLong().toInt()
            val weeklyOt = rule.weeklyOvertimeAfterHours > 0.0 &&
                (priorWeeklyWorkedMinutes + paidMinutesSoFar) >= (rule.weeklyOvertimeAfterHours * 60.0).roundToLong().toInt()

            var multiplier = 1.0
            if (dailyOt || weeklyOt) multiplier += max(0.0, rule.overtimeMultiplier - 1.0)
            if (isNightHour(zdt.hour, rule.nightStartHour, rule.nightEndHour)) {
                multiplier += max(0.0, rule.nightPremiumPercent / 100.0)
            }
            if (activeShift.isHoliday) {
                multiplier += max(0.0, rule.holidayPremiumPercent / 100.0)
            } else if (isWeekend(zdt.dayOfWeek)) {
                multiplier += max(0.0, rule.weekendPremiumPercent / 100.0)
            }
            val ratePerMsCents = (rule.baseHourlyRate * 100.0 * multiplier) / 3_600_000.0
            ratePerMsCents * remainderMillis
        } else 0.0

        return baseBreakdown.totalPayCents + fractionalCents
    }

    fun summarize(breakdowns: Collection<ShiftPayBreakdown>): PeriodSummary {
        var worked = 0
        var ot = 0
        var night = 0
        var base = 0L
        var otPay = 0L
        var nightPay = 0L
        var wkndPay = 0L
        for (b in breakdowns) {
            worked += b.totalWorkedMinutes
            ot += b.overtimeMinutes
            night += b.nightMinutes
            base += b.basePayCents
            otPay += b.overtimePremiumCents
            nightPay += b.nightPremiumCents
            wkndPay += b.weekendHolidayPremiumCents
        }
        return PeriodSummary(
            shiftCount = breakdowns.size,
            totalWorkedMinutes = worked,
            overtimeMinutes = ot,
            nightMinutes = night,
            basePayCents = base,
            overtimePremiumCents = otPay,
            nightPremiumCents = nightPay,
            weekendHolidayPremiumCents = wkndPay,
            totalPayCents = base + otPay + nightPay + wkndPay
        )
    }

    /**
     * Counts consecutive days with at least one logged shift, ending today or yesterday.
     */
    fun calculateStreakDays(
        shifts: List<ShiftEntry>,
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Int {
        if (shifts.isEmpty()) return 0
        val dates = shifts.map {
            Instant.ofEpochMilli(it.startEpochMillis).atZone(zoneId).toLocalDate()
        }.toSet()

        var cursor = if (dates.contains(today)) today else today.minusDays(1)
        if (!dates.contains(cursor)) return 0

        var streak = 0
        while (dates.contains(cursor)) {
            streak++
            cursor = cursor.minusDays(1)
        }
        return streak
    }

    fun formatMoney(cents: Long, currencySymbol: String): String {
        val negative = cents < 0
        val absCents = kotlin.math.abs(cents)
        val whole = absCents / 100
        val frac = absCents % 100
        val sign = if (negative) "-" else ""
        return String.format("%s%s%,d.%02d", sign, currencySymbol, whole, frac)
    }

    fun formatHours(minutes: Int): String {
        val h = minutes / 60
        val m = minutes % 60
        return if (m == 0) "${h}h" else "${h}h ${m}m"
    }
}
