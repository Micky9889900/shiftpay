package com.frostcoregames.shiftpay.trucker

import java.time.Instant
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.roundToLong

object TruckerPayCalculator {


    private fun cents(amount: Double): Long = (max(0.0, amount) * 100.0).roundToLong()

    /**
     * v1.3 per-type extras pay. [type] decides which extras count; a trip without a truck type
     * counts every extra that was recorded, so nothing entered is silently dropped.
     */
    fun extrasBreakdown(trip: TripEntry, settings: TruckerSettings): ExtrasPayBreakdown {
        val x = trip.extras
        val type = trip.truckType
        fun on(flag: (TruckType) -> Boolean) = type == null || flag(type)
        val base = tripPayCents(trip)
        val portFree = if (x.portFreeMinutes > 0) x.portFreeMinutes else settings.detentionFreeMinutes
        val portRate = if (x.portRatePerHour > 0) x.portRatePerHour else settings.detentionRatePerHour
        return ExtrasPayBreakdown(
            tarpCents = if (on { it.usesTarp }) cents(max(0, x.tarpCount) * max(0.0, x.tarpRate)) else 0L,
            hazmatCents = if (on { it.usesHazmat }) (base * max(0.0, x.hazmatPercent) / 100.0).roundToLong() else 0L,
            reeferCents = if (on { it.usesReefer }) cents(max(0.0, x.reeferHours) * max(0.0, x.reeferRatePerHour)) +
                (if (x.preCool) cents(x.preCoolPay) else 0L) else 0L,
            dropsCents = if (on { it.usesDrops }) cents(max(0, x.drops) * max(0.0, x.payPerDrop)) else 0L,
            movesCents = if (on { it.usesContainer }) cents(max(0, x.moves) * max(0.0, x.payPerMove)) else 0L,
            portWaitCents = if (on { it.usesPortWait })
                cents(max(0, x.portWaitMinutes - max(0, portFree)) / 60.0 * max(0.0, portRate)) else 0L,
            carsCents = if (on { it.usesCars }) cents(max(0, x.cars) * max(0.0, x.payPerCar)) else 0L,
            tonnesCents = if (on { it.usesTonnes }) cents(max(0.0, x.tonnes) * max(0.0, x.payPerTonne)) else 0L
        )
    }

    fun extrasPayCents(trip: TripEntry, settings: TruckerSettings): Long = extrasBreakdown(trip, settings).totalCents

    /** Extras for a new trip, pre-filled with the default rates from Rules. */
    fun defaultExtras(settings: TruckerSettings): TripExtras {
        val r = settings.extraRates
        return TripExtras(
            tarpRate = r.tarpRate, hazmatPercent = r.hazmatPercent, reeferRatePerHour = r.reeferRatePerHour,
            preCoolPay = r.preCoolPay, payPerDrop = r.payPerDrop, payPerMove = r.payPerMove,
            portRatePerHour = r.portRatePerHour, payPerCar = r.payPerCar, payPerTonne = r.payPerTonne
        )
    }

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
        durationMinutes = tripDurationMinutes(trip),
        extrasBreakdown = extrasBreakdown(trip, settings),
        extrasPayCents = extrasPayCents(trip, settings)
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
        var extras = ExtrasPayBreakdown()
        for (t in inPeriod) {
            tripPay += tripPayCents(t)
            detention += detentionPayCents(t.detentionMinutes, settings.detentionFreeMinutes, settings.detentionRatePerHour)
            perDiem += perDiemCents(t.nationalDaysAway, t.internationalDaysAway, settings)
            extras += extrasBreakdown(t, settings)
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
            advancesCents = advanceTotal,
            extrasPayCents = extras.totalCents,
            extrasBreakdown = extras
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
