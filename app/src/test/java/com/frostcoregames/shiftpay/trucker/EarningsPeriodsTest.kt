package com.frostcoregames.shiftpay.trucker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

class EarningsPeriodsTest {
    private val utc = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 12, 25)

    private fun ms(d: LocalDate, h: Int = 8) = LocalDateTime.of(d, java.time.LocalTime.of(h, 0)).toInstant(utc).toEpochMilli()

    private val settings = TruckerSettings(payMode = TripPayMode.PER_DISTANCE, ratePerKm = 1.0)

    /** Trip paying [euros] (1 EUR per km). */
    private fun trip(day: LocalDate, euros: Int) = TripEntry(
        startEpochMillis = ms(day), endEpochMillis = ms(day, 16),
        distanceKm = euros.toDouble(), payMode = TripPayMode.PER_DISTANCE, rateValue = 1.0
    )

    private fun data(vararg trips: TripEntry) = TruckerData(settings = settings, trips = trips.toList())

    @Test
    fun percentChangeBasics() {
        assertEquals(12, EarningsPeriods.percentChange(11200, 10000))
        assertEquals(-50, EarningsPeriods.percentChange(5000, 10000))
        assertEquals(0, EarningsPeriods.percentChange(0, 0))
        assertEquals(0, EarningsPeriods.percentChange(10000, 10000))
        assertNull(EarningsPeriods.percentChange(5000, 0))
        assertEquals(33, EarningsPeriods.percentChange(4000, 3000))
    }

    @Test
    fun sevenDaysComparesWithPreviousSevenDays() {
        val t = data(
            trip(today, 100),                 // current: 100
            trip(today.minusDays(6), 50),     // current, first day of window: 50
            trip(today.minusDays(7), 100),    // previous window
            trip(today.minusDays(13), 20),    // previous window, first day
            trip(today.minusDays(14), 999)    // outside both
        )
        val s = EarningsPeriods.stats(t, EarningsRange.D7, today, utc, ms(today, 20))
        assertEquals(15000L, s.totalCents)
        assertEquals(12000L, s.previousCents)
        assertEquals(25, s.changePercent)
        assertEquals(7, s.bars.size)
        assertEquals(today.minusDays(6), s.bars.first().start)
        assertEquals(today, s.bars.last().start)
        assertEquals(5000L, s.bars.first().grossCents)
        assertEquals(10000L, s.bars.last().grossCents)
        assertEquals(2, s.tripCount)
        assertEquals(150.0, s.distanceKm, 0.001)
    }

    @Test
    fun noPreviousPeriodGivesNullChange() {
        val s = EarningsPeriods.stats(data(trip(today.minusDays(2), 80)), EarningsRange.D30, today, utc, ms(today, 20))
        assertEquals(8000L, s.totalCents)
        assertEquals(0L, s.previousCents)
        assertNull(s.changePercent)
        assertEquals(30, s.bars.size)
    }

    @Test
    fun ninetyDaysUsesWeeklyBarsCoveringAllDays() {
        val t = data(trip(today, 10), trip(today.minusDays(89), 5), trip(today.minusDays(90), 7))
        val s = EarningsPeriods.stats(t, EarningsRange.D90, today, utc, ms(today, 20))
        assertEquals(1500L, s.totalCents)
        assertEquals(700L, s.previousCents)
        assertEquals(13, s.bars.size)
        assertEquals(90, s.bars.sumOf { it.days })
        assertEquals(today.minusDays(89), s.bars.first().start)
        assertEquals(6, s.bars.first().days)
        assertEquals(7, s.bars.last().days)
        assertEquals(s.totalCents, s.bars.sumOf { it.grossCents })
    }

    @Test
    fun emptyDataIsZero() {
        val s = EarningsPeriods.stats(TruckerData(), EarningsRange.D7, today, utc, ms(today, 20))
        assertEquals(0L, s.totalCents)
        assertEquals(0, s.changePercent)
        assertEquals(7, s.bars.size)
    }
}
