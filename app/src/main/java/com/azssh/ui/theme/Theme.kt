package com.azssh.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** AzSSH 深色科技风配色 */
object Az {
    val Bg = Color(0xFF06090D)
    val Surface = Color(0xFF0B121A)
    val SurfaceHigh = Color(0xFF111B26)
    val SurfaceHigher = Color(0xFF17232F)
    val Border = Color(0xFF1E2C39)
    val Accent = Color(0xFF22D3EE)
    val AccentDim = Color(0xFF0E7490)
    val Green = Color(0xFF34D399)
    val Amber = Color(0xFFFBBF24)
    val Red = Color(0xFFF87171)
    val TextPrimary = Color(0xFFE6F1F8)
    val TextSecondary = Color(0xFF8FA3B3)
    val TextMuted = Color(0xFF5C7183)
    val TerminalBg = Color(0xFF05080C)
}

private val AzColorScheme = darkColorScheme(
    primary = Az.Accent,
    onPrimary = Color(0xFF04141A),
    primaryContainer = Az.AccentDim,
    onPrimaryContainer = Az.TextPrimary,
    secondary = Az.Green,
    onSecondary = Color(0xFF04140E),
    tertiary = Az.Amber,
    background = Az.Bg,
    onBackground = Az.TextPrimary,
    surface = Az.Surface,
    onSurface = Az.TextPrimary,
    surfaceVariant = Az.SurfaceHigh,
    onSurfaceVariant = Az.TextSecondary,
    surfaceContainer = Az.Surface,
    surfaceContainerHigh = Az.SurfaceHigh,
    surfaceContainerHighest = Az.SurfaceHigher,
    outline = Az.Border,
    outlineVariant = Az.Border,
    error = Az.Red,
    onError = Color(0xFF1A0505),
)

private val AzTypography = Typography(
    displaySmall = TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, fontSize = 30.sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, fontSize = 24.sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 19.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 15.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 15.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 13.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 12.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 13.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 10.sp),
)

@Composable
fun AzTheme(content: @Composable () -> Unit) {
    // 设计为始终深色，保持终端类工具的视觉一致性
    isSystemInDarkTheme()
    MaterialTheme(
        colorScheme = AzColorScheme,
        typography = AzTypography,
        content = content,
    )
}
