package com.frostcoregames.shiftpay.ui.trucker

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.frostcoregames.shiftpay.R
import com.frostcoregames.shiftpay.ui.theme.LocalShiftColors
import com.frostcoregames.shiftpay.voice.VoiceListener
import com.frostcoregames.shiftpay.voice.VoiceLocales
import java.util.Locale

/** Big round mic button for the Drive tab. */
@Composable
fun VoiceMicButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalShiftColors.current
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(colors.emerald.copy(alpha = 0.16f))
            .border(1.dp, colors.emerald.copy(alpha = 0.7f), CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Rounded.Mic, contentDescription = stringResource(R.string.voice_title), tint = colors.emerald)
    }
}

private enum class VoiceUiState { REQUESTING, DENIED, LISTENING, PROCESSING, DONE, UNAVAILABLE, ERROR }

/**
 * Listens for one command, hands the recognition hypotheses to [onHeard] and shows the spoken
 * confirmation text returned by it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceCommandSheet(
    languageTag: String,
    onHeard: (List<String>) -> String,
    onDismiss: () -> Unit
) {
    val colors = LocalShiftColors.current
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    fun hasMic() = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    var uiState by remember { mutableStateOf(if (hasMic()) VoiceUiState.LISTENING else VoiceUiState.REQUESTING) }
    var heardText by remember { mutableStateOf("") }
    var reply by remember { mutableStateOf("") }
    var listenKey by remember { mutableStateOf(0) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        uiState = if (granted) VoiceUiState.LISTENING else VoiceUiState.DENIED
    }
    LaunchedEffect(Unit) {
        if (!hasMic()) permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    val listener = remember {
        VoiceListener(
            context = context,
            onReady = { },
            onResults = { list ->
                heardText = list.firstOrNull().orEmpty()
                reply = onHeard(list)
                uiState = VoiceUiState.DONE
            },
            onError = { code ->
                uiState = when (code) {
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> VoiceUiState.DENIED
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> VoiceUiState.ERROR
                    else -> VoiceUiState.ERROR
                }
            }
        )
    }
    DisposableEffect(Unit) { onDispose { listener.destroy() } }

    LaunchedEffect(uiState, listenKey) {
        if (uiState == VoiceUiState.LISTENING) {
            if (!listener.isAvailable()) {
                uiState = VoiceUiState.UNAVAILABLE
            } else {
                heardText = ""
                listener.start(VoiceLocales.forLanguage(languageTag.ifBlank { Locale.getDefault().language }))
            }
        }
    }

    val pulse = rememberInfiniteTransition(label = "mic")
    val scale by pulse.animateFloat(
        initialValue = 1f, targetValue = 1.12f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "micScale"
    )

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = colors.surface) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(stringResource(R.string.voice_title), color = colors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 20.sp)
            Spacer(Modifier.height(20.dp))
            val listening = uiState == VoiceUiState.LISTENING
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .scale(if (listening) scale else 1f)
                    .clip(CircleShape)
                    .background(if (listening) colors.emerald else colors.surfaceElevated)
                    .clickable(enabled = uiState == VoiceUiState.ERROR || uiState == VoiceUiState.DONE) {
                        uiState = VoiceUiState.LISTENING
                        listenKey++
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.Mic, contentDescription = null,
                    tint = if (listening) colors.background else colors.textSecondary,
                    modifier = Modifier.size(44.dp)
                )
            }
            Spacer(Modifier.height(18.dp))
            val status = when (uiState) {
                VoiceUiState.REQUESTING -> stringResource(R.string.voice_permission_needed)
                VoiceUiState.DENIED -> stringResource(R.string.voice_permission_denied)
                VoiceUiState.LISTENING -> stringResource(R.string.voice_listening)
                VoiceUiState.PROCESSING -> stringResource(R.string.voice_listening)
                VoiceUiState.DONE -> reply
                VoiceUiState.UNAVAILABLE -> stringResource(R.string.voice_unavailable)
                VoiceUiState.ERROR -> stringResource(R.string.voice_not_heard)
            }
            Text(status, color = colors.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            if (heardText.isNotBlank() && uiState == VoiceUiState.DONE) {
                Spacer(Modifier.height(6.dp))
                Text("“" + heardText + "”", color = colors.textSecondary, fontSize = 13.sp, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(18.dp))

            when (uiState) {
                VoiceUiState.DENIED -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }) {
                            Text(stringResource(R.string.voice_try_again))
                        }
                        Button(
                            onClick = {
                                context.startActivity(
                                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = colors.emerald)
                        ) { Text(stringResource(R.string.voice_open_settings)) }
                    }
                }
                VoiceUiState.ERROR, VoiceUiState.DONE -> {
                    OutlinedButton(onClick = { uiState = VoiceUiState.LISTENING; listenKey++ }) {
                        Text(stringResource(if (uiState == VoiceUiState.ERROR) R.string.voice_try_again else R.string.voice_speak_again))
                    }
                }
                else -> {}
            }

            Spacer(Modifier.height(18.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.surfaceElevated)
                    .padding(14.dp)
            ) {
                Text(stringResource(R.string.voice_examples_title), color = colors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.voice_examples), color = colors.textPrimary, fontSize = 13.sp, lineHeight = 19.sp)
            }
        }
    }
}
