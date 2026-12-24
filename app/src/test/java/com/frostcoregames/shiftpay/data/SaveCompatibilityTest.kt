package com.frostcoregames.shiftpay.data

import com.frostcoregames.shiftpay.domain.*
import com.frostcoregames.shiftpay.trucker.*
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SaveCompatibilityTest {

    private val v10Save = """
    {
      "onboardingCompleted": true,
      "currencyCode": "EUR",
      "themePreference": "DARK",
      "weeklyGoalCents": 35000,
      "activeJobId": "default-job",
      "pdfUnlockUntilEpochMillis": 0,
      "savedShiftCountForAds": 3,
      "jobs": [{"id":"default-job","jobName":"Warehouse","baseHourlyRate":9.0,"dailyOvertimeAfterHours":8.0,
        "weeklyOvertimeAfterHours":40.0,"overtimeMultiplier":1.5,"nightStartHour":22,"nightEndHour":6,
        "nightPremiumPercent":25.0,"weekendPremiumPercent":25.0,"holidayPremiumPercent":100.0,"defaultBreakMinutes":30}],
      "activeShift": {"jobId":"default-job","startEpochMillis":1798000000000,"isOnBreak":false,"accumulatedBreakMillis":0,"isHoliday":false,"notes":""},
      "shifts": [
        {"id":"a","jobId":"default-job","startEpochMillis":1797900000000,"endEpochMillis":1797930000000,"breakMinutes":30,"isHoliday":false,"notes":"night"},
        {"id":"b","jobId":"default-job","startEpochMillis":1797986400000,"endEpochMillis":1798016400000,"breakMinutes":30,"isHoliday":true,"notes":""}
      ],
      "payslipAudits": [{"id":"p","periodLabel":"This Month","periodStartEpochMillis":1,"periodEndEpochMillis":2,"expectedCents":100000,"employerPaidCents":95000,"taxDeductionPercent":0.0,"checkedAtEpochMillis":3}]
    }
    """.trimIndent()

    @Test fun v10SaveLoadsWithAllData() {
        val s = ShiftRepository.parseStateJson(v10Save)
        assertTrue(s.onboardingCompleted)
        assertEquals(2, s.shifts.size)
        assertEquals("night", s.shifts[0].notes)
        assertEquals(9.0, s.jobs[0].baseHourlyRate, 0.0)
        assertEquals(1, s.payslipAudits.size)
        assertEquals(1798000000000, s.activeShift!!.startEpochMillis)
        assertEquals(3, s.savedShiftCountForAds)
    }

    @Test fun v10UserKeepsClassicShiftScreensUntilChoosing() {
        val s = ShiftRepository.parseStateJson(v10Save)
        assertEquals(AppMode.SHIFTS, s.trucker.mode)
        assertFalse(s.trucker.setupCompleted)
        assertEquals(DataConsent.NOT_ASKED, s.profile.dataConsent)
    }

    @Test fun freshInstallDefaultsToTruckerSetup() {
        val s = ShiftRepository.parseStateJson("{}")
        assertEquals(AppMode.TRUCKER, s.trucker.mode)
        assertFalse(s.onboardingCompleted)
    }

    @Test fun v11DataRoundTrips() {
        val state = AppStateData(
            onboardingCompleted = true,
            currencyCode = "MAD",
            shifts = listOf(ShiftEntry(id = "s", jobId = "default-job", startEpochMillis = 10, endEpochMillis = 20)),
            trucker = TruckerData(
                setupCompleted = true,
                mode = AppMode.TRUCKER,
                settings = TruckerSettings(region = TruckerRegion.AFRICA, payMode = TripPayMode.PER_LOAD, ruleSet = HoursRuleSet.NONE, trackCashAdvances = true, distanceUnit = DistanceUnit.KM),
                trips = listOf(TripEntry(id = "t", startEpochMillis = 100, endEpochMillis = 200, fromLocation = "Tanger", toLocation = "Casablanca", loadNumber = "L-9", distanceKm = 340.0, payMode = TripPayMode.PER_LOAD, rateValue = 800.0, detentionMinutes = 45, nationalDaysAway = 1)),
                expenses = listOf(
                    ExpenseEntry(id = "e", epochMillis = 150, category = ExpenseCategory.FUEL, amountCents = 12345),
                    ExpenseEntry(id = "adv", epochMillis = 120, amountCents = 50000, kind = AdvanceKind.ADVANCE)
                ),
                driveSegments = listOf(DriveSegment(id = "d", status = DriveStatus.DRIVING, startEpochMillis = 100, endEpochMillis = 160)),
                activeDrive = ActiveDrive(DriveStatus.BREAK, 160)
            ),
            profile = UserProfile(languageTag = "ar", ageRange = AgeRange.A35_44, countryCode = "MA", dataConsent = DataConsent.GRANTED, anonymousId = "anon-1", profileSetupCompleted = true)
        )
        val json = ShiftRepository.serializeStateJson(state)
        val back = ShiftRepository.parseStateJson(json)
        assertEquals(state.shifts, back.shifts)
        assertEquals(state.trucker, back.trucker)
        assertEquals(state.profile, back.profile)
        assertEquals("MAD", back.currencyCode)
        // sanity: valid JSON
        JSONObject(json)
    }
}
