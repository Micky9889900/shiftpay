package com.frostcoregames.shiftpay.trucker

import com.frostcoregames.shiftpay.domain.AppStateData
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

enum class BadgeId {
    FIRST_TRIP,
    KM_1000,
    KM_10000,
    STREAK_7,
    FIRST_PAYSLIP,
    ALL_TRUCK_TYPES
}

data class BadgeProgress(
    val id: BadgeId,
    val unlocked: Boolean,
    val progressFraction: Float,
    val progressLabel: String
)

object AchievementEngine {

    fun bestStreakDays(state: AppStateData, zone: ZoneId = ZoneId.systemDefault()): Int {
        val dates = mutableSetOf<LocalDate>()
        state.trucker.trips.forEach { dates.add(Instant.ofEpochMilli(it.startEpochMillis).atZone(zone).toLocalDate()) }
        state.trucker.driveSegments.forEach { dates.add(Instant.ofEpochMilli(it.startEpochMillis).atZone(zone).toLocalDate()) }
        if (dates.isEmpty()) return 0
        val sorted = dates.sorted()
        var best = 1
        var cur = 1
        for (i in 1 until sorted.size) {
            if (sorted[i] == sorted[i - 1].plusDays(1)) {
                cur++
                if (cur > best) best = cur
            } else {
                cur = 1
            }
        }
        return best
    }

    fun evaluate(state: AppStateData, zone: ZoneId = ZoneId.systemDefault()): List<BadgeProgress> {
        val trips = state.trucker.trips
        val totalKm = trips.sumOf { it.distanceKm }
        val streak = bestStreakDays(state, zone)
        val audits = state.payslipAudits.size
        val typesUsed = buildSet {
            trips.mapNotNull { it.truckType }.forEach { add(it) }
            state.trucker.settings.vehicles.forEach { add(it.type) }
        }
        val totalTypes = TruckType.values().size

        return listOf(
            BadgeProgress(
                id = BadgeId.FIRST_TRIP,
                unlocked = trips.isNotEmpty(),
                progressFraction = if (trips.isNotEmpty()) 1f else 0f,
                progressLabel = if (trips.isNotEmpty()) "1/1" else "0/1"
            ),
            BadgeProgress(
                id = BadgeId.KM_1000,
                unlocked = totalKm >= 1000.0,
                progressFraction = (totalKm / 1000.0).toFloat().coerceIn(0f, 1f),
                progressLabel = "${totalKm.roundToInt().coerceAtMost(1000)}/1,000 km"
            ),
            BadgeProgress(
                id = BadgeId.KM_10000,
                unlocked = totalKm >= 10_000.0,
                progressFraction = (totalKm / 10_000.0).toFloat().coerceIn(0f, 1f),
                progressLabel = "${totalKm.roundToInt().coerceAtMost(10000)}/10,000 km"
            ),
            BadgeProgress(
                id = BadgeId.STREAK_7,
                unlocked = streak >= 7,
                progressFraction = (streak / 7f).coerceIn(0f, 1f),
                progressLabel = "${streak.coerceAtMost(7)}/7d"
            ),
            BadgeProgress(
                id = BadgeId.FIRST_PAYSLIP,
                unlocked = audits >= 1,
                progressFraction = if (audits >= 1) 1f else 0f,
                progressLabel = if (audits >= 1) "1/1" else "0/1"
            ),
            BadgeProgress(
                id = BadgeId.ALL_TRUCK_TYPES,
                unlocked = typesUsed.size >= totalTypes,
                progressFraction = (typesUsed.size.toFloat() / totalTypes).coerceIn(0f, 1f),
                progressLabel = "${typesUsed.size}/$totalTypes"
            )
        )
    }

    fun newlyUnlocked(previous: List<BadgeProgress>, current: List<BadgeProgress>): List<BadgeProgress> {
        val prevUnlocked = previous.filter { it.unlocked }.map { it.id }.toSet()
        return current.filter { it.unlocked && it.id !in prevUnlocked }
    }
}
