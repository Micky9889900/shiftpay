package com.frostcoregames.shiftpay.ui.trucker

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frostcoregames.shiftpay.R
import com.frostcoregames.shiftpay.domain.AppStateData
import com.frostcoregames.shiftpay.trucker.*
import com.frostcoregames.shiftpay.ui.theme.LocalShiftColors
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun DrivingHoursScreen(
    state: AppStateData,
    onRuleSetChange: (HoursRuleSet) -> Unit,
    onToggleReminders: (Boolean) -> Unit,
    onDeleteSegment: (DriveSegment) -> Unit
) {
    val colors = LocalShiftColors.current
    val t = state.trucker
    val s = t.settings
    val zone = ZoneId.systemDefault()
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) { nowMs = System.currentTimeMillis(); delay(15000L) }
    }
    val st = remember(t.driveSegments, t.activeDrive, nowMs / 30000, s) {
        DrivingHoursCalculator.status(t.driveSegments, t.activeDrive, nowMs, s.ruleSet, zone, s)
    }
    val fmt = remember { DateTimeFormatter.ofPattern("EEE d MMM, HH:mm") }
    val timeFmt = remember { DateTimeFormatter.ofPattern("HH:mm") }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(stringResource(R.string.driving_time), style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)

        ChoiceChips(HoursRuleSet.values().toList(), s.ruleSet, { ruleSetLabel(it) }, onRuleSetChange, perRow = 3)

        SectionCard {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(R.string.rest_status), color = colors.textSecondary, fontSize = 12.sp)
                Text(restStatusLabel(st.restStatus), color = restColor(st.restStatus), fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
            Spacer(Modifier.height(10.dp))
            if (s.ruleSet == HoursRuleSet.NONE) {
                LabeledValue(stringResource(R.string.driven_today), DrivingHoursCalculator.formatHm(st.dailyDrivingMinutes))
                LabeledValue(stringResource(R.string.driven_this_week), DrivingHoursCalculator.formatHm(st.weeklyDrivingMinutes))
                LabeledValue(stringResource(R.string.continuous_driving), DrivingHoursCalculator.formatHm(st.continuousDrivingMinutes))
                Text(stringResource(R.string.no_rules_note), color = colors.textSecondary, fontSize = 12.sp)
            } else {
                if (st.breakRequiredMinutes > 0) {
                    Meter(stringResource(R.string.until_break) + " (" + st.breakRequiredMinutes + " min)", st.minutesUntilBreak, null)
                }
                Meter(stringResource(R.string.left_today), st.remainingDailyMinutes, st.dailyLimitMinutes)
                Meter(
                    if (s.ruleSet == HoursRuleSet.US || s.ruleSet == HoursRuleSet.CANADA) stringResource(R.string.cycle_left) else stringResource(R.string.left_week),
                    st.remainingWeeklyMinutes, st.weeklyLimitMinutes
                )
                if (s.ruleSet == HoursRuleSet.EU) {
                    Meter(stringResource(R.string.left_two_weeks), st.remainingPeriodMinutes, st.periodLimitMinutes)
                    LabeledValue(stringResource(R.string.extensions_used), (st.extensionsUsedThisWeek ?: 0).toString() + " / 2")
                }
                st.windowRemainingMinutes?.let { Meter(stringResource(R.string.window_left), it, null) }
                if (st.requiredRestMinutes > 0 && (st.restStatus == RestStatus.RESTING || st.restStatus == RestStatus.REST_COMPLETE)) {
                    LabeledValue(stringResource(R.string.current_rest), DrivingHoursCalculator.formatHm(st.currentRestMinutes))
                }
            }
        }

        if (s.ruleSet != HoursRuleSet.NONE) {
            SectionCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.break_reminders), color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.break_reminders_sub), color = colors.textSecondary, fontSize = 12.sp)
                    }
                    Switch(checked = s.breakRemindersEnabled, onCheckedChange = onToggleReminders)
                }
            }
        }

        Text(stringResource(R.string.legal_disclaimer), color = colors.textSecondary, fontSize = 11.sp)

        Text(stringResource(R.string.activity_log), color = colors.textSecondary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        t.activeDrive?.let { a ->
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colors.surfaceElevated).padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(driveStatusLabel(a.status) + " • " + stringResource(R.string.now_label), color = colors.emerald, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text(Instant.ofEpochMilli(a.sinceEpochMillis).atZone(zone).format(fmt), color = colors.textSecondary, fontSize = 12.sp)
            }
        }
        val recent = t.driveSegments.sortedByDescending { it.startEpochMillis }.take(40)
        if (recent.isEmpty() && t.activeDrive == null) {
            Text(stringResource(R.string.no_activity), color = colors.textSecondary, fontSize = 13.sp)
        }
        recent.forEach { seg ->
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colors.surface).border(1.dp, colors.border, RoundedCornerShape(12.dp)).padding(start = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(vertical = 8.dp)) {
                    Text(driveStatusLabel(seg.status), color = colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Text(
                        Instant.ofEpochMilli(seg.startEpochMillis).atZone(zone).format(fmt) + " – " + Instant.ofEpochMilli(seg.endEpochMillis).atZone(zone).format(timeFmt),
                        color = colors.textSecondary, fontSize = 11.sp
                    )
                }
                Text(DrivingHoursCalculator.formatHm(((seg.endEpochMillis - seg.startEpochMillis) / 60000L).toInt()), color = colors.textSecondary, fontSize = 12.sp)
                IconButton(onClick = { onDeleteSegment(seg) }) { Icon(Icons.Rounded.DeleteOutline, null, tint = colors.textSecondary, modifier = Modifier.size(18.dp)) }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun Meter(label: String, remaining: Int, limit: Int?) {
    val colors = LocalShiftColors.current
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = colors.textSecondary, fontSize = 13.sp)
            Text(
                DrivingHoursCalculator.formatHm(remaining) + (if (limit != null && limit > 0) " / " + DrivingHoursCalculator.formatHm(limit) else ""),
                color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp
            )
        }
        if (limit != null && limit > 0) {
            Spacer(Modifier.height(4.dp))
            val frac = (remaining.toFloat() / limit).coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = { frac },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                color = if (frac <= 0.1f) colors.coral else if (frac <= 0.25f) colors.amber else colors.emerald,
                trackColor = colors.border
            )
        }
    }
}
