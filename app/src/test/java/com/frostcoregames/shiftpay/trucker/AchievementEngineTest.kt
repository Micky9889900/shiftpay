package com.frostcoregames.shiftpay.trucker

import com.frostcoregames.shiftpay.domain.AppStateData
import com.frostcoregames.shiftpay.domain.PayslipAuditRecord
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class AchievementEngineTest {
    private val zone = ZoneId.of("UTC")
    private fun epoch(d: LocalDate, h: Int): Long = d.atTime(LocalTime.of(h, 0)).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun evaluatesAllSixBadgesAndNewlyUnlockedDiff() {
        val empty = AppStateData()
        val before = AchievementEngine.evaluate(empty, zone)
        assertEquals(6, before.size)
        assertTrue(before.none { it.unlocked })

        val baseDay = LocalDate.of(2026, 12, 20)
        val trips = (0 until 7).map { i ->
            TripEntry(
                startEpochMillis = epoch(baseDay.plusDays(i.toLong()), 8),
                endEpochMillis = epoch(baseDay.plusDays(i.toLong()), 16),
                distanceKm = 200.0,
                truckType = TruckType.DRY_VAN
            )
        }
        val state = AppStateData(
            trucker = TruckerData(trips = trips),
            payslipAudits = listOf(PayslipAuditRecord(periodLabel = "Dec", periodStartEpochMillis = 0, periodEndEpochMillis = 1, expectedCents = 1000, employerPaidCents = 1000))
        )
        val after = AchievementEngine.evaluate(state, zone)
        val map = after.associateBy { it.id }
        assertTrue(map[BadgeId.FIRST_TRIP]!!.unlocked)
        assertTrue(map[BadgeId.KM_1000]!!.unlocked)
        assertFalse(map[BadgeId.KM_10000]!!.unlocked)
        assertTrue(map[BadgeId.STREAK_7]!!.unlocked)
        assertTrue(map[BadgeId.FIRST_PAYSLIP]!!.unlocked)
        assertFalse(map[BadgeId.ALL_TRUCK_TYPES]!!.unlocked)

        val newly = AchievementEngine.newlyUnlocked(before, after).map { it.id }.toSet()
        assertEquals(setOf(BadgeId.FIRST_TRIP, BadgeId.KM_1000, BadgeId.STREAK_7, BadgeId.FIRST_PAYSLIP), newly)
    }
}
