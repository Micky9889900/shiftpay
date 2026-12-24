package com.frostcoregames.shiftpay.trucker

import com.frostcoregames.shiftpay.analytics.AnonymousStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class TruckerPayCalculatorTest {
    private val utc = ZoneOffset.UTC
    private fun epoch(d: Int, h: Int, m: Int = 0) =
        LocalDateTime.of(2026, 12, d, h, m).toInstant(utc).toEpochMilli()

    private val settings = TruckerSettings(
        ratePerKm = 0.50,
        ratePerLoad = 200.0,
        percentOfLoad = 25.0,
        hourlyRate = 15.0,
        perDiemPerDay = 30.0,
        perDiemInternational = 50.0,
        detentionFreeMinutes = 120,
        detentionRatePerHour = 20.0
    )

    private fun trip(
        mode: TripPayMode,
        km: Double = 0.0,
        rate: Double = 0.0,
        pct: Double = 0.0,
        startH: Int = 6,
        endH: Int = 16,
        detention: Int = 0,
        nat: Int = 0,
        intl: Int = 0
    ) = TripEntry(
        id = "t1", startEpochMillis = epoch(21, startH), endEpochMillis = epoch(21, endH),
        distanceKm = km, payMode = mode, rateValue = rate, percentValue = pct,
        detentionMinutes = detention, nationalDaysAway = nat, internationalDaysAway = intl
    )

    @Test fun perKmPay() {
        assertEquals(30000L, TruckerPayCalculator.tripPayCents(trip(TripPayMode.PER_DISTANCE, km = 600.0, rate = 0.50)))
    }

    @Test fun perMileRateConvertsToPerKm() {
        // $0.62 per mile -> per km; 100 miles = 160.9344 km -> $62.00
        val perKm = 0.62 / DistanceUnit.KM_PER_MILE
        val km = DistanceUnit.MILES.toKm(100.0)
        assertEquals(6200L, TruckerPayCalculator.tripPayCents(trip(TripPayMode.PER_DISTANCE, km = km, rate = perKm)))
    }

    @Test fun perLoadPay() {
        assertEquals(20000L, TruckerPayCalculator.tripPayCents(trip(TripPayMode.PER_LOAD, rate = 200.0)))
    }

    @Test fun percentOfLoadPay() {
        assertEquals(62500L, TruckerPayCalculator.tripPayCents(trip(TripPayMode.PERCENT_OF_LOAD, rate = 2500.0, pct = 25.0)))
    }

    @Test fun hourlyPayUsesTripDuration() {
        // 06:00 -> 16:00 = 10 h * 15 = 150
        assertEquals(15000L, TruckerPayCalculator.tripPayCents(trip(TripPayMode.HOURLY, rate = 15.0)))
    }

    @Test fun detentionOnlyAfterFreeTime() {
        assertEquals(0L, TruckerPayCalculator.detentionPayCents(90, 120, 20.0))
        assertEquals(3000L, TruckerPayCalculator.detentionPayCents(210, 120, 20.0)) // 1.5 h * 20
    }

    @Test fun perDiemNationalAndInternational() {
        assertEquals(16000L, TruckerPayCalculator.perDiemCents(2, 2, settings)) // 60 + 100
    }

    @Test fun netProfitSubtractsExpensesNotAdvances() {
        val t = trip(TripPayMode.PER_DISTANCE, km = 600.0, rate = 0.50, detention = 180, nat = 1)
        val expenses = listOf(
            ExpenseEntry(epochMillis = epoch(21, 10), category = ExpenseCategory.FUEL, amountCents = 12000, tripId = "t1"),
            ExpenseEntry(epochMillis = epoch(21, 12), category = ExpenseCategory.TOLLS, amountCents = 3000, tripId = "t1"),
            ExpenseEntry(epochMillis = epoch(21, 12), amountCents = 50000, kind = AdvanceKind.ADVANCE)
        )
        val b = TruckerPayCalculator.breakdown(t, settings, expenses)
        assertEquals(30000L + 2000L + 3000L, b.grossCents)
        assertEquals(15000L, b.expensesCents)
        assertEquals(20000L, b.netCents)
    }

    @Test fun periodSummaryIncludesAdvancesAndPerDistance() {
        val t = trip(TripPayMode.PER_DISTANCE, km = 500.0, rate = 0.40)
        val expenses = listOf(
            ExpenseEntry(epochMillis = epoch(21, 10), amountCents = 5000),
            ExpenseEntry(epochMillis = epoch(22, 10), amountCents = 20000, kind = AdvanceKind.ADVANCE)
        )
        val s = TruckerPayCalculator.summarizePeriod(listOf(t), expenses, emptyList(), settings, epoch(21, 0), epoch(27, 23), epoch(27, 23))
        assertEquals(20000L, s.grossCents)
        assertEquals(5000L, s.expensesCents)
        assertEquals(20000L, s.advancesCents)
        assertEquals(0.40, s.earningsPerKm(DistanceUnit.KM), 0.0001)
        assertEquals(15000L, s.netCents)
    }

    @Test fun regionPresets() {
        assertEquals(DistanceUnit.MILES, RegionPresets.forRegion(TruckerRegion.USA).settings.distanceUnit)
        assertEquals(HoursRuleSet.US, RegionPresets.forRegion(TruckerRegion.USA).settings.ruleSet)
        assertEquals(HoursRuleSet.CANADA, RegionPresets.forRegion(TruckerRegion.CANADA).settings.ruleSet)
        assertEquals(HoursRuleSet.EU, RegionPresets.forRegion(TruckerRegion.EUROPE).settings.ruleSet)
        assertEquals(TripPayMode.PER_LOAD, RegionPresets.forRegion(TruckerRegion.AFRICA).settings.payMode)
        assertEquals(HoursRuleSet.NONE, RegionPresets.forRegion(TruckerRegion.AFRICA).settings.ruleSet)
        assertTrue(RegionPresets.forRegion(TruckerRegion.AFRICA).settings.trackCashAdvances)
        assertEquals("CAD", RegionPresets.forRegion(TruckerRegion.CANADA).currencyCode)
    }

    @Test fun earningsBucketsAreCoarse() {
        assertEquals("0", AnonymousStats.earningsBucket(0))
        assertEquals("500-999", AnonymousStats.earningsBucket(75000))
        assertEquals("5000+", AnonymousStats.kmBucket(6200.0))
        assertEquals("40-55", AnonymousStats.hoursBucket(50 * 60))
    }
}
