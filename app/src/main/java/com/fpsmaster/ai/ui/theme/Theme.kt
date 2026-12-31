package com.fpsmaster.ai.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object FpsColors {
    val ObsidianBg = Color(0xFF05070C)
    val CarbonSurface = Color(0xFF0B101B)
    val GlassFill = Color(0xFF121A2B)
    val GlassFillStrong = Color(0xFF172136)
    val BorderSubtle = Color(0xFF28354F)

    val Cyan = Color(0xFF00E5FF)
    val CyanDim = Color(0xFF0091A8)
    val Crimson = Color(0xFFFF2E54)
    val CrimsonDim = Color(0xFFB31A38)
    val Violet = Color(0xFF8B5CF6)
    val Emerald = Color(0xFF00E676)
    val Amber = Color(0xFFFFB300)

    val TextPrimary = Color(0xFFF1F5F9)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)
}

private val DarkScheme = darkColorScheme(
    primary = FpsColors.Cyan,
    onPrimary = Color(0xFF021319),
    secondary = FpsColors.Crimson,
    onSecondary = Color.White,
    tertiary = FpsColors.Violet,
    onTertiary = Color.White,
    background = FpsColors.ObsidianBg,
    onBackground = FpsColors.TextPrimary,
    surface = FpsColors.CarbonSurface,
    onSurface = FpsColors.TextPrimary,
    surfaceVariant = FpsColors.GlassFill,
    onSurfaceVariant = FpsColors.TextSecondary,
    outline = FpsColors.BorderSubtle,
    error = Color(0xFFFF5252),
    onError = Color.White
)

private val FpsTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Black,
        fontSize = 26.sp,
        letterSpacing = 0.8.sp,
        color = FpsColors.TextPrimary
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 20.sp,
        letterSpacing = 0.4.sp,
        color = FpsColors.TextPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        letterSpacing = 0.2.sp,
        color = FpsColors.TextPrimary
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        letterSpacing = 0.25.sp,
        color = FpsColors.TextPrimary
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp,
        color = FpsColors.TextSecondary
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        color = FpsColors.TextSecondary
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        letterSpacing = 0.6.sp,
        color = FpsColors.TextPrimary
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.sp,
        letterSpacing = 0.4.sp,
        color = FpsColors.TextMuted
    )
)

private val FpsShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp)
)

@Composable
fun FpsMasterTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkScheme,
        typography = FpsTypography,
        shapes = FpsShapes,
        content = content
    )
}
