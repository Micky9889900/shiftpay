package com.frostcoregames.shiftpay.ui.trucker

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frostcoregames.shiftpay.R
import com.frostcoregames.shiftpay.domain.*
import com.frostcoregames.shiftpay.trucker.*
import com.frostcoregames.shiftpay.ui.components.GoalProgressRing
import com.frostcoregames.shiftpay.ui.components.SlideToClockPill
import com.frostcoregames.shiftpay.ui.theme.LocalShiftColors
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

@Composable
fun TruckerDashboardScreen(
    state: AppStateData,
    onDriveStatus: (DriveStatus) -> Unit,
    onEndDuty: () -> Unit,
    onAddTrip: () -> Unit,
    onAddExpense: () -> Unit,
    onOpenHours: () -> Unit,
    onShareWeek: () -> Unit = {},
    onVoice: () -> Unit = {}
) {
    val colors = LocalShiftColors.current
    val t = state.trucker
    val s = t.settings
    val currency = Currencies.byCode(state.currencyCode)
    val zone = ZoneId.systemDefault()

    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(t.activeDrive != null) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(if (t.activeDrive != null) 1000L else 15000L)
        }
    }

    val today = LocalDate.now(zone)
    val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).atStartOfDay(zone).toInstant().toEpochMilli()
    val week = remember(t, weekStart, nowMs / 60000) {
        TruckerPayCalculator.summarizePeriod(t.trips, t.expenses, t.driveSegments, s, weekStart, Long.MAX_VALUE, nowMs)
    }
    val driving = remember(t.driveSegments, t.activeDrive, nowMs / 30000, s) {
        DrivingHoursCalculator.status(t.driveSegments, t.activeDrive, nowMs, s.ruleSet, zone, s)
    }
    val unit = s.distanceUnit

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text(stringResource(R.string.app_name), color = colors.textPrimary, style = MaterialTheme.typography.titleLarge)
                Text(regionLabel(s.region) + "  •  " + ruleSetLabel(s.ruleSet), color = colors.textSecondary, fontSize = 12.sp)
                val av = s.activeVehicle()
                if (av != null) {
                    Text(
                        (if (av.name.isNotBlank()) av.name + " · " else "") + truckTypeLabel(av.type),
                        color = colors.emerald, fontSize = 12.sp, fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VoiceMicButton(onClick = onVoice)
                IconButton(
                    onClick = onAddExpense,
                    modifier = Modifier.size(40.dp).clip(CircleShape).background(colors.surface).border(1.dp, colors.border, CircleShape)
                ) { Icon(Icons.Rounded.LocalGasStation, contentDescription = stringResource(R.string.add_expense), tint = colors.textPrimary) }
                IconButton(
                    onClick = onAddTrip,
                    modifier = Modifier.size(40.dp).clip(CircleShape).background(colors.surface).border(1.dp, colors.border, CircleShape)
                ) { Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.add_trip), tint = colors.textPrimary) }
            }
        }

        DriveHeroCard(
            active = t.activeDrive,
            nowMs = nowMs,
            driving = driving,
            onDriveStatus = onDriveStatus,
            onEndDuty = onEndDuty
        )

        // Weekly money card
        SectionCard {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.this_week), color = colors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(PayCalculator.formatMoney(week.grossCents, currency.symbol), style = MaterialTheme.typography.displaySmall, color = colors.textPrimary)
                    Text(
                        stringResource(R.string.net_profit) + ": " + PayCalculator.formatMoney(week.netCents, currency.symbol),
                        color = if (week.netCents >= 0) colors.emerald else colors.coral,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }
                val progress = if (state.weeklyGoalCents > 0) week.grossCents.toFloat() / state.weeklyGoalCents.toFloat() else 0f
                GoalProgressRing(progress = progress)
            }
            Spacer(Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniTile(stringResource(R.string.weekly_distance), PayCalculator.let { TruckerPayCalculator.formatDistance(week.distanceKm, unit) }, colors.cyan, Modifier.weight(1f))
                val perUnit = week.earningsPerKm(unit)
                MiniTile(
                    stringResource(R.string.earnings_per_unit, unit.label),
                    currency.symbol.trim() + String.format("%.2f", perUnit),
                    colors.emerald,
                    Modifier.weight(1f)
                )
                MiniTile(stringResource(R.string.trips_label), week.tripCount.toString(), colors.amber, Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            LabeledValue(stringResource(R.string.trip_pay), PayCalculator.formatMoney(week.tripPayCents, currency.symbol))
            LabeledValue(stringResource(R.string.detention_pay), PayCalculator.formatMoney(week.detentionPayCents, currency.symbol))
            LabeledValue(stringResource(R.string.per_diem), PayCalculator.formatMoney(week.perDiemCents, currency.symbol))
            if (week.extrasPayCents != 0L) LabeledValue(stringResource(R.string.extras_pay), PayCalculator.formatMoney(week.extrasPayCents, currency.symbol))
            LabeledValue(stringResource(R.string.expenses), "−" + PayCalculator.formatMoney(week.expensesCents, currency.symbol), colors.coral)
            if (s.trackCashAdvances || week.advancesCents > 0) {
                LabeledValue(stringResource(R.string.cash_advances), PayCalculator.formatMoney(week.advancesCents, currency.symbol), colors.cyan)
                LabeledValue(
                    stringResource(R.string.advance_balance),
                    PayCalculator.formatMoney(week.advancesCents - week.expensesCents, currency.symbol),
                    if (week.advancesCents - week.expensesCents >= 0) colors.emerald else colors.coral
                )
            }
        }

        // Share weekly card
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.surface)
                .border(1.dp, colors.emerald.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                .clickable { onShareWeek() }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.IosShare, contentDescription = null, tint = colors.emerald)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.card_share_week), color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(stringResource(R.string.card_tagline), color = colors.textSecondary, fontSize = 12.sp)
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.textSecondary)
        }

        // Driving time summary
        SectionCard(modifier = Modifier.clickable { onOpenHours() }) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.driving_time), color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(restStatusLabel(driving.restStatus), color = restColor(driving.restStatus), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(10.dp))
            if (s.ruleSet == HoursRuleSet.NONE) {
                LabeledValue(stringResource(R.string.driven_today), DrivingHoursCalculator.formatHm(driving.dailyDrivingMinutes))
                LabeledValue(stringResource(R.string.driven_this_week), DrivingHoursCalculator.formatHm(driving.weeklyDrivingMinutes))
                Text(stringResource(R.string.no_rules_note), color = colors.textSecondary, fontSize = 12.sp)
            } else {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MiniTile(stringResource(R.string.left_today), DrivingHoursCalculator.formatHm(driving.remainingDailyMinutes), limitColor(driving.remainingDailyMinutes, driving.dailyLimitMinutes), Modifier.weight(1f))
                    MiniTile(stringResource(R.string.left_week), DrivingHoursCalculator.formatHm(driving.remainingWeeklyMinutes), limitColor(driving.remainingWeeklyMinutes, driving.weeklyLimitMinutes), Modifier.weight(1f))
                    if (driving.breakRequiredMinutes > 0) {
                        MiniTile(stringResource(R.string.until_break), DrivingHoursCalculator.formatHm(driving.minutesUntilBreak), if (driving.breakNear || driving.breakDue) colors.amber else colors.cyan, Modifier.weight(1f))
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
fun restStatusLabel(r: RestStatus): String = stringResource(
    when (r) {
        RestStatus.DRIVING -> R.string.rest_driving
        RestStatus.ON_BREAK -> R.string.rest_on_break
        RestStatus.RESTING -> R.string.rest_resting
        RestStatus.OFF_DUTY -> R.string.rest_off_duty
        RestStatus.REST_COMPLETE -> R.string.rest_complete
    }
)

@Composable
fun restColor(r: RestStatus): Color {
    val c = LocalShiftColors.current
    return when (r) {
        RestStatus.DRIVING -> c.emerald
        RestStatus.ON_BREAK -> c.amber
        RestStatus.RESTING -> c.cyan
        RestStatus.OFF_DUTY -> c.textSecondary
        RestStatus.REST_COMPLETE -> c.emerald
    }
}

@Composable
private fun limitColor(remaining: Int, limit: Int): Color {
    val c = LocalShiftColors.current
    if (limit <= 0) return c.textPrimary
    val f = remaining.toFloat() / limit
    return when {
        f <= 0.1f -> c.coral
        f <= 0.25f -> c.amber
        else -> c.emerald
    }
}

@Composable
fun MiniTile(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    val colors = LocalShiftColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceElevated)
            .padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, color = accent, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(label, color = colors.textSecondary, fontSize = 10.sp, maxLines = 1)
    }
}

@Composable
private fun DriveHeroCard(
    active: ActiveDrive?,
    nowMs: Long,
    driving: DrivingTimeStatus,
    onDriveStatus: (DriveStatus) -> Unit,
    onEndDuty: () -> Unit
) {
    val colors = LocalShiftColors.current
    val pulse = rememberInfiniteTransition(label = "pulse")
    val dotAlpha by pulse.animateFloat(
        initialValue = 0.35f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "dot"
    )
    val isDriving = active?.status == DriveStatus.DRIVING
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                if (active != null) Brush.linearGradient(
                    if (colors.isDark) listOf(Color(0xFF0E2523), Color(0xFF111B2E)) else listOf(Color(0xFFECFDF5), Color(0xFFFFFFFF))
                ) else Brush.linearGradient(listOf(colors.surface, colors.surface))
            )
            .border(1.2.dp, if (active != null) colors.emerald.copy(alpha = 0.55f) else colors.border, RoundedCornerShape(24.dp))
            .padding(20.dp)
    ) {
        if (active == null) {
            Text(stringResource(R.string.ready_to_drive), color = colors.textPrimary, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.slide_hint), color = colors.textSecondary, fontSize = 12.sp)
            Spacer(Modifier.height(16.dp))
            SlideToClockPill(isClockedIn = false, label = stringResource(R.string.slide_to_start_driving), onCompleted = { onDriveStatus(DriveStatus.DRIVING) })
        } else {
            val elapsedMin = ((nowMs - active.sinceEpochMillis) / 60000L).toInt().coerceAtLeast(0)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(9.dp).alpha(if (isDriving) dotAlpha else 1f).clip(CircleShape)
                            .background(if (isDriving) colors.emerald else colors.amber)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(driveStatusLabel(active.status).uppercase(), color = if (isDriving) colors.emerald else colors.amber, fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 1.sp)
                }
                Text(DrivingHoursCalculator.formatHm(elapsedMin), color = colors.textSecondary, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(8.dp))
            if (driving.breakRequiredMinutes > 0 && driving.ruleSet != HoursRuleSet.NONE) {
                Text(
                    if (driving.breakDue) stringResource(R.string.break_due_now, driving.breakRequiredMinutes)
                    else stringResource(R.string.break_in, DrivingHoursCalculator.formatHm(driving.minutesUntilBreak)),
                    color = if (driving.breakDue || driving.breakNear) colors.amber else colors.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 26.sp
                )
                Text(
                    stringResource(R.string.left_today) + ": " + DrivingHoursCalculator.formatHm(driving.remainingDailyMinutes),
                    color = colors.textSecondary, fontSize = 13.sp
                )
            } else {
                Text(DrivingHoursCalculator.formatHm(driving.dailyDrivingMinutes), color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 30.sp)
                Text(stringResource(R.string.driven_today), color = colors.textSecondary, fontSize = 13.sp)
            }
            Spacer(Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DriveStatus.values().forEach { st ->
                    val sel = st == active.status
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) colors.emerald.copy(alpha = 0.22f) else colors.surfaceElevated)
                            .border(1.dp, if (sel) colors.emerald else colors.border, RoundedCornerShape(10.dp))
                            .clickable(enabled = !sel) { onDriveStatus(st) }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(driveStatusLabel(st), color = if (sel) colors.emerald else colors.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            SlideToClockPill(isClockedIn = true, label = stringResource(R.string.slide_to_end_duty), onCompleted = onEndDuty)
        }
    }
}
