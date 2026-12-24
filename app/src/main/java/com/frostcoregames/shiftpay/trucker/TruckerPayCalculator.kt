package com.frostcoregames.shiftpay.trucker

import java.time.Instant
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.roundToLong

object TruckerPayCalculator {

    fun tripDurationMinutes(trip: TripEntry): Int =
        max(0L, (trip.endEpochMillis - trip.startEpochMillis) / 60_000L).toInt()

    /** Base trip pay for the chosen pay mode (without detention, per diem or expenses). */
    fun tripPayCents(trip: TripEntry): Long {
        val amount = when (trip.payMode) {
            TripPayMode.PER_DISTANCE -> trip.distanceKm * trip.rateValue
            TripPayMode.PER_LOAD -> trip.rateValue
            TripPayMode.PERCENT_OF_LOAD -> trip.rateValue * trip.percentValue / 100.0
            TripPayMode.HOURLY -> tripDurationMinutes(trip) / 60.0 * trip.rateValue
        }
        return (max(0.0, amount) * 100.0).roundToLong()
    }

    /** Detention / waiting pay: only minutes beyond the free waiting time are paid. */
    fun detentionPayCents(detentionMinutes: Int, freeMinutes: Int, ratePerHour: Double): Long {
        val billable = max(0, detentionMinutes - max(0, freeMinutes))
        return (billable / 60.0 * max(0.0, ratePerHour) * 100.0).roundToLong()
    }

    fun perDiemCents(nationalDays: Int, internationalDays: Int, settings: TruckerSettings): Long {
        val total = max(0, nationalDays) * max(0.0, settings.perDiemPerDay) +
            max(0, internationalDays) * max(0.0, settings.perDiemInternational)
        return (total * 100.0).roundToLong()
    }

    fun breakdown(
        trip: TripEntry,
        settings: TruckerSettings,
        expenses: List<ExpenseEntry> = emptyList()
    ): TripPayBreakdown = TripPayBreakdown(
        tripPayCents = tripPayCents(trip),
        detentionPayCents = detentionPayCents(trip.detentionMinutes, settings.detentionFreeMinutes, settings.detentionRatePerHour),
        perDiemCents = perDiemCents(trip.nationalDaysAway, trip.internationalDaysAway, settings),
        expensesCents = expenses.filter { it.tripId == trip.id && it.kind == AdvanceKind.EXPENSE }.sumOf { it.amountCents },
        durationMinutes = tripDurationMinutes(trip)
    )

    fun summarizePeriod(
        trips: List<TripEntry>,
        expenses: List<ExpenseEntry>,
        driveSegments: List<DriveSegment>,
        settings: TruckerSettings,
        startMs: Long,
        endMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): TruckerPeriodSummary {
        val inPeriod = trips.filter { it.startEpochMillis in startMs..endMs }
        var tripPay = 0L
        var detention = 0L
        var perDiem = 0L
        for (t in inPeriod) {
            tripPay += tripPayCents(t)
            detention += detentionPayCents(t.detentionMinutes, settings.detentionFreeMinutes, settings.detentionRatePerHour)
            perDiem += perDiemCents(t.nationalDaysAway, t.internationalDaysAway, settings)
        }
        val periodMoney = expenses.filter { it.epochMillis in startMs..endMs }
        val expenseTotal = periodMoney.filter { it.kind == AdvanceKind.EXPENSE }.sumOf { it.amountCents }
        val advanceTotal = periodMoney.filter { it.kind == AdvanceKind.ADVANCE }.sumOf { it.amountCents }
        val driving = DrivingHoursCalculator.drivingMinutesBetween(driveSegments, startMs, endMs, nowMs)
        return TruckerPeriodSummary(
            tripCount = inPeriod.size,
            distanceKm = inPeriod.sumOf { max(0.0, it.distanceKm) },
            tripPayCents = tripPay,
            detentionPayCents = detention,
            perDiemCents = perDiem,
            expensesCents = expenseTotal,
            drivingMinutes = driving,
            advancesCents = advanceTotal
        )
    }

    /** Expected gross pay in a period: logged shift pay (v1.0 data) + trip gross (pay + detention + per diem). */
    fun expectedGrossCents(shiftPayCents: Long, trucker: TruckerPeriodSummary): Long =
        shiftPayCents + trucker.grossCents

    fun formatDistance(km: Double, unit: DistanceUnit): String =
        String.format("%,.0f %s", unit.fromKm(km), unit.label)

    fun tripDate(trip: TripEntry, zone: ZoneId = ZoneId.systemDefault()) =
        Instant.ofEpochMilli(trip.startEpochMillis).atZone(zone).toLocalDate()
}
