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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.frostcoregames.shiftpay.R
import com.frostcoregames.shiftpay.domain.*
import com.frostcoregames.shiftpay.ui.theme.LocalShiftColors

@Composable
fun RulesScreen(
    state: AppStateData,
    showPrivacyButton: Boolean,
    onSelectActiveJob: (String) -> Unit,
    onSaveJobRule: (PayRule) -> Unit,
    onDeleteJobRule: (String) -> Unit,
    onUpdateCurrency: (String) -> Unit,
    onUpdateTheme: (ThemePreference) -> Unit,
    onOpenPrivacyOptions: () -> Unit,
    onSwitchToTrucker: (() -> Unit)? = null
) {
    val colors = LocalShiftColors.current
    val currency = Currencies.byCode(state.currencyCode)

    var editingJob by remember { mutableStateOf<PayRule?>(null) }
    var isCreatingJob by remember { mutableStateOf(false) }
    var showCurrencyPicker by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = stringResource(R.string.rules_title),
            style = MaterialTheme.typography.headlineMedium,
            color = colors.textPrimary
        )

        // Jobs & Pay Rules section
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Jobs & Pay Rules", color = colors.textSecondary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            TextButton(onClick = {
                isCreatingJob = true
                editingJob = PayRule(jobName = "Side Job")
            }) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add Job")
            }
        }

        state.jobs.forEach { job ->
            val isActive = job.id == state.activeJobId
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(colors.surface)
                    .border(
                        width = if (isActive) 1.5.dp else 1.dp,
                        color = if (isActive) colors.emerald else colors.border,
                        shape = RoundedCornerShape(18.dp)
                    )
                    .clickable { onSelectActiveJob(job.id) }
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(job.jobName, color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            if (isActive) {
                                Spacer(Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(colors.emerald.copy(alpha = 0.2f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text("ACTIVE", color = colors.emerald, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${currency.symbol}${String.format("%.2f", job.baseHourlyRate)}/hr  •  OT ${job.overtimeMultiplier}x after ${job.dailyOvertimeAfterHours.toInt()}h/d or ${job.weeklyOvertimeAfterHours.toInt()}h/w",
                            color = colors.textSecondary,
                            fontSize = 12.sp
                        )
                        Text(
                            text = "Night ${job.nightStartHour}:00–${job.nightEndHour}:00 (+${job.nightPremiumPercent.toInt()}%)  •  Wknd +${job.weekendPremiumPercent.toInt()}%  •  Break ${job.defaultBreakMinutes}m",
                            color = colors.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                    IconButton(onClick = { isCreatingJob = false; editingJob = job }) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit job", tint = colors.textPrimary)
                    }
                }
            }
        }

        // App Preferences
        Text("Preferences", color = colors.textSecondary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(colors.surface)
                .border(1.dp, colors.border, RoundedCornerShape(18.dp))
        ) {
            // Currency row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showCurrencyPicker = true }
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CurrencyExchange, contentDescription = null, tint = colors.emerald)
                    Spacer(Modifier.width(12.dp))
                    Text("Currency", color = colors.textPrimary, fontWeight = FontWeight.Medium)
                }
                Text("${currency.code} (${currency.symbol.trim()})", color = colors.textSecondary, fontWeight = FontWeight.SemiBold)
            }

            HorizontalDivider(color = colors.border)

            // Theme row
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.DarkMode, contentDescription = null, tint = colors.cyan)
                    Spacer(Modifier.width(12.dp))
                    Text("Appearance", color = colors.textPrimary, fontWeight = FontWeight.Medium)
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ThemePreference.values().forEach { pref ->
                        val active = state.themePreference == pref
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) colors.emerald.copy(alpha = 0.2f) else colors.surfaceElevated)
                                .border(1.dp, if (active) colors.emerald else colors.border, RoundedCornerShape(10.dp))
                                .clickable { onUpdateTheme(pref) }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = pref.name.lowercase().replaceFirstChar { it.uppercase() },
                                color = if (active) colors.emerald else colors.textPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            if (showPrivacyButton) {
                HorizontalDivider(color = colors.border)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenPrivacyOptions() }
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.PrivacyTip, contentDescription = null, tint = colors.amber)
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(R.string.privacy_options), color = colors.textPrimary, fontWeight = FontWeight.Medium)
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.textSecondary)
                }
            }
        }

        if (onSwitchToTrucker != null) {
            OutlinedButton(
                onClick = onSwitchToTrucker,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(stringResource(R.string.switch_to_trucker))
            }
        }

        // Offline storage note
        Text(
            text = "All shift data stays 100% private on your device. No account required.",
            color = colors.textSecondary,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        Spacer(Modifier.height(8.dp))
    }

    if (showCurrencyPicker) {
        AlertDialog(
            onDismissRequest = { showCurrencyPicker = false },
            title = { Text("Select Currency") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Currencies.ALL.forEach { c ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onUpdateCurrency(c.code)
                                    showCurrencyPicker = false
                                }
                                .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${c.name} (${c.code})", fontWeight = if (c.code == state.currencyCode) FontWeight.Bold else FontWeight.Normal)
                            Text(c.symbol.trim(), color = colors.emerald, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCurrencyPicker = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    editingJob?.let { jobToEdit ->
        JobRuleEditorDialog(
            rule = jobToEdit,
            canDelete = !isCreatingJob && state.jobs.size > 1,
            currencySymbol = currency.symbol,
            onDismiss = { editingJob = null },
            onDelete = {
                onDeleteJobRule(jobToEdit.id)
                editingJob = null
            },
            onSave = { updated ->
                onSaveJobRule(updated)
                editingJob = null
            }
        )
    }
}

@Composable
private fun JobRuleEditorDialog(
    rule: PayRule,
    canDelete: Boolean,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
    onSave: (PayRule) -> Unit
) {
    val colors = LocalShiftColors.current
    var name by remember { mutableStateOf(rule.jobName) }
    var rate by remember { mutableStateOf(rule.baseHourlyRate.toString()) }
    var dailyOt by remember { mutableStateOf(rule.dailyOvertimeAfterHours.toString()) }
    var weeklyOt by remember { mutableStateOf(rule.weeklyOvertimeAfterHours.toString()) }
    var otMult by remember { mutableStateOf(rule.overtimeMultiplier.toString()) }
    var nightStart by remember { mutableStateOf(rule.nightStartHour.toString()) }
    var nightEnd by remember { mutableStateOf(rule.nightEndHour.toString()) }
    var nightPct by remember { mutableStateOf(rule.nightPremiumPercent.toString()) }
    var wkndPct by remember { mutableStateOf(rule.weekendPremiumPercent.toString()) }
    var holPct by remember { mutableStateOf(rule.holidayPremiumPercent.toString()) }
    var breakMin by remember { mutableStateOf(rule.defaultBreakMinutes.toString()) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .clip(RoundedCornerShape(24.dp))
                .border(1.dp, colors.border, RoundedCornerShape(24.dp)),
            color = colors.surface
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Pay Rules", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Job Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = rate,
                    onValueChange = { rate = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                    label = { Text("Base Hourly Rate (${currencySymbol.trim()}/hr)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = dailyOt,
                        onValueChange = { dailyOt = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("Daily OT (hrs)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = weeklyOt,
                        onValueChange = { weeklyOt = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("Weekly OT (hrs)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = otMult,
                        onValueChange = { otMult = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("OT Multiplier (x)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = breakMin,
                        onValueChange = { breakMin = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Default Break (m)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = nightStart,
                        onValueChange = { nightStart = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Night Start (0–23)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = nightEnd,
                        onValueChange = { nightEnd = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Night End (0–23)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = nightPct,
                        onValueChange = { nightPct = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("Night +%") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = wkndPct,
                        onValueChange = { wkndPct = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("Wknd +%") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = holPct,
                        onValueChange = { holPct = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("Hol +%") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (canDelete) {
                        OutlinedButton(
                            onClick = onDelete,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.coral),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(stringResource(R.string.delete))
                        }
                    }
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(stringResource(R.string.cancel))
                    }
                    Button(
                        onClick = {
                            onSave(
                                rule.copy(
                                    jobName = name.trim().ifEmpty { "Job" },
                                    baseHourlyRate = rate.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.1) ?: rule.baseHourlyRate,
                                    dailyOvertimeAfterHours = dailyOt.toDoubleOrNull()?.coerceAtLeast(0.0) ?: rule.dailyOvertimeAfterHours,
                                    weeklyOvertimeAfterHours = weeklyOt.toDoubleOrNull()?.coerceAtLeast(0.0) ?: rule.weeklyOvertimeAfterHours,
                                    overtimeMultiplier = otMult.toDoubleOrNull()?.coerceAtLeast(1.0) ?: rule.overtimeMultiplier,
                                    nightStartHour = (nightStart.toIntOrNull() ?: rule.nightStartHour).coerceIn(0, 23),
                                    nightEndHour = (nightEnd.toIntOrNull() ?: rule.nightEndHour).coerceIn(0, 23),
                                    nightPremiumPercent = nightPct.toDoubleOrNull()?.coerceAtLeast(0.0) ?: rule.nightPremiumPercent,
                                    weekendPremiumPercent = wkndPct.toDoubleOrNull()?.coerceAtLeast(0.0) ?: rule.weekendPremiumPercent,
                                    holidayPremiumPercent = holPct.toDoubleOrNull()?.coerceAtLeast(0.0) ?: rule.holidayPremiumPercent,
                                    defaultBreakMinutes = (breakMin.toIntOrNull() ?: rule.defaultBreakMinutes).coerceIn(0, 240)
                                )
                            )
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.emerald)
                    ) {
                        Text(stringResource(R.string.save), color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
