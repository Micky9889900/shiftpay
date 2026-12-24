package com.frostcoregames.shiftpay.ui.trucker

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.frostcoregames.shiftpay.R
import com.frostcoregames.shiftpay.domain.PayCalculator
import com.frostcoregames.shiftpay.trucker.*
import com.frostcoregames.shiftpay.ui.theme.LocalShiftColors
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

private fun fmtNum(v: Double): String =
    if (v == 0.0) "" else if (v % 1.0 == 0.0) String.format(Locale.US, "%.0f", v) else String.format(Locale.US, "%.2f", v)

@Composable
fun TripEditorDialog(
    initial: TripEntry?,
    settings: TruckerSettings,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onSave: (TripEntry) -> Unit
) {
    val colors = LocalShiftColors.current
    val zone = ZoneId.systemDefault()
    val unit = settings.distanceUnit

    val startZ = initial?.let { Instant.ofEpochMilli(it.startEpochMillis).atZone(zone) }
    val endZ = initial?.let { Instant.ofEpochMilli(it.endEpochMillis).atZone(zone) }

    var date by remember { mutableStateOf(startZ?.toLocalDate() ?: LocalDate.now(zone)) }
    var startMin by remember { mutableStateOf(startZ?.let { it.hour * 60 + it.minute } ?: 6 * 60) }
    var endDayOffset by remember { mutableStateOf(if (startZ != null && endZ != null) (endZ.toLocalDate().toEpochDay() - startZ.toLocalDate().toEpochDay()).toInt().coerceIn(0, 14) else 0) }
    var endMin by remember { mutableStateOf(endZ?.let { it.hour * 60 + it.minute } ?: 16 * 60) }
    var from by remember { mutableStateOf(initial?.fromLocation ?: "") }
    var to by remember { mutableStateOf(initial?.toLocation ?: "") }
    var loadNo by remember { mutableStateOf(initial?.loadNumber ?: "") }
    var distance by remember { mutableStateOf(initial?.let { fmtNum(unit.fromKm(it.distanceKm)) } ?: "") }
    var payMode by remember { mutableStateOf(initial?.payMode ?: settings.payMode) }
    var rate by remember {
        mutableStateOf(
            initial?.let {
                fmtNum(if (it.payMode == TripPayMode.PER_DISTANCE && unit == DistanceUnit.MILES) it.rateValue * DistanceUnit.KM_PER_MILE else it.rateValue)
            } ?: when (settings.payMode) {
                TripPayMode.PER_DISTANCE -> fmtNum(settings.ratePerUnit())
                TripPayMode.PER_LOAD -> fmtNum(settings.ratePerLoad)
                TripPayMode.PERCENT_OF_LOAD -> ""
                TripPayMode.HOURLY -> fmtNum(settings.hourlyRate)
            }
        )
    }
    var percent by remember { mutableStateOf(initial?.let { fmtNum(it.percentValue) } ?: fmtNum(settings.percentOfLoad)) }
    var detention by remember { mutableStateOf(initial?.detentionMinutes?.takeIf { it > 0 }?.toString() ?: "") }
    var natDays by remember { mutableStateOf(initial?.nationalDaysAway ?: 0) }
    var intlDays by remember { mutableStateOf(initial?.internationalDaysAway ?: 0) }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }

    // v1.3 truck type / vehicle / extras
    val activeVehicle = settings.activeVehicle()
    var vehicleId by remember {
        mutableStateOf(
            if (initial != null) initial.vehicleId
            else activeVehicle?.id ?: ""
        )
    }
    val tripType: TruckType? = if (initial != null && initial.vehicleId.isEmpty() && initial.truckType == null && vehicleId.isEmpty()) null
        else settings.vehicles.firstOrNull { it.id == vehicleId }?.type ?: initial?.truckType ?: activeVehicle?.type
    var extras by remember { mutableStateOf(initial?.extras ?: TruckerPayCalculator.defaultExtras(settings)) }

    val startMs = date.atTime(LocalTime.of(startMin / 60, startMin % 60)).atZone(zone).toInstant().toEpochMilli()
    val endMs = date.plusDays(endDayOffset.toLong()).atTime(LocalTime.of(endMin / 60, endMin % 60)).atZone(zone).toInstant().toEpochMilli()
    val distKm = unit.toKm(parseDecimal(distance) ?: 0.0)
    val rateVal = parseDecimal(rate) ?: 0.0
    val storedRate = if (payMode == TripPayMode.PER_DISTANCE && unit == DistanceUnit.MILES) rateVal / DistanceUnit.KM_PER_MILE else rateVal

    val draft = TripEntry(
        id = initial?.id ?: "preview",
        startEpochMillis = startMs,
        endEpochMillis = maxOf(endMs, startMs),
        fromLocation = from.trim(),
        toLocation = to.trim(),
        loadNumber = loadNo.trim(),
        distanceKm = distKm,
        payMode = payMode,
        rateValue = storedRate,
        percentValue = parseDecimal(percent) ?: 0.0,
        detentionMinutes = detention.toIntOrNull() ?: 0,
        nationalDaysAway = natDays,
        internationalDaysAway = intlDays,
        notes = notes.trim(),
        vehicleId = vehicleId,
        truckType = tripType,
        extras = extras
    )
    val bd = TruckerPayCalculator.breakdown(draft, settings)
    val dateFmt = remember { DateTimeFormatter.ofPattern("EEE, MMM d") }
    val sym = currencySymbol.trim()

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.94f).clip(RoundedCornerShape(24.dp)).border(1.dp, colors.border, RoundedCornerShape(24.dp)),
            color = colors.surface
        ) {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(if (initial == null) stringResource(R.string.add_trip) else stringResource(R.string.edit_trip), style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = null, tint = colors.textSecondary) }
                }

                // Date + time
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.surfaceElevated).padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { date = date.minusDays(1) }) { Icon(Icons.Rounded.ChevronLeft, null, tint = colors.textPrimary) }
                    Text(date.format(dateFmt), color = colors.textPrimary, fontWeight = FontWeight.Bold)
                    IconButton(onClick = { date = date.plusDays(1) }) { Icon(Icons.Rounded.ChevronRight, null, tint = colors.textPrimary) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TimeAdjust(stringResource(R.string.start_time), startMin, { startMin = it }, Modifier.weight(1f))
                    TimeAdjust(stringResource(R.string.end_time), endMin, { endMin = it }, Modifier.weight(1f))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.ends_days_later), color = colors.textSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    IconButton(onClick = { if (endDayOffset > 0) endDayOffset-- }, modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.Remove, null, tint = colors.textPrimary) }
                    Text("+" + endDayOffset + "d", color = colors.textPrimary, fontWeight = FontWeight.Bold)
                    IconButton(onClick = { if (endDayOffset < 14) endDayOffset++ }, modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.Add, null, tint = colors.textPrimary) }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(from, { from = it }, label = { Text(stringResource(R.string.from_location)) }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(to, { to = it }, label = { Text(stringResource(R.string.to_location)) }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(loadNo, { loadNo = it }, label = { Text(stringResource(R.string.load_number)) }, singleLine = true, modifier = Modifier.weight(1f))
                    DecimalField(distance, { distance = it }, stringResource(R.string.distance_in_unit, unit.label), Modifier.weight(1f))
                }

                Text(stringResource(R.string.pay_mode), color = colors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                ChoiceChips(TripPayMode.values().toList(), payMode, { payModeLabel(it) }, { payMode = it }, perRow = 2)

                if (payMode == TripPayMode.PERCENT_OF_LOAD) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DecimalField(rate, { rate = it }, stringResource(R.string.load_revenue, sym), Modifier.weight(1f))
                        DecimalField(percent, { percent = it }, stringResource(R.string.percent_of_load), Modifier.weight(1f))
                    }
                } else {
                    DecimalField(
                        rate, { rate = it },
                        when (payMode) {
                            TripPayMode.PER_DISTANCE -> stringResource(R.string.rate_per_unit, sym, unit.label)
                            TripPayMode.HOURLY -> stringResource(R.string.rate_hourly, sym)
                            else -> stringResource(R.string.rate_per_load, sym)
                        },
                        Modifier.fillMaxWidth()
                    )
                }

                DecimalField(detention, { detention = it.filter { ch -> ch.isDigit() } }, stringResource(R.string.detention_minutes, settings.detentionFreeMinutes), Modifier.fillMaxWidth())

                CounterRow(stringResource(R.string.days_away_national), natDays) { natDays = it }
                if (settings.perDiemInternational > 0 || intlDays > 0) {
                    CounterRow(stringResource(R.string.days_away_international), intlDays) { intlDays = it }
                }

                if (settings.vehicles.size > 1) {
                    Text(stringResource(R.string.vehicle_label), color = colors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    ChoiceChips(
                        settings.vehicles.map { it.id }, vehicleId.ifEmpty { activeVehicle?.id },
                        { id -> val i = settings.vehicles.indexOfFirst { it.id == id }; settings.vehicles.getOrNull(i)?.let { vehicleDisplayName(it, i) } ?: id },
                        { vehicleId = it }, perRow = 2
                    )
                }
                TripExtrasEditor(tripType, extras, settings, sym) { extras = it }

                OutlinedTextField(notes, { notes = it }, label = { Text(stringResource(R.string.notes_optional)) }, singleLine = true, modifier = Modifier.fillMaxWidth())

                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .background(colors.emeraldSoft.copy(alpha = if (colors.isDark) 0.45f else 0.7f))
                        .border(1.dp, colors.emerald.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                        .padding(14.dp)
                ) {
                    LabeledValue(stringResource(R.string.trip_pay), PayCalculator.formatMoney(bd.tripPayCents, currencySymbol))
                    LabeledValue(stringResource(R.string.detention_pay), PayCalculator.formatMoney(bd.detentionPayCents, currencySymbol))
                    LabeledValue(stringResource(R.string.per_diem), PayCalculator.formatMoney(bd.perDiemCents, currencySymbol))
                    ExtrasPayRows(bd.extrasBreakdown, currencySymbol)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(stringResource(R.string.gross_total), color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                        Text(PayCalculator.formatMoney(bd.grossCents, currencySymbol), color = colors.emerald, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    }
                }

                Button(
                    onClick = { onSave(if (initial != null) draft else draft.copy(id = UUID.randomUUID().toString())) },
                    enabled = endMs >= startMs,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.emerald)
                ) { Text(stringResource(R.string.save_trip), color = Color.White, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun TimeAdjust(title: String, minutes: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalShiftColors.current
    Column(
        modifier = modifier.clip(RoundedCornerShape(14.dp)).background(colors.surfaceElevated).border(1.dp, colors.border, RoundedCornerShape(14.dp)).padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, color = colors.textSecondary, fontSize = 11.sp)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = { onChange((minutes - 15 + 1440) % 1440) }, modifier = Modifier.size(30.dp)) { Icon(Icons.Rounded.Remove, null, tint = colors.textPrimary, modifier = Modifier.size(18.dp)) }
            Text(String.format(Locale.US, "%02d:%02d", minutes / 60, minutes % 60), color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            IconButton(onClick = { onChange((minutes + 15) % 1440) }, modifier = Modifier.size(30.dp)) { Icon(Icons.Rounded.Add, null, tint = colors.textPrimary, modifier = Modifier.size(18.dp)) }
        }
    }
}

@Composable
fun CounterRow(label: String, value: Int, max: Int = 60, onChange: (Int) -> Unit) {
    val colors = LocalShiftColors.current
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = colors.textPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f))
        IconButton(onClick = { if (value > 0) onChange(value - 1) }, modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.Remove, null, tint = colors.textPrimary) }
        Text(value.toString(), color = colors.textPrimary, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp))
        IconButton(onClick = { if (value < max) onChange(value + 1) }, modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.Add, null, tint = colors.textPrimary) }
    }
}

@Composable
fun ExpenseEditorDialog(
    settings: TruckerSettings,
    currencySymbol: String,
    trips: List<TripEntry>,
    onDismiss: () -> Unit,
    onSave: (ExpenseEntry) -> Unit
) {
    val colors = LocalShiftColors.current
    var kind by remember { mutableStateOf(AdvanceKind.EXPENSE) }
    var category by remember { mutableStateOf(ExpenseCategory.FUEL) }
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(LocalDate.now()) }
    val zone = ZoneId.systemDefault()
    val sym = currencySymbol.trim()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_expense)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (settings.trackCashAdvances) {
                    ChoiceChips(
                        listOf(AdvanceKind.EXPENSE, AdvanceKind.ADVANCE), kind,
                        { if (it == AdvanceKind.EXPENSE) stringResource(R.string.expenses) else stringResource(R.string.cash_advance) },
                        { kind = it }
                    )
                }
                if (kind == AdvanceKind.EXPENSE) {
                    ChoiceChips(ExpenseCategory.values().toList(), category, { expenseCategoryLabel(it) }, { category = it }, perRow = 3)
                }
                DecimalField(amount, { amount = it }, stringResource(R.string.amount_with_symbol, sym), Modifier.fillMaxWidth())
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { date = date.minusDays(1) }) { Icon(Icons.Rounded.ChevronLeft, null) }
                    Text(date.format(DateTimeFormatter.ofPattern("EEE, MMM d")), fontWeight = FontWeight.Bold)
                    IconButton(onClick = { date = date.plusDays(1) }) { Icon(Icons.Rounded.ChevronRight, null) }
                }
                OutlinedTextField(note, { note = it }, label = { Text(stringResource(R.string.notes_optional)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                enabled = (parseDecimal(amount) ?: 0.0) > 0.0,
                onClick = {
                    val cents = Math.round((parseDecimal(amount) ?: 0.0) * 100.0)
                    val ms = if (date == LocalDate.now(zone)) System.currentTimeMillis() else date.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
                    onSave(ExpenseEntry(epochMillis = ms, category = if (kind == AdvanceKind.ADVANCE) ExpenseCategory.OTHER else category, amountCents = cents, note = note.trim(), kind = kind))
                }
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}
