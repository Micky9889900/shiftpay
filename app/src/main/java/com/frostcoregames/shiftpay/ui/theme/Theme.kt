package com.frostcoregames.shiftpay.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.frostcoregames.shiftpay.domain.ThemePreference

data class ShiftPayColors(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val emerald: Color,
    val emeraldSoft: Color,
    val cyan: Color,
    val amber: Color,
    val coral: Color,
    val coralSoft: Color
)

private val DarkShiftColors = ShiftPayColors(
    isDark = true,
    background = Color(0xFF0A0E17),
    surface = Color(0xFF121927),
    surfaceElevated = Color(0xFF1A2336),
    border = Color(0xFF23304A),
    textPrimary = Color(0xFFF8FAFC),
    textSecondary = Color(0xFF94A3B8),
    emerald = Color(0xFF10B981),
    emeraldSoft = Color(0xFF064E3B),
    cyan = Color(0xFF22D3EE),
    amber = Color(0xFFF59E0B),
    coral = Color(0xFFF43F5E),
    coralSoft = Color(0xFF4C0519)
)

private val LightShiftColors = ShiftPayColors(
    isDark = false,
    background = Color(0xFFF4F6FA),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFEDF2F7),
    border = Color(0xFFE2E8F0),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF64748B),
    emerald = Color(0xFF059669),
    emeraldSoft = Color(0xFFD1FAE5),
    cyan = Color(0xFF0891B2),
    amber = Color(0xFFD97706),
    coral = Color(0xFFE11D48),
    coralSoft = Color(0xFFFFE4E6)
)

val LocalShiftColors = staticCompositionLocalOf { DarkShiftColors }

private val ShiftTypography = Typography(
    displaySmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 34.sp, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 24.sp, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 19.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.Normal, fontSize = 15.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.Normal, fontSize = 13.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 12.sp, letterSpacing = 0.4.sp)
)

@Composable
fun ShiftPayTheme(
    preference: ThemePreference,
    content: @Composable () -> Unit
) {
    val useDark = when (preference) {
        ThemePreference.DARK -> true
        ThemePreference.LIGHT -> false
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
    }
    val palette = if (useDark) DarkShiftColors else LightShiftColors

    val colorScheme = if (useDark) {
        darkColorScheme(
            primary = palette.emerald,
            secondary = palette.cyan,
            tertiary = palette.amber,
            error = palette.coral,
            background = palette.background,
            surface = palette.surface,
            onPrimary = Color.White,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary
        )
    } else {
        lightColorScheme(
            primary = palette.emerald,
            secondary = palette.cyan,
            tertiary = palette.amber,
            error = palette.coral,
            background = palette.background,
            surface = palette.surface,
            onPrimary = Color.White,
            onBackground = palette.textPrimary,
            onSurface = palette.textPrimary
        )
    }

    CompositionLocalProvider(LocalShiftColors provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ShiftTypography,
            content = content
        )
    }
}
