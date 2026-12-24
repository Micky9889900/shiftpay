package com.frostcoregames.shiftpay.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frostcoregames.shiftpay.R
import com.frostcoregames.shiftpay.domain.Currencies
import com.frostcoregames.shiftpay.domain.PayRule
import com.frostcoregames.shiftpay.ui.theme.LocalShiftColors

@Composable
fun OnboardingScreen(
    onFinish: (currencyCode: String, weeklyGoalCents: Long, initialRule: PayRule) -> Unit
) {
    val colors = LocalShiftColors.current
    var step by remember { mutableStateOf(0) }

    var currencyCode by remember { mutableStateOf("EUR") }
    var jobName by remember { mutableStateOf("Warehouse / Shift Job") }
    var hourlyRateText by remember { mutableStateOf("8.50") }
    var weeklyGoalText by remember { mutableStateOf("350") }

    var otAfterHoursText by remember { mutableStateOf("8") }
    var otMultiplierText by remember { mutableStateOf("1.5") }
    var nightPctText by remember { mutableStateOf("25") }
    var weekendPctText by remember { mutableStateOf("25") }
    var breakMinText by remember { mutableStateOf("30") }

    val selectedCurrency = Currencies.byCode(currencyCode)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp)
    ) {
        // Step progress pills
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            repeat(3) { idx ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(if (idx <= step) colors.emerald else colors.border)
                )
            }
        }

        Spacer(Modifier.height(28.dp))

        Box(modifier = Modifier.weight(1f)) {
            AnimatedContent(targetState = step, label = "onboardingStep") { currentStep ->
                when (currentStep) {
                    0 -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Brush.linearGradient(listOf(colors.emerald, colors.cyan))),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Payments, contentDescription = null, tint = Color.White, modifier = Modifier.size(30.dp))
                            }
                            Spacer(Modifier.height(20.dp))
                            Text(
                                text = stringResource(R.string.onboarding_title_1),
                                style = MaterialTheme.typography.headlineMedium,
                                color = colors.textPrimary
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = stringResource(R.string.onboarding_sub_1),
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.textSecondary
                            )
                            Spacer(Modifier.height(24.dp))
                            Text("Select your currency", color = colors.textSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(10.dp))
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(3),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                items(Currencies.ALL) { c ->
                                    val selected = c.code == currencyCode
                                    Column(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(if (selected) colors.emerald.copy(alpha = 0.16f) else colors.surface)
                                            .border(
                                                1.5.dp,
                                                if (selected) colors.emerald else colors.border,
                                                RoundedCornerShape(14.dp)
                                            )
                                            .clickable { currencyCode = c.code }
                                            .padding(vertical = 12.dp, horizontal = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(c.symbol.trim(), color = if (selected) colors.emerald else colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                        Text(c.code, color = colors.textSecondary, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                        ) {
                            Text(
                                text = stringResource(R.string.onboarding_title_2),
                                style = MaterialTheme.typography.headlineMedium,
                                color = colors.textPrimary
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.onboarding_sub_2),
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.textSecondary
                            )
                            Spacer(Modifier.height(24.dp))

                            OutlinedTextField(
                                value = jobName,
                                onValueChange = { jobName = it },
                                label = { Text("Job / Role Name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(14.dp))
                            OutlinedTextField(
                                value = hourlyRateText,
                                onValueChange = { hourlyRateText = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                                label = { Text("Base Hourly Rate (${selectedCurrency.symbol.trim()}/hr)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(14.dp))
                            OutlinedTextField(
                                value = weeklyGoalText,
                                onValueChange = { weeklyGoalText = it.filter { ch -> ch.isDigit() } },
                                label = { Text("Weekly Earnings Goal (${selectedCurrency.symbol.trim()})") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    else -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                        ) {
                            Text(
                                text = stringResource(R.string.onboarding_title_3),
                                style = MaterialTheme.typography.headlineMedium,
                                color = colors.textPrimary
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.onboarding_sub_3),
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.textSecondary
                            )
                            Spacer(Modifier.height(20.dp))

                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                OutlinedTextField(
                                    value = otAfterHoursText,
                                    onValueChange = { otAfterHoursText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                                    label = { Text("OT after (hrs/day)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = otMultiplierText,
                                    onValueChange = { otMultiplierText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                                    label = { Text("OT multiplier (x)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                OutlinedTextField(
                                    value = nightPctText,
                                    onValueChange = { nightPctText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                                    label = { Text("Night + (%) 22–06") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = weekendPctText,
                                    onValueChange = { weekendPctText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                                    label = { Text("Weekend + (%)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            OutlinedTextField(
                                value = breakMinText,
                                onValueChange = { breakMinText = it.filter { ch -> ch.isDigit() } },
                                label = { Text("Default Unpaid Break (minutes)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (step > 0) {
                OutlinedButton(
                    onClick = { step-- },
                    modifier = Modifier.height(54.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text("Back")
                }
            }
            Button(
                onClick = {
                    if (step < 2) {
                        step++
                    } else {
                        val rate = hourlyRateText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.5) ?: 8.50
                        val goalCents = ((weeklyGoalText.toLongOrNull() ?: 350L).coerceAtLeast(10L)) * 100L
                        val rule = PayRule(
                            id = "default-job",
                            jobName = jobName.trim().ifEmpty { "Main Shift Job" },
                            baseHourlyRate = rate,
                            dailyOvertimeAfterHours = otAfterHoursText.toDoubleOrNull() ?: 8.0,
                            weeklyOvertimeAfterHours = 40.0,
                            overtimeMultiplier = (otMultiplierText.toDoubleOrNull() ?: 1.5).coerceAtLeast(1.0),
                            nightStartHour = 22,
                            nightEndHour = 6,
                            nightPremiumPercent = nightPctText.toDoubleOrNull() ?: 25.0,
                            weekendPremiumPercent = weekendPctText.toDoubleOrNull() ?: 25.0,
                            holidayPremiumPercent = 100.0,
                            defaultBreakMinutes = breakMinText.toIntOrNull() ?: 30
                        )
                        onFinish(currencyCode, goalCents, rule)
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .height(54.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.emerald)
            ) {
                Text(
                    text = if (step < 2) stringResource(R.string.next) else stringResource(R.string.start_tracking),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            }
        }
    }
}
