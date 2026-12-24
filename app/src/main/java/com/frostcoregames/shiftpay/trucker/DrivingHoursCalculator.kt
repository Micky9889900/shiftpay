package com.frostcoregames.shiftpay.trucker

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import kotlin.math.max
import kotlin.math.min

enum class RestStatus { DRIVING, ON_BREAK, RESTING, OFF_DUTY, REST_COMPLETE }

data class DrivingTimeStatus(
    val ruleSet: HoursRuleSet,
    /** Continuous driving since the last qualifying break. */
    val continuousDrivingMinutes: Int,
    /** Driving allowed before the next mandatory break is due. */
    val minutesUntilBreak: Int,
    val breakRequiredMinutes: Int,
    val dailyDrivingMinutes: Int,
    val dailyLimitMinutes: Int,
    val remainingDailyMinutes: Int,
    val weeklyDrivingMinutes: Int,
    val weeklyLimitMinutes: Int,
    val remainingWeeklyMinutes: Int,
    /** EU: driving in this + previous week vs 90 h. US: on-duty in the last 8 days vs 70 h. */
    val periodDrivingMinutes: Int,
    val periodLimitMinutes: Int,
    val remainingPeriodMinutes: Int,
    /** US 14-hour driving window remaining; null for EU. */
    val windowRemainingMinutes: Int?,
    /** EU 10-hour extensions used this week (max 2); null for US. */
    val extensionsUsedThisWeek: Int?,
    val restStatus: RestStatus,
    val currentRestMinutes: Int,
    val requiredRestMinutes: Int
) {
    val breakDue: Boolean get() = minutesUntilBreak <= 0
    val breakNear: Boolean get() = minutesUntilBreak in 1..DrivingHoursCalculator.BREAK_WARNING_MINUTES
}

/**
 * Driving-time rules. This is a planning aid, not a legal tachograph / ELD record.
 *
 * EU (Reg. 561/2006): 9 h daily driving (10 h twice a week), 56 h per week (Mon–Sun),
 * 90 h per two consecutive weeks, 45-min break after 4.5 h driving (splittable 15 + 30),
 * daily rest 11 h (reduced 9 h).
 *
 * US (FMCSA, property-carrying): 11 h driving after 10 h off, 14 h window, 30-min break
 * after 8 h cumulative driving, 70 h on duty in 8 days.
 */
object DrivingHoursCalculator {

    const val BREAK_WARNING_MINUTES = 30
    private const val MIN = 60_000L

    private const val EU_CONTINUOUS_LIMIT = 270
    private const val EU_BREAK = 45
    private const val EU_DAILY = 540
    private const val EU_DAILY_EXTENDED = 600
    private const val EU_WEEKLY = 3360
    private const val EU_FORTNIGHT = 5400
    private const val EU_DAILY_REST = 660
    private const val EU_DAILY_REST_REDUCED = 540

    private const val US_BREAK_AFTER = 480
    private const val US_BREAK = 30
    private const val US_DAILY = 660
    private const val US_WINDOW = 840
    private const val US_CYCLE = 4200
    private const val US_OFF_DUTY_RESET = 600

    data class Interval(val status: DriveStatus, val start: Long, val end: Long) {
        val minutes: Int get() = max(0L, (end - start) / MIN).toInt()
    }

    /** Closed segments plus the live activity, merged where the same status continues. */
    fun timeline(segments: List<DriveSegment>, active: ActiveDrive?, nowMs: Long): List<Interval> {
        val raw = segments
            .filter { it.endEpochMillis > it.startEpochMillis }
            .map { Interval(it.status, it.startEpochMillis, it.endEpochMillis) }
            .toMutableList()
        if (active != null && nowMs > active.sinceEpochMillis) {
            raw.add(Interval(active.status, active.sinceEpochMillis, nowMs))
        }
        val sorted = raw.sortedBy { it.start }
        val merged = mutableListOf<Interval>()
        for (iv in sorted) {
            val last = merged.lastOrNull()
            if (last != null && last.status == iv.status && iv.start - last.end <= MIN) {
                merged[merged.lastIndex] = last.copy(end = max(last.end, iv.end))
            } else if (last != null && iv.start < last.end) {
                // Overlap: trim the new interval so time is never double counted
                if (iv.end > last.end) merged.add(iv.copy(start = last.end))
            } else {
                merged.add(iv)
            }
        }
        return merged
    }

    fun drivingMinutesBetween(segments: List<DriveSegment>, startMs: Long, endMs: Long, nowMs: Long, active: ActiveDrive? = null): Int {
        var total = 0L
        for (iv in timeline(segments, active, nowMs)) {
            if (iv.status != DriveStatus.DRIVING) continue
            val s = max(iv.start, startMs)
            val e = min(iv.end, endMs)
            if (e > s) total += e - s
        }
        return (total / MIN).toInt()
    }

    private fun overlapMinutes(iv: Interval, startMs: Long, endMs: Long): Int {
        val s = max(iv.start, startMs)
        val e = min(iv.end, endMs)
        return if (e > s) ((e - s) / MIN).toInt() else 0
    }

    private fun isOffDuty(s: DriveStatus) = s == DriveStatus.BREAK || s == DriveStatus.REST

    fun status(
        segments: List<DriveSegment>,
        active: ActiveDrive?,
        nowMs: Long,
        ruleSet: HoursRuleSet,
        zone: ZoneId = ZoneId.systemDefault(),
        settings: TruckerSettings = TruckerSettings()
    ): DrivingTimeStatus = when (ruleSet) {
        HoursRuleSet.EU -> euStatus(segments, active, nowMs, zone)
        HoursRuleSet.US -> usStatus(segments, active, nowMs, zone)
        HoursRuleSet.CANADA -> canadaStatus(segments, active, nowMs, zone)
        HoursRuleSet.CUSTOM -> customStatus(segments, active, nowMs, zone, settings)
        HoursRuleSet.NONE -> noneStatus(segments, active, nowMs, zone)
    }

    // ---------------- EU ----------------

    private fun euStatus(segments: List<DriveSegment>, active: ActiveDrive?, nowMs: Long, zone: ZoneId): DrivingTimeStatus {
        val tl = timeline(segments, active, nowMs)

        // Continuous driving and split break (15 then 30)
        var continuous = 0
        var firstPartTaken = false
        for (iv in tl) {
            when (iv.status) {
                DriveStatus.DRIVING -> continuous += iv.minutes
                DriveStatus.OTHER_WORK -> { /* other work is not a break */ }
                DriveStatus.BREAK, DriveStatus.REST -> {
                    val m = iv.minutes
                    if (m >= EU_BREAK || (firstPartTaken && m >= 30) || m >= EU_DAILY_REST_REDUCED) {
                        continuous = 0
                        firstPartTaken = false
                    } else if (!firstPartTaken && m >= 15) {
                        firstPartTaken = true
                    }
                }
            }
        }

        // Daily driving periods: separated by a rest of 9 h or more
        val periods = mutableListOf<Pair<Long, Int>>() // start of period, driving minutes
        var currentStart: Long? = null
        var currentDriving = 0
        var gapOffDuty = 0
        var lastEnd: Long? = null
        for (iv in tl) {
            val gap = if (lastEnd != null) ((iv.start - lastEnd) / MIN).toInt() else 0
            val offBefore = gapOffDuty + max(0, gap)
            if (isOffDuty(iv.status) && iv.minutes + offBefore >= EU_DAILY_REST_REDUCED) {
                if (currentStart != null) periods.add(currentStart!! to currentDriving)
                currentStart = null
                currentDriving = 0
                gapOffDuty = 0
            } else if (iv.status == DriveStatus.DRIVING) {
                if (currentStart == null) currentStart = iv.start
                currentDriving += iv.minutes
                gapOffDuty = 0
            } else if (isOffDuty(iv.status)) {
                gapOffDuty = offBefore + iv.minutes
            }
            lastEnd = iv.end
        }
        if (currentStart != null) periods.add(currentStart!! to currentDriving)
        val dailyDriving = if (currentStart != null) currentDriving else 0

        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).atStartOfDay(zone).toInstant().toEpochMilli()
        val prevWeekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val nextWeekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusWeeks(1).atStartOfDay(zone).toInstant().toEpochMilli()

        var weekly = 0
        var fortnight = 0
        for (iv in tl) {
            if (iv.status != DriveStatus.DRIVING) continue
            weekly += overlapMinutes(iv, weekStart, nextWeekStart)
            fortnight += overlapMinutes(iv, prevWeekStart, nextWeekStart)
        }

        // 10-hour extensions used this week: periods starting this week with more than 9 h driving
        var extensions = 0
        for ((start, driving) in periods) {
            if (start in weekStart until nextWeekStart && driving > EU_DAILY) extensions++
        }
        val dailyLimit = if (extensions >= 2 && dailyDriving <= EU_DAILY) EU_DAILY else EU_DAILY_EXTENDED

        val remainingDaily = max(0, dailyLimit - dailyDriving)
        val remainingWeekly = max(0, EU_WEEKLY - weekly)
        val remainingFortnight = max(0, EU_FORTNIGHT - fortnight)

        val (restStatus, restMinutes) = restStatus(tl, active, nowMs)
        return DrivingTimeStatus(
            ruleSet = HoursRuleSet.EU,
            continuousDrivingMinutes = continuous,
            minutesUntilBreak = max(0, EU_CONTINUOUS_LIMIT - continuous),
            breakRequiredMinutes = EU_BREAK,
            dailyDrivingMinutes = dailyDriving,
            dailyLimitMinutes = dailyLimit,
            remainingDailyMinutes = min(remainingDaily, min(remainingWeekly, remainingFortnight)),
            weeklyDrivingMinutes = weekly,
            weeklyLimitMinutes = EU_WEEKLY,
            remainingWeeklyMinutes = remainingWeekly,
            periodDrivingMinutes = fortnight,
            periodLimitMinutes = EU_FORTNIGHT,
            remainingPeriodMinutes = remainingFortnight,
            windowRemainingMinutes = null,
            extensionsUsedThisWeek = extensions.coerceAtMost(2),
            restStatus = restStatus,
            currentRestMinutes = restMinutes,
            requiredRestMinutes = EU_DAILY_REST
        )
    }

    // ---------------- US ----------------

    private fun usStatus(segments: List<DriveSegment>, active: ActiveDrive?, nowMs: Long, zone: ZoneId): DrivingTimeStatus {
        val tl = timeline(segments, active, nowMs)

        // Cumulative driving since last 30-min non-driving interruption
        var sinceBreak = 0
        for (iv in tl) {
            if (iv.status == DriveStatus.DRIVING) sinceBreak += iv.minutes
            else if (iv.minutes >= US_BREAK) sinceBreak = 0
        }

        // Find last 10-hour off-duty period (break or rest >= 10 h, or unlogged gap >= 10 h)
        var dutyStartIdx = 0
        var lastEnd: Long? = null
        for ((idx, iv) in tl.withIndex()) {
            val gap = if (lastEnd != null) ((iv.start - lastEnd) / MIN).toInt() else 0
            if (gap >= US_OFF_DUTY_RESET) dutyStartIdx = idx
            if (isOffDuty(iv.status) && iv.minutes >= US_OFF_DUTY_RESET) dutyStartIdx = idx + 1
            lastEnd = iv.end
        }
        val duty = tl.drop(dutyStartIdx)
        val dutyStart = duty.firstOrNull { !isOffDuty(it.status) }?.start
        val drivingSinceRest = duty.filter { it.status == DriveStatus.DRIVING }.sumOf { it.minutes }
        val windowElapsed = if (dutyStart != null) ((nowMs - dutyStart) / MIN).toInt().coerceAtLeast(0) else 0
        val windowRemaining = if (dutyStart != null) max(0, US_WINDOW - windowElapsed) else US_WINDOW

        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).atStartOfDay(zone).toInstant().toEpochMilli()
        val eightDayStart = today.minusDays(7).atStartOfDay(zone).toInstant().toEpochMilli()

        var weekly = 0
        var cycleOnDuty = 0
        for (iv in tl) {
            if (iv.status == DriveStatus.DRIVING) weekly += overlapMinutes(iv, weekStart, nowMs + 1)
            if (!isOffDuty(iv.status)) cycleOnDuty += overlapMinutes(iv, eightDayStart, nowMs + 1)
        }

        val remainingDaily = max(0, US_DAILY - drivingSinceRest)
        val remainingCycle = max(0, US_CYCLE - cycleOnDuty)
        val (restStatus, restMinutes) = restStatus(tl, active, nowMs)

        return DrivingTimeStatus(
            ruleSet = HoursRuleSet.US,
            continuousDrivingMinutes = sinceBreak,
            minutesUntilBreak = max(0, US_BREAK_AFTER - sinceBreak),
            breakRequiredMinutes = US_BREAK,
            dailyDrivingMinutes = drivingSinceRest,
            dailyLimitMinutes = US_DAILY,
            remainingDailyMinutes = min(remainingDaily, min(windowRemaining, remainingCycle)),
            weeklyDrivingMinutes = weekly,
            weeklyLimitMinutes = US_CYCLE,
            remainingWeeklyMinutes = remainingCycle,
            periodDrivingMinutes = cycleOnDuty,
            periodLimitMinutes = US_CYCLE,
            remainingPeriodMinutes = remainingCycle,
            windowRemainingMinutes = windowRemaining,
            extensionsUsedThisWeek = null,
            restStatus = restStatus,
            currentRestMinutes = restMinutes,
            requiredRestMinutes = US_OFF_DUTY_RESET
        )
    }

    private fun restStatus(tl: List<Interval>, active: ActiveDrive?, nowMs: Long): Pair<RestStatus, Int> {
        val last = tl.lastOrNull() ?: return RestStatus.OFF_DUTY to 0
        val live = active != null && last.end >= nowMs - MIN
        return when (last.status) {
            DriveStatus.DRIVING -> (if (live) RestStatus.DRIVING else RestStatus.OFF_DUTY) to 0
            DriveStatus.OTHER_WORK -> RestStatus.OFF_DUTY to 0
            DriveStatus.BREAK -> RestStatus.ON_BREAK to last.minutes
            DriveStatus.REST -> {
                val required = if (last.minutes >= EU_DAILY_REST_REDUCED) RestStatus.REST_COMPLETE else RestStatus.RESTING
                required to ((nowMs - last.start) / MIN).toInt().coerceAtLeast(last.minutes)
            }
        }
    }

    /**
     * Epoch millis when the break warning should fire (30 min before the break is due),
     * or null when not driving or already due/past.
     */
    fun breakWarningAt(status: DrivingTimeStatus, active: ActiveDrive?, nowMs: Long): Long? {
        if (active == null || active.status != DriveStatus.DRIVING) return null
        val warnIn = status.minutesUntilBreak - BREAK_WARNING_MINUTES
        if (status.minutesUntilBreak <= 0) return null
        return nowMs + max(1, warnIn) * MIN
    }

    fun formatHm(minutes: Int): String {
        val m = max(0, minutes)
        return String.format("%dh %02dm", m / 60, m % 60)
    }

    // ---------------- Canada (federal HOS, south of 60°N) ----------------
    // 13 h driving, 14 h on duty, no driving after 16 h elapsed since the end of the last
    // 8 consecutive hours off duty; Cycle 1: 70 h on duty in 7 days.

    private const val CA_DAILY = 780
    private const val CA_ON_DUTY = 840
    private const val CA_WINDOW = 960
    private const val CA_OFF_RESET = 480
    private const val CA_CYCLE = 4200

    private fun canadaStatus(segments: List<DriveSegment>, active: ActiveDrive?, nowMs: Long, zone: ZoneId): DrivingTimeStatus {
        val tl = timeline(segments, active, nowMs)

        // Last period of >= 8 consecutive hours off duty
        var dutyStartIdx = 0
        var lastEnd: Long? = null
        for ((idx, iv) in tl.withIndex()) {
            val gap = if (lastEnd != null) ((iv.start - lastEnd) / MIN).toInt() else 0
            if (gap >= CA_OFF_RESET) dutyStartIdx = idx
            if (isOffDuty(iv.status) && iv.minutes >= CA_OFF_RESET) dutyStartIdx = idx + 1
            lastEnd = iv.end
        }
        val duty = tl.drop(dutyStartIdx)
        val dutyStart = duty.firstOrNull { !isOffDuty(it.status) }?.start
        val driving = duty.filter { it.status == DriveStatus.DRIVING }.sumOf { it.minutes }
        val onDuty = duty.filter { !isOffDuty(it.status) }.sumOf { it.minutes }
        val elapsed = if (dutyStart != null) ((nowMs - dutyStart) / MIN).toInt().coerceAtLeast(0) else 0
        val windowRemaining = if (dutyStart != null) max(0, CA_WINDOW - elapsed) else CA_WINDOW

        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).atStartOfDay(zone).toInstant().toEpochMilli()
        val sevenDayStart = today.minusDays(6).atStartOfDay(zone).toInstant().toEpochMilli()
        var weekly = 0
        var cycle = 0
        for (iv in tl) {
            if (iv.status == DriveStatus.DRIVING) weekly += overlapMinutes(iv, weekStart, nowMs + 1)
            if (!isOffDuty(iv.status)) cycle += overlapMinutes(iv, sevenDayStart, nowMs + 1)
        }
        val remainingCycle = max(0, CA_CYCLE - cycle)
        // Canada has no US-style 30-minute break rule; show continuous driving for information,
        // with the warning tied to the 13 h daily driving limit instead.
        var continuous = 0
        for (iv in tl) {
            if (iv.status == DriveStatus.DRIVING) continuous += iv.minutes
            else if (iv.minutes >= CA_OFF_RESET) continuous = 0
        }
        val (rs, rm) = restStatus(tl, active, nowMs)
        return DrivingTimeStatus(
            ruleSet = HoursRuleSet.CANADA,
            continuousDrivingMinutes = continuous,
            minutesUntilBreak = max(0, CA_DAILY - driving),
            breakRequiredMinutes = 0,
            dailyDrivingMinutes = driving,
            dailyLimitMinutes = CA_DAILY,
            remainingDailyMinutes = min(max(0, CA_DAILY - driving), min(max(0, CA_ON_DUTY - onDuty), min(windowRemaining, remainingCycle))),
            weeklyDrivingMinutes = weekly,
            weeklyLimitMinutes = CA_CYCLE,
            remainingWeeklyMinutes = remainingCycle,
            periodDrivingMinutes = cycle,
            periodLimitMinutes = CA_CYCLE,
            remainingPeriodMinutes = remainingCycle,
            windowRemainingMinutes = windowRemaining,
            extensionsUsedThisWeek = null,
            restStatus = rs,
            currentRestMinutes = rm,
            requiredRestMinutes = 600
        )
    }

    // ---------------- Custom limits (Middle East, Latin America, company rules) ----------------

    private fun customStatus(segments: List<DriveSegment>, active: ActiveDrive?, nowMs: Long, zone: ZoneId, s: TruckerSettings): DrivingTimeStatus {
        val tl = timeline(segments, active, nowMs)
        val breakMin = max(15, s.customBreakMinutes)
        val contLimit = (s.customContinuousDrivingHours * 60).toInt().coerceAtLeast(30)
        val dailyLimit = (s.customDailyDrivingHours * 60).toInt().coerceAtLeast(60)
        val weeklyLimit = (s.customWeeklyDrivingHours * 60).toInt().coerceAtLeast(60)

        var continuous = 0
        for (iv in tl) {
            if (iv.status == DriveStatus.DRIVING) continuous += iv.minutes
            else if (iv.minutes >= breakMin) continuous = 0
        }
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val dayStart = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).atStartOfDay(zone).toInstant().toEpochMilli()
        var daily = 0
        var weekly = 0
        for (iv in tl) {
            if (iv.status != DriveStatus.DRIVING) continue
            daily += overlapMinutes(iv, dayStart, nowMs + 1)
            weekly += overlapMinutes(iv, weekStart, nowMs + 1)
        }
        val (rs, rm) = restStatus(tl, active, nowMs)
        return DrivingTimeStatus(
            ruleSet = HoursRuleSet.CUSTOM,
            continuousDrivingMinutes = continuous,
            minutesUntilBreak = max(0, contLimit - continuous),
            breakRequiredMinutes = breakMin,
            dailyDrivingMinutes = daily,
            dailyLimitMinutes = dailyLimit,
            remainingDailyMinutes = min(max(0, dailyLimit - daily), max(0, weeklyLimit - weekly)),
            weeklyDrivingMinutes = weekly,
            weeklyLimitMinutes = weeklyLimit,
            remainingWeeklyMinutes = max(0, weeklyLimit - weekly),
            periodDrivingMinutes = weekly,
            periodLimitMinutes = weeklyLimit,
            remainingPeriodMinutes = max(0, weeklyLimit - weekly),
            windowRemainingMinutes = null,
            extensionsUsedThisWeek = null,
            restStatus = rs,
            currentRestMinutes = rm,
            requiredRestMinutes = 0
        )
    }

    // ---------------- No formal limits: tracking only ----------------

    private fun noneStatus(segments: List<DriveSegment>, active: ActiveDrive?, nowMs: Long, zone: ZoneId): DrivingTimeStatus {
        val tl = timeline(segments, active, nowMs)
        var continuous = 0
        for (iv in tl) {
            if (iv.status == DriveStatus.DRIVING) continuous += iv.minutes
            else if (iv.minutes >= 30) continuous = 0
        }
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val dayStart = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).atStartOfDay(zone).toInstant().toEpochMilli()
        var daily = 0
        var weekly = 0
        for (iv in tl) {
            if (iv.status != DriveStatus.DRIVING) continue
            daily += overlapMinutes(iv, dayStart, nowMs + 1)
            weekly += overlapMinutes(iv, weekStart, nowMs + 1)
        }
        val (rs, rm) = restStatus(tl, active, nowMs)
        return DrivingTimeStatus(
            ruleSet = HoursRuleSet.NONE,
            continuousDrivingMinutes = continuous,
            minutesUntilBreak = Int.MAX_VALUE,
            breakRequiredMinutes = 0,
            dailyDrivingMinutes = daily,
            dailyLimitMinutes = 0,
            remainingDailyMinutes = Int.MAX_VALUE,
            weeklyDrivingMinutes = weekly,
            weeklyLimitMinutes = 0,
            remainingWeeklyMinutes = Int.MAX_VALUE,
            periodDrivingMinutes = weekly,
            periodLimitMinutes = 0,
            remainingPeriodMinutes = Int.MAX_VALUE,
            windowRemainingMinutes = null,
            extensionsUsedThisWeek = null,
            restStatus = rs,
            currentRestMinutes = rm,
            requiredRestMinutes = 0
        )
    }
}
