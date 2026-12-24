package com.frostcoregames.shiftpay.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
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
import com.frostcoregames.shiftpay.ui.theme.LocalShiftColors
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun HistoryScreen(
    state: AppStateData,
    breakdowns: Map<String, ShiftPayBreakdown>,
    onAddShiftForDate: (LocalDate) -> Unit,
    onEditShift: (ShiftEntry) -> Unit,
    onDeleteShift: (ShiftEntry) -> Unit,
    onExportCsv: (YearMonth, List<ShiftEntry>) -> Unit,
    onExportPdf: (YearMonth, List<ShiftEntry>) -> Unit
) {
    val colors = LocalShiftColors.current
    val currency = Currencies.byCode(state.currencyCode)
    val zone = ZoneId.systemDefault()

    var currentMonth by remember { mutableStateOf(YearMonth.now(zone)) }
    var selectedDate by remember { mutableStateOf<LocalDate?>(null) }

    val monthShifts = remember(state.shifts, currentMonth) {
        state.shifts.filter {
            val d = Instant.ofEpochMilli(it.startEpochMillis).atZone(zone).toLocalDate()
            YearMonth.from(d) == currentMonth
        }.sortedByDescending { it.startEpochMillis }
    }

    val shiftsByDate = remember(monthShifts) {
        monthShifts.groupBy { Instant.ofEpochMilli(it.startEpochMillis).atZone(zone).toLocalDate() }
    }

    val displayedShifts = remember(monthShifts, selectedDate) {
        if (selectedDate == null) monthShifts
        else monthShifts.filter { Instant.ofEpochMilli(it.startEpochMillis).atZone(zone).toLocalDate() == selectedDate }
    }

    val monthSummary = remember(monthShifts, breakdowns) {
        PayCalculator.summarize(monthShifts.mapNotNull { breakdowns[it.id] })
    }

    val isPdfUnlocked = state.pdfUnlockUntilEpochMillis > System.currentTimeMillis()
    val monthTitleFmt = remember { DateTimeFormatter.ofPattern("MMMM yyyy") }
    val dateFmt = remember { DateTimeFormatter.ofPattern("EEE, MMM d") }
    val timeFmt = remember { DateTimeFormatter.ofPattern("HH:mm") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Month switcher + summary
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(colors.surface)
                    .border(1.dp, colors.border, RoundedCornerShape(20.dp))
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { currentMonth = currentMonth.minusMonths(1); selectedDate = null }) {
                        Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous month", tint = colors.textPrimary)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = currentMonth.format(monthTitleFmt),
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp
                        )
                        Text(
                            text = "${PayCalculator.formatMoney(monthSummary.totalPayCents, currency.symbol)}  •  ${PayCalculator.formatHours(monthSummary.totalWorkedMinutes)}",
                            color = colors.emerald,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    IconButton(onClick = { currentMonth = currentMonth.plusMonths(1); selectedDate = null }) {
                        Icon(Icons.Rounded.ChevronRight, contentDescription = "Next month", tint = colors.textPrimary)
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Day-of-week header
                Row(modifier = Modifier.fillMaxWidth()) {
                    listOf("M", "T", "W", "T", "F", "S", "S").forEach { d ->
                        Text(
                            text = d,
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))

                // Calendar grid
                val firstDayOfMonth = currentMonth.atDay(1)
                val leadingBlanks = firstDayOfMonth.dayOfWeek.value - 1 // Mon=1 -> 0
                val daysInMonth = currentMonth.lengthOfMonth()
                val totalCells = ((leadingBlanks + daysInMonth + 6) / 7) * 7
                val today = LocalDate.now(zone)

                for (row in 0 until totalCells / 7) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        for (col in 0 until 7) {
                            val cellIdx = row * 7 + col
                            val dayNum = cellIdx - leadingBlanks + 1
                            if (dayNum in 1..daysInMonth) {
                                val cellDate = currentMonth.atDay(dayNum)
                                val dayList = shiftsByDate[cellDate].orEmpty()
                                val hasShift = dayList.isNotEmpty()
                                val hasOtOrNight = dayList.any {
                                    val b = breakdowns[it.id]
                                    (b?.overtimeMinutes ?: 0) > 0 || (b?.nightMinutes ?: 0) > 0
                                }
                                val isSelected = selectedDate == cellDate
                                val isToday = cellDate == today

                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(2.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            when {
                                                isSelected -> colors.emerald.copy(alpha = 0.25f)
                                                isToday -> colors.surfaceElevated
                                                else -> Color.Transparent
                                            }
                                        )
                                        .border(
                                            width = if (isSelected || isToday) 1.dp else 0.dp,
                                            color = if (isSelected) colors.emerald else if (isToday) colors.border else Color.Transparent,
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                        .clickable {
                                            selectedDate = if (selectedDate == cellDate) null else cellDate
                                        }
                                        .padding(vertical = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = dayNum.toString(),
                                        color = if (isSelected) colors.emerald else colors.textPrimary,
                                        fontWeight = if (hasShift || isToday) FontWeight.Bold else FontWeight.Normal,
                                        fontSize = 12.sp
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(5.dp)
                                            .clip(CircleShape)
                                            .background(
                                                when {
                                                    !hasShift -> Color.Transparent
                                                    hasOtOrNight -> colors.amber
                                                    else -> colors.emerald
                                                }
                                            )
                                    )
                                }
                            } else {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        // Export & Add row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onExportCsv(currentMonth, monthShifts) },
                    enabled = monthShifts.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.export_csv), fontSize = 12.sp, maxLines = 1)
                }

                Button(
                    onClick = { onExportPdf(currentMonth, monthShifts) },
                    enabled = monthShifts.isNotEmpty(),
                    modifier = Modifier.weight(1.25f),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isPdfUnlocked) colors.emerald else colors.surfaceElevated,
                        contentColor = if (isPdfUnlocked) Color.White else colors.textPrimary
                    )
                ) {
                    Icon(
                        if (isPdfUnlocked) Icons.Rounded.PictureAsPdf else Icons.Rounded.PlayCircle,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isPdfUnlocked) stringResource(R.string.export_pdf) else "PDF (Watch Ad)",
                        fontSize = 12.sp,
                        maxLines = 1
                    )
                }
            }
        }

        // Filter header + Add button
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (selectedDate != null) "Shifts on ${selectedDate!!.format(dateFmt)}" else "All Shifts (${displayedShifts.size})",
                    color = colors.textSecondary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
                TextButton(onClick = { onAddShiftForDate(selectedDate ?: LocalDate.now(zone)) }) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.add_shift), fontSize = 13.sp)
                }
            }
        }

        if (displayedShifts.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(colors.surface)
                        .border(1.dp, colors.border, RoundedCornerShape(18.dp))
                        .padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Rounded.CalendarToday, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(32.dp))
                    Spacer(Modifier.height(10.dp))
                    Text("No shifts logged yet", color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text("Slide to clock in on Today or tap Add Shift above.", color = colors.textSecondary, fontSize = 13.sp, textAlign = TextAlign.Center)
                }
            }
        } else {
            itemsIndexed(displayedShifts, key = { _, s -> s.id }) { idx, shift ->
                val b = breakdowns[shift.id]
                val job = state.jobFor(shift.jobId)
                val startZ = Instant.ofEpochMilli(shift.startEpochMillis).atZone(zone)
                val endZ = Instant.ofEpochMilli(shift.endEpochMillis).atZone(zone)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.surface)
                        .border(1.dp, colors.border, RoundedCornerShape(16.dp))
                        .clickable { onEditShift(shift) }
                        .padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${startZ.format(dateFmt)}  •  ${startZ.format(timeFmt)}–${endZ.format(timeFmt)}",
                                color = colors.textPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            )
                            Text(
                                text = "${job.jobName}  •  ${PayCalculator.formatHours(b?.totalWorkedMinutes ?: 0)}" +
                                    if (shift.breakMinutes > 0) " (${shift.breakMinutes}m break)" else "",
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = PayCalculator.formatMoney(b?.totalPayCents ?: 0L, currency.symbol),
                                color = colors.emerald,
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp
                            )
                            IconButton(
                                onClick = { onDeleteShift(shift) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    if (b != null && (b.overtimeMinutes > 0 || b.nightMinutes > 0 || b.weekendHolidayPremiumCents > 0 || shift.notes.isNotBlank())) {
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (b.overtimeMinutes > 0) {
                                TagBadge("OT ${PayCalculator.formatHours(b.overtimeMinutes)}", colors.amber)
                            }
                            if (b.nightMinutes > 0) {
                                TagBadge("Night ${PayCalculator.formatHours(b.nightMinutes)}", Color(0xFF818CF8))
                            }
                            if (b.holidayMinutes > 0) {
                                TagBadge("Holiday", colors.coral)
                            } else if (b.weekendMinutes > 0) {
                                TagBadge("Weekend", colors.cyan)
                            }
                        }
                        if (shift.notes.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(shift.notes, color = colors.textSecondary, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                // Clean Native Ad after 2nd shift card
                if (idx == 1 && displayedShifts.size >= 2) {
                    Spacer(Modifier.height(12.dp))
                    NativeHistoryAdCard(
                        cardBg = colors.surface,
                        borderColor = colors.border,
                        isDark = colors.isDark
                    )
                }
            }
        }
    }
}

@Composable
private fun TagBadge(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.16f))
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        Text(text, color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}
