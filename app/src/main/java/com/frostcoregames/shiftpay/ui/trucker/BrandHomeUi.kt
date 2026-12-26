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
import androidx.compose.ui.platform.LocalLayoutDirection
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
    val Neon = Color(0xFF5CFF3A)
    val NeonDeep = Color(0xFF22C55E)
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
            Icon(
                icon, contentDescription = null, tint = BrandColors.Neon,
                modifier = Modifier.size(32.dp)
            )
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

/** Back row shown above the Driving Hours screen (opened from the home tiles). */
@Composable
fun BackToHomeRow(onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onBack() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.nav_home), tint = BrandColors.Neon)
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.nav_home), color = BrandColors.Neon, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
}
