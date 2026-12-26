package com.frostcoregames.shiftpay.ui.trucker

import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frostcoregames.shiftpay.R
import com.frostcoregames.shiftpay.trucker.EarningsPeriodStats
import com.frostcoregames.shiftpay.trucker.EarningsRange

/** v1.4 brand palette taken from the ShiftPay Trucker logo and home mockup. */
object BrandColors {
    val Navy = Color(0xFF020B1F)
    val NavyMid = Color(0xFF04163A)
    val NavyDeep = Color(0xFF010713)
    val CardTop = Color(0xFF0A2148)
    val CardBottom = Color(0xFF05122C)
    val Neon = Color(0xFF4CFF2E)
    val NeonDeep = Color(0xFF18D653)
    val Electric = Color(0xFF1E8CFF)
    val ElectricBright = Color(0xFF4DB2FF)
    val TextPrimary = Color(0xFFF4F8FF)
    val TextSecondary = Color(0xFFA9B8D4)
    val Danger = Color(0xFFFF5A6E)

    val backgroundBrush = Brush.verticalGradient(listOf(NavyMid, Navy, NavyDeep))
    val cardBrush = Brush.linearGradient(listOf(CardTop.copy(alpha = 0.92f), CardBottom.copy(alpha = 0.96f)))
}

val BrandHeadlineFont = FontFamily(Font(R.font.barlow_condensed_black_italic, FontWeight.Black, FontStyle.Italic))

/** Glassy rounded card with a glowing neon/electric border. */
@Composable
fun GlowCard(
    modifier: Modifier = Modifier,
    glow: Color = BrandColors.Electric,
    corner: Dp = 22.dp,
    borderAlpha: Float = 0.75f,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(corner)
    Column(
        modifier = modifier
            .drawBehind {
                // soft outer glow
                val r = corner.toPx()
                for (i in 1..4) {
                    val spread = i * 2.2.dp.toPx()
                    drawRoundRect(
                        color = glow.copy(alpha = 0.07f * (5 - i) / 4f * borderAlpha),
                        topLeft = Offset(-spread, -spread),
                        size = Size(size.width + spread * 2, size.height + spread * 2),
                        cornerRadius = CornerRadius(r + spread, r + spread),
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
            }
            .clip(shape)
            .background(BrandColors.cardBrush)
            .border(
                1.4.dp,
                Brush.linearGradient(listOf(BrandColors.Neon.copy(alpha = borderAlpha), glow.copy(alpha = borderAlpha), glow.copy(alpha = borderAlpha * 0.6f))),
                shape
            )
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(contentPadding),
        content = content
    )
}

/** Top bar: brand logo at the start, mic + profile/settings circle at the end. */
@Composable
fun BrandTopBar(onProfile: () -> Unit, onVoice: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(R.drawable.brand_logo),
            contentDescription = stringResource(R.string.app_name),
            modifier = Modifier.height(78.dp).width(150.dp),
            contentScale = ContentScale.Fit,
            alignment = Alignment.CenterStart
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(BrandColors.Neon.copy(alpha = 0.12f))
                    .border(1.5.dp, BrandColors.Neon.copy(alpha = 0.8f), CircleShape)
                    .clickable { onVoice() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Mic, contentDescription = stringResource(R.string.voice_title), tint = BrandColors.Neon, modifier = Modifier.size(22.dp))
            }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(BrandColors.Electric.copy(alpha = 0.12f))
                    .border(1.5.dp, BrandColors.Neon.copy(alpha = 0.85f), CircleShape)
                    .clickable { onProfile() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Person, contentDescription = stringResource(R.string.nav_settings), tint = BrandColors.TextPrimary, modifier = Modifier.size(24.dp))
            }
        }
    }
}

/** Hero: bold italic headline (second line neon green), tagline, truck art at the end side. */
@Composable
fun BrandHero() {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(modifier = Modifier.fillMaxWidth().height(if (rtl) 148.dp else 176.dp)) {
        Image(
            painter = painterResource(R.drawable.hero_truck),
            contentDescription = null,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .fillMaxWidth(0.66f)
                .then(if (rtl) Modifier.graphicsLayer { scaleX = -1f } else Modifier),
            contentScale = ContentScale.Fit,
            alignment = Alignment.CenterEnd
        )
        // Blend the photo edges into the navy background (start side, top and bottom)
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .fillMaxWidth(0.66f)
                .background(
                    Brush.horizontalGradient(
                        *(if (rtl) arrayOf(
                            0f to Color.Transparent,
                            0.58f to Color.Transparent,
                            1f to BrandColors.NavyMid
                        ) else arrayOf(
                            0f to BrandColors.NavyMid,
                            0.42f to Color.Transparent,
                            1f to Color.Transparent
                        ))
                    )
                )
                .background(
                    Brush.verticalGradient(
                        0f to BrandColors.NavyMid.copy(alpha = 0.85f),
                        0.22f to Color.Transparent,
                        0.78f to Color.Transparent,
                        1f to BrandColors.Navy
                    )
                )
        )
        Column(
            modifier = Modifier.align(Alignment.CenterStart).fillMaxWidth(0.62f),
            verticalArrangement = Arrangement.Center
        ) {
            val style = TextStyle(
                fontFamily = BrandHeadlineFont,
                fontWeight = FontWeight.Black,
                fontStyle = FontStyle.Italic,
                fontSize = 46.sp,
                lineHeight = 46.sp,
                shadow = Shadow(Color.Black.copy(alpha = 0.6f), Offset(0f, 3f), 8f)
            )
            val heroStyle = if (rtl) style.copy(
                fontFamily = FontFamily.Default,
                fontStyle = FontStyle.Normal,
                fontSize = 34.sp,
                lineHeight = 44.sp
            ) else style
            Text(
                stringResource(R.string.hero_line1).uppercase(),
                color = BrandColors.TextPrimary,
                style = heroStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                stringResource(R.string.hero_line2).uppercase(),
                color = BrandColors.Neon,
                style = heroStyle.copy(shadow = Shadow(BrandColors.Neon.copy(alpha = 0.55f), Offset.Zero, 18f)),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.hero_tagline),
                color = BrandColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                fontStyle = FontStyle.Italic,
                maxLines = 2
            )
        }
    }
}

/** Quick-action tile: glowing icon over a short label. */
@Composable
fun QuickActionTile(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    GlowCard(
        modifier = modifier.height(96.dp),
        corner = 18.dp,
        borderAlpha = 0.6f,
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp),
        onClick = onClick
    ) {
        Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(BrandColors.Neon.copy(alpha = 0.12f))
                    .border(1.2.dp, BrandColors.Neon.copy(alpha = 0.7f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icon, contentDescription = null, tint = BrandColors.Neon,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                label, color = BrandColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 13.sp
            )
        }
    }
}

/** "Your Earnings" card with 7D/30D/90D toggle, % change and gradient bars. */
@Composable
fun EarningsChartCard(
    stats: EarningsPeriodStats,
    range: EarningsRange,
    onRange: (EarningsRange) -> Unit,
    money: (Long) -> String
) {
    GlowCard(modifier = Modifier.fillMaxWidth(), glow = BrandColors.Electric, borderAlpha = 0.6f) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.BarChart, contentDescription = null, tint = BrandColors.Neon, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.your_earnings), color = BrandColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
            Row(
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xFF061634)).padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                EarningsRange.values().forEach { r ->
                    val sel = r == range
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (sel) Brush.horizontalGradient(listOf(BrandColors.Electric, Color(0xFF1560E0))) else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent)))
                            .clickable { onRange(r) }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            stringResource(when (r) { EarningsRange.D7 -> R.string.range_7d; EarningsRange.D30 -> R.string.range_30d; EarningsRange.D90 -> R.string.range_90d }),
                            color = if (sel) Color.White else BrandColors.TextSecondary,
                            fontSize = 11.sp, fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Column(modifier = Modifier.weight(1f)) {
                Text(money(stats.totalCents), color = BrandColors.TextPrimary, fontWeight = FontWeight.Black, fontSize = 30.sp, maxLines = 1)
                Spacer(Modifier.height(2.dp))
                val pct = stats.changePercent
                val up = (pct ?: 1) >= 0
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (pct != null) {
                        Icon(
                            if (up) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                            contentDescription = null,
                            tint = if (up) BrandColors.Neon else BrandColors.Danger,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            (if (pct > 0) "+" else "") + pct + "%",
                            color = if (up) BrandColors.Neon else BrandColors.Danger,
                            fontWeight = FontWeight.Bold, fontSize = 13.sp
                        )
                        Spacer(Modifier.width(6.dp))
                    } else {
                        Text(stringResource(R.string.change_new), color = BrandColors.Neon, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(stringResource(R.string.vs_previous_period), color = BrandColors.TextSecondary, fontSize = 11.sp, maxLines = 1)
                }
            }
            EarningsBars(stats, modifier = Modifier.weight(1.1f).height(84.dp))
        }
    }
}

@Composable
private fun EarningsBars(stats: EarningsPeriodStats, modifier: Modifier = Modifier) {
    val maxV = (stats.bars.maxOfOrNull { it.grossCents } ?: 0L).coerceAtLeast(1L)
    val anim = remember(stats) { Animatable(0f) }
    LaunchedEffect(stats) { anim.animateTo(1f, tween(650, easing = FastOutSlowInEasing)) }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    androidx.compose.foundation.Canvas(modifier = modifier) {
        val n = stats.bars.size.coerceAtLeast(1)
        val gap = if (n > 14) 2.dp.toPx() else 5.dp.toPx()
        val bw = ((size.width - gap * (n - 1)) / n).coerceAtLeast(1f)
        val minH = 3.dp.toPx()
        stats.bars.forEachIndexed { i, bar ->
            val idx = if (rtl) n - 1 - i else i
            val frac = bar.grossCents.toFloat() / maxV.toFloat()
            val h = (minH + (size.height - minH) * frac) * anim.value
            val x = idx * (bw + gap)
            val last = i == n - 1
            val brush = if (bar.grossCents <= 0L) Brush.verticalGradient(listOf(Color(0xFF1B3358), Color(0xFF12243F)))
            else if (last) Brush.verticalGradient(listOf(BrandColors.Neon, Color(0xFF1E8CFF)))
            else Brush.verticalGradient(listOf(BrandColors.ElectricBright, Color(0xFF1557C8)))
            drawRoundRect(
                brush = brush,
                topLeft = Offset(x, size.height - h),
                size = Size(bw, h),
                cornerRadius = CornerRadius(bw / 3f, bw / 3f)
            )
        }
    }
}

/** Small useful stats row (replaces the mockup's marketing row). */
@Composable
fun BrandStatTile(icon: ImageVector, value: String, label: String, modifier: Modifier = Modifier) {
    GlowCard(modifier = modifier, corner = 16.dp, borderAlpha = 0.45f, contentPadding = PaddingValues(vertical = 12.dp, horizontal = 6.dp)) {
        Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null, tint = BrandColors.Neon, modifier = Modifier.size(24.dp))
            Spacer(Modifier.height(6.dp))
            Text(value, color = BrandColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1)
            Text(label, color = BrandColors.TextSecondary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

data class BrandNavItem(val labelRes: Int, val icon: ImageVector)

/** Bottom navigation in the mockup style: glowing neon active item with an underline. */
@Composable
fun BrandBottomNav(items: List<BrandNavItem>, selectedIndex: Int, onSelect: (Int) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color(0xFF04122B), Color(0xFF020A1A))))
            .padding(top = 6.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        items.forEachIndexed { i, item ->
            val sel = i == selectedIndex
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onSelect(i) }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    item.icon,
                    contentDescription = stringResource(item.labelRes),
                    tint = if (sel) BrandColors.Neon else BrandColors.TextSecondary,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    stringResource(item.labelRes),
                    color = if (sel) BrandColors.Neon else BrandColors.TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1
                )
                Spacer(Modifier.height(3.dp))
                Box(
                    modifier = Modifier
                        .width(if (sel) 34.dp else 0.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (sel) BrandColors.Neon else Color.Transparent)
                        .drawBehind {
                            if (sel) drawRoundRect(BrandColors.Neon.copy(alpha = 0.35f), topLeft = Offset(-6.dp.toPx(), -3.dp.toPx()), size = Size(size.width + 12.dp.toPx(), size.height + 6.dp.toPx()), cornerRadius = CornerRadius(8.dp.toPx()))
                        }
                )
            }
        }
    }
}

/** Back row shown above Driving Hours and Payslip Audit (matches mockups). */
@Composable
fun BackToHomeRow(onBack: () -> Unit, showClose: Boolean = false) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onBack() }.padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.nav_home), tint = BrandColors.Neon, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.nav_home), color = BrandColors.Neon, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
        if (showClose) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable { onBack() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Close, contentDescription = null, tint = BrandColors.TextPrimary, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** Respects Android's system "Remove animations" accessibility setting. */
@Composable
fun rememberAnimationsEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        try {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
        } catch (_: Throwable) {
            true
        }
    }
}

/**
 * Primary neon-green gradient button matching the v1.5 mockups (Start shift, Compare Payslip, Continue, Share)
 * with subtle outer glow, haptic feedback and spring press scale.
 */
@Composable
fun NeonGradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    darkText: Boolean = false,
    corner: Dp = 14.dp,
    height: Dp = 50.dp,
    colors: List<Color> = listOf(Color(0xFF5BFF2E), Color(0xFF1AD952))
) {
    val haptic = LocalHapticFeedback.current
    val animEnabled = rememberAnimationsEnabled()
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed && animEnabled) 0.96f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "neonBtnScale"
    )
    val shape = RoundedCornerShape(corner)
    val fg = if (darkText) Color(0xFF02160A) else Color.White
    val bgBrush = if (enabled) Brush.horizontalGradient(colors)
        else Brush.horizontalGradient(listOf(Color(0xFF1E324F), Color(0xFF162740)))

    Box(
        modifier = modifier
            .height(height)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .drawBehind {
                if (enabled) {
                    val r = corner.toPx()
                    drawRoundRect(
                        color = BrandColors.Neon.copy(alpha = 0.28f),
                        topLeft = Offset(-3.dp.toPx(), -2.dp.toPx()),
                        size = Size(size.width + 6.dp.toPx(), size.height + 5.dp.toPx()),
                        cornerRadius = CornerRadius(r + 3.dp.toPx(), r + 3.dp.toPx())
                    )
                }
            }
            .clip(shape)
            .background(bgBrush)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures(
                    onPress = {
                        pressed = true
                        val released = tryAwaitRelease()
                        pressed = false
                        if (released) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onClick()
                        }
                    }
                )
            }
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (leadingIcon != null) {
                Icon(leadingIcon, contentDescription = null, tint = if (enabled) fg else BrandColors.TextSecondary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(7.dp))
            }
            Text(
                text = text,
                color = if (enabled) fg else BrandColors.TextSecondary,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (trailingIcon != null) {
                Spacer(Modifier.width(6.dp))
                Icon(trailingIcon, contentDescription = null, tint = if (enabled) fg else BrandColors.TextSecondary, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** Smooth count-up earnings text that respects "Remove animations". */
@Composable
fun AnimatedMoneyText(
    cents: Long,
    formatter: (Long) -> String,
    color: Color,
    fontSize: androidx.compose.ui.unit.TextUnit,
    fontWeight: FontWeight = FontWeight.Black,
    modifier: Modifier = Modifier
) {
    val animEnabled = rememberAnimationsEnabled()
    val animated by animateFloatAsState(
        targetValue = cents.toFloat(),
        animationSpec = if (animEnabled) tween(durationMillis = 650, easing = FastOutSlowInEasing) else snap(),
        label = "moneyCountUp"
    )
    val displayCents = if (animEnabled) animated.toLong() else cents
    Text(
        text = formatter(displayCents),
        color = color,
        fontSize = fontSize,
        fontWeight = fontWeight,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

/** Subtle pulsing flame icon for an active driving streak. */
@Composable
fun PulsingFlameIcon(active: Boolean, modifier: Modifier = Modifier) {
    val animEnabled = rememberAnimationsEnabled()
    val scale = if (active && animEnabled) {
        val tr = rememberInfiniteTransition(label = "flamePulse")
        tr.animateFloat(
            initialValue = 0.92f,
            targetValue = 1.14f,
            animationSpec = infiniteRepeatable(tween(950, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "flameScale"
        ).value
    } else 1f
    Icon(
        Icons.Rounded.LocalFireDepartment,
        contentDescription = null,
        tint = if (active) Color(0xFFFF9800) else BrandColors.TextSecondary,
        modifier = modifier.graphicsLayer { scaleX = scale; scaleY = scale }
    )
}

/** Premium neon confetti + glow burst overlay played when saving a trip or hitting the weekly goal. */
@Composable
fun NeonCelebrationBurst(triggerKey: Int, modifier: Modifier = Modifier) {
    if (triggerKey <= 0) return
    val animEnabled = rememberAnimationsEnabled()
    val haptic = LocalHapticFeedback.current
    val progress = remember(triggerKey) { Animatable(0f) }

    LaunchedEffect(triggerKey) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if (animEnabled) {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(durationMillis = 1050, easing = FastOutSlowInEasing))
        }
    }
    if (!animEnabled || progress.value <= 0f || progress.value >= 1f) return

    val p = progress.value
    val alpha = (1f - p).coerceIn(0f, 1f)
    val palette = listOf(BrandColors.Neon, BrandColors.ElectricBright, Color(0xFFFFD54F), Color(0xFF00E5FF))

    Canvas(modifier = modifier.fillMaxSize()) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.34f
        // Central radial glow pulse
        drawCircle(
            color = BrandColors.Neon.copy(alpha = alpha * 0.16f),
            radius = size.minDimension * 0.42f * p,
            center = Offset(cx, cy)
        )
        // 28 crisp geometric particles radiating outward with gravity
        val count = 28
        for (i in 0 until count) {
            val angle = (i * (360.0 / count) + (i % 3) * 7.0) * Math.PI / 180.0
            val speed = (0.28f + (i % 5) * 0.11f) * size.minDimension
            val x = cx + (cos(angle) * speed * p).toFloat()
            val y = cy + (sin(angle) * speed * p + 120f * p * p).toFloat()
            val c = palette[i % palette.size].copy(alpha = alpha)
            val sz = (5f + (i % 4) * 2.5f) * (1f - p * 0.35f)
            drawRoundRect(
                color = c,
                topLeft = Offset(x - sz / 2f, y - sz / 2f),
                size = Size(sz, sz * 1.5f),
                cornerRadius = CornerRadius(2f, 2f)
            )
        }
    }
}

/** Compact premium row of driver achievement badges on the home screen. */
@Composable
fun AchievementBadgesRow(badges: List<com.frostcoregames.shiftpay.trucker.BadgeProgress>, modifier: Modifier = Modifier) {
    GlowCard(
        modifier = modifier.fillMaxWidth(),
        glow = BrandColors.Electric,
        borderAlpha = 0.55f,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
    ) {
        val unlockedCount = badges.count { it.unlocked }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = BrandColors.Neon, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.badges_title), color = BrandColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            Text("$unlockedCount/${badges.size}", color = BrandColors.Neon, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            badges.forEach { badge ->
                val (icon, labelRes) = when (badge.id) {
                    com.frostcoregames.shiftpay.trucker.BadgeId.FIRST_TRIP -> Icons.Rounded.Flag to R.string.badge_first_trip
                    com.frostcoregames.shiftpay.trucker.BadgeId.KM_1000 -> Icons.Rounded.Route to R.string.badge_km_1000
                    com.frostcoregames.shiftpay.trucker.BadgeId.KM_10000 -> Icons.Rounded.MilitaryTech to R.string.badge_km_10000
                    com.frostcoregames.shiftpay.trucker.BadgeId.STREAK_7 -> Icons.Rounded.LocalFireDepartment to R.string.badge_streak_7
                    com.frostcoregames.shiftpay.trucker.BadgeId.FIRST_PAYSLIP -> Icons.Rounded.Verified to R.string.badge_first_payslip
                    com.frostcoregames.shiftpay.trucker.BadgeId.ALL_TRUCK_TYPES -> Icons.Rounded.LocalShipping to R.string.badge_all_trucks
                }
                val bg = if (badge.unlocked) BrandColors.Neon.copy(alpha = 0.16f) else Color(0xFF061634)
                val border = if (badge.unlocked) BrandColors.Neon.copy(alpha = 0.85f) else Color(0xFF1D3B6B)
                val tint = if (badge.unlocked) BrandColors.Neon else BrandColors.TextSecondary.copy(alpha = 0.55f)
                Column(
                    modifier = Modifier
                        .width(86.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(bg)
                        .border(1.2.dp, border, RoundedCornerShape(14.dp))
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(labelRes),
                        color = if (badge.unlocked) BrandColors.TextPrimary else BrandColors.TextSecondary,
                        fontSize = 10.sp,
                        fontWeight = if (badge.unlocked) FontWeight.Bold else FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        badge.progressLabel,
                        color = if (badge.unlocked) BrandColors.Neon else BrandColors.TextSecondary.copy(alpha = 0.7f),
                        fontSize = 9.sp,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
