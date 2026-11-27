package com.schneidermayer.reset.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.schneidermayer.reset.ThemeMode

val HeroSurface = Color(0xFF172523)
val HeroMint = Color(0xFFA6E6CE)
val HeroMuted = Color(0xFFB9CBC6)

private val light = lightColorScheme(
    primary = Color(0xFF17634F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD9F2E8),
    onPrimaryContainer = Color(0xFF153D31),
    secondary = Color(0xFF45645C),
    secondaryContainer = Color(0xFFDBEAE5),
    onSecondaryContainer = Color(0xFF203D37),
    background = Color(0xFFF6F7F4),
    onBackground = Color(0xFF18231F),
    surface = Color(0xFFF6F7F4),
    onSurface = Color(0xFF18231F),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFEDF1ED),
    surfaceContainerHigh = Color(0xFFE7EDE8),
    surfaceContainerHighest = Color(0xFFDFE6DF),
    onSurfaceVariant = Color(0xFF51615B),
    outline = Color(0xFF74847D),
    outlineVariant = Color(0xFFDCE4DE),
)

private val dark = darkColorScheme(
    primary = Color(0xFF91D7BE),
    onPrimary = Color(0xFF0D392C),
    primaryContainer = Color(0xFF23483D),
    onPrimaryContainer = Color(0xFFC2EEDE),
    secondary = Color(0xFFABCEC2),
    secondaryContainer = Color(0xFF2C403B),
    onSecondaryContainer = Color(0xFFD4E9E2),
    background = Color(0xFF101413),
    onBackground = Color(0xFFE4ECE7),
    surface = Color(0xFF101413),
    onSurface = Color(0xFFE4ECE7),
    surfaceContainerLowest = Color(0xFF0B100F),
    surfaceContainerLow = Color(0xFF191F1D),
    surfaceContainer = Color(0xFF1E2724),
    surfaceContainerHigh = Color(0xFF26312D),
    surfaceContainerHighest = Color(0xFF2F3B36),
    onSurfaceVariant = Color(0xFFAABCB5),
    outline = Color(0xFF9CAA9D),
    outlineVariant = Color(0xFF35443E),
)

private val defaults = Typography()
private val typography = Typography(
    displayLarge = defaults.displayLarge.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, letterSpacing = (-2).sp),
    displayMedium = defaults.displayMedium.copy(fontWeight = FontWeight.Medium, letterSpacing = (-1.5).sp),
    displaySmall = defaults.displaySmall.copy(fontWeight = FontWeight.Medium, letterSpacing = (-1).sp),
    headlineLarge = defaults.headlineLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.7).sp),
    headlineMedium = defaults.headlineMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp),
    titleLarge = defaults.titleLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
)

@Composable
fun resetDarkTheme(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun ResetTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (darkTheme) dark else light, typography = typography, content = content)
}
