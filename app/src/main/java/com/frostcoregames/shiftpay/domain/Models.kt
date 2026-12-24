package com.frostcoregames.shiftpay.domain

import com.frostcoregames.shiftpay.trucker.TruckerData
import java.util.UUID

enum class ThemePreference {
    DARK, LIGHT, SYSTEM
}

data class CurrencyOption(
    val code: String,
    val symbol: String,
    val name: String
)

object Currencies {
    val ALL = listOf(
        CurrencyOption("EUR", "€", "Euro"),
        CurrencyOption("USD", "$", "US Dollar"),
        CurrencyOption("GBP", "£", "British Pound"),
        CurrencyOption("CHF", "CHF ", "Swiss Franc"),
        CurrencyOption("NOK", "kr ", "Norwegian Krone"),
        CurrencyOption("SEK", "kr ", "Swedish Krona"),
        CurrencyOption("PLN", "zł", "Polish Zloty"),
        CurrencyOption("BRL", "R$", "Brazilian Real"),
        CurrencyOption("CAD", "CA$", "Canadian Dollar"),
        CurrencyOption("AUD", "A$", "Australian Dollar"),
        CurrencyOption("MAD", "DH ", "Moroccan Dirham"),
        CurrencyOption("SAR", "SAR ", "Saudi Riyal"),
        CurrencyOption("AED", "AED ", "UAE Dirham"),
        CurrencyOption("ZAR", "R ", "South African Rand"),
        CurrencyOption("NGN", "₦", "Nigerian Naira"),
        CurrencyOption("KES", "KSh ", "Kenyan Shilling"),
        CurrencyOption("MXN", "MX$", "Mexican Peso")
    )

    fun byCode(code: String): CurrencyOption = ALL.firstOrNull { it.code == code } ?: ALL.first()
}

data class PayRule(
    val id: String = UUID.randomUUID().toString(),
    val jobName: String = "Main Job",
    val baseHourlyRate: Double = 8.50,
    val dailyOvertimeAfterHours: Double = 8.0,
    val weeklyOvertimeAfterHours: Double = 40.0,
    val overtimeMultiplier: Double = 1.5,
    val nightStartHour: Int = 22,
    val nightEndHour: Int = 6,
    val nightPremiumPercent: Double = 25.0,
    val weekendPremiumPercent: Double = 25.0,
    val holidayPremiumPercent: Double = 100.0,
    val defaultBreakMinutes: Int = 30
)

data class ShiftEntry(
    val id: String = UUID.randomUUID().toString(),
    val jobId: String,
    val startEpochMillis: Long,
    val endEpochMillis: Long,
    val breakMinutes: Int = 0,
    val isHoliday: Boolean = false,
    val notes: String = ""
)

data class ActiveShift(
    val jobId: String,
    val startEpochMillis: Long,
    val isOnBreak: Boolean = false,
    val breakStartEpochMillis: Long? = null,
    val accumulatedBreakMillis: Long = 0L,
    val isHoliday: Boolean = false,
    val notes: String = ""
)

data class PayslipAuditRecord(
    val id: String = UUID.randomUUID().toString(),
    val periodLabel: String,
    val periodStartEpochMillis: Long,
    val periodEndEpochMillis: Long,
    val expectedCents: Long,
    val employerPaidCents: Long,
    val taxDeductionPercent: Double = 0.0,
    val checkedAtEpochMillis: Long = System.currentTimeMillis()
) {
    val differenceCents: Long get() = employerPaidCents - expectedCents
}

data class ShiftPayBreakdown(
    val totalWorkedMinutes: Int,
    val regularMinutes: Int,
    val overtimeMinutes: Int,
    val nightMinutes: Int,
    val weekendMinutes: Int,
    val holidayMinutes: Int,
    val basePayCents: Long,
    val overtimePremiumCents: Long,
    val nightPremiumCents: Long,
    val weekendHolidayPremiumCents: Long
) {
    val totalPayCents: Long
        get() = basePayCents + overtimePremiumCents + nightPremiumCents + weekendHolidayPremiumCents

    val totalHours: Double get() = totalWorkedMinutes / 60.0
    val overtimeHours: Double get() = overtimeMinutes / 60.0
    val nightHours: Double get() = nightMinutes / 60.0
    val effectiveHourlyRate: Double
        get() = if (totalWorkedMinutes > 0) (totalPayCents / 100.0) / (totalWorkedMinutes / 60.0) else 0.0
}

data class PeriodSummary(
    val shiftCount: Int,
    val totalWorkedMinutes: Int,
    val overtimeMinutes: Int,
    val nightMinutes: Int,
    val basePayCents: Long,
    val overtimePremiumCents: Long,
    val nightPremiumCents: Long,
    val weekendHolidayPremiumCents: Long,
    val totalPayCents: Long
) {
    val totalHours: Double get() = totalWorkedMinutes / 60.0
    val overtimeHours: Double get() = overtimeMinutes / 60.0
    val nightHours: Double get() = nightMinutes / 60.0
    val avgEffectiveRate: Double
        get() = if (totalWorkedMinutes > 0) (totalPayCents / 100.0) / (totalWorkedMinutes / 60.0) else 0.0
}

data class AppStateData(
    val onboardingCompleted: Boolean = false,
    val currencyCode: String = "EUR",
    val themePreference: ThemePreference = ThemePreference.DARK,
    val weeklyGoalCents: Long = 35000L, // €350.00 default
    val jobs: List<PayRule> = listOf(PayRule(id = "default-job", jobName = "Main Shift Job")),
    val activeJobId: String = "default-job",
    val activeShift: ActiveShift? = null,
    val shifts: List<ShiftEntry> = emptyList(),
    val payslipAudits: List<PayslipAuditRecord> = emptyList(),
    val pdfUnlockUntilEpochMillis: Long = 0L,
    val savedShiftCountForAds: Int = 0,
    /** v1.1 trucker edition data (defaults when loading a v1.0 save). */
    val trucker: TruckerData = TruckerData(),
    /** v1.1 language, age range and anonymous-data consent. */
    val profile: UserProfile = UserProfile()
) {
    val activeJob: PayRule
        get() = jobs.firstOrNull { it.id == activeJobId } ?: jobs.firstOrNull() ?: PayRule(id = "default-job")

    fun jobFor(jobId: String): PayRule =
        jobs.firstOrNull { it.id == jobId } ?: activeJob
}
