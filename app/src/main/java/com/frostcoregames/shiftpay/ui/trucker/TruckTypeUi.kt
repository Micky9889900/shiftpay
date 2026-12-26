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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frostcoregames.shiftpay.R
import com.frostcoregames.shiftpay.domain.PayCalculator
import com.frostcoregames.shiftpay.trucker.*
import com.frostcoregames.shiftpay.ui.theme.LocalShiftColors
import java.util.Locale

@Composable
fun truckTypeLabel(type: TruckType?): String = stringResource(
    when (type) {
        null -> R.string.truck_not_set
        TruckType.DRY_VAN -> R.string.truck_dry_van
        TruckType.REEFER -> R.string.truck_reefer
        TruckType.FLATBED -> R.string.truck_flatbed
        TruckType.HOTSHOT -> R.string.truck_hotshot
        TruckType.TANKER -> R.string.truck_tanker
        TruckType.HAZMAT -> R.string.truck_hazmat
        TruckType.CONTAINER -> R.string.truck_container
        TruckType.CAR_TRANSPORTER -> R.string.truck_car_transporter
        TruckType.TIPPER -> R.string.truck_tipper
        TruckType.BOX_TRUCK -> R.string.truck_box_truck
        TruckType.VAN -> R.string.truck_van
        TruckType.LTL -> R.string.truck_ltl
        TruckType.OTHER -> R.string.truck_other
    }
)

@Composable
fun vehicleDisplayName(v: TruckVehicle, index: Int): String =
    v.name.ifBlank { stringResource(R.string.vehicle_default_name, index + 1) } + " · " + truckTypeLabel(v.type)

private fun fmtX(v: Double): String =
    if (v == 0.0) "" else if (v % 1.0 == 0.0) String.format(Locale.US, "%.0f", v) else String.format(Locale.US, "%.2f", v)

/** Grid of truck types (2 per row). */
@Composable
fun TruckTypePicker(selected: TruckType?, onSelect: (TruckType) -> Unit) {
    ChoiceChips(TruckType.values().toList(), selected, { truckTypeLabel(it) }, onSelect, perRow = 2, showCheck = true)
}

/**
 * Per-type extras editor shown in the trip editor. Only the extras that fit [type] are shown;
 * a null type (no truck type chosen) shows nothing unless the trip already has extras recorded.
 */
@Composable
fun TripExtrasEditor(
    type: TruckType?,
    extras: TripExtras,
    settings: TruckerSettings,
    sym: String,
    onChange: (TripExtras) -> Unit
) {
    val colors = LocalShiftColors.current
    val showAll = type == null
    if (type == null && extras.isEmpty) return
    fun on(f: (TruckType) -> Boolean) = showAll || (type != null && f(type))

    // Local text state so typing "1." works
    var tarpRate by remember { mutableStateOf(fmtX(extras.tarpRate)) }
    var hazmat by remember { mutableStateOf(fmtX(extras.hazmatPercent)) }
    var reeferH by remember { mutableStateOf(fmtX(extras.reeferHours)) }
    var reeferL by remember { mutableStateOf(fmtX(extras.reeferLitres)) }
    var reeferRate by remember { mutableStateOf(fmtX(extras.reeferRatePerHour)) }
    var preCoolPay by remember { mutableStateOf(fmtX(extras.preCoolPay)) }
    var dropRate by remember { mutableStateOf(fmtX(extras.payPerDrop)) }
    var moveRate by remember { mutableStateOf(fmtX(extras.payPerMove)) }
    var portRate by remember { mutableStateOf(fmtX(extras.portRatePerHour)) }
    var carRate by remember { mutableStateOf(fmtX(extras.payPerCar)) }
    var tonnes by remember { mutableStateOf(fmtX(extras.tonnes)) }
    var tonneRate by remember { mutableStateOf(fmtX(extras.payPerTonne)) }
    var weight by remember { mutableStateOf(fmtX(extras.loadWeightTonnes)) }

    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.surfaceElevated)
            .border(1.dp, colors.border, RoundedCornerShape(14.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            stringResource(R.string.trip_extras) + (type?.let { " · " + truckTypeLabel(it) } ?: ""),
            color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp
        )
        if (on { it.usesTarp }) {
            CounterRow(stringResource(R.string.tarp_count), extras.tarpCount, max = 999) { onChange(extras.copy(tarpCount = it)) }
            DecimalField(tarpRate, { tarpRate = it; onChange(extras.copy(tarpRate = parseDecimal(it) ?: 0.0)) }, stringResource(R.string.tarp_rate, sym), Modifier.fillMaxWidth())
        }
        if (on { it.usesHazmat }) {
            DecimalField(hazmat, { hazmat = it; onChange(extras.copy(hazmatPercent = parseDecimal(it) ?: 0.0)) }, stringResource(R.string.hazmat_premium), Modifier.fillMaxWidth())
        }
        if (on { it.usesReefer }) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DecimalField(reeferH, { reeferH = it; onChange(extras.copy(reeferHours = parseDecimal(it) ?: 0.0)) }, stringResource(R.string.reefer_hours), Modifier.weight(1f))
                DecimalField(reeferL, { reeferL = it; onChange(extras.copy(reeferLitres = parseDecimal(it) ?: 0.0)) }, stringResource(R.string.reefer_litres), Modifier.weight(1f))
            }
            DecimalField(reeferRate, { reeferRate = it; onChange(extras.copy(reeferRatePerHour = parseDecimal(it) ?: 0.0)) }, stringResource(R.string.reefer_rate, sym), Modifier.fillMaxWidth())
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.pre_cool), color = colors.textPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Switch(checked = extras.preCool, onCheckedChange = { onChange(extras.copy(preCool = it)) })
            }
            if (extras.preCool) {
                DecimalField(preCoolPay, { preCoolPay = it; onChange(extras.copy(preCoolPay = parseDecimal(it) ?: 0.0)) }, stringResource(R.string.pre_cool_pay, sym), Modifier.fillMaxWidth())
            }
            OutlinedTextField(extras.tempNote, { onChange(extras.copy(tempNote = it.take(60))) }, label = { Text(stringResource(R.string.temp_note)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
        if (on { it.usesDrops }) {
            CounterRow(stringResource(R.string.drops_count), extras.drops, max = 999) { onChange(extras.copy(drops = it)) }
            DecimalField(dropRate, { dropRate = it; onChange(extras.copy(payPerDrop = parseDecimal(it) ?: 0.0)) }, stringResource(R.string.pay_per_drop, sym), Modifier.fillMaxWidth())
        }
        if (on { it.usesContainer }) {
            CounterRow(stringResource(R.string.moves_count), extras.moves, max = 999) { onChange(extras.copy(moves = it)) }
            DecimalField(moveRate, { moveRate = it; onChange(extras.copy(payPerMove = parseDecimal(it) ?: 0.0)) }, stringResource(R.string.pay_per_move, sym), Modifier.fillMaxWidth())
        }
        if (on { it.usesPortWait }) {
            DecimalField(
                if (extras.portWaitMinutes > 0) extras.portWaitMinutes.toString() else "",
                { v -> onChange(extras.copy(portWaitMinutes = v.filter { c -> c.isDigit() }.toIntOrNull() ?: 0)) },
                stringResource(R.string.port_wait_minutes), Modifier.fillMaxWidth()
            )
            DecimalField(
                portRate, { portRate = it; onChange(extras.copy(portRatePerHour = parseDecimal(it) ?: 0.0)) },
                stringResource(R.string.port_rate, sym), Modifier.fillMaxWidth()
            )
        }
        if (on { it.usesCars }) {
            CounterRow(stringResource(R.string.cars_count), extras.cars, max = 999) { onChange(extras.copy(cars = it)) }
            DecimalField(carRate, { carRate = it; onChange(extras.copy(payPerCar = parseDecimal(it) ?: 0.0)) }, stringResource(R.string.pay_per_car, sym), Modifier.fillMaxWidth())
        }
        if (on { it.usesTonnes }) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DecimalField(tonnes, { tonnes = it; onChange(extras.copy(tonnes = parseDecimal(it) ?: 0.0)) }, stringResource(R.string.tonnes_count), Modifier.weight(1f))
                DecimalField(tonneRate, { tonneRate = it; onChange(extras.copy(payPerTonne = parseDecimal(it) ?: 0.0)) }, stringResource(R.string.pay_per_tonne, sym), Modifier.weight(1f))
            }
        }
        if (showAll || (type != null && type.isHeavy)) {
            DecimalField(weight, { weight = it; onChange(extras.copy(loadWeightTonnes = parseDecimal(it) ?: 0.0)) }, stringResource(R.string.load_weight), Modifier.fillMaxWidth())
        }
    }
}

/** Itemised extras pay rows (only non-zero rows). */
@Composable
fun ExtrasPayRows(b: ExtrasPayBreakdown, currencySymbol: String) {
    val colors = LocalShiftColors.current
    val rows = listOf(
        R.string.tarp_pay to b.tarpCents,
        R.string.hazmat_pay to b.hazmatCents,
        R.string.reefer_pay to b.reeferCents,
        R.string.drops_pay to b.dropsCents,
        R.string.moves_pay to b.movesCents,
        R.string.port_wait_pay to b.portWaitCents,
        R.string.cars_pay to b.carsCents,
        R.string.tonnes_pay to b.tonnesCents
    ).filter { it.second != 0L }
    rows.forEach { (res, c) -> LabeledValue(stringResource(res), PayCalculator.formatMoney(c, currencySymbol), colors.cyan) }
}

/** Short summary of recorded extras for trip list rows. */
@Composable
fun extrasSummary(x: TripExtras): String {
    val parts = mutableListOf<String>()
    if (x.tarpCount > 0) parts += stringResource(R.string.tarp_count) + " " + x.tarpCount
    if (x.hazmatPercent > 0) parts += stringResource(R.string.hazmat_pay) + " " + fmtX(x.hazmatPercent) + "%"
    if (x.reeferHours > 0) parts += stringResource(R.string.reefer_hours) + " " + fmtX(x.reeferHours)
    if (x.tempNote.isNotBlank()) parts += x.tempNote
    if (x.drops > 0) parts += stringResource(R.string.drops_count) + " " + x.drops
    if (x.moves > 0) parts += stringResource(R.string.moves_count) + " " + x.moves
    if (x.cars > 0) parts += stringResource(R.string.cars_count) + " " + x.cars
    if (x.tonnes > 0) parts += fmtX(x.tonnes) + " t"
    if (x.loadWeightTonnes > 0) parts += stringResource(R.string.load_weight) + " " + fmtX(x.loadWeightTonnes)
    return parts.joinToString(" · ")
}

/** Vehicles manager + default extra rates, used in Rules. */
@Composable
fun VehiclesSection(settings: TruckerSettings, sym: String, onSettingsChange: (TruckerSettings) -> Unit) {
    val colors = LocalShiftColors.current
    var editing by remember { mutableStateOf<TruckVehicle?>(null) }
    var adding by remember { mutableStateOf(false) }
    val active = settings.activeVehicle()

    SectionCard {
        Text(stringResource(R.string.my_vehicles), color = colors.textPrimary, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.vehicle_hint), color = colors.textSecondary, fontSize = 11.sp)
        Spacer(Modifier.height(8.dp))
        if (settings.vehicles.isEmpty()) {
            Text(stringResource(R.string.truck_not_set), color = colors.textSecondary, fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
        }
        settings.vehicles.forEachIndexed { i, v ->
            val sel = v.id == active?.id
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(12.dp))
                    .background(if (sel) colors.emerald.copy(alpha = 0.16f) else colors.surfaceElevated)
                    .border(1.dp, if (sel) colors.emerald else colors.border, RoundedCornerShape(12.dp))
                    .clickable { onSettingsChange(settings.copy(activeVehicleId = v.id)) }
                    .padding(start = 12.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(if (sel) Icons.Rounded.RadioButtonChecked else Icons.Rounded.RadioButtonUnchecked, null, tint = if (sel) colors.emerald else colors.textSecondary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(vehicleDisplayName(v, i), color = colors.textPrimary, fontSize = 14.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium)
                    if (sel) Text(stringResource(R.string.vehicle_active), color = colors.emerald, fontSize = 11.sp)
                }
                IconButton(onClick = { editing = v }) { Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.edit_vehicle), tint = colors.textSecondary, modifier = Modifier.size(18.dp)) }
                IconButton(onClick = {
                    val rest = settings.vehicles.filterNot { it.id == v.id }
                    onSettingsChange(settings.copy(vehicles = rest, activeVehicleId = if (settings.activeVehicleId == v.id) rest.firstOrNull()?.id ?: "" else settings.activeVehicleId))
                }) { Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.remove_vehicle), tint = colors.textSecondary, modifier = Modifier.size(18.dp)) }
            }
        }
        Spacer(Modifier.height(6.dp))
        OutlinedButton(onClick = { adding = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.add_vehicle))
        }
    }

    val types = settings.vehicles.map { it.type }.toSet()
    if (types.isNotEmpty()) {
        ExtraRatesCard(types, settings, sym, onSettingsChange)
    }

    if (adding || editing != null) {
        VehicleDialog(
            initial = editing,
            defaultType = active?.type ?: TruckType.defaultForRegion(settings.region),
            onDismiss = { adding = false; editing = null },
            onSave = { v ->
                if (editing != null) {
                    onSettingsChange(settings.copy(vehicles = settings.vehicles.map { if (it.id == v.id) v else it }))
                } else {
                    onSettingsChange(settings.copy(vehicles = settings.vehicles + v, activeVehicleId = if (settings.vehicles.isEmpty()) v.id else settings.activeVehicleId))
                }
                adding = false; editing = null
            }
        )
    }
}

@Composable
private fun ExtraRatesCard(types: Set<TruckType>, settings: TruckerSettings, sym: String, onSettingsChange: (TruckerSettings) -> Unit) {
    val colors = LocalShiftColors.current
    val r = settings.extraRates
    fun any(f: (TruckType) -> Boolean) = types.any { f(it) || it == TruckType.OTHER }
    var tarp by remember { mutableStateOf(fmtX(r.tarpRate)) }
    var haz by remember { mutableStateOf(fmtX(r.hazmatPercent)) }
    var reefer by remember { mutableStateOf(fmtX(r.reeferRatePerHour)) }
    var pre by remember { mutableStateOf(fmtX(r.preCoolPay)) }
    var drop by remember { mutableStateOf(fmtX(r.payPerDrop)) }
    var move by remember { mutableStateOf(fmtX(r.payPerMove)) }
    var port by remember { mutableStateOf(fmtX(r.portRatePerHour)) }
    var car by remember { mutableStateOf(fmtX(r.payPerCar)) }
    var tonne by remember { mutableStateOf(fmtX(r.payPerTonne)) }
    fun push(t: (TruckExtraRates) -> TruckExtraRates) = onSettingsChange(settings.copy(extraRates = t(settings.extraRates)))

    val showTarp = any { it.usesTarp }; val showHaz = any { it.usesHazmat }; val showReefer = any { it.usesReefer }
    val showDrops = any { it.usesDrops }; val showCont = any { it.usesContainer }; val showCars = any { it.usesCars }; val showTonnes = any { it.usesTonnes }
    if (!(showTarp || showHaz || showReefer || showDrops || showCont || showCars || showTonnes)) return

    SectionCard {
        Text(stringResource(R.string.extra_rates_title), color = colors.textPrimary, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.extra_rates_hint), color = colors.textSecondary, fontSize = 11.sp)
        Spacer(Modifier.height(8.dp))
        if (showTarp) { DecimalField(tarp, { tarp = it; push { x -> x.copy(tarpRate = parseDecimal(it) ?: 0.0) } }, stringResource(R.string.tarp_rate, sym), Modifier.fillMaxWidth()); Spacer(Modifier.height(8.dp)) }
        if (showHaz) { DecimalField(haz, { haz = it; push { x -> x.copy(hazmatPercent = parseDecimal(it) ?: 0.0) } }, stringResource(R.string.hazmat_premium), Modifier.fillMaxWidth()); Spacer(Modifier.height(8.dp)) }
        if (showReefer) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DecimalField(reefer, { reefer = it; push { x -> x.copy(reeferRatePerHour = parseDecimal(it) ?: 0.0) } }, stringResource(R.string.reefer_rate, sym), Modifier.weight(1f))
                DecimalField(pre, { pre = it; push { x -> x.copy(preCoolPay = parseDecimal(it) ?: 0.0) } }, stringResource(R.string.pre_cool_pay, sym), Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
        }
        if (showDrops) { DecimalField(drop, { drop = it; push { x -> x.copy(payPerDrop = parseDecimal(it) ?: 0.0) } }, stringResource(R.string.pay_per_drop, sym), Modifier.fillMaxWidth()); Spacer(Modifier.height(8.dp)) }
        if (showCont) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DecimalField(move, { move = it; push { x -> x.copy(payPerMove = parseDecimal(it) ?: 0.0) } }, stringResource(R.string.pay_per_move, sym), Modifier.weight(1f))
                DecimalField(port, { port = it; push { x -> x.copy(portRatePerHour = parseDecimal(it) ?: 0.0) } }, stringResource(R.string.port_rate, sym), Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
        }
        if (showCars) { DecimalField(car, { car = it; push { x -> x.copy(payPerCar = parseDecimal(it) ?: 0.0) } }, stringResource(R.string.pay_per_car, sym), Modifier.fillMaxWidth()); Spacer(Modifier.height(8.dp)) }
        if (showTonnes) { DecimalField(tonne, { tonne = it; push { x -> x.copy(payPerTonne = parseDecimal(it) ?: 0.0) } }, stringResource(R.string.pay_per_tonne, sym), Modifier.fillMaxWidth()) }
    }
}

@Composable
fun VehicleDialog(initial: TruckVehicle?, defaultType: TruckType, onDismiss: () -> Unit, onSave: (TruckVehicle) -> Unit) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var type by remember { mutableStateOf(initial?.type ?: defaultType) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial == null) R.string.add_vehicle else R.string.edit_vehicle)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it.take(30) }, label = { Text(stringResource(R.string.vehicle_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text(stringResource(R.string.truck_type), fontSize = 12.sp)
                TruckTypePicker(type) { type = it }
            }
        },
        confirmButton = {
            Button(onClick = { onSave((initial ?: TruckVehicle()).copy(name = name.trim(), type = type)) }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}
