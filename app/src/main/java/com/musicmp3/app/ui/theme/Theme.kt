package com.musicmp3.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val Teal = Color(0xFF2DD4BF)
private val DeepTeal = Color(0xFF0D9488)
private val Night = Color(0xFF0B1220)
private val NightElevated = Color(0xFF151E2E)
private val Mist = Color(0xFFE8EEF7)
private val SoftGray = Color(0xFF9AA8BC)

private val DarkColors = darkColorScheme(
    primary = Teal,
    onPrimary = Night,
    secondary = DeepTeal,
    background = Night,
    surface = NightElevated,
    onBackground = Mist,
    onSurface = Mist,
    onSurfaceVariant = SoftGray,
    surfaceVariant = Color(0xFF1C2738)
)

private val LightColors = lightColorScheme(
    primary = DeepTeal,
    onPrimary = Color.White,
    secondary = Teal,
    background = Color(0xFFF3F7FB),
    surface = Color.White,
    onBackground = Night,
    onSurface = Night,
    onSurfaceVariant = Color(0xFF5A6A7E),
    surfaceVariant = Color(0xFFE4EBF4)
)

private val Serif = FontFamily.Serif
private val Sans = FontFamily.SansSerif

private val AppTypography = Typography(
    displayLarge = TextStyle(fontFamily = Serif, fontWeight = FontWeight.SemiBold, fontSize = 40.sp),
    headlineLarge = TextStyle(fontFamily = Serif, fontWeight = FontWeight.SemiBold, fontSize = 30.sp),
    headlineMedium = TextStyle(fontFamily = Serif, fontWeight = FontWeight.SemiBold, fontSize = 24.sp),
    titleLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 20.sp),
    titleMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    bodyLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 16.sp),
    bodyMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 14.sp),
    labelLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
)

@Composable
fun MusicMp3Theme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = AppTypography,
        content = content
    )
}
