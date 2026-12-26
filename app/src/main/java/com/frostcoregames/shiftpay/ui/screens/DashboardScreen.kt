package com.frostcoregames.shiftpay.ui.screens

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
import com.frostcoregames.shiftpay.ui.components.*
import com.frostcoregames.shiftpay.ui.theme.LocalShiftColors
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

@Composable
fun DashboardScreen(
    state: AppStateData,
    breakdowns: Map<String, ShiftPayBreakdown>,
    onClockIn: () -> Unit,
    onClockOut: () -> Unit,
    onToggleBreak: () -> Unit,
    onToggleActiveHoliday: () -> Unit,
    onOpenAddShift: () -> Unit,
    onSelectJob: (String) -> Unit,
    onEditWeeklyGoal: (Long) -> Unit
) {
    val colors = LocalShiftColors.current
    val currency = Currencies.byCode(state.currencyCode)
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)

    var showMonth by remember { mutableStateOf(false) }
    var showGoalDialog by remember { mutableStateOf(false) }
    var showJobMenu by remember { mutableStateOf(false) }

    // Live ticker clock (100ms when clocked in, 5s idle)
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state.activeShift != null) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(if (state.activeShift != null) 100L else 5000L)
        }
    }

    val startOfWeek = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val startOfMonth = today.withDayOfMonth(1)

    val weekShifts = remember(state.shifts, startOfWeek) {
        val startMs = startOfWeek.atStartOfDay(zone).toInstant().toEpochMilli()
        state.shifts.filter { it.startEpochMillis >= startMs }
    }
    val monthShifts = remember(state.shifts, startOfMonth) {
        val startMs = startOfMonth.atStartOfDay(zone).toInstant().toEpochMilli()
        state.shifts.filter { it.startEpochMillis >= startMs }
    }

    val weekSummary = remember(weekShifts, breakdowns) {
        PayCalculator.summarize(weekShifts.mapNotNull { breakdowns[it.id] })
    }
    val monthSummary = remember(monthShifts, breakdowns) {
        PayCalculator.summarize(monthShifts.mapNotNull { breakdowns[it.id] })
    }
    val displaySummary = if (showMonth) monthSummary else weekSummary
    val streak = remember(state.shifts, today) { PayCalculator.calculateStreakDays(state.shifts, today, zone) }

    // Prior weekly minutes for live shift OT accuracy
    val priorWeekMinutesForActiveJob = remember(weekShifts, breakdowns, state.activeShift) {
        val jobId = state.activeShift?.jobId ?: state.activeJobId
        weekShifts.filter { it.jobId == jobId }.sumOf { breakdowns[it.id]?.totalWorkedMinutes ?: 0 }
    }

    val liveCents = state.activeShift?.let { active ->
        PayCalculator.calculateLiveEarningsCents(
            activeShift = active,
            rule = state.jobFor(active.jobId),
            nowEpochMillis = nowMs,
            priorWeeklyWorkedMinutes = priorWeekMinutesForActiveJob,
            zoneId = zone
        )
    } ?: 0.0

    // Last 7 days bar chart data
    val last7Bars = remember(state.shifts, breakdowns, today) {
        (6 downTo 0).map { offset ->
            val d = today.minusDays(offset.toLong())
            val dayShifts = state.shifts.filter {
                Instant.ofEpochMilli(it.startEpochMillis).atZone(zone).toLocalDate() == d
            }
            val dayBreakdowns = dayShifts.mapNotNull { breakdowns[it.id] }
            DayBarData(
                label = d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(3),
                date = d,
                cents = dayBreakdowns.sumOf { it.totalPayCents },
                workedMinutes = dayBreakdowns.sumOf { it.totalWorkedMinutes },
                overtimeMinutes = dayBreakdowns.sumOf { it.overtimeMinutes }
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Top header bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.surface)
                        .border(1.dp, colors.border, RoundedCornerShape(14.dp))
                        .clickable(enabled = state.jobs.size > 1) { showJobMenu = true }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(colors.emerald)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = state.activeJob.jobName,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                    if (state.jobs.size > 1) {
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.Rounded.ExpandMore, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                    }
                }
                DropdownMenu(expanded = showJobMenu, onDismissRequest = { showJobMenu = false }) {
                    state.jobs.forEach { j ->
                        DropdownMenuItem(
                            text = { Text("${j.jobName} (${currency.symbol}${String.format("%.2f", j.baseHourlyRate)}/h)") },
                            onClick = {
                                onSelectJob(j.id)
                                showJobMenu = false
                            }
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (streak > 0) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.amber.copy(alpha = 0.14f))
                            .border(1.dp, colors.amber.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = colors.amber, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("${streak}d", color = colors.amber, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }

                IconButton(
                    onClick = onOpenAddShift,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(colors.surface)
                        .border(1.dp, colors.border, CircleShape)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.add_shift), tint = colors.textPrimary)
                }
            }
        }

        // HERO LIVE SHIFT CARD
        LiveShiftHeroCard(
            activeShift = state.activeShift,
            activeJob = state.activeShift?.let { state.jobFor(it.jobId) } ?: state.activeJob,
            currencySymbol = currency.symbol,
            nowMs = nowMs,
            liveCents = liveCents,
            onClockIn = onClockIn,
            onClockOut = onClockOut,
            onToggleBreak = onToggleBreak,
            onToggleHoliday = onToggleActiveHoliday
        )

        // EARNINGS & WEEKLY GOAL RING CARD
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(colors.surface)
                .border(1.dp, colors.border, RoundedCornerShape(22.dp))
                .padding(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Week / Month switcher
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceElevated)
                        .padding(3.dp)
                ) {
                    PeriodPill(stringResource(R.string.this_week), !showMonth) { showMonth = false }
                    PeriodPill(stringResource(R.string.this_month), showMonth) { showMonth = true }
                }

                Text(
                    text = "${displaySummary.shiftCount} shifts",
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = PayCalculator.formatMoney(displaySummary.totalPayCents, currency.symbol),
                        style = MaterialTheme.typography.displaySmall,
                        color = colors.textPrimary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (!showMonth) {
                            "Goal: ${PayCalculator.formatMoney(state.weeklyGoalCents, currency.symbol)} / wk"
                        } else {
                            "Avg ${currency.symbol}${String.format("%.2f", displaySummary.avgEffectiveRate)}/hr effective"
                        },
                        color = colors.textSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier.clickable { showGoalDialog = true }
                    )
                }

                val ringTarget = if (!showMonth) state.weeklyGoalCents else state.weeklyGoalCents * 4L
                val progress = if (ringTarget > 0) displaySummary.totalPayCents.toFloat() / ringTarget.toFloat() else 0f
                GoalProgressRing(
                    progress = progress,
                    modifier = Modifier.clickable { showGoalDialog = true }
                )
            }

            Spacer(Modifier.height(16.dp))

            // 4 compact stat tiles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatMiniTile(stringResource(R.string.hours_label), PayCalculator.formatHours(displaySummary.totalWorkedMinutes), colors.cyan, Modifier.weight(1f))
                StatMiniTile(stringResource(R.string.overtime_label), PayCalculator.formatHours(displaySummary.overtimeMinutes), colors.amber, Modifier.weight(1f))
                StatMiniTile(stringResource(R.string.night_label), PayCalculator.formatHours(displaySummary.nightMinutes), Color(0xFF818CF8), Modifier.weight(1f))
                StatMiniTile(stringResource(R.string.avg_rate_label), "${currency.symbol}${String.format("%.1f", displaySummary.avgEffectiveRate)}", colors.emerald, Modifier.weight(1f))
            }
        }

        // INTERACTIVE 7-DAY EARNINGS CHART
        InteractiveEarningsBarChart(
            bars = last7Bars,
            currencySymbol = currency.symbol
        )

        Spacer(Modifier.height(8.dp))
    }

    if (showGoalDialog) {
        var goalInput by remember { mutableStateOf((state.weeklyGoalCents / 100L).toString()) }
        AlertDialog(
            onDismissRequest = { showGoalDialog = false },
            title = { Text("Weekly Earnings Goal") },
            text = {
                OutlinedTextField(
                    value = goalInput,
                    onValueChange = { goalInput = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Target (${currency.symbol.trim()})") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    val cents = (goalInput.toLongOrNull() ?: 350L).coerceAtLeast(10L) * 100L
                    onEditWeeklyGoal(cents)
                    showGoalDialog = false
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = { showGoalDialog = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

@Composable
private fun LiveShiftHeroCard(
    activeShift: ActiveShift?,
    activeJob: PayRule,
    currencySymbol: String,
    nowMs: Long,
    liveCents: Double,
    onClockIn: () -> Unit,
    onClockOut: () -> Unit,
    onToggleBreak: () -> Unit,
    onToggleHoliday: () -> Unit
) {
    val colors = LocalShiftColors.current
    val pulse = rememberInfiniteTransition(label = "pulse")
    val dotAlpha by pulse.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "dotAlpha"
    )

    val cardBrush = if (activeShift != null) {
        Brush.linearGradient(
            if (colors.isDark) listOf(Color(0xFF0E2523), Color(0xFF111B2E))
            else listOf(Color(0xFFECFDF5), Color(0xFFFFFFFF))
        )
    } else {
        Brush.linearGradient(listOf(colors.surface, colors.surface))
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(cardBrush)
            .border(
                1.2.dp,
                if (activeShift != null) colors.emerald.copy(alpha = 0.55f) else colors.border,
                RoundedCornerShape(24.dp)
            )
            .padding(20.dp)
    ) {
        if (activeShift != null) {
            val currentBreakMs = activeShift.accumulatedBreakMillis +
                if (activeShift.isOnBreak && activeShift.breakStartEpochMillis != null) {
                    (nowMs - activeShift.breakStartEpochMillis).coerceAtLeast(0L)
                } else 0L
            val workedMs = (nowMs - activeShift.startEpochMillis - currentBreakMs).coerceAtLeast(0L)
            val totalSec = workedMs / 1000L
            val hrs = totalSec / 3600
            val mins = (totalSec % 3600) / 60
            val secs = totalSec % 60

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .alpha(dotAlpha)
                            .clip(CircleShape)
                            .background(if (activeShift.isOnBreak) colors.amber else colors.emerald)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (activeShift.isOnBreak) stringResource(R.string.on_break) else stringResource(R.string.on_shift),
                        color = if (activeShift.isOnBreak) colors.amber else colors.emerald,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        letterSpacing = 1.sp
                    )
                }
                Text(
                    text = String.format("%02d:%02d:%02d", hrs, mins, secs),
                    color = colors.textSecondary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp
                )
            }

            Spacer(Modifier.height(10.dp))

            // Real-time ticking earnings
            Text(
                text = String.format("%s%.2f", currencySymbol, liveCents / 100.0),
                color = colors.textPrimary,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 42.sp,
                letterSpacing = (-1).sp
            )

            Spacer(Modifier.height(10.dp))

            // Quick break & holiday controls
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(
                    onClick = onToggleBreak,
                    label = { Text(if (activeShift.isOnBreak) stringResource(R.string.resume_shift) else stringResource(R.string.take_break)) },
                    leadingIcon = {
                        Icon(
                            if (activeShift.isOnBreak) Icons.Rounded.PlayArrow else Icons.Rounded.Coffee,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                )
                FilterChip(
                    selected = activeShift.isHoliday,
                    onClick = onToggleHoliday,
                    label = { Text("Holiday +${activeJob.holidayPremiumPercent.toInt()}%") }
                )
            }

            Spacer(Modifier.height(14.dp))

            SlideToClockPill(
                isClockedIn = true,
                label = stringResource(R.string.slide_to_clock_out),
                onCompleted = onClockOut
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Ready for your shift?",
                        color = colors.textPrimary,
                        style = MaterialTheme.typography.titleLarge
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Base ${currencySymbol}${String.format("%.2f", activeJob.baseHourlyRate)}/hr  •  OT ${activeJob.overtimeMultiplier}x  •  Night +${activeJob.nightPremiumPercent.toInt()}%",
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            SlideToClockPill(
                isClockedIn = false,
                label = stringResource(R.string.slide_to_clock_in),
                onCompleted = onClockIn
            )
        }
    }
}

@Composable
private fun PeriodPill(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = LocalShiftColors.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) colors.surface else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = if (selected) colors.textPrimary else colors.textSecondary,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            fontSize = 12.sp
        )
    }
}

@Composable
private fun StatMiniTile(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    val colors = LocalShiftColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceElevated)
            .padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, color = accent, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(label, color = colors.textSecondary, fontSize = 10.sp, maxLines = 1)
    }
}
