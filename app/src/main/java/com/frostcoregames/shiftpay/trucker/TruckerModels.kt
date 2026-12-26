package com.frostcoregames.shiftpay.trucker

import java.util.UUID

enum class AppMode { TRUCKER, SHIFTS }

enum class DistanceUnit(val label: String) {
    KM("km"), MILES("mi");

    /** Convert a distance stored in km into this unit. */
    fun fromKm(km: Double): Double = if (this == MILES) km / KM_PER_MILE else km

    /** Convert a distance entered in this unit into km. */
    fun toKm(value: Double): Double = if (this == MILES) value * KM_PER_MILE else value

    companion object {
        const val KM_PER_MILE = 1.609344
    }
}

enum class TripPayMode { PER_DISTANCE, PER_LOAD, PERCENT_OF_LOAD, HOURLY }

enum class HoursRuleSet { EU, US, CANADA, CUSTOM, NONE }

enum class TruckerRegion { EUROPE, USA, CANADA, AFRICA, MIDDLE_EAST, LATIN_AMERICA, OTHER }

enum class ExpenseCategory { FUEL, TOLLS, PARKING, FOOD, OTHER }

enum class DriveStatus { DRIVING, OTHER_WORK, BREAK, REST }

/**
 * Trucker pay defaults. Distance rates are stored per kilometre so switching the km/mi
 * display never changes saved money.
 */
data class TruckerSettings(
    val payMode: TripPayMode = TripPayMode.PER_DISTANCE,
    val ratePerKm: Double = 0.45,
    val ratePerLoad: Double = 150.0,
    val percentOfLoad: Double = 25.0,
    val hourlyRate: Double = 12.0,
    val perDiemPerDay: Double = 0.0,
    val perDiemInternational: Double = 0.0,
    val detentionFreeMinutes: Int = 120,
    val detentionRatePerHour: Double = 0.0,
    val distanceUnit: DistanceUnit = DistanceUnit.KM,
    val ruleSet: HoursRuleSet = HoursRuleSet.EU,
    val breakRemindersEnabled: Boolean = true,
    val region: TruckerRegion = TruckerRegion.EUROPE,
    /** Cash advance for trip costs (Africa "avance / frais de route", trip float). */
    val trackCashAdvances: Boolean = false,
    /** Used when ruleSet == CUSTOM. */
    val customDailyDrivingHours: Double = 10.0,
    val customContinuousDrivingHours: Double = 5.0,
    val customBreakMinutes: Int = 30,
    val customWeeklyDrivingHours: Double = 60.0,
    /** v1.3: vehicles (empty = truck type not chosen yet, as in v1.0-v1.2 saves). */
    val vehicles: List<TruckVehicle> = emptyList(),
    val activeVehicleId: String = "",
    /** v1.3: default extra rates pre-filled on new trips. */
    val extraRates: TruckExtraRates = TruckExtraRates(),
    /** v1.5: user-controlled smart notifications. */
    val dailyLogReminderEnabled: Boolean = true,
    val dailyLogReminderHour: Int = 20,
    val dailyLogReminderMinute: Int = 0,
    val streakAtRiskEnabled: Boolean = true,
    val weeklySummaryEnabled: Boolean = true,
    val longShiftAlertEnabled: Boolean = true,
    val longShiftThresholdHours: Int = 10
) {
    fun activeVehicle(): TruckVehicle? = vehicles.firstOrNull { it.id == activeVehicleId } ?: vehicles.firstOrNull()
    fun activeTruckType(): TruckType? = activeVehicle()?.type

    fun ratePerUnit(unit: DistanceUnit = distanceUnit): Double =
        if (unit == DistanceUnit.MILES) ratePerKm * DistanceUnit.KM_PER_MILE else ratePerKm
}

data class TripEntry(
    val id: String = UUID.randomUUID().toString(),
    val startEpochMillis: Long,
    val endEpochMillis: Long,
    val fromLocation: String = "",
    val toLocation: String = "",
    val loadNumber: String = "",
    val distanceKm: Double = 0.0,
    val payMode: TripPayMode = TripPayMode.PER_DISTANCE,
    /** Rate per km (PER_DISTANCE), flat amount (PER_LOAD), load revenue (PERCENT_OF_LOAD) or hourly rate (HOURLY). */
    val rateValue: Double = 0.0,
    val percentValue: Double = 0.0,
    val detentionMinutes: Int = 0,
    val nationalDaysAway: Int = 0,
    val internationalDaysAway: Int = 0,
    val notes: String = "",
    /** v1.3: vehicle used for this trip (empty = none recorded). */
    val vehicleId: String = "",
    /** v1.3: truck type snapshot for this trip (null = not recorded). */
    val truckType: TruckType? = null,
    /** v1.3: per-type extras. */
    val extras: TripExtras = TripExtras()
)

data class ExpenseEntry(
    val id: String = UUID.randomUUID().toString(),
    val epochMillis: Long,
    val category: ExpenseCategory = ExpenseCategory.FUEL,
    val amountCents: Long = 0L,
    val tripId: String? = null,
    val note: String = "",
    /** EXPENSE = money spent; ADVANCE = cash advance / trip float received from the company. */
    val kind: AdvanceKind = AdvanceKind.EXPENSE
)

data class DriveSegment(
    val id: String = UUID.randomUUID().toString(),
    val status: DriveStatus,
    val startEpochMillis: Long,
    val endEpochMillis: Long
)

data class ActiveDrive(
    val status: DriveStatus,
    val sinceEpochMillis: Long
)

data class TripPayBreakdown(
    val tripPayCents: Long,
    val detentionPayCents: Long,
    val perDiemCents: Long,
    val expensesCents: Long,
    val durationMinutes: Int,
    /** v1.3: per-type extras pay (tarp, hazmat, drops, ...). */
    val extrasPayCents: Long = 0L,
    val extrasBreakdown: ExtrasPayBreakdown = ExtrasPayBreakdown()
) {
    val grossCents: Long get() = tripPayCents + detentionPayCents + perDiemCents + extrasPayCents
    val netCents: Long get() = grossCents - expensesCents
}

data class TruckerPeriodSummary(
    val tripCount: Int,
    val distanceKm: Double,
    val tripPayCents: Long,
    val detentionPayCents: Long,
    val perDiemCents: Long,
    val expensesCents: Long,
    val drivingMinutes: Int,
    /** Cash advances / trip floats received in the period. */
    val advancesCents: Long = 0L,
    /** v1.3: per-type extras pay in the period. */
    val extrasPayCents: Long = 0L,
    val extrasBreakdown: ExtrasPayBreakdown = ExtrasPayBreakdown()
) {
    val grossCents: Long get() = tripPayCents + detentionPayCents + perDiemCents + extrasPayCents
    val netCents: Long get() = grossCents - expensesCents
    fun earningsPerKm(unit: DistanceUnit): Double {
        val d = unit.fromKm(distanceKm)
        return if (d > 0.0) (grossCents / 100.0) / d else 0.0
    }
    fun netPerKm(unit: DistanceUnit): Double {
        val d = unit.fromKm(distanceKm)
        return if (d > 0.0) (netCents / 100.0) / d else 0.0
    }
}

/** Defaults applied when the driver picks a region during setup. Everything stays editable in Rules. */
data class RegionDefaults(
    val settings: TruckerSettings,
    val currencyCode: String
)

object RegionPresets {
    fun forRegion(region: TruckerRegion): RegionDefaults = when (region) {
        TruckerRegion.EUROPE -> RegionDefaults(
            TruckerSettings(
                region = region, payMode = TripPayMode.PER_DISTANCE, ratePerKm = 0.45,
                perDiemPerDay = 0.0, distanceUnit = DistanceUnit.KM, ruleSet = HoursRuleSet.EU
            ), "EUR"
        )
        TruckerRegion.USA -> RegionDefaults(
            TruckerSettings(
                region = region, payMode = TripPayMode.PER_DISTANCE,
                ratePerKm = 0.62 / DistanceUnit.KM_PER_MILE, // about $0.62 per mile
                distanceUnit = DistanceUnit.MILES, ruleSet = HoursRuleSet.US,
                detentionFreeMinutes = 120, detentionRatePerHour = 0.0
            ), "USD"
        )
        TruckerRegion.CANADA -> RegionDefaults(
            TruckerSettings(
                region = region, payMode = TripPayMode.PER_DISTANCE,
                ratePerKm = 0.65 / DistanceUnit.KM_PER_MILE,
                distanceUnit = DistanceUnit.KM, ruleSet = HoursRuleSet.CANADA
            ), "CAD"
        )
        TruckerRegion.AFRICA -> RegionDefaults(
            TruckerSettings(
                region = region, payMode = TripPayMode.PER_LOAD, ratePerLoad = 0.0,
                perDiemPerDay = 0.0, distanceUnit = DistanceUnit.KM, ruleSet = HoursRuleSet.NONE,
                trackCashAdvances = true
            ), "USD"
        )
        TruckerRegion.MIDDLE_EAST -> RegionDefaults(
            TruckerSettings(
                region = region, payMode = TripPayMode.PER_LOAD, ratePerLoad = 0.0,
                distanceUnit = DistanceUnit.KM, ruleSet = HoursRuleSet.CUSTOM,
                customDailyDrivingHours = 9.0, customContinuousDrivingHours = 4.5,
                customBreakMinutes = 45, customWeeklyDrivingHours = 56.0
            ), "SAR"
        )
        TruckerRegion.LATIN_AMERICA -> RegionDefaults(
            TruckerSettings(
                region = region, payMode = TripPayMode.PER_LOAD, ratePerLoad = 0.0,
                distanceUnit = DistanceUnit.KM, ruleSet = HoursRuleSet.CUSTOM,
                customDailyDrivingHours = 10.0, customContinuousDrivingHours = 5.5,
                customBreakMinutes = 30, customWeeklyDrivingHours = 44.0
            ), "BRL"
        )
        TruckerRegion.OTHER -> RegionDefaults(
            TruckerSettings(region = region, ruleSet = HoursRuleSet.NONE), "EUR"
        )
    }
}

enum class AdvanceKind { ADVANCE, EXPENSE }

data class TruckerData(
    val setupCompleted: Boolean = false,
    val mode: AppMode = AppMode.TRUCKER,
    val settings: TruckerSettings = TruckerSettings(),
    val trips: List<TripEntry> = emptyList(),
    val expenses: List<ExpenseEntry> = emptyList(),
    val driveSegments: List<DriveSegment> = emptyList(),
    val activeDrive: ActiveDrive? = null
)
