package com.frostcoregames.shiftpay.ui.trucker

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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

data class SetupResult(
    val languageTag: String,
    val ageRange: AgeRange,
    val region: TruckerRegion,
    val countryCode: String,
    val currencyCode: String,
    val settings: TruckerSettings,
    val weeklyGoalCents: Long,
    val dataConsent: DataConsent,
    val truckType: TruckType = TruckType.OTHER
)

/**
 * Trucker onboarding: language + age -> region (+country) -> pay & rules -> anonymous data consent.
 * [legacyShiftUser] shows an option to keep the classic shift screens (v1.0 users).
 */
@Composable
fun TruckerSetupScreen(
    initial: AppStateData,
    legacyShiftUser: Boolean,
    onLanguageChange: (String) -> Unit,
    onKeepShifts: () -> Unit,
    onFinish: (SetupResult) -> Unit
) {
    val colors = LocalShiftColors.current
    val context = LocalContext.current
    val deviceCountry = remember { Locale.getDefault().country ?: "" }

    var step by remember { mutableStateOf(0) }
    var language by remember { mutableStateOf(initial.profile.languageTag) }
    var age by remember { mutableStateOf(initial.profile.ageRange) }
    var region by remember { mutableStateOf(if (initial.trucker.setupCompleted) initial.trucker.settings.region else Countries.guessRegion(deviceCountry)) }
    var country by remember { mutableStateOf(initial.profile.countryCode.ifBlank { deviceCountry.uppercase(Locale.US) }) }
    val preset = RegionPresets.forRegion(region)
    var settings by remember(region) { mutableStateOf(if (initial.trucker.setupCompleted) initial.trucker.settings else preset.settings) }
    var currency by remember(region) { mutableStateOf(if (initial.trucker.setupCompleted) initial.currencyCode else preset.currencyCode) }
    var rateText by remember(region) {
        mutableStateOf(
            when (settings.payMode) {
                TripPayMode.PER_DISTANCE -> if (settings.ratePerKm > 0) String.format(Locale.US, "%.2f", settings.ratePerUnit()) else ""
                TripPayMode.PER_LOAD -> if (settings.ratePerLoad > 0) String.format(Locale.US, "%.2f", settings.ratePerLoad) else ""
                TripPayMode.PERCENT_OF_LOAD -> String.format(Locale.US, "%.0f", settings.percentOfLoad)
                TripPayMode.HOURLY -> String.format(Locale.US, "%.2f", settings.hourlyRate)
            }
        )
    }
    var perDiemText by remember(region) { mutableStateOf(if (settings.perDiemPerDay > 0) settings.perDiemPerDay.toString() else "") }
    var goalText by remember { mutableStateOf((initial.weeklyGoalCents / 100).toString()) }
    var consent by remember { mutableStateOf<DataConsent?>(null) }
    // v1.3 truck type step (pre-selected from region, or the saved active vehicle)
    var truckTouched by remember { mutableStateOf(initial.trucker.settings.vehicles.isNotEmpty()) }
    var truckType by remember { mutableStateOf(initial.trucker.settings.activeTruckType() ?: TruckType.defaultForRegion(region)) }
    LaunchedEffect(region) { if (!truckTouched) truckType = TruckType.defaultForRegion(region) }

    val underAge = age == AgeRange.UNDER_18
    val totalSteps = 5

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(22.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(totalSteps) { idx ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .background(if (idx <= step) colors.emerald else colors.border, RoundedCornerShape(2.dp))
                )
            }
        }
        Spacer(Modifier.height(22.dp))

        Box(modifier = Modifier.weight(1f)) {
            AnimatedContent(targetState = step, label = "setup") { s ->
                Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    when (s) {
                        0 -> {
                            Text(stringResource(R.string.setup_welcome_title), style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                            Spacer(Modifier.height(6.dp))
                            Text(stringResource(R.string.setup_welcome_sub), color = colors.textSecondary, fontSize = 14.sp)
                            Spacer(Modifier.height(20.dp))
                            Text(stringResource(R.string.setup_language), color = colors.textSecondary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Spacer(Modifier.height(8.dp))
                            ChoiceChips(
                                options = listOf("") + AppLanguages.ALL.map { it.first },
                                selected = language,
                                label = { tag -> if (tag.isEmpty()) stringResource(R.string.language_device) else AppLanguages.ALL.first { it.first == tag }.second },
                                onSelect = { language = it; onLanguageChange(it) },
                                perRow = 3
                            )
                            Spacer(Modifier.height(20.dp))
                            Text(stringResource(R.string.setup_age), color = colors.textSecondary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Spacer(Modifier.height(8.dp))
                            ChoiceChips(
                                options = AgeRange.values().toList(),
                                selected = age,
                                label = { it.label },
                                onSelect = { age = it },
                                perRow = 3
                            )
                            if (underAge) {
                                Spacer(Modifier.height(12.dp))
                                Text(stringResource(R.string.setup_under_18), color = colors.coral, fontSize = 13.sp)
                            }
                            if (legacyShiftUser) {
                                Spacer(Modifier.height(20.dp))
                                OutlinedButton(onClick = onKeepShifts, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                                    Text(stringResource(R.string.setup_keep_shifts))
                                }
                            }
                        }
                        1 -> {
                            Text(stringResource(R.string.setup_region_title), style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                            Spacer(Modifier.height(6.dp))
                            Text(stringResource(R.string.setup_region_sub), color = colors.textSecondary, fontSize = 14.sp)
                            Spacer(Modifier.height(18.dp))
                            ChoiceChips(
                                options = TruckerRegion.values().toList(),
                                selected = region,
                                label = { regionLabel(it) },
                                onSelect = { region = it },
                                perRow = 2
                            )
                            Spacer(Modifier.height(18.dp))
                            Text(stringResource(R.string.setup_country), color = colors.textSecondary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Spacer(Modifier.height(8.dp))
                            val countries = (Countries.BY_REGION[region] ?: emptyList()).let { if (country.isNotBlank() && country !in it) listOf(country) + it else it }
                            ChoiceChips(
                                options = countries.take(12),
                                selected = country,
                                label = { Countries.name(it) },
                                onSelect = { country = it },
                                perRow = 3
                            )
                        }
                        2 -> {
                            Text(stringResource(R.string.setup_truck_title), style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                            Spacer(Modifier.height(6.dp))
                            Text(stringResource(R.string.setup_truck_sub), color = colors.textSecondary, fontSize = 14.sp)
                            Spacer(Modifier.height(18.dp))
                            TruckTypePicker(truckType) { truckType = it; truckTouched = true }
                        }
                        3 -> {
                            Text(stringResource(R.string.setup_pay_title), style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                            Spacer(Modifier.height(6.dp))
                            Text(stringResource(R.string.setup_pay_sub), color = colors.textSecondary, fontSize = 14.sp)
                            Spacer(Modifier.height(16.dp))
                            Text(stringResource(R.string.pay_mode), color = colors.textSecondary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Spacer(Modifier.height(8.dp))
                            ChoiceChips(
                                options = TripPayMode.values().toList(),
                                selected = settings.payMode,
                                label = { payModeLabel(it) },
                                onSelect = { settings = settings.copy(payMode = it) },
                                perRow = 2
                            )
                            Spacer(Modifier.height(12.dp))
                            val symbol = Currencies.byCode(currency).symbol.trim()
                            val unit = settings.distanceUnit.label
                            DecimalField(
                                value = rateText,
                                onValueChange = { rateText = it },
                                label = when (settings.payMode) {
                                    TripPayMode.PER_DISTANCE -> stringResource(R.string.rate_per_unit, symbol, unit)
                                    TripPayMode.PER_LOAD -> stringResource(R.string.rate_per_load, symbol)
                                    TripPayMode.PERCENT_OF_LOAD -> stringResource(R.string.percent_of_load)
                                    TripPayMode.HOURLY -> stringResource(R.string.rate_hourly, symbol)
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                DecimalField(perDiemText, { perDiemText = it }, stringResource(R.string.per_diem_per_day, symbol), Modifier.weight(1f))
                                DecimalField(goalText, { goalText = it }, stringResource(R.string.weekly_goal_amount, symbol), Modifier.weight(1f))
                            }
                            Spacer(Modifier.height(14.dp))
                            Text(stringResource(R.string.distance_unit), color = colors.textSecondary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Spacer(Modifier.height(8.dp))
                            ChoiceChips(
                                options = DistanceUnit.values().toList(),
                                selected = settings.distanceUnit,
                                label = { if (it == DistanceUnit.KM) stringResource(R.string.unit_km) else stringResource(R.string.unit_miles) },
                                onSelect = { settings = settings.copy(distanceUnit = it) }
                            )
                            Spacer(Modifier.height(14.dp))
                            Text(stringResource(R.string.driving_rules), color = colors.textSecondary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Spacer(Modifier.height(8.dp))
                            ChoiceChips(
                                options = HoursRuleSet.values().toList(),
                                selected = settings.ruleSet,
                                label = { ruleSetLabel(it) },
                                onSelect = { settings = settings.copy(ruleSet = it) },
                                perRow = 3
                            )
                            Spacer(Modifier.height(14.dp))
                            Text(stringResource(R.string.currency), color = colors.textSecondary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Spacer(Modifier.height(8.dp))
                            ChoiceChips(
                                options = Currencies.ALL.map { it.code },
                                selected = currency,
                                label = { code -> code + " " + Currencies.byCode(code).symbol.trim() },
                                onSelect = { currency = it },
                                perRow = 3
                            )
                        }
                        else -> {
                            Text(stringResource(R.string.consent_title), style = MaterialTheme.typography.headlineMedium, color = colors.textPrimary)
                            Spacer(Modifier.height(10.dp))
                            SectionCard {
                                Text(stringResource(R.string.consent_body), color = colors.textPrimary, fontSize = 14.sp)
                                Spacer(Modifier.height(10.dp))
                                Text(stringResource(R.string.consent_collected), color = colors.textSecondary, fontSize = 13.sp)
                                Spacer(Modifier.height(8.dp))
                                Text(stringResource(R.string.consent_never), color = colors.textSecondary, fontSize = 13.sp)
                                Spacer(Modifier.height(8.dp))
                                Text(stringResource(R.string.consent_change_later), color = colors.textSecondary, fontSize = 12.sp)
                            }
                            Spacer(Modifier.height(16.dp))
                            ChoiceChips(
                                options = listOf(DataConsent.GRANTED, DataConsent.DECLINED),
                                selected = consent ?: DataConsent.NOT_ASKED,
                                label = { if (it == DataConsent.GRANTED) stringResource(R.string.consent_yes) else stringResource(R.string.consent_no) },
                                onSelect = { consent = it },
                                perRow = 1
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (step > 0) {
                OutlinedButton(onClick = { step-- }, modifier = Modifier.height(54.dp), shape = RoundedCornerShape(16.dp)) {
                    Text(stringResource(R.string.back))
                }
            }
            val canContinue = when (step) {
                0 -> age != null && !underAge
                4 -> consent != null
                else -> true
            }
            Button(
                onClick = {
                    if (step < 4) {
                        step++
                    } else {
                        val rate = parseDecimal(rateText) ?: 0.0
                        val unit = settings.distanceUnit
                        val finalSettings = settings.copy(
                            region = region,
                            ratePerKm = if (settings.payMode == TripPayMode.PER_DISTANCE) (if (unit == DistanceUnit.MILES) rate / DistanceUnit.KM_PER_MILE else rate) else settings.ratePerKm,
                            ratePerLoad = if (settings.payMode == TripPayMode.PER_LOAD) rate else settings.ratePerLoad,
                            percentOfLoad = if (settings.payMode == TripPayMode.PERCENT_OF_LOAD) rate else settings.percentOfLoad,
                            hourlyRate = if (settings.payMode == TripPayMode.HOURLY) rate else settings.hourlyRate,
                            perDiemPerDay = parseDecimal(perDiemText) ?: 0.0
                        )
                        onFinish(
                            SetupResult(
                                languageTag = language,
                                ageRange = age ?: AgeRange.A25_34,
                                region = region,
                                countryCode = country,
                                currencyCode = currency,
                                settings = finalSettings,
                                weeklyGoalCents = ((goalText.toLongOrNull() ?: 0L).coerceAtLeast(0L)) * 100L,
                                dataConsent = consent ?: DataConsent.DECLINED,
                                truckType = truckType
                            )
                        )
                    }
                },
                enabled = canContinue,
                modifier = Modifier.weight(1f).height(54.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1CE04D))
            ) {
                Text(
                    if (step < 4) stringResource(R.string.next) else stringResource(R.string.start_tracking),
                    color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp
                )
                Spacer(Modifier.width(6.dp))
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
    }
}
