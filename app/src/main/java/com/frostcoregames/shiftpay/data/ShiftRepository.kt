package com.frostcoregames.shiftpay.data

import android.content.Context
import com.frostcoregames.shiftpay.domain.*
import com.frostcoregames.shiftpay.trucker.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

class ShiftRepository(context: Context?) {
    private val dataFile = File(context?.filesDir ?: File("."), "shiftpay_state_v1.json")

    fun load(): AppStateData = synchronized(LOCK) { loadLocked() }

    private fun loadLocked(): AppStateData {
        if (!dataFile.exists()) return AppStateData()
        return try {
            val raw = dataFile.readText(Charsets.UTF_8)
            parseState(JSONObject(raw))
        } catch (_: Exception) {
            // Never destroy unreadable data: keep a copy before starting fresh
            try {
                dataFile.copyTo(File(dataFile.parentFile, "shiftpay_state_unreadable_" + System.currentTimeMillis() + ".json"), overwrite = true)
            } catch (_: Exception) {
            }
            AppStateData()
        }
    }

    fun save(state: AppStateData) = synchronized(LOCK) { saveLocked(state) }

    private fun saveLocked(state: AppStateData) {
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

    internal fun serializeState(s: AppStateData): JSONObject = JSONObject().apply {
        put("onboardingCompleted", s.onboardingCompleted)
        put("currencyCode", s.currencyCode)
        put("themePreference", s.themePreference.name)
        put("weeklyGoalCents", s.weeklyGoalCents)
        put("activeJobId", s.activeJobId)
        put("pdfUnlockUntilEpochMillis", s.pdfUnlockUntilEpochMillis)
        put("savedShiftCountForAds", s.savedShiftCountForAds)

        put("trucker", serializeTrucker(s.trucker))

        put("profile", JSONObject().apply {
            val p = s.profile
            put("languageTag", p.languageTag)
            if (p.ageRange != null) put("ageRange", p.ageRange.name)
            put("countryCode", p.countryCode)
            put("dataConsent", p.dataConsent.name)
            put("anonymousId", p.anonymousId)
            put("lastWeeklyStatsSentWeek", p.lastWeeklyStatsSentWeek)
            put("profileSetupCompleted", p.profileSetupCompleted)
            put("lastWeeklyCardPromptWeek", p.lastWeeklyCardPromptWeek)
        })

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

    internal fun parseState(o: JSONObject): AppStateData {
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
            savedShiftCountForAds = o.optInt("savedShiftCountForAds", 0),
            trucker = parseTrucker(o),
            profile = parseProfile(o)
        )
    }

    private fun parseProfile(root: JSONObject): UserProfile {
        val o = root.optJSONObject("profile") ?: return UserProfile()
        val age = o.optString("ageRange", "").takeIf { it.isNotEmpty() }?.let { n ->
            try { AgeRange.valueOf(n) } catch (_: Exception) { null }
        }
        return UserProfile(
            languageTag = o.optString("languageTag", ""),
            ageRange = age,
            countryCode = o.optString("countryCode", ""),
            dataConsent = enumOr(o.optString("dataConsent"), DataConsent.NOT_ASKED),
            anonymousId = o.optString("anonymousId", ""),
            lastWeeklyStatsSentWeek = o.optString("lastWeeklyStatsSentWeek", ""),
            profileSetupCompleted = o.optBoolean("profileSetupCompleted", false),
            lastWeeklyCardPromptWeek = o.optString("lastWeeklyCardPromptWeek", "")
        )
    }

    private fun serializeTrucker(t: TruckerData): JSONObject = JSONObject().apply {
        put("setupCompleted", t.setupCompleted)
        put("mode", t.mode.name)
        put("settings", JSONObject().apply {
            val s = t.settings
            put("payMode", s.payMode.name)
            put("ratePerKm", s.ratePerKm)
            put("ratePerLoad", s.ratePerLoad)
            put("percentOfLoad", s.percentOfLoad)
            put("hourlyRate", s.hourlyRate)
            put("perDiemPerDay", s.perDiemPerDay)
            put("perDiemInternational", s.perDiemInternational)
            put("detentionFreeMinutes", s.detentionFreeMinutes)
            put("detentionRatePerHour", s.detentionRatePerHour)
            put("distanceUnit", s.distanceUnit.name)
            put("ruleSet", s.ruleSet.name)
            put("breakRemindersEnabled", s.breakRemindersEnabled)
            put("dailyLogReminderEnabled", s.dailyLogReminderEnabled)
            put("dailyLogReminderHour", s.dailyLogReminderHour)
            put("dailyLogReminderMinute", s.dailyLogReminderMinute)
            put("streakAtRiskEnabled", s.streakAtRiskEnabled)
            put("weeklySummaryEnabled", s.weeklySummaryEnabled)
            put("longShiftAlertEnabled", s.longShiftAlertEnabled)
            put("longShiftThresholdHours", s.longShiftThresholdHours)
            put("region", s.region.name)
            put("trackCashAdvances", s.trackCashAdvances)
            put("customDailyDrivingHours", s.customDailyDrivingHours)
            put("customContinuousDrivingHours", s.customContinuousDrivingHours)
            put("customBreakMinutes", s.customBreakMinutes)
            put("customWeeklyDrivingHours", s.customWeeklyDrivingHours)
            put("activeVehicleId", s.activeVehicleId)
            put("vehicles", JSONArray().apply {
                s.vehicles.forEach { v ->
                    put(JSONObject().apply {
                        put("id", v.id)
                        put("name", v.name)
                        put("type", v.type.name)
                    })
                }
            })
            put("extraRates", JSONObject().apply {
                val r = s.extraRates
                put("tarpRate", r.tarpRate)
                put("hazmatPercent", r.hazmatPercent)
                put("reeferRatePerHour", r.reeferRatePerHour)
                put("preCoolPay", r.preCoolPay)
                put("payPerDrop", r.payPerDrop)
                put("payPerMove", r.payPerMove)
                put("portRatePerHour", r.portRatePerHour)
                put("payPerCar", r.payPerCar)
                put("payPerTonne", r.payPerTonne)
            })
        })
        if (t.activeDrive != null) {
            put("activeDrive", JSONObject().apply {
                put("status", t.activeDrive.status.name)
                put("sinceEpochMillis", t.activeDrive.sinceEpochMillis)
            })
        }
        put("trips", JSONArray().apply {
            t.trips.forEach { tr ->
                put(JSONObject().apply {
                    put("id", tr.id)
                    put("startEpochMillis", tr.startEpochMillis)
                    put("endEpochMillis", tr.endEpochMillis)
                    put("fromLocation", tr.fromLocation)
                    put("toLocation", tr.toLocation)
                    put("loadNumber", tr.loadNumber)
                    put("distanceKm", tr.distanceKm)
                    put("payMode", tr.payMode.name)
                    put("rateValue", tr.rateValue)
                    put("percentValue", tr.percentValue)
                    put("detentionMinutes", tr.detentionMinutes)
                    put("nationalDaysAway", tr.nationalDaysAway)
                    put("internationalDaysAway", tr.internationalDaysAway)
                    put("notes", tr.notes)
                    if (tr.vehicleId.isNotEmpty()) put("vehicleId", tr.vehicleId)
                    if (tr.truckType != null) put("truckType", tr.truckType.name)
                    if (!tr.extras.isEmpty || tr.extras != TripExtras()) {
                        val x = tr.extras
                        put("extras", JSONObject().apply {
                            put("tarpCount", x.tarpCount)
                            put("tarpRate", x.tarpRate)
                            put("hazmatPercent", x.hazmatPercent)
                            put("reeferHours", x.reeferHours)
                            put("reeferLitres", x.reeferLitres)
                            put("reeferRatePerHour", x.reeferRatePerHour)
                            put("preCool", x.preCool)
                            put("preCoolPay", x.preCoolPay)
                            put("tempNote", x.tempNote)
                            put("drops", x.drops)
                            put("payPerDrop", x.payPerDrop)
                            put("moves", x.moves)
                            put("payPerMove", x.payPerMove)
                            put("portWaitMinutes", x.portWaitMinutes)
                            put("portFreeMinutes", x.portFreeMinutes)
                            put("portRatePerHour", x.portRatePerHour)
                            put("cars", x.cars)
                            put("payPerCar", x.payPerCar)
                            put("tonnes", x.tonnes)
                            put("payPerTonne", x.payPerTonne)
                            put("loadWeightTonnes", x.loadWeightTonnes)
                        })
                    }
                })
            }
        })
        put("expenses", JSONArray().apply {
            t.expenses.forEach { e ->
                put(JSONObject().apply {
                    put("id", e.id)
                    put("epochMillis", e.epochMillis)
                    put("category", e.category.name)
                    put("amountCents", e.amountCents)
                    if (e.tripId != null) put("tripId", e.tripId)
                    put("note", e.note)
                    put("kind", e.kind.name)
                })
            }
        })
        put("driveSegments", JSONArray().apply {
            t.driveSegments.forEach { d ->
                put(JSONObject().apply {
                    put("id", d.id)
                    put("status", d.status.name)
                    put("startEpochMillis", d.startEpochMillis)
                    put("endEpochMillis", d.endEpochMillis)
                })
            }
        })
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, fallback: E): E =
        try {
            if (name.isNullOrEmpty()) fallback else java.lang.Enum.valueOf(E::class.java, name)
        } catch (_: Exception) {
            fallback
        }

    /**
     * v1.0 saves have no "trucker" object. Existing v1.0 users (onboarding already done)
     * keep the classic shift screens until they choose the trucker edition.
     */
    private fun parseTrucker(root: JSONObject): TruckerData {
        val o = root.optJSONObject("trucker")
        if (o == null) {
            val legacyUser = root.optBoolean("onboardingCompleted", false)
            return TruckerData(
                setupCompleted = false,
                mode = if (legacyUser) AppMode.SHIFTS else AppMode.TRUCKER
            )
        }
        val so = o.optJSONObject("settings")
        val d = TruckerSettings()
        val settings = if (so == null) d else TruckerSettings(
            payMode = enumOr(so.optString("payMode"), d.payMode),
            ratePerKm = so.optDouble("ratePerKm", d.ratePerKm),
            ratePerLoad = so.optDouble("ratePerLoad", d.ratePerLoad),
            percentOfLoad = so.optDouble("percentOfLoad", d.percentOfLoad),
            hourlyRate = so.optDouble("hourlyRate", d.hourlyRate),
            perDiemPerDay = so.optDouble("perDiemPerDay", d.perDiemPerDay),
            perDiemInternational = so.optDouble("perDiemInternational", d.perDiemInternational),
            detentionFreeMinutes = so.optInt("detentionFreeMinutes", d.detentionFreeMinutes),
            detentionRatePerHour = so.optDouble("detentionRatePerHour", d.detentionRatePerHour),
            distanceUnit = enumOr(so.optString("distanceUnit"), d.distanceUnit),
            ruleSet = enumOr(so.optString("ruleSet"), d.ruleSet),
            breakRemindersEnabled = so.optBoolean("breakRemindersEnabled", d.breakRemindersEnabled),
            dailyLogReminderEnabled = so.optBoolean("dailyLogReminderEnabled", d.dailyLogReminderEnabled),
            dailyLogReminderHour = so.optInt("dailyLogReminderHour", d.dailyLogReminderHour).coerceIn(0, 23),
            dailyLogReminderMinute = so.optInt("dailyLogReminderMinute", d.dailyLogReminderMinute).coerceIn(0, 59),
            streakAtRiskEnabled = so.optBoolean("streakAtRiskEnabled", d.streakAtRiskEnabled),
            weeklySummaryEnabled = so.optBoolean("weeklySummaryEnabled", d.weeklySummaryEnabled),
            longShiftAlertEnabled = so.optBoolean("longShiftAlertEnabled", d.longShiftAlertEnabled),
            longShiftThresholdHours = so.optInt("longShiftThresholdHours", d.longShiftThresholdHours).coerceIn(4, 24),
            region = enumOr(so.optString("region"), d.region),
            trackCashAdvances = so.optBoolean("trackCashAdvances", d.trackCashAdvances),
            customDailyDrivingHours = so.optDouble("customDailyDrivingHours", d.customDailyDrivingHours),
            customContinuousDrivingHours = so.optDouble("customContinuousDrivingHours", d.customContinuousDrivingHours),
            customBreakMinutes = so.optInt("customBreakMinutes", d.customBreakMinutes),
            customWeeklyDrivingHours = so.optDouble("customWeeklyDrivingHours", d.customWeeklyDrivingHours),
            vehicles = parseVehicles(so),
            activeVehicleId = so.optString("activeVehicleId", ""),
            extraRates = parseExtraRates(so.optJSONObject("extraRates"))
        )
        val ad = o.optJSONObject("activeDrive")?.let {
            ActiveDrive(
                status = enumOr(it.optString("status"), DriveStatus.DRIVING),
                sinceEpochMillis = it.optLong("sinceEpochMillis", System.currentTimeMillis())
            )
        }
        val trips = mutableListOf<TripEntry>()
        o.optJSONArray("trips")?.let { arr ->
            for (i in 0 until arr.length()) {
                val t = arr.getJSONObject(i)
                trips.add(
                    TripEntry(
                        id = t.optString("id", UUID.randomUUID().toString()),
                        startEpochMillis = t.optLong("startEpochMillis"),
                        endEpochMillis = t.optLong("endEpochMillis"),
                        fromLocation = t.optString("fromLocation", ""),
                        toLocation = t.optString("toLocation", ""),
                        loadNumber = t.optString("loadNumber", ""),
                        distanceKm = t.optDouble("distanceKm", 0.0),
                        payMode = enumOr(t.optString("payMode"), TripPayMode.PER_DISTANCE),
                        rateValue = t.optDouble("rateValue", 0.0),
                        percentValue = t.optDouble("percentValue", 0.0),
                        detentionMinutes = t.optInt("detentionMinutes", 0),
                        nationalDaysAway = t.optInt("nationalDaysAway", 0),
                        internationalDaysAway = t.optInt("internationalDaysAway", 0),
                        notes = t.optString("notes", ""),
                        vehicleId = t.optString("vehicleId", ""),
                        truckType = TruckType.parse(t.optString("truckType", "")),
                        extras = parseExtras(t.optJSONObject("extras"))
                    )
                )
            }
        }
        val expenses = mutableListOf<ExpenseEntry>()
        o.optJSONArray("expenses")?.let { arr ->
            for (i in 0 until arr.length()) {
                val e = arr.getJSONObject(i)
                expenses.add(
                    ExpenseEntry(
                        id = e.optString("id", UUID.randomUUID().toString()),
                        epochMillis = e.optLong("epochMillis"),
                        category = enumOr(e.optString("category"), ExpenseCategory.OTHER),
                        amountCents = e.optLong("amountCents", 0L),
                        tripId = if (e.has("tripId")) e.optString("tripId") else null,
                        note = e.optString("note", ""),
                        kind = enumOr(e.optString("kind"), AdvanceKind.EXPENSE)
                    )
                )
            }
        }
        val drives = mutableListOf<DriveSegment>()
        o.optJSONArray("driveSegments")?.let { arr ->
            for (i in 0 until arr.length()) {
                val s = arr.getJSONObject(i)
                drives.add(
                    DriveSegment(
                        id = s.optString("id", UUID.randomUUID().toString()),
                        status = enumOr(s.optString("status"), DriveStatus.DRIVING),
                        startEpochMillis = s.optLong("startEpochMillis"),
                        endEpochMillis = s.optLong("endEpochMillis")
                    )
                )
            }
        }
        return TruckerData(
            setupCompleted = o.optBoolean("setupCompleted", false),
            mode = enumOr(o.optString("mode"), AppMode.TRUCKER),
            settings = settings,
            trips = trips,
            expenses = expenses,
            driveSegments = drives,
            activeDrive = ad
        )
    }

    private fun num(o: JSONObject, key: String): Double {
        val v = o.optDouble(key, 0.0)
        return if (v.isNaN() || v.isInfinite()) 0.0 else v
    }

    private fun parseVehicles(so: JSONObject): List<TruckVehicle> {
        val out = mutableListOf<TruckVehicle>()
        so.optJSONArray("vehicles")?.let { arr ->
            for (i in 0 until arr.length()) {
                val v = arr.optJSONObject(i) ?: continue
                out.add(
                    TruckVehicle(
                        id = v.optString("id", UUID.randomUUID().toString()),
                        name = v.optString("name", ""),
                        type = TruckType.parse(v.optString("type", "")) ?: TruckType.OTHER
                    )
                )
            }
        }
        return out
    }

    private fun parseExtraRates(o: JSONObject?): TruckExtraRates {
        if (o == null) return TruckExtraRates()
        return TruckExtraRates(
            tarpRate = num(o, "tarpRate"),
            hazmatPercent = num(o, "hazmatPercent"),
            reeferRatePerHour = num(o, "reeferRatePerHour"),
            preCoolPay = num(o, "preCoolPay"),
            payPerDrop = num(o, "payPerDrop"),
            payPerMove = num(o, "payPerMove"),
            portRatePerHour = num(o, "portRatePerHour"),
            payPerCar = num(o, "payPerCar"),
            payPerTonne = num(o, "payPerTonne")
        )
    }

    private fun parseExtras(o: JSONObject?): TripExtras {
        if (o == null) return TripExtras()
        return TripExtras(
            tarpCount = o.optInt("tarpCount", 0),
            tarpRate = num(o, "tarpRate"),
            hazmatPercent = num(o, "hazmatPercent"),
            reeferHours = num(o, "reeferHours"),
            reeferLitres = num(o, "reeferLitres"),
            reeferRatePerHour = num(o, "reeferRatePerHour"),
            preCool = o.optBoolean("preCool", false),
            preCoolPay = num(o, "preCoolPay"),
            tempNote = o.optString("tempNote", ""),
            drops = o.optInt("drops", 0),
            payPerDrop = num(o, "payPerDrop"),
            moves = o.optInt("moves", 0),
            payPerMove = num(o, "payPerMove"),
            portWaitMinutes = o.optInt("portWaitMinutes", 0),
            portFreeMinutes = o.optInt("portFreeMinutes", 0),
            portRatePerHour = num(o, "portRatePerHour"),
            cars = o.optInt("cars", 0),
            payPerCar = num(o, "payPerCar"),
            tonnes = num(o, "tonnes"),
            payPerTonne = num(o, "payPerTonne"),
            loadWeightTonnes = num(o, "loadWeightTonnes")
        )
    }

    companion object {
        /** Serializes file access between the UI and widget/voice actions. */
        val LOCK = Any()
        fun parseStateJson(raw: String): AppStateData = ShiftRepository(null).parseState(JSONObject(raw))
        fun serializeStateJson(state: AppStateData): String = ShiftRepository(null).serializeState(state).toString()
    }
}
