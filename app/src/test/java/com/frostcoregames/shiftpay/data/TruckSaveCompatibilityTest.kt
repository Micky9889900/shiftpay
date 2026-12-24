package com.frostcoregames.shiftpay.data

import com.frostcoregames.shiftpay.trucker.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TruckSaveCompatibilityTest {

    private val v12Save = """
    {
      "onboardingCompleted": true,
      "currencyCode": "EUR",
      "weeklyGoalCents": 50000,
      "profile": {"languageTag":"pt","ageRange":"A25_34","countryCode":"PT","dataConsent":"GRANTED","anonymousId":"x","profileSetupCompleted":true,"lastWeeklyCardPromptWeek":"2026-W50"},
      "trucker": {
        "setupCompleted": true,
        "mode": "TRUCKER",
        "settings": {"payMode":"PER_DISTANCE","ratePerKm":0.45,"ratePerLoad":150.0,"percentOfLoad":25.0,"hourlyRate":12.0,
          "perDiemPerDay":30.0,"perDiemInternational":50.0,"detentionFreeMinutes":120,"detentionRatePerHour":15.0,
          "distanceUnit":"KM","ruleSet":"EU","breakRemindersEnabled":true,"region":"EUROPE","trackCashAdvances":false,
          "customDailyDrivingHours":10.0,"customContinuousDrivingHours":5.0,"customBreakMinutes":30,"customWeeklyDrivingHours":60.0},
        "trips": [
          {"id":"t1","startEpochMillis":1797900000000,"endEpochMillis":1797930000000,"fromLocation":"Porto","toLocation":"Lisboa",
           "loadNumber":"L1","distanceKm":313.0,"payMode":"PER_DISTANCE","rateValue":0.45,"percentValue":0.0,"detentionMinutes":30,
           "nationalDaysAway":1,"internationalDaysAway":0,"notes":"ok"}
        ],
        "expenses": [{"id":"e1","epochMillis":1797910000000,"category":"FUEL","amountCents":8000,"note":""}],
        "driveSegments": [{"id":"d1","status":"DRIVING","startEpochMillis":1797900000000,"endEpochMillis":1797910000000}]
      }
    }
    """.trimIndent()

    private val v11Save = """
    {"onboardingCompleted": true, "currencyCode": "USD",
     "trucker": {"setupCompleted": true, "mode": "TRUCKER",
       "settings": {"payMode":"PER_DISTANCE","ratePerKm":0.38,"distanceUnit":"MILES","ruleSet":"US","region":"USA"},
       "trips": [{"id":"u1","startEpochMillis":100,"endEpochMillis":200,"distanceKm":800.0,"payMode":"PER_DISTANCE","rateValue":0.38}]}}
    """.trimIndent()

    @Test fun v12SaveLoadsWithNoVehiclesAndNoExtras() {
        val s = ShiftRepository.parseStateJson(v12Save)
        val t = s.trucker
        assertTrue(t.setupCompleted)
        assertEquals(TruckerRegion.EUROPE, t.settings.region)
        assertTrue(t.settings.vehicles.isEmpty())
        assertNull(t.settings.activeTruckType())
        assertEquals(TruckExtraRates(), t.settings.extraRates)
        assertEquals(1, t.trips.size)
        val trip = t.trips[0]
        assertEquals("Porto", trip.fromLocation)
        assertNull(trip.truckType)
        assertEquals("", trip.vehicleId)
        assertEquals(TripExtras(), trip.extras)
        val b = TruckerPayCalculator.breakdown(trip, t.settings)
        assertEquals(0L, b.extrasPayCents)
        assertEquals(Math.round(313.0 * 0.45 * 100) + 3000L, b.grossCents)
        assertEquals("2026-W50", s.profile.lastWeeklyCardPromptWeek)
    }

    @Test fun v11SaveLoadsWithDefaults() {
        val t = ShiftRepository.parseStateJson(v11Save).trucker
        assertEquals(DistanceUnit.MILES, t.settings.distanceUnit)
        assertTrue(t.settings.vehicles.isEmpty())
        assertEquals(TripExtras(), t.trips[0].extras)
    }

    @Test fun v13VehiclesAndExtrasRoundTrip() {
        val v1 = TruckVehicle(id = "v1", name = "Volvo FH", type = TruckType.FLATBED)
        val v2 = TruckVehicle(id = "v2", name = "", type = TruckType.REEFER)
        val extras = TripExtras(
            tarpCount = 2, tarpRate = 60.0, hazmatPercent = 10.0, reeferHours = 12.5, reeferLitres = 33.0, reeferRatePerHour = 3.0,
            preCool = true, preCoolPay = 25.0, tempNote = "-18 °C", drops = 14, payPerDrop = 1.2, moves = 3, payPerMove = 45.0,
            portWaitMinutes = 150, portFreeMinutes = 90, portRatePerHour = 22.0, cars = 7, payPerCar = 12.0, tonnes = 24.5,
            payPerTonne = 9.0, loadWeightTonnes = 23.8
        )
        val state = com.frostcoregames.shiftpay.domain.AppStateData(
            onboardingCompleted = true,
            trucker = TruckerData(
                setupCompleted = true,
                settings = TruckerSettings(
                    vehicles = listOf(v1, v2), activeVehicleId = "v2",
                    extraRates = TruckExtraRates(tarpRate = 60.0, hazmatPercent = 10.0, payPerTonne = 9.0)
                ),
                trips = listOf(
                    TripEntry(id = "a", startEpochMillis = 1, endEpochMillis = 2, vehicleId = "v1", truckType = TruckType.FLATBED, extras = extras),
                    TripEntry(id = "b", startEpochMillis = 3, endEpochMillis = 4)
                )
            )
        )
        val back = ShiftRepository.parseStateJson(ShiftRepository.serializeStateJson(state))
        assertEquals(state.trucker, back.trucker)
        assertEquals(TruckType.REEFER, back.trucker.settings.activeTruckType())
    }

    @Test fun unknownTruckTypeNamesFallBackSafely() {
        val raw = """{"trucker":{"setupCompleted":true,"settings":{"vehicles":[{"id":"v","type":"SPACESHIP"}]},
            "trips":[{"id":"t","startEpochMillis":1,"endEpochMillis":2,"truckType":"SPACESHIP","extras":{"tarpCount":"bad"}}]}}"""
        val t = ShiftRepository.parseStateJson(raw).trucker
        assertEquals(TruckType.OTHER, t.settings.vehicles[0].type)
        assertNull(t.trips[0].truckType)
        assertEquals(0, t.trips[0].extras.tarpCount)
    }
}
