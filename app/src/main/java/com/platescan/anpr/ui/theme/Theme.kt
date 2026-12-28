package com.platescan.anpr.ui.theme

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

// Control-room palette: deep ink surfaces, warm amber detection accents, cool cyan badges.
val Ink = Color(0xFF070C12)
val InkSoft = Color(0xFF0B131D)
val Panel = Color(0xFF101B27)
val PanelHigh = Color(0xFF172534)
val Line = Color(0xFF26394C)
val LineSoft = Color(0xFF1B2B3B)
val Amber = Color(0xFFFFC83D)
val AmberDeep = Color(0xFF3A2A00)
val Cyan = Color(0xFF4FC3F7)
val BadgeBlue = Color(0xFF3DA5F5)
val Success = Color(0xFF55E08F)
val Warning = Color(0xFFFFB547)
val Danger = Color(0xFFFF6B6B)
val TextPrimary = Color(0xFFF3F7FB)
val TextSecondary = Color(0xFF9CB0C4)
val TextMuted = Color(0xFF6F859A)

private val PlateColors = darkColorScheme(
    primary = Amber,
    onPrimary = Color(0xFF1C1500),
    primaryContainer = Color(0xFF3B2C04),
    onPrimaryContainer = Color(0xFFFFE59A),
    secondary = Cyan,
    onSecondary = Color(0xFF00202E),
    secondaryContainer = Color(0xFF0E2F42),
    onSecondaryContainer = Color(0xFFC7ECFF),
    tertiary = Success,
    onTertiary = Color(0xFF00210F),
    background = Ink,
    onBackground = TextPrimary,
    surface = Panel,
    onSurface = TextPrimary,
    surfaceVariant = PanelHigh,
    onSurfaceVariant = TextSecondary,
    surfaceTint = Amber,
    outline = Line,
    outlineVariant = LineSoft,
    error = Danger,
    onError = Color(0xFF2A0505),
    errorContainer = Color(0xFF401414),
    onErrorContainer = Color(0xFFFFDAD6),
    scrim = Color(0xFF000000),
)

private val PlateTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.4).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 23.sp,
        lineHeight = 29.sp,
        letterSpacing = (-0.25).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 19.sp,
        lineHeight = 25.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 19.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 19.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.3.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 10.sp,
        lineHeight = 13.sp,
        letterSpacing = 1.1.sp,
    ),
)

private val PlateShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp),
)

@Composable
fun PlateScanTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PlateColors,
        typography = PlateTypography,
        shapes = PlateShapes,
        content = content,
    )
}
