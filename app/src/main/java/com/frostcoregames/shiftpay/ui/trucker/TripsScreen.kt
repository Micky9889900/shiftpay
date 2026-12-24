package com.frostcoregames.shiftpay.ui.trucker

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frostcoregames.shiftpay.R
import com.frostcoregames.shiftpay.ads.NativeHistoryAdCard
import com.frostcoregames.shiftpay.domain.*
import com.frostcoregames.shiftpay.trucker.*
import com.frostcoregames.shiftpay.ui.theme.LocalShiftColors
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun TripsScreen(
    state: AppStateData,
    onAddTrip: () -> Unit,
    onEditTrip: (TripEntry) -> Unit,
    onDeleteTrip: (TripEntry) -> Unit,
    onAddExpense: () -> Unit,
    onDeleteExpense: (ExpenseEntry) -> Unit,
    onExportCsv: (YearMonth) -> Unit,
    onExportPdf: (YearMonth) -> Unit
) {
    val colors = LocalShiftColors.current
    val t = state.trucker
    val currency = Currencies.byCode(state.currencyCode)
    val zone = ZoneId.systemDefault()
    val unit = t.settings.distanceUnit
    var month by remember { mutableStateOf(YearMonth.now(zone)) }

    val startMs = month.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
    val endMs = month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
    val trips = remember(t.trips, month) { t.trips.filter { it.startEpochMillis in startMs..endMs }.sortedByDescending { it.startEpochMillis } }
    val expenses = remember(t.expenses, month) { t.expenses.filter { it.epochMillis in startMs..endMs }.sortedByDescending { it.epochMillis } }
    val summary = remember(t, month) { TruckerPayCalculator.summarizePeriod(t.trips, t.expenses, t.driveSegments, t.settings, startMs, endMs) }
    val monthFmt = remember { DateTimeFormatter.ofPattern("MMMM yyyy") }
    val dateFmt = remember { DateTimeFormatter.ofPattern("EEE, MMM d") }
    val pdfUnlocked = state.pdfUnlockUntilEpochMillis > System.currentTimeMillis()

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { month = month.minusMonths(1) }) { Icon(Icons.Rounded.ChevronLeft, null, tint = colors.textPrimary) }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(month.format(monthFmt), color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text(
                            PayCalculator.formatMoney(summary.grossCents, currency.symbol) + "  •  " + TruckerPayCalculator.formatDistance(summary.distanceKm, unit),
                            color = colors.emerald, fontSize = 12.sp, fontWeight = FontWeight.SemiBold
                        )
                    }
                    IconButton(onClick = { month = month.plusMonths(1) }) { Icon(Icons.Rounded.ChevronRight, null, tint = colors.textPrimary) }
                }
                Spacer(Modifier.height(6.dp))
                LabeledValue(stringResource(R.string.net_profit), PayCalculator.formatMoney(summary.netCents, currency.symbol), if (summary.netCents >= 0) colors.emerald else colors.coral)
                LabeledValue(stringResource(R.string.expenses), "−" + PayCalculator.formatMoney(summary.expensesCents, currency.symbol), colors.coral)
                if (t.settings.trackCashAdvances || summary.advancesCents > 0) {
                    LabeledValue(stringResource(R.string.advance_balance), PayCalculator.formatMoney(summary.advancesCents - summary.expensesCents, currency.symbol), colors.cyan)
                }
            }
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onExportCsv(month) }, enabled = trips.isNotEmpty() || expenses.isNotEmpty(), modifier = Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) {
                    Icon(Icons.Rounded.TableChart, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.export_csv), fontSize = 12.sp, maxLines = 1)
                }
                Button(
                    onClick = { onExportPdf(month) },
                    enabled = trips.isNotEmpty() || expenses.isNotEmpty(),
                    modifier = Modifier.weight(1.25f),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (pdfUnlocked) colors.emerald else colors.surfaceElevated,
                        contentColor = if (pdfUnlocked) Color.White else colors.textPrimary
                    )
                ) {
                    Icon(if (pdfUnlocked) Icons.Rounded.PictureAsPdf else Icons.Rounded.PlayCircle, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (pdfUnlocked) stringResource(R.string.export_pdf) else stringResource(R.string.pdf_watch_ad), fontSize = 12.sp, maxLines = 1)
                }
            }
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.trips_count, trips.size), color = colors.textSecondary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                TextButton(onClick = onAddTrip) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.add_trip), fontSize = 13.sp)
                }
            }
        }
        if (trips.isEmpty()) {
            item {
                SectionCard {
                    Text(stringResource(R.string.no_trips), color = colors.textSecondary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
            }
        }
        itemsIndexed(trips, key = { _, tr -> tr.id }) { idx, trip ->
            val bd = TruckerPayCalculator.breakdown(trip, t.settings, t.expenses)
            val d = Instant.ofEpochMilli(trip.startEpochMillis).atZone(zone)
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.surface)
                    .border(1.dp, colors.border, RoundedCornerShape(16.dp)).clickable { onEditTrip(trip) }.padding(14.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        val route = listOf(trip.fromLocation, trip.toLocation).filter { it.isNotBlank() }.joinToString(" → ")
                        Text(route.ifBlank { stringResource(R.string.trip_label) }, color = colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            d.format(dateFmt) + "  •  " + TruckerPayCalculator.formatDistance(trip.distanceKm, unit) +
                                (if (trip.loadNumber.isNotBlank()) "  •  #" + trip.loadNumber else ""),
                            color = colors.textSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            payModeLabel(trip.payMode) +
                                (if (bd.detentionPayCents > 0) "  •  " + stringResource(R.string.detention_pay) else "") +
                                (if (bd.perDiemCents > 0) "  •  " + stringResource(R.string.per_diem) else "") +
                                (if (bd.extrasPayCents != 0L) "  •  " + stringResource(R.string.extras_pay) else ""),
                            color = colors.textSecondary, fontSize = 11.sp
                        )
                        val ex = extrasSummary(trip.extras)
                        val typeText = listOf(trip.truckType?.let { truckTypeLabel(it) } ?: "", ex).filter { it.isNotBlank() }.joinToString("  •  ")
                        if (typeText.isNotBlank()) {
                            Text(typeText, color = colors.cyan, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(PayCalculator.formatMoney(bd.grossCents, currency.symbol), color = colors.emerald, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        IconButton(onClick = { onDeleteTrip(trip) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.DeleteOutline, null, tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
            if (idx == 1 && trips.size >= 2) {
                Spacer(Modifier.height(12.dp))
                NativeHistoryAdCard(cardBg = colors.surface, borderColor = colors.border, isDark = colors.isDark)
            }
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.expenses_and_advances), color = colors.textSecondary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                TextButton(onClick = onAddExpense) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.add_expense), fontSize = 13.sp)
                }
            }
        }
        itemsIndexed(expenses, key = { _, e -> "e" + e.id }) { _, e ->
            val isAdvance = e.kind == AdvanceKind.ADVANCE
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.surface).border(1.dp, colors.border, RoundedCornerShape(14.dp)).padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(if (isAdvance) stringResource(R.string.cash_advance) else expenseCategoryLabel(e.category), color = colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Text(
                        Instant.ofEpochMilli(e.epochMillis).atZone(zone).format(dateFmt) + (if (e.note.isNotBlank()) "  •  " + e.note else ""),
                        color = colors.textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    (if (isAdvance) "+" else "−") + PayCalculator.formatMoney(e.amountCents, currency.symbol),
                    color = if (isAdvance) colors.cyan else colors.coral, fontWeight = FontWeight.Bold
                )
                IconButton(onClick = { onDeleteExpense(e) }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.DeleteOutline, null, tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}
