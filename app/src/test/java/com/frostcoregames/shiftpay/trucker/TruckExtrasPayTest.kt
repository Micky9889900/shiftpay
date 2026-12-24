package com.frostcoregames.shiftpay.trucker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TruckExtrasPayTest {

    private val settings = TruckerSettings(detentionFreeMinutes = 60, detentionRatePerHour = 20.0)

    private fun trip(type: TruckType?, extras: TripExtras, payMode: TripPayMode = TripPayMode.PER_LOAD, rate: Double = 200.0) =
        TripEntry(id = "t", startEpochMillis = 0, endEpochMillis = 3_600_000, payMode = payMode, rateValue = rate, truckType = type, extras = extras)

    @Test fun flatbedTarpPay() {
        val b = TruckerPayCalculator.breakdown(trip(TruckType.FLATBED, TripExtras(tarpCount = 3, tarpRate = 50.0)), settings)
        assertEquals(15000L, b.extrasBreakdown.tarpCents)
        assertEquals(35000L, b.grossCents)
    }

    @Test fun hotshotAlsoGetsTarpPayButDryVanDoesNot() {
        assertEquals(5000L, TruckerPayCalculator.extrasPayCents(trip(TruckType.HOTSHOT, TripExtras(tarpCount = 1, tarpRate = 50.0)), settings))
        assertEquals(0L, TruckerPayCalculator.extrasPayCents(trip(TruckType.DRY_VAN, TripExtras(tarpCount = 1, tarpRate = 50.0)), settings))
    }

    @Test fun hazmatPremiumIsPercentOfBaseTripPay() {
        val b = TruckerPayCalculator.breakdown(trip(TruckType.HAZMAT, TripExtras(hazmatPercent = 15.0)), settings)
        assertEquals(3000L, b.extrasBreakdown.hazmatCents)
        assertEquals(23000L, b.grossCents)
        // tanker counts too
        assertEquals(3000L, TruckerPayCalculator.extrasPayCents(trip(TruckType.TANKER, TripExtras(hazmatPercent = 15.0)), settings))
    }

    @Test fun reeferHoursAndPreCool() {
        val x = TripExtras(reeferHours = 10.0, reeferLitres = 40.0, reeferRatePerHour = 2.5, preCool = true, preCoolPay = 30.0, tempNote = "-18")
        assertEquals(5500L, TruckerPayCalculator.extrasPayCents(trip(TruckType.REEFER, x), settings))
        // pre-cool off: only hours paid
        assertEquals(2500L, TruckerPayCalculator.extrasPayCents(trip(TruckType.REEFER, x.copy(preCool = false)), settings))
    }

    @Test fun dropsForVansBoxAndLtl() {
        for (t in listOf(TruckType.VAN, TruckType.BOX_TRUCK, TruckType.LTL)) {
            assertEquals(t.name, 4500L, TruckerPayCalculator.extrasPayCents(trip(t, TripExtras(drops = 30, payPerDrop = 1.5)), settings))
        }
    }

    @Test fun containerMovesAndPortWaiting() {
        // 3 moves x 40 = 120; port wait 180 min with 60 free at 20/h = 40
        val x = TripExtras(moves = 3, payPerMove = 40.0, portWaitMinutes = 180)
        val b = TruckerPayCalculator.extrasBreakdown(trip(TruckType.CONTAINER, x), settings)
        assertEquals(12000L, b.movesCents)
        assertEquals(4000L, b.portWaitCents)
        // explicit port rate
        val b2 = TruckerPayCalculator.extrasBreakdown(trip(TruckType.CONTAINER, x.copy(portRatePerHour = 30.0, portFreeMinutes = 120)), settings)
        assertEquals(3000L, b2.portWaitCents)
    }

    @Test fun carsAndTonnes() {
        assertEquals(8000L, TruckerPayCalculator.extrasPayCents(trip(TruckType.CAR_TRANSPORTER, TripExtras(cars = 8, payPerCar = 10.0)), settings))
        assertEquals(37500L, TruckerPayCalculator.extrasPayCents(trip(TruckType.TIPPER, TripExtras(tonnes = 25.0, payPerTonne = 15.0)), settings))
    }

    @Test fun loadWeightIsInformationOnly() {
        assertEquals(0L, TruckerPayCalculator.extrasPayCents(trip(TruckType.DRY_VAN, TripExtras(loadWeightTonnes = 24.0)), settings))
    }

    @Test fun tripWithoutTruckTypeCountsRecordedExtras() {
        assertEquals(15000L, TruckerPayCalculator.extrasPayCents(trip(null, TripExtras(tarpCount = 3, tarpRate = 50.0)), settings))
    }

    @Test fun oldTripsWithoutExtrasAreUnchanged() {
        val old = TripEntry(id = "o", startEpochMillis = 0, endEpochMillis = 1, payMode = TripPayMode.PER_DISTANCE, rateValue = 0.5, distanceKm = 100.0)
        val b = TruckerPayCalculator.breakdown(old, settings)
        assertEquals(5000L, b.tripPayCents)
        assertEquals(0L, b.extrasPayCents)
        assertEquals(5000L, b.grossCents)
        assertNull(old.truckType)
    }

    @Test fun negativeInputsNeverReducePay() {
        val x = TripExtras(tarpCount = -2, tarpRate = 50.0, hazmatPercent = -10.0)
        assertEquals(0L, TruckerPayCalculator.extrasPayCents(trip(TruckType.FLATBED, x), settings))
    }

    @Test fun periodSummaryIncludesExtras() {
        val trips = listOf(
            trip(TruckType.FLATBED, TripExtras(tarpCount = 2, tarpRate = 50.0)).copy(id = "a", startEpochMillis = 1000),
            trip(TruckType.TIPPER, TripExtras(tonnes = 10.0, payPerTonne = 5.0)).copy(id = "b", startEpochMillis = 2000)
        )
        val s = TruckerPayCalculator.summarizePeriod(trips, emptyList(), emptyList(), settings, 0, 10_000)
        assertEquals(15000L, s.extrasPayCents)
        assertEquals(10000L, s.extrasBreakdown.tarpCents)
        assertEquals(5000L, s.extrasBreakdown.tonnesCents)
        assertEquals(40000L + 15000L, s.grossCents)
    }

    @Test fun defaultExtrasUseRulesRates() {
        val s = settings.copy(extraRates = TruckExtraRates(tarpRate = 75.0, payPerDrop = 2.0))
        val x = TruckerPayCalculator.defaultExtras(s)
        assertEquals(75.0, x.tarpRate, 0.0)
        assertEquals(2.0, x.payPerDrop, 0.0)
        assertEquals(0, x.tarpCount)
    }

    @Test fun setupTruckTypeCreatesOrUpdatesActiveVehicle() {
        val fresh = TruckerSettings().withSetupTruckType(TruckType.REEFER)
        assertEquals(1, fresh.vehicles.size)
        assertEquals(TruckType.REEFER, fresh.activeTruckType())
        val two = fresh.copy(vehicles = fresh.vehicles + TruckVehicle(id = "v2", type = TruckType.TIPPER))
        val changed = two.copy(activeVehicleId = "v2").withSetupTruckType(TruckType.TANKER)
        assertEquals(2, changed.vehicles.size)
        assertEquals(TruckType.TANKER, changed.activeTruckType())
        assertEquals(TruckType.REEFER, changed.vehicles[0].type)
    }

    @Test fun activeVehicleFallsBackToFirst() {
        val a = TruckVehicle(id = "a", type = TruckType.VAN)
        val s = TruckerSettings(vehicles = listOf(a), activeVehicleId = "missing")
        assertEquals(TruckType.VAN, s.activeTruckType())
        assertNull(TruckerSettings().activeTruckType())
    }

    @Test fun everyRegionHasADefaultTruckType() {
        TruckerRegion.values().forEach { TruckType.defaultForRegion(it) }
        assertEquals(13, TruckType.values().size)
    }
}
