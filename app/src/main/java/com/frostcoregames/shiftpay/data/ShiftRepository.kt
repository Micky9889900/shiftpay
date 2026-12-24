package com.frostcoregames.shiftpay.data

import android.content.Context
import com.frostcoregames.shiftpay.domain.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class ShiftRepository(context: Context) {
    private val dataFile = File(context.filesDir, "shiftpay_state_v1.json")

    fun load(): AppStateData {
        if (!dataFile.exists()) return AppStateData()
        return try {
            val raw = dataFile.readText(Charsets.UTF_8)
            parseState(JSONObject(raw))
        } catch (_: Exception) {
            AppStateData()
        }
    }

    fun save(state: AppStateData) {
        try {
            val json = serializeState(state).toString()
            val tmp = File(dataFile.parentFile, "shiftpay_state_v1.tmp")
            tmp.writeText(json, Charsets.UTF_8)
            if (!tmp.renameTo(dataFile)) {
                dataFile.writeText(json, Charsets.UTF_8)
            }
        } catch (_: Exception) {
            // Keep app resilient on storage pressure
        }
    }

    private fun serializeState(s: AppStateData): JSONObject = JSONObject().apply {
        put("onboardingCompleted", s.onboardingCompleted)
        put("currencyCode", s.currencyCode)
        put("themePreference", s.themePreference.name)
        put("weeklyGoalCents", s.weeklyGoalCents)
        put("activeJobId", s.activeJobId)
        put("pdfUnlockUntilEpochMillis", s.pdfUnlockUntilEpochMillis)
        put("savedShiftCountForAds", s.savedShiftCountForAds)

        put("jobs", JSONArray().apply {
            s.jobs.forEach { j ->
                put(JSONObject().apply {
                    put("id", j.id)
                    put("jobName", j.jobName)
                    put("baseHourlyRate", j.baseHourlyRate)
                    put("dailyOvertimeAfterHours", j.dailyOvertimeAfterHours)
                    put("weeklyOvertimeAfterHours", j.weeklyOvertimeAfterHours)
                    put("overtimeMultiplier", j.overtimeMultiplier)
                    put("nightStartHour", j.nightStartHour)
                    put("nightEndHour", j.nightEndHour)
                    put("nightPremiumPercent", j.nightPremiumPercent)
                    put("weekendPremiumPercent", j.weekendPremiumPercent)
                    put("holidayPremiumPercent", j.holidayPremiumPercent)
                    put("defaultBreakMinutes", j.defaultBreakMinutes)
                })
            }
        })

        if (s.activeShift != null) {
            put("activeShift", JSONObject().apply {
                put("jobId", s.activeShift.jobId)
                put("startEpochMillis", s.activeShift.startEpochMillis)
                put("isOnBreak", s.activeShift.isOnBreak)
                if (s.activeShift.breakStartEpochMillis != null) {
                    put("breakStartEpochMillis", s.activeShift.breakStartEpochMillis)
                }
                put("accumulatedBreakMillis", s.activeShift.accumulatedBreakMillis)
                put("isHoliday", s.activeShift.isHoliday)
                put("notes", s.activeShift.notes)
            })
        }

        put("shifts", JSONArray().apply {
            s.shifts.forEach { sh ->
                put(JSONObject().apply {
                    put("id", sh.id)
                    put("jobId", sh.jobId)
                    put("startEpochMillis", sh.startEpochMillis)
                    put("endEpochMillis", sh.endEpochMillis)
                    put("breakMinutes", sh.breakMinutes)
                    put("isHoliday", sh.isHoliday)
                    put("notes", sh.notes)
                })
            }
        })

        put("payslipAudits", JSONArray().apply {
            s.payslipAudits.forEach { a ->
                put(JSONObject().apply {
                    put("id", a.id)
                    put("periodLabel", a.periodLabel)
                    put("periodStartEpochMillis", a.periodStartEpochMillis)
                    put("periodEndEpochMillis", a.periodEndEpochMillis)
                    put("expectedCents", a.expectedCents)
                    put("employerPaidCents", a.employerPaidCents)
                    put("taxDeductionPercent", a.taxDeductionPercent)
                    put("checkedAtEpochMillis", a.checkedAtEpochMillis)
                })
            }
        })
    }

    private fun parseState(o: JSONObject): AppStateData {
        val jobsArr = o.optJSONArray("jobs")
        val jobs = mutableListOf<PayRule>()
        if (jobsArr != null) {
            for (i in 0 until jobsArr.length()) {
                val j = jobsArr.getJSONObject(i)
                jobs.add(
                    PayRule(
                        id = j.optString("id", "default-job"),
                        jobName = j.optString("jobName", "Main Job"),
                        baseHourlyRate = j.optDouble("baseHourlyRate", 8.50),
                        dailyOvertimeAfterHours = j.optDouble("dailyOvertimeAfterHours", 8.0),
                        weeklyOvertimeAfterHours = j.optDouble("weeklyOvertimeAfterHours", 40.0),
                        overtimeMultiplier = j.optDouble("overtimeMultiplier", 1.5),
                        nightStartHour = j.optInt("nightStartHour", 22),
                        nightEndHour = j.optInt("nightEndHour", 6),
                        nightPremiumPercent = j.optDouble("nightPremiumPercent", 25.0),
                        weekendPremiumPercent = j.optDouble("weekendPremiumPercent", 25.0),
                        holidayPremiumPercent = j.optDouble("holidayPremiumPercent", 100.0),
                        defaultBreakMinutes = j.optInt("defaultBreakMinutes", 30)
                    )
                )
            }
        }
        val finalJobs = jobs.ifEmpty { listOf(PayRule(id = "default-job", jobName = "Main Shift Job")) }

        val activeShiftObj = o.optJSONObject("activeShift")
        val activeShift = activeShiftObj?.let {
            ActiveShift(
                jobId = it.optString("jobId", finalJobs.first().id),
                startEpochMillis = it.optLong("startEpochMillis", System.currentTimeMillis()),
                isOnBreak = it.optBoolean("isOnBreak", false),
                breakStartEpochMillis = if (it.has("breakStartEpochMillis")) it.optLong("breakStartEpochMillis") else null,
                accumulatedBreakMillis = it.optLong("accumulatedBreakMillis", 0L),
                isHoliday = it.optBoolean("isHoliday", false),
                notes = it.optString("notes", "")
            )
        }

        val shiftsArr = o.optJSONArray("shifts")
        val shifts = mutableListOf<ShiftEntry>()
        if (shiftsArr != null) {
            for (i in 0 until shiftsArr.length()) {
                val sh = shiftsArr.getJSONObject(i)
                shifts.add(
                    ShiftEntry(
                        id = sh.optString("id"),
                        jobId = sh.optString("jobId", finalJobs.first().id),
                        startEpochMillis = sh.optLong("startEpochMillis"),
                        endEpochMillis = sh.optLong("endEpochMillis"),
                        breakMinutes = sh.optInt("breakMinutes", 0),
                        isHoliday = sh.optBoolean("isHoliday", false),
                        notes = sh.optString("notes", "")
                    )
                )
            }
        }

        val auditsArr = o.optJSONArray("payslipAudits")
        val audits = mutableListOf<PayslipAuditRecord>()
        if (auditsArr != null) {
            for (i in 0 until auditsArr.length()) {
                val a = auditsArr.getJSONObject(i)
                audits.add(
                    PayslipAuditRecord(
                        id = a.optString("id"),
                        periodLabel = a.optString("periodLabel"),
                        periodStartEpochMillis = a.optLong("periodStartEpochMillis"),
                        periodEndEpochMillis = a.optLong("periodEndEpochMillis"),
                        expectedCents = a.optLong("expectedCents"),
                        employerPaidCents = a.optLong("employerPaidCents"),
                        taxDeductionPercent = a.optDouble("taxDeductionPercent", 0.0),
                        checkedAtEpochMillis = a.optLong("checkedAtEpochMillis")
                    )
                )
            }
        }

        val theme = try {
            ThemePreference.valueOf(o.optString("themePreference", "DARK"))
        } catch (_: Exception) {
            ThemePreference.DARK
        }

        return AppStateData(
            onboardingCompleted = o.optBoolean("onboardingCompleted", false),
            currencyCode = o.optString("currencyCode", "EUR"),
            themePreference = theme,
            weeklyGoalCents = o.optLong("weeklyGoalCents", 35000L),
            jobs = finalJobs,
            activeJobId = o.optString("activeJobId", finalJobs.first().id),
            activeShift = activeShift,
            shifts = shifts,
            payslipAudits = audits,
            pdfUnlockUntilEpochMillis = o.optLong("pdfUnlockUntilEpochMillis", 0L),
            savedShiftCountForAds = o.optInt("savedShiftCountForAds", 0)
        )
    }
}
