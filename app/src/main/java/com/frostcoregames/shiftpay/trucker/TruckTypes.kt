package com.frostcoregames.shiftpay.trucker

import java.util.UUID

/** Truck / vehicle types a driver can pick (v1.3). */
enum class TruckType {
    DRY_VAN, REEFER, FLATBED, HOTSHOT, TANKER, HAZMAT, CONTAINER, CAR_TRANSPORTER, TIPPER, BOX_TRUCK, VAN, LTL, OTHER;

    /** Types heavier than a 3.5 t van record load weight. */
    val isHeavy: Boolean get() = this != VAN

    val usesTarp: Boolean get() = this == FLATBED || this == HOTSHOT
    val usesHazmat: Boolean get() = this == HAZMAT || this == TANKER
    val usesReefer: Boolean get() = this == REEFER
    val usesDrops: Boolean get() = this == VAN || this == BOX_TRUCK || this == LTL
    val usesContainer: Boolean get() = this == CONTAINER
    val usesCars: Boolean get() = this == CAR_TRANSPORTER
    val usesTonnes: Boolean get() = this == TIPPER
    val usesPortWait: Boolean get() = this == CONTAINER

    companion object {
        fun parse(name: String?): TruckType? =
            if (name.isNullOrEmpty()) null else values().firstOrNull { it.name == name }

        /** Suggested truck type when the driver picks a region during setup. */
        fun defaultForRegion(region: TruckerRegion): TruckType = when (region) {
            TruckerRegion.EUROPE -> DRY_VAN
            TruckerRegion.USA -> DRY_VAN
            TruckerRegion.CANADA -> DRY_VAN
            TruckerRegion.AFRICA -> DRY_VAN
            TruckerRegion.MIDDLE_EAST -> DRY_VAN
            TruckerRegion.LATIN_AMERICA -> DRY_VAN
            TruckerRegion.OTHER -> DRY_VAN
        }
    }
}

/** A vehicle the driver uses. Several vehicles are allowed; one is active. */
data class TruckVehicle(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val type: TruckType = TruckType.OTHER
)

/**
 * Per-type extras recorded on a trip. Quantities and the rates used are stored on the trip,
 * so later changes to default rates never change past trips. All zero = no extras (v1.0-v1.2 trips).
 */
data class TripExtras(
    val tarpCount: Int = 0,
    val tarpRate: Double = 0.0,
    /** Hazmat / ADR premium, percent of base trip pay. */
    val hazmatPercent: Double = 0.0,
    val reeferHours: Double = 0.0,
    val reeferLitres: Double = 0.0,
    /** Pay per hour the reefer unit runs (0 = record only). */
    val reeferRatePerHour: Double = 0.0,
    val preCool: Boolean = false,
    val preCoolPay: Double = 0.0,
    val tempNote: String = "",
    val drops: Int = 0,
    val payPerDrop: Double = 0.0,
    val moves: Int = 0,
    val payPerMove: Double = 0.0,
    val portWaitMinutes: Int = 0,
    /** 0 = use the general detention / waiting rule. */
    val portFreeMinutes: Int = 0,
    val portRatePerHour: Double = 0.0,
    val cars: Int = 0,
    val payPerCar: Double = 0.0,
    val tonnes: Double = 0.0,
    val payPerTonne: Double = 0.0,
    /** Load weight in tonnes (information only). */
    val loadWeightTonnes: Double = 0.0
) {
    val isEmpty: Boolean
        get() = tarpCount == 0 && hazmatPercent == 0.0 && reeferHours == 0.0 && reeferLitres == 0.0 && !preCool &&
            tempNote.isBlank() && drops == 0 && moves == 0 && portWaitMinutes == 0 && cars == 0 && tonnes == 0.0 &&
            loadWeightTonnes == 0.0
}

/** Default extra rates kept in Rules; pre-filled on new trips. */
data class TruckExtraRates(
    val tarpRate: Double = 0.0,
    val hazmatPercent: Double = 0.0,
    val reeferRatePerHour: Double = 0.0,
    val preCoolPay: Double = 0.0,
    val payPerDrop: Double = 0.0,
    val payPerMove: Double = 0.0,
    val portRatePerHour: Double = 0.0,
    val payPerCar: Double = 0.0,
    val payPerTonne: Double = 0.0
)

/** Itemised extra pay for one trip, in cents. */
data class ExtrasPayBreakdown(
    val tarpCents: Long = 0L,
    val hazmatCents: Long = 0L,
    val reeferCents: Long = 0L,
    val dropsCents: Long = 0L,
    val movesCents: Long = 0L,
    val portWaitCents: Long = 0L,
    val carsCents: Long = 0L,
    val tonnesCents: Long = 0L
) {
    val totalCents: Long get() = tarpCents + hazmatCents + reeferCents + dropsCents + movesCents + portWaitCents + carsCents + tonnesCents

    operator fun plus(o: ExtrasPayBreakdown) = ExtrasPayBreakdown(
        tarpCents + o.tarpCents, hazmatCents + o.hazmatCents, reeferCents + o.reeferCents, dropsCents + o.dropsCents,
        movesCents + o.movesCents, portWaitCents + o.portWaitCents, carsCents + o.carsCents, tonnesCents + o.tonnesCents
    )
}
