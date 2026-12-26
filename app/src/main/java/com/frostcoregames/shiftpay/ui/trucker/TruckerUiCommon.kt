package com.frostcoregames.shiftpay.ui.trucker

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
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
import com.frostcoregames.shiftpay.trucker.*
import com.frostcoregames.shiftpay.ui.theme.LocalShiftColors

fun parseDecimal(text: String): Double? = text.trim().replace(',', '.').replace(" ", "").toDoubleOrNull()

@Composable
fun regionLabel(region: TruckerRegion): String = stringResource(
    when (region) {
        TruckerRegion.EUROPE -> R.string.region_europe
        TruckerRegion.USA -> R.string.region_usa
        TruckerRegion.CANADA -> R.string.region_canada
        TruckerRegion.AFRICA -> R.string.region_africa
        TruckerRegion.MIDDLE_EAST -> R.string.region_middle_east
        TruckerRegion.LATIN_AMERICA -> R.string.region_latin_america
        TruckerRegion.OTHER -> R.string.region_other
    }
)

@Composable
fun payModeLabel(mode: TripPayMode): String = stringResource(
    when (mode) {
        TripPayMode.PER_DISTANCE -> R.string.pay_per_distance
        TripPayMode.PER_LOAD -> R.string.pay_per_load
        TripPayMode.PERCENT_OF_LOAD -> R.string.pay_percent_load
        TripPayMode.HOURLY -> R.string.pay_hourly
    }
)

@Composable
fun ruleSetLabel(rule: HoursRuleSet): String = stringResource(
    when (rule) {
        HoursRuleSet.EU -> R.string.rules_eu
        HoursRuleSet.US -> R.string.rules_us
        HoursRuleSet.CANADA -> R.string.rules_canada
        HoursRuleSet.CUSTOM -> R.string.rules_custom
        HoursRuleSet.NONE -> R.string.rules_none
    }
)

@Composable
fun expenseCategoryLabel(c: ExpenseCategory): String = stringResource(
    when (c) {
        ExpenseCategory.FUEL -> R.string.exp_fuel
        ExpenseCategory.TOLLS -> R.string.exp_tolls
        ExpenseCategory.PARKING -> R.string.exp_parking
        ExpenseCategory.FOOD -> R.string.exp_food
        ExpenseCategory.OTHER -> R.string.exp_other
    }
)

@Composable
fun driveStatusLabel(s: DriveStatus): String = stringResource(
    when (s) {
        DriveStatus.DRIVING -> R.string.status_driving
        DriveStatus.OTHER_WORK -> R.string.status_other_work
        DriveStatus.BREAK -> R.string.status_break
        DriveStatus.REST -> R.string.status_rest
    }
)

@Composable
fun <T> ChoiceChips(
    options: List<T>,
    selected: T?,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    perRow: Int = 2,
    showCheck: Boolean = false
) {
    val colors = LocalShiftColors.current
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.chunked(perRow).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { opt ->
                    val active = opt != null && opt == selected
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(13.dp))
                            .background(
                                if (active && showCheck) Color(0xFF149C36)
                                else if (active) colors.emerald.copy(alpha = 0.18f)
                                else colors.surface
                            )
                            .border(if (active) 1.5.dp else 1.dp, if (active) colors.emerald else colors.border, RoundedCornerShape(13.dp))
                            .clickable { onSelect(opt) }
                            .padding(horizontal = 10.dp, vertical = 11.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                            if (active && showCheck) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                            }
                            Text(
                                label(opt),
                                color = if (active && showCheck) Color.White else if (active) colors.emerald else colors.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 2
                            )
                        }
                    }
                }
                repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalShiftColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colors.surface)
            .border(1.dp, colors.border, RoundedCornerShape(20.dp))
            .padding(16.dp),
        content = content
    )
}

@Composable
fun DecimalField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null
) {
    val colors = LocalShiftColors.current
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }) },
        label = { Text(label) },
        leadingIcon = leadingIcon,
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = colors.emerald,
            unfocusedBorderColor = colors.border,
            focusedContainerColor = colors.surfaceElevated.copy(alpha = 0.55f),
            unfocusedContainerColor = colors.surfaceElevated.copy(alpha = 0.35f)
        ),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier
    )
}

@Composable
fun LabeledValue(label: String, value: String, valueColor: Color? = null, modifier: Modifier = Modifier) {
    val colors = LocalShiftColors.current
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = colors.textSecondary, fontSize = 13.sp)
        Text(value, color = valueColor ?: colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
    }
}
