package com.frostcoregames.shiftpay.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frostcoregames.shiftpay.R
import com.frostcoregames.shiftpay.domain.*
import com.frostcoregames.shiftpay.trucker.TruckerPayCalculator
import com.frostcoregames.shiftpay.ui.theme.LocalShiftColors
import com.frostcoregames.shiftpay.ui.trucker.BackToHomeRow
import com.frostcoregames.shiftpay.ui.trucker.NeonGradientButton
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import kotlin.math.abs
import kotlin.math.roundToLong

private enum class AuditPeriod(val label: String) {
    THIS_MONTH("This Month"),
    LAST_MONTH("Last Month"),
    THIS_WEEK("This Week"),
    LAST_WEEK("Last Week")
}

@Composable
fun PayslipScreen(
    state: AppStateData,
    breakdowns: Map<String, ShiftPayBreakdown>,
    onSaveAudit: (PayslipAuditRecord) -> Unit,
    includeTrucker: Boolean = false,
    onBackToHome: (() -> Unit)? = null,
    onExportAuditReport: (() -> Unit)? = null
) {
    val colors = LocalShiftColors.current
    val currency = Currencies.byCode(state.currencyCode)
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)

    var selectedPeriod by remember { mutableStateOf(AuditPeriod.THIS_MONTH) }
    var employerPaidText by remember { mutableStateOf("") }
    var taxDeductionText by remember { mutableStateOf("0") }
    var lastResult by remember { mutableStateOf<PayslipAuditRecord?>(null) }

    val (startDate, endDate) = remember(selectedPeriod, today) {
        when (selectedPeriod) {
            AuditPeriod.THIS_MONTH -> today.withDayOfMonth(1) to YearMonth.from(today).atEndOfMonth()
            AuditPeriod.LAST_MONTH -> {
                val prev = YearMonth.from(today).minusMonths(1)
                prev.atDay(1) to prev.atEndOfMonth()
            }
            AuditPeriod.THIS_WEEK -> {
                val mon = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                mon to mon.plusDays(6)
            }
            AuditPeriod.LAST_WEEK -> {
                val mon = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(1)
                mon to mon.plusDays(6)
            }
        }
    }

    val startMs = startDate.atStartOfDay(zone).toInstant().toEpochMilli()
    val endMs = endDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L

    val periodShifts = remember(state.shifts, startMs, endMs) {
        state.shifts.filter { it.startEpochMillis in startMs..endMs }
    }
    val summary = remember(periodShifts, breakdowns) {
        PayCalculator.summarize(periodShifts.mapNotNull { breakdowns[it.id] })
    }

    val truckerSummary = remember(state.trucker, startMs, endMs, includeTrucker) {
        if (includeTrucker) TruckerPayCalculator.summarizePeriod(
            state.trucker.trips, state.trucker.expenses, state.trucker.driveSegments, state.trucker.settings, startMs, endMs
        ) else null
    }
    val expectedGrossCents = summary.totalPayCents + (truckerSummary?.grossCents ?: 0L)

    val taxPct = (taxDeductionText.replace(',', '.').toDoubleOrNull() ?: 0.0).coerceIn(0.0, 60.0)
    val expectedAfterTaxCents = (expectedGrossCents * (1.0 - taxPct / 100.0)).roundToLong()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = stringResource(R.string.payslip_title),
            style = MaterialTheme.typography.headlineMedium,
            color = colors.textPrimary
        )

        // Period selector chips
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AuditPeriod.values().forEach { p ->
                val active = p == selectedPeriod
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (active) colors.emerald.copy(alpha = 0.18f) else colors.surface)
                        .border(1.dp, if (active) colors.emerald else colors.border, RoundedCornerShape(12.dp))
                        .clickable { selectedPeriod = p; lastResult = null }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = p.label,
                        color = if (active) colors.emerald else colors.textSecondary,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 11.sp,
                        maxLines = 1
                    )
                }
            }
        }

        // Expected Pay Breakdown Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(colors.surface)
                .border(1.dp, colors.border, RoundedCornerShape(20.dp))
                .padding(18.dp)
        ) {
            Text(stringResource(R.string.expected_pay), color = colors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(
                text = PayCalculator.formatMoney(expectedGrossCents, currency.symbol),
                style = MaterialTheme.typography.displaySmall,
                color = colors.textPrimary
            )
            val truckerOnly = truckerSummary != null && summary.shiftCount == 0
            val subtitleText = when {
                truckerOnly -> {
                    val ts = truckerSummary!!
                    val unit = state.trucker.settings.distanceUnit
                    val distStr = String.format("%,.0f %s", unit.fromKm(ts.distanceKm), unit.label)
                    val base = "${ts.tripCount} trips  •  $distStr"
                    if (ts.drivingMinutes > 0) "$base  •  ${PayCalculator.formatHours(ts.drivingMinutes)} driven" else base
                }
                truckerSummary != null && truckerSummary.tripCount > 0 ->
                    "${truckerSummary.tripCount} trips  •  ${summary.shiftCount} shifts  •  ${PayCalculator.formatHours(summary.totalWorkedMinutes + truckerSummary.drivingMinutes)} logged"
                else ->
                    "${summary.shiftCount} shifts  •  ${PayCalculator.formatHours(summary.totalWorkedMinutes)} worked"
            }
            Text(
                text = subtitleText,
                color = colors.textSecondary,
                fontSize = 12.sp
            )

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = colors.border)
            Spacer(Modifier.height(12.dp))

            if (!truckerOnly) {
                BreakdownRow("Base Pay", PayCalculator.formatMoney(summary.basePayCents, currency.symbol), colors.textPrimary)
                BreakdownRow("Overtime (${PayCalculator.formatHours(summary.overtimeMinutes)})", PayCalculator.formatMoney(summary.overtimePremiumCents, currency.symbol), colors.amber)
                BreakdownRow("Night Premium (${PayCalculator.formatHours(summary.nightMinutes)})", PayCalculator.formatMoney(summary.nightPremiumCents, currency.symbol), Color(0xFF818CF8))
                BreakdownRow("Weekend / Holiday", PayCalculator.formatMoney(summary.weekendHolidayPremiumCents, currency.symbol), colors.cyan)
            }
            truckerSummary?.let { ts ->
                BreakdownRow(androidx.compose.ui.res.stringResource(com.frostcoregames.shiftpay.R.string.trip_pay) + " (${ts.tripCount})", PayCalculator.formatMoney(ts.tripPayCents, currency.symbol), colors.emerald)
                BreakdownRow(androidx.compose.ui.res.stringResource(com.frostcoregames.shiftpay.R.string.detention_pay), PayCalculator.formatMoney(ts.detentionPayCents, currency.symbol), colors.amber)
                BreakdownRow(androidx.compose.ui.res.stringResource(com.frostcoregames.shiftpay.R.string.per_diem), PayCalculator.formatMoney(ts.perDiemCents, currency.symbol), colors.cyan)
                if (ts.extrasPayCents != 0L) {
                    BreakdownRow(androidx.compose.ui.res.stringResource(com.frostcoregames.shiftpay.R.string.extras_pay), PayCalculator.formatMoney(ts.extrasPayCents, currency.symbol), colors.emerald)
                }
            }

            if (taxPct > 0.0) {
                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = colors.border)
                Spacer(Modifier.height(8.dp))
                BreakdownRow("Est. Net (-${String.format("%.1f", taxPct)}%)", PayCalculator.formatMoney(expectedAfterTaxCents, currency.symbol), colors.emerald)
            }
        }

        // Comparison Input Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(colors.surface)
                .border(1.dp, colors.border, RoundedCornerShape(20.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Check Against Your Payslip", color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = employerPaidText,
                    onValueChange = { employerPaidText = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                    label = { Text("${stringResource(R.string.employer_paid)} (${currency.symbol.trim()})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1.6f)
                )
                OutlinedTextField(
                    value = taxDeductionText,
                    onValueChange = { taxDeductionText = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                    label = { Text("Tax %") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(0.8f)
                )
            }

            NeonGradientButton(
                text = stringResource(R.string.check_payslip),
                onClick = {
                    val paidVal = employerPaidText.replace(',', '.').toDoubleOrNull() ?: return@NeonGradientButton
                    val paidCents = (paidVal * 100.0).roundToLong()
                    val record = PayslipAuditRecord(
                        periodLabel = "${selectedPeriod.label} ($startDate)",
                        periodStartEpochMillis = startMs,
                        periodEndEpochMillis = endMs,
                        expectedCents = expectedAfterTaxCents,
                        employerPaidCents = paidCents,
                        taxDeductionPercent = taxPct
                    )
                    lastResult = record
                    onSaveAudit(record)
                },
                enabled = employerPaidText.replace(',', '.').toDoubleOrNull() != null,
                leadingIcon = Icons.Rounded.Verified,
                modifier = Modifier.fillMaxWidth(),
                height = 50.dp
            )
            if (onExportAuditReport != null) {
                val unlocked = state.pdfUnlockUntilEpochMillis > System.currentTimeMillis()
                OutlinedButton(
                    onClick = onExportAuditReport,
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.Description, contentDescription = null, tint = colors.emerald, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(if (unlocked) R.string.export_audit_report_unlocked else R.string.export_audit_report),
                        color = colors.emerald,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }
            }
        }

        // Verdict banner
        lastResult?.let { res ->
            val diff = res.differenceCents
            val (bg, accent, icon, title, detail) = when {
                abs(diff) <= 50L -> FiveTuple(
                    colors.emeraldSoft.copy(alpha = 0.5f),
                    colors.emerald,
                    Icons.Rounded.CheckCircle,
                    stringResource(R.string.exact_match),
                    if (truckerSummary != null && summary.shiftCount == 0)
                        "Your settlement matches your logged trips within 0.50."
                    else
                        "Your payslip matches your logged shifts within 0.50."
                )
                diff < 0L -> {
                    val detailText = if (truckerSummary != null && summary.shiftCount == 0) {
                        "Check your logged trips, detention, and daily allowances against your settlement sheet."
                    } else {
                        val missingHrs = if (state.activeJob.baseHourlyRate > 0) (abs(diff) / 100.0) / state.activeJob.baseHourlyRate else 0.0
                        "Roughly ${String.format("%.1f", missingHrs)} hrs of base pay missing. Export your CSV/PDF from History to double-check with HR."
                    }
                    FiveTuple(
                        colors.coralSoft.copy(alpha = 0.55f),
                        colors.coral,
                        Icons.Rounded.Warning,
                        stringResource(R.string.underpaid_by, PayCalculator.formatMoney(abs(diff), currency.symbol)),
                        detailText
                    )
                }
                else -> FiveTuple(
                    colors.surfaceElevated,
                    colors.cyan,
                    Icons.Rounded.TrendingUp,
                    stringResource(R.string.overpaid_by, PayCalculator.formatMoney(diff, currency.symbol)),
                    "Employer paid more than expected (bonus, allowance, or meal subsidy)."
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(bg)
                    .border(1.2.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(title, color = accent, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(detail, color = colors.textPrimary, fontSize = 13.sp)
                }
            }
        }

        // Past Audits
        if (state.payslipAudits.isNotEmpty()) {
            Text("Recent Audits", color = colors.textSecondary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            state.payslipAudits.take(6).forEach { a ->
                val diff = a.differenceCents
                val badgeColor = when {
                    abs(diff) <= 50L -> colors.emerald
                    diff < 0L -> colors.coral
                    else -> colors.cyan
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.surface)
                        .border(1.dp, colors.border, RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(a.periodLabel, color = colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text(
                            "Expected ${PayCalculator.formatMoney(a.expectedCents, currency.symbol)}  •  Paid ${PayCalculator.formatMoney(a.employerPaidCents, currency.symbol)}",
                            color = colors.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                    Text(
                        text = if (abs(diff) <= 50L) "OK" else (if (diff > 0) "+" else "") + PayCalculator.formatMoney(diff, currency.symbol),
                        color = badgeColor,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
    }
}

private data class FiveTuple<A, B, C, D, E>(val a: A, val b: B, val c: C, val d: D, val e: E)

@Composable
private fun BreakdownRow(label: String, amount: String, amountColor: Color) {
    val colors = LocalShiftColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = colors.textSecondary, fontSize = 13.sp)
        Text(amount, color = amountColor, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
    }
}
