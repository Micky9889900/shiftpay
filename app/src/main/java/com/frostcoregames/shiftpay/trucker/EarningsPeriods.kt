package com.frostcoregames.shiftpay.trucker

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

/** Ranges offered by the "Your Earnings" card on the home screen. */
enum class EarningsRange(val days: Int) { D7(7), D30(30), D90(90) }

/** One bar of the earnings chart. [start] is the first day covered by the bar. */
data class EarningsBar(val start: LocalDate, val days: Int, val grossCents: Long)

data class EarningsPeriodStats(
    val range: EarningsRange,
    val start: LocalDate,
    val end: LocalDate,
    /** Gross trip pay (trip pay + detention + per diem + extras) in the period, from the pay engine. */
    val totalCents: Long,
    /** Same figure for the equally long period right before this one. */
    val previousCents: Long,
    /**
     * Change vs the previous period in percent, rounded to a whole number.
     * Null when the previous period earned nothing (no meaningful percentage).
     */
    val changePercent: Int?,
    val bars: List<EarningsBar>,
    val tripCount: Int,
    val distanceKm: Double,
    val drivingMinutes: Int
)

/** Pure Kotlin period statistics for the home screen chart. */
object EarningsPeriods {

    fun percentChange(current: Long, previous: Long): Int? {
        if (previous <= 0L) return if (current <= 0L) 0 else null
        return (((current - previous).toDouble() / previous.toDouble()) * 100.0).roundToInt()
    }

    private fun dayOf(ms: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

    private fun startMs(d: LocalDate, zone: ZoneId) = d.atStartOfDay(zone).toInstant().toEpochMilli()

    /** Gross pay of one trip, using the same engine as the rest of the app. */
    fun tripGrossCents(trip: TripEntry, settings: TruckerSettings): Long =
        TruckerPayCalculator.breakdown(trip, settings).grossCents

    /**
     * Stats for the [range] ending today ([today] included).
     * 7D and 30D use one bar per day; 90D groups days into weeks (the oldest bar may be shorter).
     */
    fun stats(
        trucker: TruckerData,
        range: EarningsRange,
        today: LocalDate,
        zone: ZoneId = ZoneId.systemDefault(),
        nowMs: Long = System.currentTimeMillis()
    ): EarningsPeriodStats {
        val end = today
        val start = today.minusDays((range.days - 1).toLong())
        val prevEnd = start.minusDays(1)
        val prevStart = prevEnd.minusDays((range.days - 1).toLong())

        val perDay = HashMap<LocalDate, Long>()
        var trips = 0
        var distance = 0.0
        var prevTotal = 0L
        for (trip in trucker.trips) {
            val d = dayOf(trip.startEpochMillis, zone)
            val gross = tripGrossCents(trip, trucker.settings)
            if (!d.isBefore(start) && !d.isAfter(end)) {
                perDay[d] = (perDay[d] ?: 0L) + gross
                trips++
                distance += maxOf(0.0, trip.distanceKm)
            } else if (!d.isBefore(prevStart) && !d.isAfter(prevEnd)) {
                prevTotal += gross
            }
        }
        val total = perDay.values.sum()

        val bars = ArrayList<EarningsBar>()
        if (range == EarningsRange.D90) {
            // Weeks counted back from today so the last bar always ends today.
            var bucketEnd = end
            while (!bucketEnd.isBefore(start)) {
                var bucketStart = bucketEnd.minusDays(6)
                if (bucketStart.isBefore(start)) bucketStart = start
                var sum = 0L
                var d = bucketStart
                while (!d.isAfter(bucketEnd)) {
                    sum += perDay[d] ?: 0L
                    d = d.plusDays(1)
                }
                bars.add(0, EarningsBar(bucketStart, (bucketEnd.toEpochDay() - bucketStart.toEpochDay()).toInt() + 1, sum))
                bucketEnd = bucketStart.minusDays(1)
            }
        } else {
            var d = start
            while (!d.isAfter(end)) {
                bars.add(EarningsBar(d, 1, perDay[d] ?: 0L))
                d = d.plusDays(1)
            }
        }

        val driving = DrivingHoursCalculator.drivingMinutesBetween(
            trucker.driveSegments, startMs(start, zone), startMs(end.plusDays(1), zone) - 1, nowMs, trucker.activeDrive
        )
        return EarningsPeriodStats(
            range = range,
            start = start,
            end = end,
            totalCents = total,
            previousCents = prevTotal,
            changePercent = percentChange(total, prevTotal),
            bars = bars,
            tripCount = trips,
            distanceKm = distance,
            drivingMinutes = driving
        )
    }
}
