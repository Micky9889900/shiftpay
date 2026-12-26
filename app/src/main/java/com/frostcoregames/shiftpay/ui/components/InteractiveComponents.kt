package com.frostcoregames.shiftpay.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import android.provider.Settings
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.frostcoregames.shiftpay.domain.*
import com.frostcoregames.shiftpay.ui.theme.LocalShiftColors
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/**
 * Tactile Slide-to-Clock-In / Slide-to-Clock-Out pill with haptic ticks and spring snap-back.
 */
@Composable
fun SlideToClockPill(
    isClockedIn: Boolean,
    label: String,
    onCompleted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalShiftColors.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val thumbSizeDp = 54.dp
    val paddingDp = 5.dp
    val thumbSizePx = with(density) { thumbSizeDp.toPx() }
    val paddingPx = with(density) { paddingDp.toPx() }

    var trackWidthPx by remember { mutableStateOf(0f) }
    val maxOffsetPx = (trackWidthPx - thumbSizePx - paddingPx * 2).coerceAtLeast(1f)
    val offsetX = remember { Animatable(0f) }
    var lastHapticBucket by remember { mutableStateOf(0) }

    val progress = (offsetX.value / maxOffsetPx).coerceIn(0f, 1f)
    val accent = if (isClockedIn) colors.coral else colors.emerald
    val trackBg = if (isClockedIn) {
        if (colors.isDark) Color(0xFF28121B) else Color(0xFFFFE4E6)
    } else {
        if (colors.isDark) Color(0xFF0A2621) else Color(0xFFD1FAE5)
    }

    val infiniteTransition = rememberInfiniteTransition(label = "shimmer")
    val shimmerAlpha by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "shimmerAlpha"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(RoundedCornerShape(32.dp))
            .background(trackBg)
            .border(1.5.dp, accent.copy(alpha = 0.45f + progress * 0.55f), RoundedCornerShape(32.dp))
            .onSizeChanged { trackWidthPx = it.width.toFloat() },
        contentAlignment = Alignment.CenterStart
    ) {
        // Dynamic fill sweep behind thumb
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(with(density) { (offsetX.value + thumbSizePx + paddingPx * 2).toDp() })
                .clip(RoundedCornerShape(32.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(accent.copy(alpha = 0.35f), accent.copy(alpha = 0.15f))
                    )
                )
        )

        // Centered prompt label
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                color = accent.copy(alpha = (1f - progress * 1.15f).coerceIn(0f, 1f) * shimmerAlpha),
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                letterSpacing = 0.3.sp
            )
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = accent.copy(alpha = (1f - progress * 1.2f).coerceIn(0f, 1f) * shimmerAlpha),
                modifier = Modifier.size(18.dp)
            )
        }

        // Draggable thumb
        Box(
            modifier = Modifier
                .padding(start = paddingDp)
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .size(thumbSizeDp)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        if (isClockedIn) listOf(colors.coral, colors.amber)
                        else listOf(colors.emerald, colors.cyan)
                    )
                )
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta ->
                        val next = (offsetX.value + delta).coerceIn(0f, maxOffsetPx)
                        scope.launch { offsetX.snapTo(next) }
                        val bucket = ((next / maxOffsetPx) * 4).toInt()
                        if (bucket != lastHapticBucket && bucket in 1..3) {
                            lastHapticBucket = bucket
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    },
                    onDragStopped = {
                        if (offsetX.value >= maxOffsetPx * 0.82f) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            scope.launch {
                                offsetX.animateTo(maxOffsetPx, tween(120))
                                onCompleted()
                                offsetX.snapTo(0f)
                                lastHapticBucket = 0
                            }
                        } else {
                            scope.launch {
                                offsetX.animateTo(
                                    0f,
                                    spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
                                )
                                lastHapticBucket = 0
                            }
                        }
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isClockedIn) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

/**
 * Apple Fitness-style circular weekly goal ring.
 */
@Composable
fun GoalProgressRing(
    progress: Float,
    sizeDp: Int = 92,
    modifier: Modifier = Modifier
) {
    val colors = LocalShiftColors.current
    val clamped = progress.coerceIn(0f, 1f)
    val ctx = LocalContext.current
    val animEnabled = remember(ctx) {
        try { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f } catch (_: Throwable) { true }
    }
    val animatedSweep by animateFloatAsState(
        targetValue = clamped * 360f,
        animationSpec = if (animEnabled) tween(durationMillis = 750, easing = FastOutSlowInEasing) else snap(),
        label = "goalRingSweep"
    )
    val pct = (progress * 100f).roundToInt().coerceAtLeast(0)

    Box(
        modifier = modifier.size(sizeDp.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 10.dp.toPx()
            val inset = strokeWidth / 2f
            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
            // Background track
            drawArc(
                color = colors.border,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
            // Active glowing gradient arc
            if (animatedSweep > 0.5f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        listOf(colors.cyan, colors.emerald, colors.cyan)
                    ),
                    startAngle = -90f,
                    sweepAngle = animatedSweep,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$pct%",
                color = colors.textPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
            Text(
                text = "GOAL",
                color = colors.textSecondary,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp
            )
        }
    }
}

data class DayBarData(
    val label: String,
    val date: LocalDate,
    val cents: Long,
    val workedMinutes: Int,
    val overtimeMinutes: Int
)

/**
 * Interactive 7-day bar chart: tap any bar to inspect exact day pay & hours.
 */
@Composable
fun InteractiveEarningsBarChart(
    bars: List<DayBarData>,
    currencySymbol: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalShiftColors.current
    var selectedIdx by remember(bars) {
        mutableStateOf(bars.indexOfLast { it.cents > 0 }.takeIf { it >= 0 } ?: (bars.lastIndex.coerceAtLeast(0)))
    }
    val maxCents = (bars.maxOfOrNull { it.cents } ?: 0L).coerceAtLeast(100L)
    val selected = bars.getOrNull(selectedIdx)

    Column(
        modifier = modifier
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
            Text(
                text = "Last 7 Days",
                color = colors.textSecondary,
                style = MaterialTheme.typography.labelMedium
            )
            if (selected != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${selected.label}: ${PayCalculator.formatMoney(selected.cents, currencySymbol)}",
                        color = colors.emerald,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    if (selected.workedMinutes > 0) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "(${PayCalculator.formatHours(selected.workedMinutes)})",
                            color = colors.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            bars.forEachIndexed { idx, bar ->
                val fraction = (bar.cents.toFloat() / maxCents.toFloat()).coerceIn(0f, 1f)
                val animFraction by animateFloatAsState(
                    targetValue = fraction,
                    animationSpec = tween(550, easing = FastOutSlowInEasing),
                    label = "bar_$idx"
                )
                val isSelected = idx == selectedIdx

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { selectedIdx = idx }
                        .padding(horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        val barHeightFraction = if (bar.cents > 0) animFraction.coerceAtLeast(0.10f) else 0.04f
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.68f)
                                .fillMaxHeight(barHeightFraction)
                                .clip(RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                                .background(
                                    when {
                                        bar.cents == 0L -> SolidColor(colors.border.copy(alpha = 0.6f))
                                        isSelected -> Brush.verticalGradient(listOf(colors.cyan, colors.emerald))
                                        bar.overtimeMinutes > 0 -> Brush.verticalGradient(listOf(colors.amber.copy(alpha = 0.85f), colors.emerald.copy(alpha = 0.7f)))
                                        else -> Brush.verticalGradient(listOf(colors.emerald.copy(alpha = 0.65f), colors.emerald.copy(alpha = 0.35f)))
                                    }
                                )
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = bar.label,
                        color = if (isSelected) colors.textPrimary else colors.textSecondary,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

/**
 * Fast Manual Shift Add/Edit Dialog with 1-tap presets and live earnings preview.
 */
@Composable
fun ShiftEditorDialog(
    initialShift: ShiftEntry?,
    jobs: List<PayRule>,
    defaultJobId: String,
    currencySymbol: String,
    initialDate: LocalDate = LocalDate.now(),
    onDismiss: () -> Unit,
    onSave: (ShiftEntry) -> Unit
) {
    val colors = LocalShiftColors.current
    val zone = ZoneId.systemDefault()

    val startZdt = initialShift?.let { Instant.ofEpochMilli(it.startEpochMillis).atZone(zone) }
    val endZdt = initialShift?.let { Instant.ofEpochMilli(it.endEpochMillis).atZone(zone) }

    var selectedJobId by remember { mutableStateOf(initialShift?.jobId ?: defaultJobId) }
    var date by remember { mutableStateOf(startZdt?.toLocalDate() ?: initialDate) }
    var startHour by remember { mutableStateOf(startZdt?.hour ?: 8) }
    var startMin by remember { mutableStateOf(startZdt?.minute ?: 0) }
    var endHour by remember { mutableStateOf(endZdt?.hour ?: 16) }
    var endMin by remember { mutableStateOf(endZdt?.minute ?: 30) }
    val activeRule = jobs.firstOrNull { it.id == selectedJobId } ?: jobs.first()
    var breakMinutes by remember { mutableStateOf(initialShift?.breakMinutes ?: activeRule.defaultBreakMinutes) }
    var isHoliday by remember { mutableStateOf(initialShift?.isHoliday ?: false) }
    var notes by remember { mutableStateOf(initialShift?.notes ?: "") }

    // Compute timestamps (automatically wraps end to next day if end <= start, e.g. 22:00 -> 06:00)
    val startEpoch = date.atTime(LocalTime.of(startHour, startMin)).atZone(zone).toInstant().toEpochMilli()
    val endLocalDate = if (endHour * 60 + endMin <= startHour * 60 + startMin) date.plusDays(1) else date
    val endEpoch = endLocalDate.atTime(LocalTime.of(endHour, endMin)).atZone(zone).toInstant().toEpochMilli()

    val previewShift = ShiftEntry(
        id = initialShift?.id ?: "preview",
        jobId = selectedJobId,
        startEpochMillis = startEpoch,
        endEpochMillis = endEpoch,
        breakMinutes = breakMinutes,
        isHoliday = isHoliday,
        notes = notes
    )
    val previewBreakdown = remember(previewShift, activeRule) {
        PayCalculator.calculateShift(previewShift, activeRule, 0, zone)
    }
    val dateFormatter = remember { DateTimeFormatter.ofPattern("EEE, MMM d") }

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
                    .padding(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (initialShift == null) "Log Shift" else "Edit Shift",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = colors.textSecondary)
                    }
                }

                // Quick shift presets
                Text("Quick Presets", color = colors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        Triple("Morning", 6 to 0, 14 to 0),
                        Triple("Day", 8 to 0, 16 to 30),
                        Triple("Late", 14 to 0, 22 to 0),
                        Triple("Night", 22 to 0, 6 to 0)
                    ).forEach { (title, st, en) ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.surfaceElevated)
                                .border(1.dp, colors.border, RoundedCornerShape(10.dp))
                                .clickable {
                                    startHour = st.first; startMin = st.second
                                    endHour = en.first; endMin = en.second
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(title, color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }

                // Job selector if multiple jobs exist
                if (jobs.size > 1) {
                    Spacer(Modifier.height(14.dp))
                    Text("Job", color = colors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        jobs.forEach { j ->
                            val active = j.id == selectedJobId
                            FilterChip(
                                selected = active,
                                onClick = { selectedJobId = j.id },
                                label = { Text(j.jobName, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Date stepper
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.surfaceElevated)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { date = date.minusDays(1) }) {
                        Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous day", tint = colors.textPrimary)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(date.format(dateFormatter), color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        if (endLocalDate != date) {
                            Text("Ends next day (+1d)", color = colors.amber, fontSize = 11.sp)
                        }
                    }
                    IconButton(onClick = { date = date.plusDays(1) }) {
                        Icon(Icons.Rounded.ChevronRight, contentDescription = "Next day", tint = colors.textPrimary)
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Start & End Time Steppers
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TimeStepperCard(
                        title = "Start",
                        hour = startHour,
                        minute = startMin,
                        onMinus = {
                            val total = (startHour * 60 + startMin - 15 + 1440) % 1440
                            startHour = total / 60; startMin = total % 60
                        },
                        onPlus = {
                            val total = (startHour * 60 + startMin + 15) % 1440
                            startHour = total / 60; startMin = total % 60
                        },
                        modifier = Modifier.weight(1f)
                    )
                    TimeStepperCard(
                        title = "End",
                        hour = endHour,
                        minute = endMin,
                        onMinus = {
                            val total = (endHour * 60 + endMin - 15 + 1440) % 1440
                            endHour = total / 60; endMin = total % 60
                        },
                        onPlus = {
                            val total = (endHour * 60 + endMin + 15) % 1440
                            endHour = total / 60; endMin = total % 60
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(12.dp))

                // Unpaid break selector
                Text("Unpaid Break", color = colors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(0, 15, 30, 45, 60).forEach { m ->
                        val selected = breakMinutes == m
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) colors.emerald.copy(alpha = 0.2f) else colors.surfaceElevated)
                                .border(
                                    1.dp,
                                    if (selected) colors.emerald else colors.border,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { breakMinutes = m }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${m}m",
                                color = if (selected) colors.emerald else colors.textPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Public holiday switch
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Public Holiday Shift", color = colors.textPrimary, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                        Text("Applies +${activeRule.holidayPremiumPercent.toInt()}% holiday rate", color = colors.textSecondary, fontSize = 11.sp)
                    }
                    Switch(checked = isHoliday, onCheckedChange = { isHoliday = it })
                }

                Spacer(Modifier.height(8.dp))

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(14.dp))

                // Live pay preview card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.emeraldSoft.copy(alpha = if (colors.isDark) 0.45f else 0.7f))
                        .border(1.dp, colors.emerald.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                        .padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Estimated Shift Pay", color = colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text(
                            text = PayCalculator.formatMoney(previewBreakdown.totalPayCents, currencySymbol),
                            color = colors.emerald,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = buildString {
                            append(PayCalculator.formatHours(previewBreakdown.totalWorkedMinutes))
                            if (previewBreakdown.overtimeMinutes > 0) append("  •  OT ${PayCalculator.formatHours(previewBreakdown.overtimeMinutes)}")
                            if (previewBreakdown.nightMinutes > 0) append("  •  Night ${PayCalculator.formatHours(previewBreakdown.nightMinutes)}")
                            if (previewBreakdown.weekendHolidayPremiumCents > 0) append("  •  +${PayCalculator.formatMoney(previewBreakdown.weekendHolidayPremiumCents, currencySymbol)} wknd/hol")
                        },
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                }

                Spacer(Modifier.height(16.dp))

                Button(
                    onClick = {
                        onSave(
                            if (initialShift != null) previewShift
                            else previewShift.copy(id = java.util.UUID.randomUUID().toString())
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.emerald)
                ) {
                    Text("Save Shift", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 15.sp)
                }
            }
        }
    }
}

@Composable
private fun TimeStepperCard(
    title: String,
    hour: Int,
    minute: Int,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalShiftColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surfaceElevated)
            .border(1.dp, colors.border, RoundedCornerShape(14.dp))
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, color = colors.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            IconButton(onClick = onMinus, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.Remove, contentDescription = "Minus 15m", tint = colors.textPrimary, modifier = Modifier.size(18.dp))
            }
            Text(
                text = String.format("%02d:%02d", hour, minute),
                color = colors.textPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp
            )
            IconButton(onClick = onPlus, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.Add, contentDescription = "Plus 15m", tint = colors.textPrimary, modifier = Modifier.size(18.dp))
            }
        }
    }
}
