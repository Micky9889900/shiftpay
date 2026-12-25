package com.frostcoregames.shiftpay.ui.trucker

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.frostcoregames.shiftpay.R
import com.frostcoregames.shiftpay.domain.AppStateData
import com.frostcoregames.shiftpay.domain.Currencies
import com.frostcoregames.shiftpay.share.CardFormat
import com.frostcoregames.shiftpay.share.CardLabels
import com.frostcoregames.shiftpay.share.WeeklyCardData
import com.frostcoregames.shiftpay.share.WeeklyCardRenderer
import com.frostcoregames.shiftpay.ui.theme.LocalShiftColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun cardLabels(state: AppStateData, data: WeeklyCardData): CardLabels = CardLabels(
    title = stringResource(R.string.card_title),
    distance = stringResource(R.string.card_distance),
    earnings = stringResource(R.string.card_earnings),
    hours = stringResource(R.string.card_hours),
    trips = stringResource(R.string.trips_label),
    perUnit = stringResource(R.string.earnings_per_unit, state.trucker.settings.distanceUnit.label),
    streak = stringResource(R.string.card_streak),
    streakValue = stringResource(R.string.card_streak_days, data.streakDays),
    region = regionLabel(state.trucker.settings.region),
    truckType = state.trucker.settings.activeTruckType()?.let { truckTypeLabel(it) } ?: "",
    brandTagline = stringResource(R.string.card_tagline),
    playLink = stringResource(R.string.card_play_link)
)

@Composable
fun WeeklyCardDialog(
    state: AppStateData,
    data: WeeklyCardData,
    heading: String,
    onDismiss: () -> Unit
) {
    val colors = LocalShiftColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var format by remember { mutableStateOf(CardFormat.STORY) }
    var hideAmount by remember { mutableStateOf(false) }
    val labels = cardLabels(state, data)
    val currency = Currencies.byCode(state.currencyCode)
    val unit = state.trucker.settings.distanceUnit
    val locale = Locale.getDefault()

    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(format, hideAmount, data) {
        bitmap = withContext(Dispatchers.Default) {
            WeeklyCardRenderer.render(data, labels, format, hideAmount, currency.symbol, unit, locale, WeeklyCardRenderer.loadLogo(context))
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.92f)
                .clip(RoundedCornerShape(24.dp))
                .background(colors.surface)
                .border(1.dp, colors.border, RoundedCornerShape(24.dp))
                .padding(18.dp)
        ) {
            Text(heading, color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                val bmp = bitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = heading,
                        modifier = Modifier.fillMaxHeight().clip(RoundedCornerShape(14.dp))
                    )
                } else {
                    CircularProgressIndicator(color = colors.emerald)
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FormatChip(stringResource(R.string.card_format_story), format == CardFormat.STORY, Modifier.weight(1f)) { format = CardFormat.STORY }
                FormatChip(stringResource(R.string.card_format_square), format == CardFormat.SQUARE, Modifier.weight(1f)) { format = CardFormat.SQUARE }
            }
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.card_hide_amount), color = colors.textPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Switch(
                    checked = hideAmount,
                    onCheckedChange = { hideAmount = it },
                    colors = SwitchDefaults.colors(checkedTrackColor = colors.emerald)
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.card_close), color = colors.textSecondary)
                }
                Button(
                    onClick = {
                        val bmp = bitmap ?: return@Button
                        scope.launch {
                            val file = withContext(Dispatchers.IO) {
                                WeeklyCardRenderer.save(context, bmp, "ShiftPay_Week_" + data.weekKey + "_" + format.name.lowercase() + ".png")
                            }
                            WeeklyCardRenderer.share(
                                context, file,
                                context.getString(R.string.card_share_text, context.getString(R.string.card_play_link)),
                                context.getString(R.string.card_share_week)
                            )
                        }
                    },
                    enabled = bitmap != null,
                    modifier = Modifier.weight(2f).height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.emerald)
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.card_share), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun FormatChip(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = LocalShiftColors.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) colors.emerald.copy(alpha = 0.18f) else colors.surfaceElevated)
            .border(1.dp, if (selected) colors.emerald else colors.border, RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (selected) colors.emerald else colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}
