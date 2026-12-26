package com.frostcoregames.shiftpay.ui.trucker

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frostcoregames.shiftpay.AppLanguages
import com.frostcoregames.shiftpay.R
import com.frostcoregames.shiftpay.domain.*
import com.frostcoregames.shiftpay.trucker.*
import com.frostcoregames.shiftpay.ui.theme.LocalShiftColors
import java.util.Locale

@Composable
fun TruckerRulesScreen(
    state: AppStateData,
    showPrivacyButton: Boolean,
    onSettingsChange: (TruckerSettings) -> Unit,
    onRegionChange: (TruckerRegion) -> Unit,
    onLanguageChange: (String) -> Unit,
    onUpdateCurrency: (String) -> Unit,
    onUpdateTheme: (ThemePreference) -> Unit,
    onDataConsentChange: (Boolean) -> Unit,
    onSwitchToShifts: () -> Unit,
    onOpenPrivacyOptions: () -> Unit,
    onEditWeeklyGoal: (Long) -> Unit,
    onRequestNotificationPermission: () -> Unit = {}
) {
    val colors = LocalShiftColors.current
    val s = state.trucker.settings
    val currency = Currencies.byCode(state.currencyCode)
    val sym = currency.symbol.trim()
    val unit = s.distanceUnit

    // Text fields keep local edits and push parsed values up
    var rateDist by remember(unit) { mutableStateOf(fmt(s.ratePerUnit())) }
    var rateLoad by remember { mutableStateOf(fmt(s.ratePerLoad)) }
    var pct by remember { mutableStateOf(fmt(s.percentOfLoad)) }
    var hourly by remember { mutableStateOf(fmt(s.hourlyRate)) }
    var perDiem by remember { mutableStateOf(fmt(s.perDiemPerDay)) }
    var perDiemIntl by remember { mutableStateOf(fmt(s.perDiemInternational)) }
    var detFree by remember { mutableStateOf(s.detentionFreeMinutes.toString()) }
    var detRate by remember { mutableStateOf(fmt(s.detentionRatePerHour)) }
    var goal by remember { mutableStateOf((state.weeklyGoalCents / 100).toString()) }
    var cDaily by remember { mutableStateOf(fmt(s.customDailyDrivingHours)) }
    var cCont by remember { mutableStateOf(fmt(s.customContinuousDrivingHours)) }
    var cBreak by remember { mutableStateOf(s.customBreakMinutes.toString()) }
    var cWeek by remember { mutableStateOf(fmt(s.customWeeklyDrivingHours)) }

    fun push(transform: (TruckerSettings) -> TruckerSettings) = onSettingsChange(transform(s))

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(stringResource(R.string.tab_rules), style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)

        SectionCard {
            Text(stringResource(R.string.setup_region_title), color = colors.textPrimary, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            ChoiceChips(TruckerRegion.values().toList(), s.region, { regionLabel(it) }, onRegionChange, perRow = 2)
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.region_change_note), color = colors.textSecondary, fontSize = 11.sp)
        }

        VehiclesSection(s, sym, onSettingsChange)

        SectionCard {
            Text(stringResource(R.string.pay_rules), color = colors.textPrimary, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.pay_mode), color = colors.textSecondary, fontSize = 12.sp)
            Spacer(Modifier.height(6.dp))
            ChoiceChips(TripPayMode.values().toList(), s.payMode, { payModeLabel(it) }, { m -> push { it.copy(payMode = m) } })
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DecimalField(rateDist, { v ->
                    rateDist = v
                    parseDecimal(v)?.let { r -> push { it.copy(ratePerKm = if (unit == DistanceUnit.MILES) r / DistanceUnit.KM_PER_MILE else r) } }
                }, stringResource(R.string.rate_per_unit, sym, unit.label), Modifier.weight(1f))
                DecimalField(rateLoad, { v -> rateLoad = v; parseDecimal(v)?.let { r -> push { it.copy(ratePerLoad = r) } } }, stringResource(R.string.rate_per_load, sym), Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DecimalField(pct, { v -> pct = v; parseDecimal(v)?.let { r -> push { it.copy(percentOfLoad = r) } } }, stringResource(R.string.percent_of_load), Modifier.weight(1f))
                DecimalField(hourly, { v -> hourly = v; parseDecimal(v)?.let { r -> push { it.copy(hourlyRate = r) } } }, stringResource(R.string.rate_hourly, sym), Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DecimalField(perDiem, { v -> perDiem = v; parseDecimal(v)?.let { r -> push { it.copy(perDiemPerDay = r) } } }, stringResource(R.string.per_diem_per_day, sym), Modifier.weight(1f))
                DecimalField(perDiemIntl, { v -> perDiemIntl = v; parseDecimal(v)?.let { r -> push { it.copy(perDiemInternational = r) } } }, stringResource(R.string.per_diem_international, sym), Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DecimalField(detFree, { v -> detFree = v.filter { it.isDigit() }; detFree.toIntOrNull()?.let { r -> push { it.copy(detentionFreeMinutes = r) } } }, stringResource(R.string.detention_free_min), Modifier.weight(1f))
                DecimalField(detRate, { v -> detRate = v; parseDecimal(v)?.let { r -> push { it.copy(detentionRatePerHour = r) } } }, stringResource(R.string.detention_rate, sym), Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            DecimalField(goal, { v ->
                goal = v.filter { it.isDigit() }
                goal.toLongOrNull()?.let { onEditWeeklyGoal(it * 100L) }
            }, stringResource(R.string.weekly_goal_amount, sym), Modifier.fillMaxWidth())
        }

        SectionCard {
            Text(stringResource(R.string.driving_rules), color = colors.textPrimary, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            ChoiceChips(HoursRuleSet.values().toList(), s.ruleSet, { ruleSetLabel(it) }, { r -> push { it.copy(ruleSet = r) } }, perRow = 3)
            if (s.ruleSet == HoursRuleSet.CUSTOM) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecimalField(cDaily, { v -> cDaily = v; parseDecimal(v)?.let { r -> push { it.copy(customDailyDrivingHours = r) } } }, stringResource(R.string.custom_daily_h), Modifier.weight(1f))
                    DecimalField(cWeek, { v -> cWeek = v; parseDecimal(v)?.let { r -> push { it.copy(customWeeklyDrivingHours = r) } } }, stringResource(R.string.custom_weekly_h), Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DecimalField(cCont, { v -> cCont = v; parseDecimal(v)?.let { r -> push { it.copy(customContinuousDrivingHours = r) } } }, stringResource(R.string.custom_continuous_h), Modifier.weight(1f))
                    DecimalField(cBreak, { v -> cBreak = v.filter { it.isDigit() }; cBreak.toIntOrNull()?.let { r -> push { it.copy(customBreakMinutes = r) } } }, stringResource(R.string.custom_break_min), Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.distance_unit), color = colors.textSecondary, fontSize = 12.sp)
            Spacer(Modifier.height(6.dp))
            ChoiceChips(DistanceUnit.values().toList(), unit, { if (it == DistanceUnit.KM) stringResource(R.string.unit_km) else stringResource(R.string.unit_miles) }, { u -> push { it.copy(distanceUnit = u) } })
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.track_advances), color = colors.textPrimary, modifier = Modifier.weight(1f))
                Switch(checked = s.trackCashAdvances, onCheckedChange = { v -> push { it.copy(trackCashAdvances = v) } })
            }
        }

        SectionCard {
            Text(stringResource(R.string.currency), color = colors.textPrimary, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            ChoiceChips(Currencies.ALL.map { it.code }, state.currencyCode, { it + " " + Currencies.byCode(it).symbol.trim() }, onUpdateCurrency, perRow = 3)
        }

        SectionCard {
            Text(stringResource(R.string.setup_language), color = colors.textPrimary, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            ChoiceChips(
                listOf("") + AppLanguages.ALL.map { it.first },
                state.profile.languageTag,
                { tag -> if (tag.isEmpty()) stringResource(R.string.language_device) else AppLanguages.ALL.first { it.first == tag }.second },
                onLanguageChange,
                perRow = 3
            )
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.appearance), color = colors.textSecondary, fontSize = 12.sp)
            Spacer(Modifier.height(6.dp))
            ChoiceChips(ThemePreference.values().toList(), state.themePreference, { it.name.lowercase(Locale.US).replaceFirstChar { c -> c.uppercase() } }, onUpdateTheme, perRow = 3)
        }

        SectionCard {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.data_sharing), color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.data_sharing_sub), color = colors.textSecondary, fontSize = 12.sp)
                }
                Switch(checked = state.profile.dataConsent == DataConsent.GRANTED, onCheckedChange = onDataConsentChange)
            }
            if (showPrivacyButton) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onOpenPrivacyOptions, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                    Text(stringResource(R.string.privacy_options))
                }
            }
        }

        SectionCard {
            Text(stringResource(R.string.notif_section_title), color = colors.textPrimary, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            val timeStr = String.format(Locale.US, "%02d:%02d", s.dailyLogReminderHour, s.dailyLogReminderMinute)
            NotifToggleRow(
                title = stringResource(R.string.break_reminders),
                subtitle = stringResource(R.string.break_reminders_sub),
                checked = s.breakRemindersEnabled,
                onChecked = { v -> if (v) onRequestNotificationPermission(); push { it.copy(breakRemindersEnabled = v) } }
            )
            NotifToggleRow(
                title = stringResource(R.string.notif_daily_toggle),
                subtitle = stringResource(R.string.notif_daily_sub, timeStr),
                checked = s.dailyLogReminderEnabled,
                onChecked = { v -> if (v) onRequestNotificationPermission(); push { it.copy(dailyLogReminderEnabled = v) } }
            )
            if (s.dailyLogReminderEnabled) {
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.notif_daily_time), color = colors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                val hours = listOf(18, 19, 20, 21, 22)
                ChoiceChips(
                    options = hours,
                    selected = s.dailyLogReminderHour,
                    label = { String.format(Locale.US, "%02d:00", it) },
                    onSelect = { h -> push { it.copy(dailyLogReminderHour = h, dailyLogReminderMinute = 0) } },
                    perRow = 5
                )
                Spacer(Modifier.height(8.dp))
            }
            NotifToggleRow(
                title = stringResource(R.string.notif_streak_toggle),
                subtitle = stringResource(R.string.notif_streak_sub),
                checked = s.streakAtRiskEnabled,
                onChecked = { v -> if (v) onRequestNotificationPermission(); push { it.copy(streakAtRiskEnabled = v) } }
            )
            NotifToggleRow(
                title = stringResource(R.string.notif_weekly_toggle),
                subtitle = stringResource(R.string.notif_weekly_sub),
                checked = s.weeklySummaryEnabled,
                onChecked = { v -> if (v) onRequestNotificationPermission(); push { it.copy(weeklySummaryEnabled = v) } }
            )
            NotifToggleRow(
                title = stringResource(R.string.notif_long_shift_toggle),
                subtitle = stringResource(R.string.notif_long_shift_sub),
                checked = s.longShiftAlertEnabled,
                onChecked = { v -> if (v) onRequestNotificationPermission(); push { it.copy(longShiftAlertEnabled = v) } }
            )
        }

        OutlinedButton(onClick = onSwitchToShifts, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
            Text(stringResource(R.string.switch_to_shifts))
        }
        Text(stringResource(R.string.offline_note), color = colors.textSecondary, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
    }
}

private fun fmt(v: Double): String =
    if (v == 0.0) "" else if (v % 1.0 == 0.0) String.format(Locale.US, "%.0f", v) else String.format(Locale.US, "%.2f", v)


@Composable
private fun NotifToggleRow(title: String, subtitle: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    val colors = LocalShiftColors.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, color = colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(subtitle, color = colors.textSecondary, fontSize = 12.sp)
        }
        Switch(checked = checked, onCheckedChange = onChecked)
    }
}
