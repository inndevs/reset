package com.schneidermayer.reset.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.schneidermayer.reset.ThemeMode

val HeroSurface = Color(0xFF122923)
val HeroMint = Color(0xFFA2E8D0)
val HeroMuted = Color(0xFFBDD4C9)
val HeroInk = Color(0xFFF4FBF6)

private val light = lightColorScheme(
    primary = Color(0xFF0D5946),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCEEDDF),
    onPrimaryContainer = Color(0xFF124534),
    secondary = Color(0xFF42634F),
    secondaryContainer = Color(0xFFDFEDE1),
    onSecondaryContainer = Color(0xFF253F32),
    background = Color(0xFFF5F4ED),
    onBackground = Color(0xFF172822),
    surface = Color(0xFFF5F4ED),
    onSurface = Color(0xFF172822),
    surfaceContainerLowest = Color(0xFFFFFEF9),
    surfaceContainerLow = Color(0xFFFCFBF5),
    surfaceContainer = Color(0xFFECEFE5),
    surfaceContainerHigh = Color(0xFFE5EAE0),
    surfaceContainerHighest = Color(0xFFDCE5DA),
    onSurfaceVariant = Color(0xFF4D6056),
    outline = Color(0xFF738479),
    outlineVariant = Color(0xFFD9E1D6),
)

private val dark = darkColorScheme(
    primary = HeroMint,
    onPrimary = Color(0xFF103D30),
    primaryContainer = Color(0xFF214C3D),
    onPrimaryContainer = Color(0xFFD0F5E5),
    secondary = Color(0xFFABCEC2),
    secondaryContainer = Color(0xFF2C403B),
    onSecondaryContainer = Color(0xFFD4E9E2),
    background = Color(0xFF101B17),
    onBackground = Color(0xFFE4ECE7),
    surface = Color(0xFF101B17),
    onSurface = Color(0xFFE4ECE7),
    surfaceContainerLowest = Color(0xFF0B1511),
    surfaceContainerLow = Color(0xFF17251F),
    surfaceContainer = Color(0xFF1C2D25),
    surfaceContainerHigh = Color(0xFF24372D),
    surfaceContainerHighest = Color(0xFF304338),
    onSurfaceVariant = Color(0xFFAABCB5),
    outline = Color(0xFF9CAA9D),
    outlineVariant = Color(0xFF34493E),
)

private val defaults = Typography()
private val typography = Typography(
    displayLarge = defaults.displayLarge.copy(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, letterSpacing = (-2).sp),
    displayMedium = defaults.displayMedium.copy(fontWeight = FontWeight.Medium, letterSpacing = (-1.5).sp),
    displaySmall = defaults.displaySmall.copy(fontWeight = FontWeight.Medium, letterSpacing = (-1).sp),
    headlineLarge = defaults.headlineLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.7).sp),
    headlineMedium = defaults.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.7).sp),
    headlineSmall = defaults.headlineSmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.4).sp),
    titleLarge = defaults.titleLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    titleMedium = defaults.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    labelMedium = defaults.labelMedium.copy(fontWeight = FontWeight.Medium),
)

private val shapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(17.dp),
    large = RoundedCornerShape(23.dp),
    extraLarge = RoundedCornerShape(31.dp),
)

@Composable
fun resetDarkTheme(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun ResetTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (darkTheme) dark else light, typography = typography, shapes = shapes, content = content)
}

@Composable
fun ResetHero(onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val gradient = Brush.linearGradient(listOf(Color(0xFF173B31), HeroSurface, Color(0xFF244C3D)))
    val body: @Composable () -> Unit = { Box(Modifier.background(gradient)) { content() } }
    val modifier = Modifier.fillMaxWidth()
    val shape = MaterialTheme.shapes.extraLarge
    if (onClick != null) Surface(onClick, modifier, color = HeroSurface, contentColor = HeroInk, shape = shape, content = body)
    else Surface(modifier, color = HeroSurface, contentColor = HeroInk, shape = shape, content = body)
}
